import AppKit
import SwiftUI
import UpnextShared
import WidgetKit

/// Small: the top meeting. Medium: the top meeting and the next few. Large: the top meeting
/// and the dropdown's list under it. Clicking anywhere but a Join button opens the dropdown.
struct AgendaWidgetView: View {
    let entry: AgendaEntry
    @Environment(\.widgetFamily) private var family
    @Environment(\.widgetRenderingMode) private var renderingMode

    /// A small widget has only one click target, so it joins when the top meeting has a link,
    /// and otherwise opens the dropdown. Larger widgets open the dropdown, with Join on its own.
    private var clickURL: URL {
        if family == .systemSmall, let event = entry.content?.featured?.event, event.service != nil {
            return WidgetLink.join(eventID: event.id)
        }
        return WidgetLink.open
    }

    var body: some View {
        AgendaContent(entry: entry, family: family)
            .environment(\.widgetIsVibrant, renderingMode == .vibrant)
            .containerBackground(for: .widget) {
                Color(nsColor: .windowBackgroundColor)
            }
            .widgetURL(clickURL)
            // Light or Dark from Upnext's settings; System leaves it to macOS.
            .transformEnvironment(\.colorScheme) { scheme in
                switch entry.appearance {
                case "light": scheme = .light
                case "dark": scheme = .dark
                default: break
                }
            }
    }
}

/// The widget's contents for one size, apart from WidgetKit's modifiers so CI can render it.
struct AgendaContent: View {
    let entry: AgendaEntry
    let family: WidgetFamily

    var body: some View {
        content
            // Both bounds pin the content to the widget's size. With only a maximum, content
            // taller than the widget made the frame grow too, and the widget showed its middle.
            // Anything longer runs on past the bottom margin and is cut off at the widget's edge.
            .frame(minWidth: 0, maxWidth: .infinity, minHeight: 0, maxHeight: .infinity, alignment: .topLeading)
    }

    @ViewBuilder private var content: some View {
        if let content = entry.content {
            switch family {
            case .systemSmall:
                SmallAgenda(content: content)
            case .systemMedium:
                MediumAgenda(content: content)
            default:
                LargeAgenda(content: content)
            }
        } else {
            WidgetMessage(text: entry.message ?? "")
        }
    }
}

private struct SmallAgenda: View {
    let content: WidgetSnapshot.Entry

    var body: some View {
        if let featured = content.featured {
            FeaturedBlock(featured: featured, compact: true, joinIsLink: false)
                .frame(maxHeight: .infinity, alignment: .top)
        } else {
            NothingLeft()
        }
    }
}

private struct MediumAgenda: View {
    let content: WidgetSnapshot.Entry

    var body: some View {
        HStack(alignment: .top, spacing: 14) {
            if let featured = content.featured {
                FeaturedBlock(featured: featured, compact: true, joinIsLink: true)
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            } else {
                NothingLeft()
            }
            VStack(alignment: .leading, spacing: 1) {
                ForEach(Array(content.laterEvents.prefix(3).enumerated()), id: \.offset) { _, event in
                    EventLine(event: event)
                        .timelineBar(Color(hex: event.color))
                }
            }
            .fixedSize(horizontal: false, vertical: true)
            .frame(minWidth: 0, maxWidth: .infinity, minHeight: 0, maxHeight: .infinity, alignment: .topLeading)
        }
    }
}

private struct LargeAgenda: View {
    let content: WidgetSnapshot.Entry

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            if let featured = content.featured {
                FeaturedBlock(featured: featured, compact: false, joinIsLink: true)
                    .padding(10)
                    .background(Color(hex: featured.event.color).opacity(0.10), in: RoundedRectangle(cornerRadius: 10))
                    .fixedSize(horizontal: false, vertical: true)
            }
            if content.rows.isEmpty, content.featured == nil {
                Text("No more meetings")
                    .font(.system(size: 12))
                    .foregroundStyle(.secondary)
            }
            // Starts right under the top card; whatever doesn't fit is cut off at the bottom.
            AgendaRows(rows: content.rows)
                .frame(minHeight: 0, maxHeight: .infinity, alignment: .top)
        }
    }
}

/// The current or next meeting: when, what, and a Join button.
private struct FeaturedBlock: View {
    let featured: WidgetSnapshot.Featured
    /// Small and medium widgets: a shorter Join label.
    let compact: Bool
    /// False in the small widget, where the whole widget is the Join link.
    let joinIsLink: Bool
    @Environment(\.widgetIsVibrant) private var vibrant

