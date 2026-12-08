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
                LargeAgenda(content: content, joinShortcut: entry.joinShortcut)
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
            CompactFeatured(featured: featured, joinIsLink: false)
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
                CompactFeatured(featured: featured, joinIsLink: true)
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            } else {
                NothingLeft()
            }
            VStack(alignment: .leading, spacing: 1) {
                ForEach(Array(content.laterEvents.prefix(3).enumerated()), id: \.offset) { _, event in
                    EventLine(event: event, compact: true)
                        .timelineBar(Color(hex: event.color))
                }
            }
            .fixedSize(horizontal: false, vertical: true)
            .frame(minWidth: 0, maxWidth: .infinity, minHeight: 0, maxHeight: .infinity, alignment: .topLeading)
        }
    }
}

/// The dropdown in a widget: its top card, and its list under it.
private struct LargeAgenda: View {
    let content: WidgetSnapshot.Entry
    let joinShortcut: String?

    var body: some View {
        // When the next meeting follows straight on from the top one, the top card's bar runs
        // on into the list's, with no space between them.
        let continues = content.featured != nil && content.listJoinsTopMeeting
        VStack(alignment: .leading, spacing: 0) {
            if let featured = content.featured {
                TopCard(featured: featured, continuesIntoList: continues, joinShortcut: joinShortcut)
                    .fixedSize(horizontal: false, vertical: true)
            } else if content.rows.isEmpty {
                Text("No more meetings")
                    .font(.system(size: 12))
                    .foregroundStyle(.secondary)
            }
            // Starts right under the top card; whatever doesn't fit is cut off at the bottom.
            AgendaRows(rows: content.rows)
                // Puts the list's bars in line with the top card's, 10pt in.
                .padding(.horizontal, 2)
                .padding(.top, content.featured == nil || continues ? 0 : 8)
                .frame(minHeight: 0, maxHeight: .infinity, alignment: .top)
        }
    }
}

/// The large widget's top card, laid out like the dropdown's: when on the left and the time on
/// the right, then the title beside its bar, Join, and the room or location. When the next
/// meeting follows straight on, the bar runs down past Join, which moves in beside it, and out
/// of the card into the list.
private struct TopCard: View {
    let featured: WidgetSnapshot.Featured
    let continuesIntoList: Bool
    let joinShortcut: String?

    var body: some View {
        let event = featured.event
        let color = Color(hex: event.color)
        VStack(alignment: .leading, spacing: 9) {
            HStack(spacing: 8) {
                Text(featured.label)
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundStyle(Color.readable(hex: event.color))
                    .lineLimit(1)
                    .layoutPriority(1)
                Spacer(minLength: 0)
                Text(event.time)
                    .font(.system(size: 11))
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
            }
            if continuesIntoList {
                VStack(alignment: .leading, spacing: 9) {
                    title
                    join
                    place
                }
                .padding(.leading, 11)
                .padding(.bottom, 10)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(alignment: .leading) {
                    TimelineBarShape(roundedTop: true, roundedBottom: false).fill(color).frame(width: 3)
                }
            } else {
                HStack(alignment: .top, spacing: 8) {
                    TimelineBarShape(roundedTop: true, roundedBottom: true).fill(color).frame(width: 3)
                    title
                }
                .fixedSize(horizontal: false, vertical: true)
                join
                place
            }
        }
        .padding(.horizontal, 10)
        .padding(.top, 10)
        // The bar reaches the card's bottom edge, where the list's bar carries on.
        .padding(.bottom, continuesIntoList ? 0 : 10)
        .background(color.opacity(0.10), in: RoundedRectangle(cornerRadius: 10))
    }

    private var title: some View {
        Text(featured.event.title)
            .font(.system(size: 14, weight: .semibold))
            .lineLimit(2)
            .fixedSize(horizontal: false, vertical: true)
    }

    @ViewBuilder private var join: some View {
        if let service = featured.event.service {
            JoinButton(eventID: featured.event.id, text: "Join \(service)", shortcut: joinShortcut)
        }
    }

    @ViewBuilder private var place: some View {
        if let place = featured.place {
            DetailLine(systemImage: featured.placeIsRooms ? "building.2" : "mappin.and.ellipse", text: place)
                .foregroundStyle(.secondary)
        }
    }
}

/// The small and medium widgets' top meeting: when, the title and time beside its bar, and
/// Join at the bottom.
private struct CompactFeatured: View {
    let featured: WidgetSnapshot.Featured
    /// False in the small widget, where the whole widget is the Join link.
    let joinIsLink: Bool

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
                        .lineLimit(2)
                }
            }
            .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 0)
            if event.service != nil {
                JoinButton(eventID: event.id, text: "Join", shortcut: nil, isLink: joinIsLink)
            }
        }
    }
}

/// The dropdown's Join button. A link, except in the small widget, which is one big link.
private struct JoinButton: View {
    let eventID: String
    let text: String
    let shortcut: String?
    var isLink = true
    @Environment(\.widgetIsVibrant) private var vibrant

    var body: some View {
        let face = JoinButtonLabel(text: text, shortcut: shortcut).joinButtonFace(vibrant: vibrant)
        if isLink {
            Link(destination: WidgetLink.join(eventID: eventID)) { face }
        } else {
            face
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
                    DayHeader(title: title, subtitle: subtitle, isFirst: index == 0)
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
                    EventLine(event: event)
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

/// One meeting in the list, like the dropdown's rows: title over time, highlighted with "Now"
/// while it's on, and a camera when it has a meeting link.
private struct EventLine: View {
    let event: WidgetSnapshot.Event
    /// The medium widget's narrow column leaves out Now and the camera, so the title and time
    /// have the room. The highlight still marks the meeting on now.
    var compact = false

    var body: some View {
        HStack(spacing: 8) {
            EventText(title: event.title, time: event.time, reply: event.reply, isDeclined: event.isDeclined, isBusy: event.isBusy)
            if !compact {
                Spacer(minLength: 6)
                if event.isOngoing {
                    NowLabel(color: event.color)
                } else if event.service != nil {
                    Image(systemName: "video")
                        .font(.system(size: 11))
                        .foregroundStyle(.secondary)
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 6)
        .padding(.vertical, 5)
        .background(event.isOngoing ? Color(hex: event.color).opacity(0.14) : .clear, in: RoundedRectangle(cornerRadius: 6, style: .continuous))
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
