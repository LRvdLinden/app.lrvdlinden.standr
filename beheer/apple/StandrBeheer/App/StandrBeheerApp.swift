import SwiftUI

/// StandrBeheer: eigen beheer-app van Standr (iPhone, iPad en Mac), naast de Standr-omgeving in LRbeheer.
/// Zelfde gegevens en inlog als LRbeheer en het web-beheer op standr.lrvdlinden.app/beheer.
@main
struct StandrBeheerApp: App {
    #if os(macOS)
    @NSApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate
    #else
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate
    #endif
    @AppStorage(AppearanceSetting.key) private var appearance: AppearanceSetting = .system

    var body: some Scene {
        #if os(macOS)
        WindowGroup {
            root.frame(minWidth: 880, minHeight: 600)
        }
        .defaultSize(width: 1120, height: 780)
        .windowResizability(.contentMinSize)
        .commands { BeheerCommands() }

        Settings {
            NavigationStack { SettingsView() }
                .preferredColorScheme(appearance.colorScheme)
                .tint(Theme.accent)
                .frame(width: 520, height: 640)
        }
        #else
        WindowGroup { root }
        #endif
    }

    private var root: some View {
        RootView()
            .preferredColorScheme(appearance.colorScheme)
            .tint(Theme.accent)

    }
}

#if os(macOS)
/// Menubalk: Vernieuwen (⌘R) en links.
struct BeheerCommands: Commands {
    var body: some Commands {
        CommandGroup(replacing: .newItem) {}
        CommandMenu("Beheer") {
            Button("Vernieuwen") {
                Task { @MainActor in
                    await StandrStore.shared.load()
                    await StandrStore.shared.loadPush()
                    await StandrStore.shared.loadCatalog()
                    await StandrStore.shared.loadAccounts()
                }
            }
            .keyboardShortcut("r", modifiers: .command)
        }
        CommandGroup(replacing: .help) {
            Button(String("standr.lrvdlinden.app/beheer")) { NSWorkspace.shared.open(StandrStore.web) }
            Button(String("standr.lrvdlinden.app")) { NSWorkspace.shared.open(StandrStore.site) }
            Button("Builds op GitHub") { NSWorkspace.shared.open(StandrStore.actions) }
        }
    }
}
#endif
