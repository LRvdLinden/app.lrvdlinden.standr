import SwiftUI

/// Instellingen: beveiliging, weergave, sessie, links, meer apps en de app-info.
struct SettingsView: View {
    @State private var store = StandrStore.shared
    @State private var lock = AppLock.shared
    @State private var push = BeheerPush.shared
    @AppStorage(AppearanceSetting.key) private var appearance: AppearanceSetting = .system
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        Form {
            Section {
                Toggle(isOn: Binding(get: { lock.enabled }, set: { on in Task { await lock.setEnabled(on) } })) {
                    Label("Vergrendelen met \(lock.biometryName)", systemImage: lock.biometryIcon)
                }
                .disabled(!lock.canLock)
            } header: {
                Text("Beveiliging")
            } footer: {
                #if os(macOS)
                Text("StandrBeheer vraagt om \(lock.biometryName) bij het openen en als de app 5 minuten niet voorop stond.")
                #else
                Text("StandrBeheer vraagt om \(lock.biometryName) bij het openen en elke keer dat je terugkomt in de app.")
                #endif
            }

            Section {
                if push.permission == .allowed {
                    Toggle(isOn: $push.newAccount) { Label("Nieuw account", systemImage: "person.badge.plus") }
                } else {
                    Button { Task { await push.requestPermission() } } label: {
                        Label(push.permission == .denied ? "Meldingen toestaan in Instellingen" : "Meldingen aanzetten", systemImage: "bell.badge")
                    }
                }
                if let e = push.lastError {
                    Text(verbatim: e).font(.footnote).foregroundStyle(Theme.bad)
                }
            } header: {
                Text("Meldingen")
            } footer: {
                Text("Een melding zodra er een Standr-account bij komt (binnen een paar minuten, zonder e-mailadres). Tik erop om Accounts te openen.")
            }

            Section("Weergave") {
                Picker("Weergave", selection: $appearance) {
                    ForEach(AppearanceSetting.allCases) { Text($0.label).tag($0) }
                }
            }

            Section {
                if let exp = store.session?.expires {
                    LabeledContent("Ingelogd tot",
                                   value: Date(timeIntervalSince1970: exp).formatted(.dateTime.weekday(.abbreviated).hour().minute()))
                    Button("Uitloggen", role: .destructive) { store.signOut(); dismiss() }
                } else {
                    Text("Niet ingelogd").foregroundStyle(.secondary)
                }
            } header: {
                Text("Sessie")
            } footer: {
                Text("Gedeelde beheer-inlog, zelfde als in LRbeheer. Het token (12 uur) staat alleen in de sleutelhanger van dit apparaat.")
            }

            Section("Links") {
                Link(destination: StandrStore.web) { Label(String("standr.lrvdlinden.app/beheer"), systemImage: "safari") }
                Link(destination: StandrStore.site) { Label(String("standr.lrvdlinden.app"), systemImage: "globe") }
                Link(destination: StandrStore.android) { Label("Android-pagina", systemImage: "arrow.down.app") }
                Link(destination: StandrStore.actions) { Label("Builds op GitHub", systemImage: "hammer") }
            }

            Section {
                MoreAppsCard()
                    .listRowInsets(EdgeInsets())
                    .listRowBackground(Color.clear)
            } header: {
                Text(MoreAppsText.current.section)
            }

            Section {
                AppInfoFooter()
                    .listRowInsets(EdgeInsets())
                    .listRowBackground(Color.clear)
            }
        }
        .formStyle(.grouped)
        .scrollContentBackground(.hidden)
        .background(Theme.bg)
        .navigationTitle("Instellingen")
        .task { await push.refresh() }
        #if os(iOS)
        .toolbar {
            ToolbarItem(placement: .confirmationAction) { Button("Klaar") { dismiss() } }
        }
        #endif
    }
}

/// Helemaal onderaan: icoon, versie (build) en © jaar appnaam.
struct AppInfoFooter: View {
    private let info = Bundle.main.infoDictionary ?? [:]
    private var appName: String { info["CFBundleDisplayName"] as? String ?? info["CFBundleName"] as? String ?? "StandrBeheer" }
    private var version: String { info["CFBundleShortVersionString"] as? String ?? "–" }
    private var build: String { info["CFBundleVersion"] as? String ?? "–" }
    private var year: String { String(Calendar.current.component(.year, from: .now)) }

    var body: some View {
        VStack(spacing: 10) {
            Image("AppIconDisplay")
                .resizable()
                .scaledToFit()
                .frame(width: 64, height: 64)
                .clipShape(RoundedRectangle(cornerRadius: 64 * 0.2237, style: .continuous))
                .accessibilityHidden(true)
                .padding(.bottom, 6)
            Text(verbatim: "\(AppInfoText.current.version): \(version) (\(build))")
            Text(verbatim: "© \(year) \(appName)")
        }
        .font(.subheadline)
        .foregroundStyle(.secondary)
        .multilineTextAlignment(.center)
        .frame(maxWidth: .infinity)
        .padding(.vertical, 24)
        .accessibilityElement(children: .combine)
    }
}

struct AppInfoText {
    let version: String
    static var current: AppInfoText {
        let lang = String((Bundle.main.preferredLocalizations.first ?? "en").prefix(2))
        return all[lang] ?? all["en"]!
    }
    static let all: [String: AppInfoText] = ["nl": .init(version: "Versie"), "en": .init(version: "Version")]
}
