import SwiftUI
import WidgetKit

struct ClassWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "kelas", provider: PackSource()) { ClassFace(entry: $0) }
            .configurationDisplayName("Kelas")
            .description("Kelas yang berlangsung atau berikutnya.")
            .supportedFamilies([.systemSmall, .systemMedium, .accessoryRectangular, .accessoryInline])
    }
}

private struct ClassFace: View {
    let entry: PackEntry
    @Environment(\.widgetFamily) private var family
    private var now: Date { entry.date }

    var body: some View {
        Held(entry: entry, ground: AnyShapeStyle(Ink.sky), leads: leads) { pack in
            if let meeting = pack.meeting(now) { face(meeting, pack) } else { nothing(pack) }
        }
    }

    private func leads(_ pack: WidgetPack) -> URL {
        guard let meeting = pack.meeting(now) else { return WidgetLink.to(pack.hasTimetable ? .calendar : .neosia) }
        return meeting.course.isEmpty ? WidgetLink.to(.calendar, pack.day(meeting.start)?.key ?? "") : WidgetLink.to(.course, meeting.course)
    }

    private func isOn(_ meeting: WidgetPack.Meeting) -> Bool { meeting.start - 600 <= now }

    private func chip(_ meeting: WidgetPack.Meeting, _ pack: WidgetPack) -> String {
        if meeting.start <= now { return "Berlangsung" }
        let day = pack.name(of: meeting.start, now)
        return day == "Hari ini" ? meeting.from : "\(day) \(meeting.from)"
    }

    @ViewBuilder private func face(_ meeting: WidgetPack.Meeting, _ pack: WidgetPack) -> some View {
        let until = meeting.start <= now ? "Sampai \(meeting.until)" : ""
        let below = [meeting.room, meeting.room.isEmpty ? until : until.lowercased()].filter { !$0.isEmpty }.joined(separator: ", ")
        switch family {
        case .accessoryInline: Text("\(meeting.start <= now ? until : chip(meeting, pack)) \(meeting.title)")
        case .accessoryRectangular:
            VStack(alignment: .leading, spacing: 1) {
                Text(chip(meeting, pack)).font(.sulo(13)).widgetAccentable()
                Text(meeting.title).font(.sulo(16, .semibold)).tracking(-0.3)
                if !below.isEmpty { Text(below).font(.sulo(13)).opacity(0.8) }
            }
            .lineLimit(1).minimumScaleFactor(0.85)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        default:
            HStack(spacing: 14) {
                VStack(alignment: .leading, spacing: 3) {
                    HStack(spacing: 6) {
                        if meeting.start <= now { Circle().fill(hex(0x7CEBAE)).frame(width: 7, height: 7) }
                        Text(chip(meeting, pack)).font(.sulo(14)).lineLimit(1)
                    }
                    Spacer(minLength: 4)
                    Text(meeting.title).font(.sulo(family == .systemSmall ? 19 : 22, .semibold)).tracking(-0.6).lineLimit(3).minimumScaleFactor(0.75)
                    if family == .systemSmall {
                        if !meeting.room.isEmpty { Text(meeting.room).font(.sulo(13)).opacity(0.85).lineLimit(1).truncationMode(.middle) }
                        if !until.isEmpty { Text(until).font(.sulo(13)).opacity(0.85).lineLimit(1) }
                    } else if !below.isEmpty {
                        Text(below).font(.sulo(14)).opacity(0.85).lineLimit(1).truncationMode(.middle)
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
                // The small one is a single target: its tap opens the course.
                if family == .systemMedium, isOn(meeting), pack.scan {
                    Link(destination: ScanShortcut.address) {
                        Image("scan").resizable().frame(width: 30, height: 30).frame(width: 68, height: 68)
                            .background(Ink.ember, in: .rect(cornerRadius: 22, style: .continuous))
                    }
                    .accessibilityLabel("Pindai presensi")
                }
            }
            .foregroundStyle(.white)
        }
    }

    @ViewBuilder private func nothing(_ pack: WidgetPack) -> some View {
        let title = pack.hasTimetable ? "Tidak ada kelas" : "Jadwal belum ada"
        let line = pack.hasTimetable ? "Dua pekan ke depan" : "Hubungkan NEOSIA"
        if family == .accessoryInline { Text(title) } else { Quiet(title: title, line: line, ink: family == .accessoryRectangular ? .primary : .white) }
    }
}