    var body: some View {
        let event = featured.event
        VStack(alignment: .leading, spacing: 6) {
            Text(featured.label)
                .font(.system(size: 11, weight: .semibold))
                .foregroundStyle(Color.readable(hex: event.color))
                .lineLimit(1)
            HStack(alignment: .top, spacing: 8) {
                TimelineBarShape(roundedTop: true, roundedBottom: true)
                    .fill(Color(hex: event.color))
                    .frame(width: 3)
                VStack(alignment: .leading, spacing: 2) {
                    Text(event.title)
                        .font(.system(size: 14, weight: .semibold))
                        .lineLimit(2)
                    Text(event.time)
                        .font(.system(size: 11))
                        .foregroundStyle(.secondary)
                        .lineLimit(compact ? 2 : 1)
                }
            }
            .fixedSize(horizontal: false, vertical: true)
            if compact {
                // Keeps Join at the bottom of the small and medium widgets.
                Spacer(minLength: 0)
            }
            if let service = event.service {
                // White on blue is all bright in vibrant mode, which hid the label in a blank bar,
                // so there it's bright text on a faint background.
                let button = Label(compact ? "Join" : "Join \(service)", systemImage: "video.fill")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(vibrant ? Color.primary : Color.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 6)
                    .background(vibrant ? Color.primary.opacity(0.15) : Color.accentColor, in: RoundedRectangle(cornerRadius: 7))
                if joinIsLink {
                    Link(destination: WidgetLink.join(eventID: event.id)) { button }
                } else {
                    button
                }
            }
        }
    }
}

/// The list under the top card, drawn like the dropdown's.
private struct AgendaRows: View {
    let rows: [WidgetSnapshot.Row]

    var body: some View {
        VStack(alignment: .leading, spacing: 1) {
            ForEach(Array(rows.enumerated()), id: \.offset) { index, row in
                switch row {
                case .day(let title, let subtitle):
                    HStack(spacing: 6) {
                        Text(title)
                            .font(.system(size: 11, weight: .semibold))
                        Text(subtitle)
                            .font(.system(size: 11))
                            .foregroundStyle(.secondary)
                    }
                    .padding(.leading, 8)
                    .padding(.top, index == 0 ? 2 : 8)
                    .padding(.bottom, 3)
                case .run(let color, let continuesAbove, let entries):
                    VStack(alignment: .leading, spacing: 2) {
                        ForEach(Array(entries.enumerated()), id: \.offset) { _, entry in
                            switch entry {
                            case .join(let text):
                                JoinLabel(text: text)
                            case .event(let event):
                                EventLine(event: event)
                            }
                        }
                    }
                    .timelineBar(Color(hex: color), continuesAbove: continuesAbove)
                case .gap(let text, let urgency):
                    GapRow(text: text, urgency: urgency)
                case .aside(let event):
                    EventLine(event: event, muted: true)
                        .timelineBar(Color(hex: event.color).opacity(0.35))
                        .padding(.top, 4)
                }
            }
        }
        // Full height, so rows past the bottom are cut off rather than squeezed to fit.
        .fixedSize(horizontal: false, vertical: true)
    }
}

private struct WidgetIsVibrantKey: EnvironmentKey {
    static let defaultValue = false
}

extension EnvironmentValues {
    /// True while macOS draws the widget in one tint from each part's brightness, as it does on
    /// the desktop when another app is in front. Set from WidgetKit's rendering mode, which can't
    /// be set, so CI's previews can draw this mode too.
    var widgetIsVibrant: Bool {
        get { self[WidgetIsVibrantKey.self] }
        set { self[WidgetIsVibrantKey.self] = newValue }
    }
}

/// One meeting in the list: title over its time, highlighted while it's on.
private struct EventLine: View {
    let event: WidgetSnapshot.Event
    /// Below the timeline: declined meetings and all-day events.
    var muted = false

    var body: some View {
        VStack(alignment: .leading, spacing: 1) {
            Text(event.title)
                .font(.system(size: 12, weight: .medium))
                .strikethrough(event.isDeclined)
                .foregroundStyle(muted ? .secondary : .primary)
                .lineLimit(1)
            Text(event.time)
                .font(.system(size: 10.5))
                .foregroundStyle(.secondary)
                .lineLimit(1)
        }
        .padding(.vertical, 3)
        .padding(.horizontal, 6)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(event.isOngoing ? Color(hex: event.color).opacity(0.14) : .clear, in: RoundedRectangle(cornerRadius: 6))
    }
}

private struct NothingLeft: View {
    var body: some View {
        Text("No more meetings")
            .font(.system(size: 12))
            .foregroundStyle(.secondary)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    }
}

private struct WidgetMessage: View {
    let text: String

    var body: some View {
        VStack(spacing: 6) {
            Image(systemName: "calendar")
                .font(.system(size: 20))
                .foregroundStyle(.secondary)
            Text(text)
                .font(.system(size: 12))
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

private extension WidgetSnapshot.Entry {
    /// Meetings after the top one, in order, for the medium widget's list.
    var laterEvents: [WidgetSnapshot.Event] {
        rows.flatMap { row -> [WidgetSnapshot.Event] in
            switch row {
            case .run(_, _, let entries):
                entries.compactMap { entry -> WidgetSnapshot.Event? in
                    if case .event(let event) = entry { return event }
                    return nil
                }
            case .day, .gap, .aside:
                []
            }
        }
    }
}
