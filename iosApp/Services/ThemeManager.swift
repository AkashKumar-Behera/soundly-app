import SwiftUI
import WidgetKit

enum SoundlyThemePreset: String, CaseIterable, Identifiable {
    case dark = "dark"
    case amoled = "amoled"
    case halloween = "halloween"
    case batman = "batman"
    case christmas = "christmas"
    case dynamic = "dynamic"
    case custom = "custom"

    var id: String { rawValue }

    var title: String {
        switch self {
        case .dark: return "Dark"
        case .amoled: return "Amoled"
        case .halloween: return "Halloween"
        case .batman: return "Batman"
        case .christmas: return "Christmas"
        case .dynamic: return "Dynamic"
        case .custom: return "Custom"
        }
    }

    var blurb: String {
        switch self {
        case .dark: return "Graphite and Soundly green."
        case .amoled: return "Pure black, saves battery on OLED."
        case .halloween: return "Purple night, pumpkin light, bats and cobwebs."
        case .batman: return "Gotham night, Bat-Signal yellow, rain and lightning."
        case .christmas: return "Pine night, gold and red lights, falling snow."
        case .dynamic: return "Colours from the song that is playing, across the whole app."
        case .custom: return "Your own accent and background colours, saved on this device."
        }
    }

    var previewBgHex: String {
        switch self {
        case .dark: return "#121214"
        case .amoled: return "#000000"
        case .halloween: return "#120B18"
        case .batman: return "#0A0C10"
        case .christmas: return "#0B1410"
        case .dynamic: return "#121214"
        case .custom: return "#121214"
        }
    }

    var previewAccentHex: String {
        switch self {
        case .dark: return "#1DB954"
        case .amoled: return "#1DB954"
        case .halloween: return "#FF7A1A"
        case .batman: return "#F5C518"
        case .christmas: return "#E53935"
        case .dynamic: return "#1DB954"
        case .custom: return "#1DB954"
        }
    }
}

enum DynamicStyle: String, CaseIterable, Identifiable {
    case classic, gradient, blurred
    var id: String { rawValue }
    var title: String {
        switch self {
        case .classic: return "Classic"
        case .gradient: return "Gradient"
        case .blurred: return "Blurred"
        }
    }
}

@MainActor
final class ThemeManager: ObservableObject {
    static let shared = ThemeManager()

    private let defaults = UserDefaults.standard
    private let kPreset = "soundly_theme_preset"
    private let kDynamicStyle = "soundly_dynamic_style"
    private let kCustomAccent = "soundly_custom_accent_hex"
    private let kCustomBg = "soundly_custom_bg_hex"

    @Published var preset: SoundlyThemePreset {
        didSet {
            defaults.set(preset.rawValue, forKey: kPreset)
            syncWidgetAccent()
        }
    }
    @Published var dynamicStyle: DynamicStyle {
        didSet { defaults.set(dynamicStyle.rawValue, forKey: kDynamicStyle) }
    }
    @Published var customAccentHex: String {
        didSet {
            defaults.set(customAccentHex, forKey: kCustomAccent)
            syncWidgetAccent()
        }
    }
    @Published var customBgHex: String {
        didSet { defaults.set(customBgHex, forKey: kCustomBg) }
    }

    /// Updated when the currently playing song changes (hue-based ambient glow).
    @Published var activeSongHue: Int = 14 {
        didSet { syncWidgetAccent() }
    }

    private func syncWidgetAccent() {
        UserDefaults(suiteName: "group.com.zemx.soundly")?.set(accent.toHex(), forKey: "soundly_widget_accent_hex")
        WidgetCenter.shared.reloadAllTimelines()
    }

    private init() {
        let savedPreset = defaults.string(forKey: kPreset) ?? "dark"
        self.preset = SoundlyThemePreset(rawValue: savedPreset) ?? .dark
        let savedStyle = defaults.string(forKey: kDynamicStyle) ?? "classic"
        self.dynamicStyle = DynamicStyle(rawValue: savedStyle) ?? .classic
        self.customAccentHex = defaults.string(forKey: kCustomAccent) ?? "#FF6B4A"
        self.customBgHex = defaults.string(forKey: kCustomBg) ?? "#0E0D0C"
    }

