import SwiftUI

// The top card and list pieces the dropdown and the desktop widget both draw, so the widget
// keeps the dropdown's look.

/// A later day's header in the list: "TOMORROW" with "Wed, Dec 9".
public struct DayHeader: View {
    let title: String
    let subtitle: String
    let isFirst: Bool

    public init(title: String, subtitle: String, isFirst: Bool) {
        self.title = title
        self.subtitle = subtitle
        self.isFirst = isFirst
    }

    public var body: some View {
        HStack(spacing: 6) {
            Text(title.uppercased())
                .font(.system(size: 10, weight: .semibold))
                .tracking(0.6)
                .foregroundStyle(.secondary)
            Text(subtitle)
                .font(.system(size: 10))
                .foregroundStyle(.tertiary)
            Spacer()
        }
        .padding(.horizontal, 8)
        .padding(.top, isFirst ? 2 : 12)
        .padding(.bottom, 4)
    }
}

/// A listed meeting's title over its time, with "Not responded" or "Maybe" after the time.
/// Declined meetings are struck through; they and all-day events are dimmed.
public struct EventText: View {
    let title: String
    let time: String
    let reply: String?
    let isDeclined: Bool
    let isBusy: Bool

    public init(title: String, time: String, reply: String?, isDeclined: Bool, isBusy: Bool) {
        self.title = title
        self.time = time
        self.reply = reply
        self.isDeclined = isDeclined
        self.isBusy = isBusy
    }

    public var body: some View {
        VStack(alignment: .leading, spacing: 1) {
            Text(title)
                .font(.system(size: 13, weight: .medium))
                .strikethrough(isDeclined)
                .foregroundStyle(isBusy ? .primary : .secondary)
                .lineLimit(1)
            Text(reply.map { "\(time) · \($0)" } ?? time)
                .font(.system(size: 11))
                .foregroundStyle(.secondary)
                .lineLimit(1)
        }
    }
}

/// Beside a listed meeting that's on now.
public struct NowLabel: View {
    let color: UInt32

    public init(color: UInt32) {
        self.color = color
    }

    public var body: some View {
        Text("Now")
            .font(.system(size: 10, weight: .semibold))
            .foregroundStyle(Color.readable(hex: color))
    }
}

/// An icon and a line of detail, such as the meeting's room or location.
public struct DetailLine: View {
    let systemImage: String
    let text: String

    public init(systemImage: String, text: String) {
        self.systemImage = systemImage
        self.text = text
    }

    public var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: 6) {
            Image(systemName: systemImage)
                .font(.system(size: 10))
                .foregroundStyle(.secondary)
                .frame(width: 14)
            Text(text)
                .font(.system(size: 11))
                .lineLimit(2)
                .fixedSize(horizontal: false, vertical: true)
        }
    }
}

/// What the full-width Join button says: "Join Zoom", with the join shortcut at the right.
public struct JoinButtonLabel: View {
    let text: String
    let shortcut: String?

    public init(text: String, shortcut: String?) {
        self.text = text
        self.shortcut = shortcut
    }

    public var body: some View {
        HStack(spacing: 6) {
            Image(systemName: "video.fill")
            Text(text)
            Spacer(minLength: 0)
            if let shortcut {
                Text(shortcut).opacity(0.7)
            }
        }
        .lineLimit(1)
    }
}

public extension View {
    /// The full-width Join button: white on the accent color, dimmed while pressed. `vibrant`
    /// gives bright text on a faint background, for the desktop widget while macOS draws it in
    /// one tint from each part's brightness, where white on blue would show as a blank bar.
    func joinButtonFace(pressed: Bool = false, vibrant: Bool = false) -> some View {
        font(.system(size: 12.5, weight: .semibold))
            .foregroundStyle(vibrant ? Color.primary : Color.white)
            .padding(.horizontal, 12)
            .padding(.vertical, 7)
            .frame(maxWidth: .infinity)
            .background(
                vibrant ? Color.primary.opacity(0.15) : Color.accentColor.opacity(pressed ? 0.75 : 1),
                in: RoundedRectangle(cornerRadius: 7, style: .continuous)
            )
    }
}
