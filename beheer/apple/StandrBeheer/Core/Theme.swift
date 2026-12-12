import SwiftUI

// Huisstijl van StandrBeheer: dezelfde bouwstenen als de Standr-omgeving in LRbeheer (Theme, lrCard, tegels),
// in de kleuren van Standr (blauw #3651E8, ink #121726). Color(light:dark:) staat in MoreAppsCard.swift.

extension Color {
    init(rgb v: UInt32) {
        self.init(red: Double((v >> 16) & 0xFF) / 255, green: Double((v >> 8) & 0xFF) / 255, blue: Double(v & 0xFF) / 255)
    }
}

enum Theme {
    static let accent = Color(light: 0x3651E8, dark: 0x8A9DFF)
    static let bg = Color(light: 0xF3F5F9, dark: 0x0D1018)
    static let surface = Color(light: 0xFFFFFF, dark: 0x161B27)
    static let ink = Color(light: 0x121726, dark: 0xE9ECF4)
    static let muted = Color(light: 0x5D6578, dark: 0x98A0B3)
    static let line = Color(light: 0xDDE2EC, dark: 0x262D3D)
    static let build = Color(light: 0xB4530D, dark: 0xF2A15E)
    static let good = Color(light: 0x0F766E, dark: 0x5EC8B8)
    static let bad = Color(light: 0xC0262D, dark: 0xFF7A80)

    /// Titels: systeemletter, afgerond en vet.
    static func display(_ style: Font.TextStyle) -> Font { .system(style, design: .rounded).weight(.bold) }
}

/// Weergave: Automatisch / Licht / Donker (Instellingen › Weergave).
enum AppearanceSetting: String, CaseIterable, Identifiable {
    case system, light, dark
    static let key = "ui.appearance"
    var id: String { rawValue }
    var label: LocalizedStringKey {
        switch self {
        case .system: "Automatisch"
        case .light: "Licht"
        case .dark: "Donker"
        }
    }
    var colorScheme: ColorScheme? {
        switch self {
        case .system: nil
        case .light: .light
        case .dark: .dark
        }
    }
}

/// Kaart: surface, dunne rand, radius 22 (zoals in LRbeheer).
struct CardBackground: ViewModifier {
    func body(content: Content) -> some View {
        content
            .padding(16)
            .background(Theme.surface, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).strokeBorder(Theme.line, lineWidth: 1))
    }
}

extension View {
    func lrCard() -> some View { modifier(CardBackground()) }
}

/// Kerncijfer-tegel (in LRbeheer: BekendrTile).
struct StatTile: View {
    let title: LocalizedStringKey
    let value: Int
    let symbol: String
    let color: Color
    var note: LocalizedStringKey?

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Label(title, systemImage: symbol)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(color)
            Text(value.formatted())
                .font(Theme.display(.title))
                .monospacedDigit()
                .contentTransition(.numericText())
            if let note { Text(note).font(.caption).foregroundStyle(.secondary) }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .lrCard()
    }
}

/// Datum van een dag uit de server ("yyyy-MM-dd", Nederlandse tijd zoals in LRbeheer).
enum DayFormat {
    static let formatter: DateFormatter = {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = TimeZone(identifier: "Europe/Amsterdam")
        f.dateFormat = "yyyy-MM-dd"
        return f
    }()
}

/// Woordmerk "standr BEHEER" met het app-icoon (login- en vergrendelscherm).
struct BeheerLogo: View {
    var size: CGFloat = 30
    var body: some View {
        HStack(spacing: size * 0.4) {
            Image("AppIconDisplay")
                .resizable()
                .scaledToFit()
                .frame(width: size * 1.8, height: size * 1.8)
                .clipShape(RoundedRectangle(cornerRadius: size * 0.4, style: .continuous))
            VStack(alignment: .leading, spacing: 0) {
                Text(verbatim: "standr").font(.system(size: size, weight: .heavy, design: .rounded))
                Text("BEHEER").font(.system(size: size * 0.42, weight: .bold)).kerning(2).foregroundStyle(Theme.accent)
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel("StandrBeheer")
    }
}
