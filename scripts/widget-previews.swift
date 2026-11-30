// Draws the desktop widget at each size, light and dark, so its layout can be checked without a
// Mac at hand. CI compiles this with the widget's sources (see .github/workflows/build.yml):
//   widget-previews <output folder>
// ImageRenderer can't draw a Link, so the Join button shows as a yellow placeholder of its size.
import AppKit
import SwiftUI
import WidgetKit

func event(_ title: String, _ time: String, color: UInt32 = 0x5AC8FA, link: Bool = true, declined: Bool = false, ongoing: Bool = false) -> WidgetSnapshot.Event {
    WidgetSnapshot.Event(
        title: title,
        time: time,
        color: color,
        joinURL: link ? URL(string: "https://zoom.us/j/1") : nil,
        service: link ? "Zoom" : nil,
        isDeclined: declined,
        isOngoing: ongoing
    )
}

func run(_ events: [WidgetSnapshot.Event], joins: [String] = []) -> WidgetSnapshot.Row {
    var entries: [WidgetSnapshot.RunEntry] = []
    for (index, event) in events.enumerated() {
        if index > 0 { entries.append(.join(text: joins[index - 1])) }
        entries.append(.event(event))
    }
    return .run(color: events[0].color, continuesAbove: false, entries: entries)
}

/// More than the large widget can hold, like a full day.
let busy = WidgetSnapshot.Entry(
    date: Date(),
    weekday: "Monday",
    monthDay: "November 30",
    featured: WidgetSnapshot.Featured(event: event("Team sync for the weekly program review", "10:30 PM - 11:00 PM (30 min)"), label: "In 7 hr 10 min"),
    rows: [
        .aside(event("Refresh slow moving programs", "All day", color: 0x8E8E93, link: false)),
        .day(title: "Tomorrow", subtitle: "Tue, 1 Dec"),
        run([event("Syncup for appointments", "3:00 PM - 3:30 PM (30 min)")]),
        .gap(text: "4 hr 30 min", urgency: .roomy),
        run([event("Refresh metrics", "8:00 PM - 9:00 PM (1 hr)")]),
        .gap(text: "1 hr", urgency: .roomy),
        run([event("One on one", "10:00 PM - 10:45 PM (45 min)"), event("Team syncup for Tue and Thu", "10:45 PM - 11:15 PM (30 min)")], joins: ["Back to back"]),
        .gap(text: "20 min", urgency: .short),
        run([event("Late review", "11:35 PM - 12:00 AM (25 min)")]),
        .aside(event("Vendor demo", "11:00 PM - 11:30 PM (30 min)", declined: true)),
    ]
)

/// A meeting on now and a few more.
let quiet = WidgetSnapshot.Entry(
    date: Date(),
    weekday: "Monday",
    monthDay: "November 30",
    featured: WidgetSnapshot.Featured(event: event("Standup", "10:00 AM - 10:30 AM (30 min)", ongoing: true), label: "Now · 18 min left"),
    rows: [
        .gap(text: "10 min", urgency: .tight),
        run([event("Pipeline review", "10:40 AM - 11:10 AM (30 min)")]),
        .aside(event("Release freeze", "All day", color: 0xAF52DE, link: false)),
    ]
)

let families: [(WidgetFamily, CGSize)] = [
    (.systemSmall, CGSize(width: 170, height: 170)),
    (.systemMedium, CGSize(width: 364, height: 170)),
    (.systemLarge, CGSize(width: 364, height: 382)),
]

@MainActor
func sheet(_ entry: WidgetSnapshot.Entry, scheme: ColorScheme) -> some View {
    HStack(alignment: .top, spacing: 24) {
        ForEach(families.indices, id: \.self) { index in
            let (family, size) = families[index]
            AgendaContent(entry: AgendaEntry(date: entry.date, content: entry, message: nil, appearance: nil), family: family)
                .padding(16)
                .frame(width: size.width, height: size.height)
                .background(Color(nsColor: .windowBackgroundColor))
                .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
        }
    }
    .padding(24)
    .background(scheme == .dark ? Color(white: 0.12) : Color(white: 0.85))
    .environment(\.colorScheme, scheme)
}

let output = URL(fileURLWithPath: CommandLine.arguments.dropFirst().first ?? "widget-previews", isDirectory: true)
try FileManager.default.createDirectory(at: output, withIntermediateDirectories: true)

MainActor.assumeIsolated {
    for (name, entry) in [("busy", busy), ("quiet", quiet)] {
        for (scheme, appearance) in [(ColorScheme.light, NSAppearance.Name.aqua), (.dark, .darkAqua)] {
            let renderer = ImageRenderer(content: sheet(entry, scheme: scheme))
            renderer.scale = 2
            var image: CGImage?
            NSAppearance(named: appearance)!.performAsCurrentDrawingAppearance { image = renderer.cgImage }
            let file = output.appendingPathComponent("\(name)-\(scheme == .dark ? "dark" : "light").png")
            guard let image, let png = NSBitmapImageRep(cgImage: image).representation(using: .png, properties: [:]) else {
                fatalError("Couldn't render \(file.lastPathComponent)")
            }
            try! png.write(to: file)
            print("Wrote \(file.path)")
        }
    }
}
