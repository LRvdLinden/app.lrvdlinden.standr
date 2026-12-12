import Foundation
import LocalAuthentication
import Observation

/// Vergrendelen met Face ID / Touch ID (of de toegangscode). Zoals PasrBeheer: op iPhone en iPad bij elke terugkeer,
/// op de Mac na 5 minuten niet voorop. Uitzetten alleen na bevestigen.
@MainActor
@Observable
final class AppLock {
    static let shared = AppLock()
    private static let key = "lock.enabled"
    #if os(macOS)
    static let lockAfter: TimeInterval = 5 * 60
    #else
    static let lockAfter: TimeInterval = 0
    #endif

    var enabled: Bool { didSet { UserDefaults.standard.set(enabled, forKey: Self.key) } }
    private(set) var isLocked = false
    var autoUnlockTried = false
    private var backgroundSince: Date?

    private init() {
        UserDefaults.standard.register(defaults: [Self.key: true])
        enabled = UserDefaults.standard.bool(forKey: Self.key)
        isLocked = enabled && canLock && StandrStore.shared.isSignedIn
    }

    var canLock: Bool { LAContext().canEvaluatePolicy(.deviceOwnerAuthentication, error: nil) }

    var biometryName: String {
        let ctx = LAContext()
        _ = ctx.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: nil)
        switch ctx.biometryType {
        case .faceID: return "Face ID"
        case .touchID: return "Touch ID"
        case .opticID: return "Optic ID"
        default:
            #if os(macOS)
            return String(localized: "je wachtwoord")
            #else
            return String(localized: "je toegangscode")
            #endif
        }
    }

    var biometryIcon: String {
        let ctx = LAContext()
        _ = ctx.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: nil)
        switch ctx.biometryType {
        case .faceID: return "faceid"
        case .touchID: return "touchid"
        case .opticID: return "opticid"
        default: return "lock.open"
        }
    }

    func unlock() async {
        let ctx = LAContext()
        ctx.localizedCancelTitle = String(localized: "Annuleren")
        guard ctx.canEvaluatePolicy(.deviceOwnerAuthentication, error: nil) else { isLocked = false; return }
        if (try? await ctx.evaluatePolicy(.deviceOwnerAuthentication, localizedReason: String(localized: "Ontgrendel StandrBeheer"))) == true {
            isLocked = false
        }
    }

    func setEnabled(_ on: Bool) async {
        guard !on else { enabled = true; return }
        let ctx = LAContext()
        guard ctx.canEvaluatePolicy(.deviceOwnerAuthentication, error: nil) else { enabled = false; return }
        let ok = (try? await ctx.evaluatePolicy(.deviceOwnerAuthentication, localizedReason: String(localized: "Vergrendeling uitzetten"))) == true
        enabled = !ok
    }

    func didLeaveForeground() {
        if backgroundSince == nil { backgroundSince = .now }
    }

    func didEnterForeground() {
        defer { backgroundSince = nil }
        guard let since = backgroundSince, enabled, StandrStore.shared.isSignedIn, !isLocked, canLock else { return }
        if Date.now.timeIntervalSince(since) >= Self.lockAfter {
            isLocked = true
            autoUnlockTried = false
        }
    }
}
