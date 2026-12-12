import SwiftUI

/// Inloggen of het beheer, met het vergrendelscherm erover (zoals PasrBeheer).
struct RootView: View {
    @State private var store = StandrStore.shared
    @State private var lock = AppLock.shared
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        ZStack {
            Theme.bg.ignoresSafeArea()
            StandrRoot()
            if shielded {
                LockView(showButton: showUnlockButton)
                    .transition(.opacity)
                    .zIndex(10)
            }
        }
        .animation(.easeOut(duration: 0.2), value: shielded)
        // Na inloggen (nieuwe sessie) dit apparaat aanmelden voor de melding "Nieuw account".
        .onChange(of: store.session?.token) { _, token in
            if token != nil { BeheerPush.shared.sync(force: true) }
        }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active { Task { await BeheerPush.shared.refresh() } }
            switch phase {
            case .active: lock.didEnterForeground()
            case .background: lock.didLeaveForeground()
            default:
                #if os(macOS)
                lock.didLeaveForeground()
                #endif
                break
            }
        }
    }

    private var showUnlockButton: Bool {
        #if os(iOS)
        lock.isLocked && scenePhase == .active
        #else
        lock.isLocked
        #endif
    }

    /// Vergrendeld; op iPhone/iPad ook afgeschermd in de app-wisselaar.
    private var shielded: Bool {
        guard store.isSignedIn, lock.enabled, lock.canLock else { return false }
        #if os(iOS)
        return lock.isLocked || scenePhase != .active
        #else
        return lock.isLocked
        #endif
    }
}

/// Vergrendelscherm: vraagt meteen om Face ID / Touch ID; de knop is er voor als je annuleert.
struct LockView: View {
    let showButton: Bool
    @State private var lock = AppLock.shared

    var body: some View {
        ZStack {
            Theme.bg.ignoresSafeArea()
            RadialGradient(colors: [Theme.accent.opacity(0.25), .clear], center: .top, startRadius: 0, endRadius: 520)
                .ignoresSafeArea()
            VStack(spacing: 28) {
                BeheerLogo(size: 30)
                if showButton {
                    Button {
                        Task { await lock.unlock() }
                    } label: {
                        Label("Ontgrendel met \(lock.biometryName)", systemImage: lock.biometryIcon)
                            .fontWeight(.semibold)
                            .padding(.horizontal, 8).frame(minHeight: 40)
                    }
                    .buttonStyle(.borderedProminent)
                    .keyboardShortcut(.defaultAction)
                }
            }
        }
        .task(id: showButton) {
            if showButton && !lock.autoUnlockTried {
                lock.autoUnlockTried = true
                await lock.unlock()
            }
        }
    }
}