    var background: Color {
        switch preset {
        case .dark: return Color(hex: "#0E0D0C")
        case .amoled: return Color.black
        case .halloween: return Color(hex: "#120B18")
        case .batman: return Color(hex: "#0A0C10")
        case .christmas: return Color(hex: "#0B1410")
        case .dynamic: return Color(hex: "#0E0D0C")
        case .custom: return Color(hex: customBgHex)
        }
    }

    var surfaceContainer: Color {
        switch preset {
        case .amoled: return Color(hex: "#111111")
        case .halloween: return Color(hex: "#1C1324")
        case .batman: return Color(hex: "#141820")
        case .christmas: return Color(hex: "#13211B")
        case .custom: return Color(hex: customBgHex).lighter(by: 0.06)
        default: return Color(hex: "#1A1816")
        }
    }

    var surfaceContainerHigh: Color {
        switch preset {
        case .amoled: return Color(hex: "#1C1C1C")
        case .custom: return Color(hex: customBgHex).lighter(by: 0.12)
        default: return Color(hex: "#262320")
        }
    }

    var surfaceHigh: Color { surfaceContainerHigh }

    var onSurface: Color { Color(hex: "#F5F1EC") }
    var onSurfaceMuted: Color { Color(hex: "#A8A29E") }
    var outline: Color { Color(hex: "#322E2A") }
    var outlineSubtle: Color { Color(hex: "#24211E") }

    var accent: Color {
        switch preset {
        case .dark, .amoled: return Color(hex: "#FF6B4A")
        case .halloween: return Color(hex: "#FF7A1A")
        case .batman: return Color(hex: "#F5C518")
        case .christmas: return Color(hex: "#E53935")
        case .dynamic: return Color(hue: Double(activeSongHue) / 360.0, saturation: 0.85, brightness: 0.96)
        case .custom: return Color(hex: customAccentHex)
        }
    }

    var onAccent: Color { Color(hex: "#0E0D0C") }

    var ambientGlow: Color {
        if preset == .dynamic {
            return Color(hue: Double(activeSongHue) / 360.0, saturation: 0.78, brightness: 0.82)
        }
        return accent
    }

    var dynamicTopGlow: Color {
        Color(hue: Double(activeSongHue) / 360.0, saturation: 0.72, brightness: 0.34)
    }

    var dynamicMidTone: Color {
        Color(hue: Double((activeSongHue + 14) % 360) / 360.0, saturation: 0.58, brightness: 0.20)
    }

    var dynamicDeepTone: Color {
        Color(hue: Double(activeSongHue) / 360.0, saturation: 0.36, brightness: 0.09)
    }

    var dynamicTintName: String {
        switch activeSongHue {
        case 0..<30: return "Coral"
        case 30..<65: return "Amber"
        case 65..<150: return "Emerald"
        case 150..<215: return "Teal"
        case 215..<265: return "Cobalt"
        case 265..<320: return "Violet"
        default: return "Rose"
        }
    }

    func applyCustom(accentHex: String, bgHex: String) {
        customAccentHex = accentHex
        customBgHex = bgHex
        preset = .custom
    }
}

// MARK: - Color Hex & Manipulation Extensions

extension Color {
    init(hex: String) {
        let cleaned = hex.trimmingCharacters(in: CharacterSet.alphanumerics.inverted)
        var int: UInt64 = 0
        Scanner(string: cleaned).scanHexInt64(&int)
        let r, g, b: UInt64
        switch cleaned.count {
        case 6:
            (r, g, b) = ((int >> 16) & 0xFF, (int >> 8) & 0xFF, int & 0xFF)
        default:
            (r, g, b) = (14, 13, 12)
        }
        self.init(.sRGB, red: Double(r) / 255, green: Double(g) / 255, blue: Double(b) / 255, opacity: 1)
    }

    func toHex() -> String {
        let ui = UIColor(self)
        var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0, a: CGFloat = 0
        ui.getRed(&r, green: &g, blue: &b, alpha: &a)
        return String(format: "#%02X%02X%02X", Int(r * 255), Int(g * 255), Int(b * 255))
    }

    func lighter(by amount: CGFloat) -> Color {
        let ui = UIColor(self)
        var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0, a: CGFloat = 0
        ui.getRed(&r, green: &g, blue: &b, alpha: &a)
        return Color(.sRGB, red: min(1, Double(r + amount)), green: min(1, Double(g + amount)), blue: min(1, Double(b + amount)), opacity: Double(a))
    }
}
