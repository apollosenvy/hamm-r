import SwiftUI

/// Terminal-inspired color palette: amber on black.
public enum TerminalColors {
    // Core
    public static let background    = Color(hex: 0x000000)
    public static let surface       = Color(hex: 0x121212)
    public static let surfaceVariant = Color(hex: 0x1E1E1E)

    // Brand
    public static let primary       = Color(hex: 0xFFBF00)  // Amber
    public static let primaryVariant = Color(hex: 0xE5AC00)
    public static let secondary     = Color(hex: 0xFF9800)  // Orange
    public static let secondaryVariant = Color(hex: 0xFFAB40)

    // Semantic
    public static let error         = Color(hex: 0xCF6679)
    public static let warning       = Color(hex: 0xFFBF00)

    // Text / On-surfaces
    public static let onBackground  = Color(hex: 0xE0E0E0)
    public static let onSurface     = Color(hex: 0xE0E0E0)
    public static let onPrimary     = Color(hex: 0x000000)
    public static let onSecondary   = Color(hex: 0x000000)

    // Bubbles
    public static let userBubble    = Color(hex: 0x2A2000)
    public static let assistantBubble = Color(hex: 0x1A1A1A)
    public static let toolBubble    = Color(hex: 0x1E1A10)
    public static let codeBackground = Color(hex: 0x0A0A0A)
}

// MARK: - Hex Color Extension

extension Color {
    init(hex: UInt32, opacity: Double = 1.0) {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: opacity)
    }
}
