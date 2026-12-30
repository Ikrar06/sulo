import SwiftUI
import WidgetKit

struct TaskWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "tugas", provider: PackSource()) { TaskFace(entry: $0) }
            .configurationDisplayName("Tugas terdekat")
            .description("Tenggat berikutnya dan sisa waktunya.")
            .supportedFamilies([.systemSmall, .systemMedium, .systemLarge, .accessoryRectangular, .accessoryCircular])
    }
}

private struct TaskFace: View {
    let entry: PackEntry
    @Environment(\.widgetFamily) private var family
    private var now: Date { entry.date }

    /// Time passes without Sulo: what was ahead may be late by now.
    private func jobs(_ pack: WidgetPack) -> [WidgetPack.Job] {
        pack.tasks.filter { ($0.due ?? .distantPast) > now } + pack.tasks.filter { $0.due.map { $0 <= now } ?? false } + pack.tasks.filter { $0.due == nil }
    }

    var body: some View {
        Held(entry: entry, leads: leads) { pack in
            let jobs = jobs(pack)
            if let first = jobs.first { face(first, jobs, pack) } else { nothing }
        }
    }

    private func leads(_ pack: WidgetPack) -> URL {
        let isOne = ![.systemMedium, .systemLarge].contains(family)
        return isOne ? jobs(pack).first.map { WidgetLink.to(.task, $0.id) } ?? WidgetLink.to(.tasks) : WidgetLink.to(.tasks)
    }

    @ViewBuilder private func left(_ job: WidgetPack.Job) -> some View {
        if let due = job.due { TimeLeft(due: due, now: now) } else { Text("Tanpa tenggat") }
    }

    @ViewBuilder private func face(_ first: WidgetPack.Job, _ jobs: [WidgetPack.Job], _ pack: WidgetPack) -> some View {
        switch family {
        case .accessoryCircular:
            ZStack {
                AccessoryWidgetBackground()
                if let due = first.due, due > now {
                    // A day is the whole ring.
                    let hours = due.timeIntervalSince(now) / 3_600
                    Gauge(value: min(hours, 24), in: 0...24) {} currentValueLabel: {
                        VStack(spacing: -3) {
                            Text(hours < 1 ? "<1" : hours < 24 ? "\(Int(hours))" : "\(Int(hours / 24))").font(.sulo(20, .semibold))
                            Text(hours < 24 ? "jam" : "hari").font(.sulo(11))
                        }
                    }
                    .gaugeStyle(.accessoryCircularCapacity)
                } else {
                    VStack(spacing: -2) { Text("\(pack.openTasks)").font(.sulo(20, .semibold)); Text("tugas").font(.sulo(11)) }
                }
            }
        case .accessoryRectangular:
            VStack(alignment: .leading, spacing: 1) {
                left(first).font(.sulo(13)).widgetAccentable()
                Text(first.name).font(.sulo(16, .semibold)).tracking(-0.3).truncationMode(.middle)
                Text(first.course).font(.sulo(13)).opacity(0.8)
            }
            .lineLimit(1)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        case .systemSmall:
            let isLate = first.due.map { $0 <= now } ?? false
            VStack(alignment: .leading, spacing: 4) {
                Text(isLate ? "Belum selesai" : "Tenggat terdekat").font(.sulo(13)).foregroundStyle(Ink.muted).lineLimit(1)
                Spacer(minLength: 0)
                left(first).font(.sulo(first.due == nil || isLate ? 22 : 34, .semibold)).tracking(-1).lineLimit(1).minimumScaleFactor(0.7)
                    .foregroundStyle(isLate ? Ink.late : Ink.text).widgetAccentable()
                Text(first.name).font(.sulo(14, .semibold)).tracking(-0.2).lineLimit(2).foregroundStyle(Ink.text)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        default:
            VStack(alignment: .leading, spacing: 0) {
                WidgetTitle(text: "Tugas", more: "\(pack.openTasks) belum selesai").padding(.bottom, 6)
                ForEach(jobs.prefix(family == .systemLarge ? 7 : 3), id: \.self) { row($0) }
                Spacer(minLength: 0)
            }
        }
    }

    private func row(_ job: WidgetPack.Job) -> some View {
        Link(destination: WidgetLink.to(.task, job.id)) {
            HStack(spacing: 10) {
                RoundedRectangle(cornerRadius: 3).fill(Ink.tile(job.color)).frame(width: 10, height: 10).widgetAccentable()
                VStack(alignment: .leading, spacing: 0) {
                    Text(job.name).font(.sulo(14, .semibold)).tracking(-0.2).foregroundStyle(Ink.text).truncationMode(.middle)
                    if family == .systemLarge { Text(job.course).font(.sulo(12)).foregroundStyle(Ink.muted) }
                }
                Spacer(minLength: 6)
                left(job).font(.sulo(13)).foregroundStyle((job.due.map { $0 <= now } ?? false) ? Ink.late : Ink.muted)
                    .multilineTextAlignment(.trailing).frame(maxWidth: 92, alignment: .trailing)
            }
            .lineLimit(1)
            .frame(maxHeight: family == .systemLarge ? 44 : 32)
        }
    }

    @ViewBuilder private var nothing: some View {
        if family == .accessoryCircular {
            ZStack { AccessoryWidgetBackground(); VStack(spacing: -2) { Text("0").font(.sulo(20, .semibold)); Text("tugas").font(.sulo(11)) } }
        } else {
            Quiet(title: "Semua beres", line: "Tidak ada tugas", ink: family == .accessoryRectangular ? .primary : Ink.text)
        }
    }
}
