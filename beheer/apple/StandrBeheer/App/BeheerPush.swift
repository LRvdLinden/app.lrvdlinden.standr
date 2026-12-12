import Foundation
import Observation
import SwiftUI
import UserNotifications
#if os(macOS)
import AppKit
#else
import UIKit
#endif

/// Pushmeldingen van StandrBeheer: melding "Nieuw Standr-account" (zonder e-mailadres) zodra er een account bij komt.
///
/// De centrale functie `lrbeheer` controleert elke 5 minuten de accounts van het Standr-project en stuurt de melding
/// (topic app.lrvdlinden.standr.beheer) naar apparaten die zich met `standr_beheer_register` hebben aangemeld. Aanmelden
/// kan alleen met een geldige Standr-sessie (gedeelde beheer-inlog); het token staat alleen op de server.
@MainActor
@Observable
final class BeheerPush {
    static let shared = BeheerPush()

    enum Permission: Equatable { case unknown, notDetermined, denied, allowed }

    private(set) var permission: Permission = .unknown
    private(set) var registered = false
    private(set) var lastError: String?
    /// Schakelaar "Nieuw account" in Instellingen.
    var newAccount: Bool {
        didSet {
            guard newAccount != oldValue else { return }
            defaults.set(newAccount, forKey: K.newAccount)
            sync(force: true)
        }
    }

    @ObservationIgnored private let defaults = UserDefaults.standard
    @ObservationIgnored private var token: String?
    @ObservationIgnored private var syncing = false

    private enum K {
        static let deviceID = "push.device_id"
        static let newAccount = "push.kind.account"
        static let registration = "push.registration"
    }

    private init() {
        newAccount = defaults.object(forKey: K.newAccount) as? Bool ?? true
        registered = defaults.string(forKey: K.registration) != nil
    }

    var deviceID: String {
        if let id = defaults.string(forKey: K.deviceID) { return id }
        let id = UUID().uuidString
        defaults.set(id, forKey: K.deviceID)
        return id
    }

    static var sandbox: Bool {
        #if DEBUG
        return true
        #else
        return false
        #endif
    }

    static var platform: String {
        #if os(macOS)
        return "macos"
        #else
        return UIDevice.current.userInterfaceIdiom == .pad ? "ipados" : "ios"
        #endif
    }

    /// Toestemming lezen en (als het mag) bij APNs registreren; elke start levert zo een eventueel nieuw token.
    func refresh() async {
        let s = await UNUserNotificationCenter.current().notificationSettings()
        switch s.authorizationStatus {
        case .notDetermined: permission = .notDetermined
        case .denied: permission = .denied
        default: permission = .allowed
        }
        guard permission == .allowed else { return }
        #if os(macOS)
        NSApplication.shared.registerForRemoteNotifications()
        #else
        UIApplication.shared.registerForRemoteNotifications()
        #endif
    }

