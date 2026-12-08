// Draws the desktop widget at each size, light and dark, so its layout can be checked without a
// Mac at hand. CI compiles this with the widget's sources (see .github/workflows/build.yml):
//   widget-previews <output folder>
// ImageRenderer can't draw a Link, so the Join button shows as a yellow placeholder of its size.
// "vibrant" imitates how macOS draws a widget while another app is in front: one white tint,
// as bright as each part of the widget, over the desktop.
import AppKit
import SwiftUI
import WidgetKit

func event(_ title: String, _ time: String, color: UInt32 = 0x5AC8FA, link: Bool = true, reply: String? = nil, declined: Bool = false, ongoing: Bool = false) -> WidgetSnapshot.Event {
    WidgetSnapshot.Event(
        id: title,
        title: title,
        time: time,
        color: color,
        service: link ? "Zoom" : nil,
        reply: reply,
        isDeclined: declined,
        isBusy: !declined && time != "All day",
        isOngoing: ongoing
    )
}

/// Meetings sharing a bar, each after the first joining the one before with its label in `joins`.
/// `continuing` starts with a label too, carrying on the top card's bar.
func run(_ events: [WidgetSnapshot.Event], joins: [String] = [], continuing: String? = nil) -> WidgetSnapshot.Row {
    var entries: [WidgetSnapshot.RunEntry] = continuing.map { [.join(text: $0)] } ?? []
    for (index, event) in events.enumerated() {
        if index > 0 { entries.append(.join(text: joins[index - 1])) }
        entries.append(.event(event))
    }
    return .run(color: events[0].color, continuesAbove: continuing != nil, entries: entries)
}

/// More than the large widget can hold, like a full day.
let busy = WidgetSnapshot.Entry(
    date: Date(),
    featured: WidgetSnapshot.Featured(event: event("Team sync for the weekly program review", "10:30 PM - 11:00 PM (30 min)"), label: "In 7 hr 10 min"),
    rows: [
        .aside(event("Refresh slow moving programs", "All day", color: 0x8E8E93, link: false)),
        .day(title: "Tomorrow", subtitle: "Tue, 1 Dec"),
        run([event("Syncup for appointments", "3:00 PM - 3:30 PM (30 min)", reply: "Not responded")]),
        .gap(text: "4 hr 30 min", urgency: .roomy),
        run([event("Refresh metrics", "8:00 PM - 9:00 PM (1 hr)")]),
        .gap(text: "1 hr", urgency: .roomy),
        run([event("One on one", "10:00 PM - 10:45 PM (45 min)"), event("Team syncup for Tue and Thu", "10:45 PM - 11:15 PM (30 min)")], joins: ["Back to back"]),
        .gap(text: "20 min", urgency: .short),
        run([event("Late review", "11:35 PM - 12:00 AM (25 min)")]),
        .aside(event("Vendor demo", "11:00 PM - 11:30 PM (30 min)", declined: true)),
    ]
)

/// The next meeting followed straight on by two more, so its bar runs on into the list.
let chain = WidgetSnapshot.Entry(
    date: Date(),
    featured: WidgetSnapshot.Featured(
        event: event("ViB Emails Transition - Weekly Project Update", "9:45 PM - 10:30 PM (45 min)"),
        label: "In 24 min",
        place: "Board room 2",
        placeIsRooms: true
    ),
    rows: [
        run(
            [event("Team Piston syncup for Tue and Thu", "10:30 PM - 11:00 PM (30 min)"), event("Retool Intro Call with Barrett Wellington", "11:00 PM - 11:30 PM (30 min)", reply: "Maybe")],
            joins: ["Back to back"],
            continuing: "Back to back"
        ),
        .aside(event("Prepare Payments by claim demo", "All day", link: false)),
        .day(title: "Tomorrow", subtitle: "Wed, Dec 9"),
        run([event("VIB - IntelliGen Sprint Review & Showcase", "7:30 PM - 8:30 PM (1 hr)")]),
    ]
)

