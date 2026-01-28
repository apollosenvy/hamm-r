import SwiftUI

/// Typography constants for the terminal aesthetic.
public enum Typography {
    /// Monospace font for code and terminal text.
    public static func mono(size: CGFloat, weight: Font.Weight = .regular) -> Font {
        .system(size: size, weight: weight, design: .monospaced)
    }

    /// Standard body font.
    public static func body(weight: Font.Weight = .regular) -> Font {
        .system(size: 14, weight: weight, design: .default)
    }

    /// Small caption font.
    public static func caption(weight: Font.Weight = .regular) -> Font {
        .system(size: 12, weight: weight, design: .default)
    }

    /// Title font.
    public static func title(weight: Font.Weight = .bold) -> Font {
        .system(size: 18, weight: weight, design: .monospaced)
    }

    /// Large display font.
    public static func display() -> Font {
        .system(size: 48, weight: .bold, design: .monospaced)
    }
}
