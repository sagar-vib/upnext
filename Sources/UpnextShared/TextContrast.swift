import Foundation

/// Calendar colors are chosen for bars, and the light ones are hard to read as text on a light
/// background (dark ones likewise on dark). This moves a color toward black or white, keeping
/// its hue, just far enough to read clearly.
public enum TextContrast {
    /// WCAG's minimum contrast for small text.
    static let minimum = 4.5
    /// Close to the dropdown's and the widget's backgrounds in each mode.
    public static let lightBackground: UInt32 = 0xECECEC
    public static let darkBackground: UInt32 = 0x2A2A2A

    /// `hex`, an sRGB 0xRRGGBB color, darkened or lightened as little as possible to read on `background`.
    public static func readable(_ hex: UInt32, on background: UInt32) -> UInt32 {
        let target: UInt32 = luminance(background) > 0.5 ? 0x000000 : 0xFFFFFF
        var color = hex
        var amount = 0.0
        while ratio(color, background) < minimum && amount < 1 {
            amount = min(amount + 0.05, 1)
            color = mix(hex, target, amount)
        }
        return color
    }

    /// From 1 (no contrast) to 21 (black on white).
    static func ratio(_ a: UInt32, _ b: UInt32) -> Double {
        let (x, y) = (luminance(a), luminance(b))
        return (max(x, y) + 0.05) / (min(x, y) + 0.05)
    }

    static func luminance(_ hex: UInt32) -> Double {
        func channel(_ shift: UInt32) -> Double {
            let value = Double((hex >> shift) & 0xFF) / 255
            return value <= 0.04045 ? value / 12.92 : pow((value + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    static func mix(_ a: UInt32, _ b: UInt32, _ amount: Double) -> UInt32 {
        func channel(_ shift: UInt32) -> UInt32 {
            let from = Double((a >> shift) & 0xFF), to = Double((b >> shift) & 0xFF)
            return UInt32((from + (to - from) * amount).rounded()) << shift
        }
        return channel(16) | channel(8) | channel(0)
    }
}