    /// Systeemvraag (Instellingen → Meldingen → Aanzetten); bij "geweigerd" de systeeminstellingen openen.
    func requestPermission() async {
        if permission == .denied {
            #if os(macOS)
            if let url = URL(string: "x-apple.systempreferences:com.apple.Notifications-Settings.extension") { NSWorkspace.shared.open(url) }
            #else
            if let url = URL(string: UIApplication.openSettingsURLString) { await UIApplication.shared.open(url) }
            #endif
            return
        }
        _ = try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge])
        await refresh()
    }

    func didRegister(deviceToken: Data) {
        token = deviceToken.map { String(format: "%02x", $0) }.joined()
        sync(force: false)
    }

    func didFail(_ error: Error) {
        lastError = error.localizedDescription
    }

    private var signature: String? {
        token.map { [$0, Self.sandbox ? "sandbox" : "production", newAccount ? "1" : "0",
                     Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String ?? ""].joined(separator: "|") }
    }

    /// Aanmelden bij lrbeheer (na inloggen, bij een nieuw token of een gewijzigde schakelaar).
    func sync(force: Bool) {
        guard !syncing, permission == .allowed, let token, let sig = signature,
              let session = StandrStore.shared.session, StandrStore.shared.isSignedIn else { return }
        if !force, defaults.string(forKey: K.registration) == sig { registered = true; return }
        syncing = true
        Task {
            defer { syncing = false }
            do {
                try await call(["action": "standr_beheer_register", "device_id": deviceID, "apns_token": token,
                                "sandbox": Self.sandbox, "platform": Self.platform, "kinds": ["account": newAccount]],
                               auth: session.token)
                defaults.set(sig, forKey: K.registration)
                registered = true
                lastError = nil
            } catch {
                lastError = error.localizedDescription
            }
        }
    }

    /// Afmelden (bij uitloggen): dit apparaat krijgt geen meldingen meer.
    func unregister(auth: String) async {
        _ = try? await call(["action": "standr_beheer_unregister", "device_id": deviceID], auth: auth)
        defaults.removeObject(forKey: K.registration)
        registered = false
    }

    /// Tik op een melding: de tab Accounts openen.
    func handle(_ info: [AnyHashable: Any]) {
        if (info["kind"] as? String) == "account" || (info["url"] as? String)?.contains("accounts") == true {
            StandrStore.shared.openAccounts = true
        }
    }

    private func call(_ body: [String: Any], auth: String) async throws {
        guard let url = URL(string: StandrStore.functionURL) else { throw StandrStore.Failure.network }
        var req = URLRequest(url: url, timeoutInterval: 30)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.setValue(StandrStore.publishableKey, forHTTPHeaderField: "apikey")
        req.setValue("Bearer \(auth)", forHTTPHeaderField: "Authorization")
        req.httpBody = try JSONSerialization.data(withJSONObject: body)
        let (data, resp): (Data, URLResponse)
        do { (data, resp) = try await URLSession.shared.data(for: req) } catch { throw StandrStore.Failure.network }
        let status = (resp as? HTTPURLResponse)?.statusCode ?? 0
        guard (200..<300).contains(status) else {
            if status == 401 { throw StandrStore.Failure.message(String(localized: "De meldingen staan nog niet live op de server. Start de workflow ‘LRbeheer push’ en probeer het opnieuw.")) }
            let code = ((try? JSONSerialization.jsonObject(with: data)) as? [String: Any])?["error"] as? String
            throw StandrStore.Failure.message(String(format: String(localized: "De pushfunctie gaf een fout (%@)."), code ?? String(status)))
        }
    }
}

// MARK: app-delegates

#if os(macOS)
final class AppDelegate: NSObject, NSApplicationDelegate, UNUserNotificationCenterDelegate {
    func applicationDidFinishLaunching(_ notification: Notification) {
        UNUserNotificationCenter.current().delegate = self
        Task { @MainActor in await BeheerPush.shared.refresh() }
    }

    func application(_ application: NSApplication, didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        Task { @MainActor in BeheerPush.shared.didRegister(deviceToken: deviceToken) }
    }

    func application(_ application: NSApplication, didFailToRegisterForRemoteNotificationsWithError error: Error) {
        Task { @MainActor in BeheerPush.shared.didFail(error) }
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification) async -> UNNotificationPresentationOptions {
        [.banner, .sound, .list]
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse) async {
        let info = response.notification.request.content.userInfo
        await MainActor.run { BeheerPush.shared.handle(info) }
    }
}
#else
final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(_ application: UIApplication, didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        Task { @MainActor in await BeheerPush.shared.refresh() }
        return true
    }

    func application(_ application: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        Task { @MainActor in BeheerPush.shared.didRegister(deviceToken: deviceToken) }
    }

    func application(_ application: UIApplication, didFailToRegisterForRemoteNotificationsWithError error: Error) {
        Task { @MainActor in BeheerPush.shared.didFail(error) }
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification) async -> UNNotificationPresentationOptions {
        [.banner, .sound, .list]
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse) async {
        let info = response.notification.request.content.userInfo
        await MainActor.run { BeheerPush.shared.handle(info) }
    }
}
#endif
