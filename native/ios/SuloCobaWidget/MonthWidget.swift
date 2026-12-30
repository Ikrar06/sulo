import SwiftUI
import WidgetKit

struct MonthWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "kalender", provider: PackSource()) { MonthFace(entry: $0) }
            .configurationDisplayName("Kalender")
            .description("Tenggat, hari libur, dan ujian bulan ini.")
            .supportedFamilies([.systemLarge])
    }
}

private struct MonthFace: View {
    let entry: PackEntry

    var body: some View {
        Held(entry: entry, leads: { _ in WidgetLink.to(.calendar) }) { pack in
            let calendar = Calendar.current
            let today = pack.day(entry.date)
            let month = pack.days.filter { calendar.isDate($0.start, equalTo: entry.date, toGranularity: .month) }
            let blank = month.first.map { (calendar.component(.weekday, from: $0.start) + 5) % 7 } ?? 0
            VStack(spacing: 4) {
                WidgetTitle(text: "\(Names.months[calendar.component(.month, from: entry.date) - 1]) \(String(calendar.component(.year, from: entry.date)))", more: today?.week ?? "")
                HStack(spacing: 0) {
                    ForEach(Names.days, id: \.self) { Text($0.prefix(3)).font(.sulo(12)).foregroundStyle(Ink.muted).frame(maxWidth: .infinity) }
                }
                .padding(.top, 6)
                ForEach(0..<((blank + month.count + 6) / 7), id: \.self) { week in
                    HStack(spacing: 0) {
                        ForEach(0..<7, id: \.self) { place in
                            let n = week * 7 + place - blank
                            if month.indices.contains(n) { cell(month[n], isToday: month[n] == today, isSunday: place == 6) } else { Color.clear.frame(maxWidth: .infinity, maxHeight: .infinity) }
                        }
                    }
                }
            }
        }
    }

    private func cell(_ day: WidgetPack.Day, isToday: Bool, isSunday: Bool) -> some View {
        Link(destination: WidgetLink.to(.calendar, day.key)) {
            VStack(spacing: 2) {
                Text("\(day.number)").font(.sulo(15, isToday ? .semibold : .medium))
                    .foregroundStyle(isToday ? Ink.onChosen : !day.holiday.isEmpty || isSunday ? Ink.late : Ink.text)
                    .frame(width: 30, height: 30)
                    .background { if isToday { Circle().fill(Ink.chosen).widgetAccentable() } else if day.exam { RoundedRectangle(cornerRadius: 9).fill(Ink.examGround) } }
                HStack(spacing: 2) { ForEach(0..<min(day.deadlines, 3), id: \.self) { _ in Circle().fill(Ink.due).frame(width: 5, height: 5) } }.frame(height: 5).widgetAccentable()
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .accessibilityLabel([
            "\(day.number)", day.holiday, day.exam ? "ujian" : "", day.deadlines > 0 ? "\(day.deadlines) tenggat" : "",
        ].filter { !$0.isEmpty }.joined(separator: ", "))
    }
}
