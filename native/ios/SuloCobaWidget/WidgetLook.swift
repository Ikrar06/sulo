import SwiftUI
import WidgetKit

func hex(_ value: UInt32) -> Color { Color(red: Double((value >> 16) & 0xFF) / 255, green: Double((value >> 8) & 0xFF) / 255, blue: Double(value & 0xFF) / 255) }

private func pair(_ light: UInt32, _ dark: UInt32) -> Color {
    Color(UIColor { UIColor(hex($0.userInterfaceStyle == .dark ? dark : light)) })
}

/// The same values as Sulo's own, in the app's Style.swift.
enum Ink {
    static let ground = pair(0xFFFFFF, 0x101B33)
    static let text = pair(0x0F2547, 0xF1F5FE)
    static let muted = pair(0x54698C, 0xA9B8D6)
    static let late = pair(0xC4232C, 0xFF9A9A)
    static let line = pair(0xE3EAF5, 0x263557)
    static let chosen = pair(0x1D55BE, 0x6FA8FF)
    static let onChosen = pair(0xFFFFFF, 0x0F2547)
    static let examGround = pair(0xFFEBE1, 0x4A2519)
    static let due = hex(0xEA5418)
    static let sky = LinearGradient(colors: [hex(0x2F70E2), hex(0x1A4DAF)], startPoint: .top, endPoint: .bottom)
    static let ember = LinearGradient(colors: [hex(0xDD4B12), hex(0xC73706)], startPoint: .top, endPoint: .bottom)

    /// In the order of the course colours in Kotlin.
    static func tile(_ color: Int?) -> LinearGradient {
        let all: [(UInt32, UInt32)] = [
            (0xFF8A50, 0xE0450F), (0xFFC24D, 0xD98200), (0x4CCB8C, 0x12935A), (0x0E8F97, 0x0E8F97),
            (0x6DB3FF, 0x2F74EC), (0xA98BFF, 0x6C48E0), (0xD64A8B, 0xD64A8B), (0xFF7D74, 0xD42B34),
        ]
        let one = color.flatMap { all.indices.contains($0) ? all[$0] : nil } ?? all[4]
        return LinearGradient(colors: [hex(one.0), hex(one.1)], startPoint: .top, endPoint: .bottom)
    }
}

extension Font {
    static func sulo(_ size: CGFloat, _ weight: Font.Weight = .medium) -> Font { .custom("Instrument Sans", size: size).weight(weight) }
}

/// How long is left: "3 jam", "2 hari". The last hour counts by itself.
struct TimeLeft: View {
    let due: Date
    let now: Date
    var late = "Terlambat"

    var body: some View {
        let left = due.timeIntervalSince(now)
        if left <= 0 {
            Text(late)
        } else if left < 3_600 {
            Text(timerInterval: now...due, countsDown: true)
        } else {
            Text(left < 86_400 ? "\(Int(left / 3_600)) jam" : "\(Int(left / 86_400)) hari")
        }
    }
}

struct WidgetTitle: View {
    let text: String
    var more = ""

    var body: some View {
        HStack(alignment: .firstTextBaseline) {
            Text(text).font(.sulo(16, .semibold)).tracking(-0.3).foregroundStyle(Ink.text)
            Spacer(minLength: 8)
            Text(more).font(.sulo(13)).foregroundStyle(Ink.muted)
        }
        .lineLimit(1)
    }
}

/// One calm sentence where there is nothing to list.
struct Quiet: View {
    let title: String
    var line = ""
    var ink = Ink.text

    var body: some View {
        VStack(alignment: .leading, spacing: 3) {
            Text(title).font(.sulo(17, .semibold)).tracking(-0.4)
            if !line.isEmpty { Text(line).font(.sulo(13)).opacity(0.75) }
        }
        .foregroundStyle(ink)
        .minimumScaleFactor(0.8)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomLeading)
    }
}

/// What every widget with facts has in common: not connected yet, locked, or nothing there.
struct Held<Facts: View>: View {
    let entry: PackEntry
    var ground: AnyShapeStyle = AnyShapeStyle(Ink.ground)
    /// Where a tap beside everything else leads.
    let leads: (WidgetPack) -> URL
    @ViewBuilder let facts: (WidgetPack) -> Facts
    @Environment(\.widgetFamily) private var family

    private var isSmallLine: Bool { [.accessoryInline, .accessoryCircular, .accessoryRectangular].contains(family) }

    var body: some View {
        content.containerBackground(for: .widget) { if !isSmallLine { if case .facts = entry.content { Rectangle().fill(ground) } else { Rectangle().fill(Ink.sky) } } }
    }

    @ViewBuilder private var content: some View {
        switch entry.content {
        case let .facts(pack): facts(pack).widgetURL(leads(pack)).privacySensitive()
        case let .connect(key):
            if family == .accessoryInline { Text("Buka Sulo") } else {
                Button(intent: ConnectWidgets(key: key)) { call("Sambungkan", "Ketuk sekali saja") }.buttonStyle(.plain)
            }
        case .locked: call("Sulo terkunci", "Ketuk untuk membuka").widgetURL(WidgetLink.to(.today))
        case .open: call("Buka Sulo", "Untuk memperbarui").widgetURL(WidgetLink.to(.today))
        }
    }

    @ViewBuilder private func call(_ title: String, _ line: String) -> some View {
        switch family {
        case .accessoryInline: Text(title)
        case .accessoryCircular: ZStack { AccessoryWidgetBackground(); Image(systemName: "flame.fill").font(.title2).accessibilityLabel(title) }
        case .accessoryRectangular:
            VStack(alignment: .leading) { Text(title).font(.sulo(16, .semibold)); Text(line).font(.sulo(13)) }.frame(maxWidth: .infinity, alignment: .leading)
        default: Quiet(title: title, line: line, ink: .white)
        }
    }
}
