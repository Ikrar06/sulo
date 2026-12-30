import SwiftUI
import WidgetKit

struct TodayWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "hari-ini", provider: PackSource()) { TodayFace(entry: $0) }
            .configurationDisplayName("Hari ini")
            .description("Kelas dan tenggat menurut jamnya.")
            .supportedFamilies([.systemMedium, .systemLarge])
    }
}

private struct Row: Hashable {
    let at: Date
    let clock, title, line: String
    let isClass: Bool
    let leads: URL
}

private struct TodayFace: View {
    let entry: PackEntry
    @Environment(\.widgetFamily) private var family
    private var now: Date { entry.date }

    var body: some View {
        Held(entry: entry, leads: { _ in WidgetLink.to(.today) }) { pack in
            let today = pack.day(now)
            let left = today.map { rows($0, pack) } ?? []
            // Nothing more today: then tomorrow is what counts.
            let next = pack.days.first { $0.start > now }
            let shown = left.isEmpty ? next.map { rows($0, pack) } ?? [] : left
            let day = left.isEmpty && !shown.isEmpty ? next : today
            VStack(alignment: .leading, spacing: 0) {
                WidgetTitle(text: day.map { pack.name(of: $0.start, now) } ?? "Hari ini", more: day.map { $0.holiday.isEmpty ? $0.week : $0.holiday } ?? "").padding(.bottom, 8)
                if shown.isEmpty {
                    Quiet(title: pack.hasTimetable ? "Tidak ada lagi hari ini" : "Tidak ada tenggat hari ini", line: pack.hasTimetable ? "" : "Hubungkan NEOSIA untuk jadwal kelas")
                } else {
                    let most = family == .systemLarge ? 6 : 2
                    ForEach(shown.prefix(most), id: \.self) { line($0, isLast: $0 == shown.prefix(most).last) }
                    Spacer(minLength: 0)
                }
            }
        }
    }

    private func rows(_ day: WidgetPack.Day, _ pack: WidgetPack) -> [Row] {
        let end = Calendar.current.date(byAdding: .day, value: 1, to: day.start) ?? day.start + 86_400
        let classes = day.classes.filter { $0.end > now }.map {
            Row(at: $0.start, clock: $0.from, title: $0.title, line: $0.room, isClass: true, leads: $0.course.isEmpty ? WidgetLink.to(.calendar, day.key) : WidgetLink.to(.course, $0.course))
        }
        let dues = pack.tasks.filter { job in job.due.map { $0 > now && $0 >= day.start && $0 < end } ?? false }.map {
            Row(at: $0.due ?? now, clock: $0.clock, title: $0.name, line: $0.course, isClass: false, leads: WidgetLink.to(.task, $0.id))
        }
        return (classes + dues).sorted { $0.at < $1.at }
    }

    private func line(_ row: Row, isLast: Bool) -> some View {
        Link(destination: row.leads) {
            HStack(alignment: .top, spacing: 10) {
                Text(row.clock).font(.sulo(14, .semibold)).foregroundStyle(Ink.text).frame(width: 44, alignment: .leading)
                VStack(spacing: 3) {
                    Circle().fill(row.isClass ? Ink.chosen : Ink.due).frame(width: 11, height: 11).padding(.top, 4).widgetAccentable()
                    if !isLast { Capsule().fill(Ink.line).frame(width: 2) }
                }
                VStack(alignment: .leading, spacing: 0) {
                    Text(row.title).font(.sulo(15, .semibold)).tracking(-0.2).foregroundStyle(Ink.text)
                    Text(row.isClass ? row.line : "Tenggat, \(row.line)").font(.sulo(12)).foregroundStyle(Ink.muted)
                }
                .truncationMode(.middle)
                Spacer(minLength: 0)
            }
            .lineLimit(1)
            .frame(height: 46, alignment: .top)
        }
    }
}