/// A meeting on now and a few more.
let quiet = WidgetSnapshot.Entry(
    date: Date(),
    featured: WidgetSnapshot.Featured(event: event("Standup", "10:00 AM - 10:30 AM (30 min)", ongoing: true), label: "Now · 18 min left"),
    rows: [
        run([event("Design review", "9:30 AM - 10:15 AM (45 min)", color: 0xFF9F0A, ongoing: true)], continuing: "Overlaps 15 min"),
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

/// Draws the tile in dark mode, then turns each pixel's brightness into that much white over a
/// desktop blue, the way macOS draws a widget while another app is in front.
@MainActor
func vibrantImage(of tile: some View) -> Image {
    let renderer = ImageRenderer(content: tile.background(Color.black).environment(\.colorScheme, .dark))
    renderer.scale = 2
    var rendered: CGImage?
    NSAppearance(named: .darkAqua)!.performAsCurrentDrawingAppearance { rendered = renderer.cgImage }
    guard let rendered,
          let context = CGContext(
              data: nil, width: rendered.width, height: rendered.height, bitsPerComponent: 8, bytesPerRow: 0,
              space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
          ) else {
        fatalError("Couldn't render a vibrant preview")
    }
    context.draw(rendered, in: CGRect(x: 0, y: 0, width: rendered.width, height: rendered.height))
    let desktop: [Double] = [56, 82, 115]
    let pixels = context.data!.bindMemory(to: UInt8.self, capacity: context.bytesPerRow * rendered.height)
    for y in 0..<rendered.height {
        for x in 0..<rendered.width {
            let i = y * context.bytesPerRow + x * 4
            let brightness = (0.2126 * Double(pixels[i]) + 0.7152 * Double(pixels[i + 1]) + 0.0722 * Double(pixels[i + 2])) / 255
            for channel in 0..<3 {
                pixels[i + channel] = UInt8(desktop[channel] + (255 - desktop[channel]) * brightness)
            }
            pixels[i + 3] = 255
        }
    }
    return Image(decorative: context.makeImage()!, scale: 2)
}

@MainActor
func sheet(_ entry: WidgetSnapshot.Entry, scheme: ColorScheme, vibrant: Bool) -> some View {
    HStack(alignment: .top, spacing: 24) {
        ForEach(families.indices, id: \.self) { index in
            let (family, size) = families[index]
            let tile = AgendaContent(entry: AgendaEntry(date: entry.date, content: entry, message: nil, appearance: nil, joinShortcut: "⌥V"), family: family)
                .environment(\.widgetIsVibrant, vibrant)
                .padding(16)
                .frame(width: size.width, height: size.height)
            if vibrant {
                vibrantImage(of: tile)
                    .resizable()
                    .frame(width: size.width, height: size.height)
                    .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
            } else {
                tile
                    .background(Color(nsColor: .windowBackgroundColor))
                    .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
            }
        }
    }
    .padding(24)
    .background(scheme == .dark ? Color(white: 0.12) : Color(white: 0.85))
    .environment(\.colorScheme, scheme)
}

let output = URL(fileURLWithPath: CommandLine.arguments.dropFirst().first ?? "widget-previews", isDirectory: true)
try FileManager.default.createDirectory(at: output, withIntermediateDirectories: true)

MainActor.assumeIsolated {
    for (name, entry) in [("chain", chain), ("busy", busy), ("quiet", quiet)] {
        for (style, scheme, appearance) in [("light", ColorScheme.light, NSAppearance.Name.aqua), ("dark", .dark, .darkAqua), ("vibrant", .dark, .darkAqua)] {
            let renderer = ImageRenderer(content: sheet(entry, scheme: scheme, vibrant: style == "vibrant"))
            renderer.scale = 2
            var image: CGImage?
            NSAppearance(named: appearance)!.performAsCurrentDrawingAppearance { image = renderer.cgImage }
            let file = output.appendingPathComponent("\(name)-\(style).png")
            guard let image, let png = NSBitmapImageRep(cgImage: image).representation(using: .png, properties: [:]) else {
                fatalError("Couldn't render \(file.lastPathComponent)")
            }
            try! png.write(to: file)
            print("Wrote \(file.path)")
        }
    }
}
