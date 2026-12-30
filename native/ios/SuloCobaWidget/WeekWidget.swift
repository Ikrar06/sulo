import SwiftUI
import WidgetKit

struct WeekWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "sepekan", provider: PackSource()) { WeekFace(entry: $0) }
            .configurationDisplayName("Jadwal sepekan")
            .description("Semua kelas dari Senin sampai Jumat.")
            .supportedFamilies([.systemLarge])
    }
}

private struct WeekFace: View {
    let entry: PackEntry
    private let calendar = Calendar.current

    /// This week, or the next one when no class is left in it.
    private func week(_ pack: WidgetPack) -> [WidgetPack.Day] {
        let place = (calendar.component(.weekday, from: entry.date) + 5) % 7
        let today = pack.days.lastIndex { $0.start <= entry.date } ?? 0
        let monday = max(today - place, 0)
        func seven(_ from: Int) -> [WidgetPack.Day] { Array(pack.days.dropFirst(from).prefix(7)) }
        let this = seven(monday), next = seven(monday + 7)
        let isOver = !this.contains { $0.classes.contains { $0.end > entry.date } }
        let chosen = isOver && next.contains { !$0.classes.isEmpty } ? next : this
        // Saturday and Sunday only when there is a class.
        return Array(chosen.prefix(5)) + chosen.dropFirst(5).filter { !$0.classes.isEmpty }
    }

    var body: some View {
        Held(entry: entry, leads: { $0.hasTimetable ? WidgetLink.to(.calendar) : WidgetLink.to(.neosia) }) { pack in
            let days = week(pack)
            let classes = days.flatMap(\.classes)
            if classes.isEmpty {
                Quiet(title: pack.hasTimetable ? "Tidak ada kelas" : "Jadwal belum ada", line: pack.hasTimetable ? "Sampai pekan depan" : "Hubungkan NEOSIA")
            } else {
                VStack(spacing: 8) {
                    WidgetTitle(text: "Jadwal", more: days.first { !$0.week.isEmpty }?.week ?? "")
                    grid(days, classes)
                }
            }
        }
    }

    private func hour(_ date: Date) -> Double { date.timeIntervalSince(calendar.startOfDay(for: date)) / 3_600 }

    private func grid(_ days: [WidgetPack.Day], _ classes: [WidgetPack.Meeting]) -> some View {
        let first = Int(classes.map { hour($0.start) }.min() ?? 7)
        let last = max(Int((classes.map { hour($0.end) }.max() ?? 17).rounded(.up)), first + 4)
        return GeometryReader { all in
            let head = 38.0, side = 22.0
            let width = (all.size.width - side) / Double(days.count)
            let high = (all.size.height - head) / Double(last - first)
            ZStack(alignment: .topLeading) {
                ForEach(Array(stride(from: first, to: last, by: last - first > 7 ? 2 : 1)), id: \.self) { one in
                    let y = head + Double(one - first) * high
                    Rectangle().fill(Ink.line).frame(height: 1).offset(y: y)
                    Text("\(one)").font(.sulo(11)).foregroundStyle(Ink.muted).offset(y: y + 2)
                }
                ForEach(Array(days.enumerated()), id: \.offset) { n, day in
                    let isToday = calendar.isDate(day.start, inSameDayAs: entry.date)
                    VStack(spacing: 1) {
                        Text(Names.days[(calendar.component(.weekday, from: day.start) + 5) % 7].prefix(3)).font(.sulo(11)).foregroundStyle(Ink.muted)
                        Text("\(day.number)").font(.sulo(13, .semibold)).foregroundStyle(isToday ? Ink.onChosen : Ink.text)
                            .frame(width: 24, height: 20).background { if isToday { Capsule().fill(Ink.chosen).widgetAccentable() } }
                    }
                    .frame(width: width).offset(x: side + Double(n) * width)
                    ForEach(day.classes, id: \.self) { one in
                        let top = (hour(one.start) - Double(first)) * high
                        let tall = max((hour(one.end) - hour(one.start)) * high - 2, 18)
                        let isPast = one.end <= entry.date
                        Link(destination: one.course.isEmpty ? WidgetLink.to(.calendar, day.key) : WidgetLink.to(.course, one.course)) {
                            Text(one.initials).font(.sulo(13, .semibold)).foregroundStyle(isPast ? Ink.muted : .white).lineLimit(1).minimumScaleFactor(0.7)
                                .frame(width: width - 4, height: tall)
                                .background { RoundedRectangle(cornerRadius: 8, style: .continuous).fill(Ink.tile(one.color)).opacity(isPast ? 0.3 : 1) }
                        }
                        .accessibilityLabel("\(one.title), \(one.from)")
                        .offset(x: side + Double(n) * width + 2, y: head + top + 1)
                    }
                }
            }
        }
    }
}
