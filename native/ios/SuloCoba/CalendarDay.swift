import Shared
import SwiftUI

struct DayHeading: View {
    let title: String

    var body: some View {
        Text(title).font(Face.section).tracking(-0.4).foregroundStyle(Palette.text).accessibilityAddTraits(.isHeader)
    }
}

/// A day's classes and deadlines on their line, then what lasts the whole day.
struct DayRows: View {
    let calls: CalendarCalls
    let day: DaySection
    let emptyHint: String
    let edge: CGFloat

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            if day.empty, !emptyHint.isEmpty { nothing }
            ForEach(Array(day.timed.enumerated()), id: \.element.id) { i, row in
                DayRow(calls: calls, row: row, edge: edge, first: i == 0, last: i == day.timed.count - 1)
            }
            ForEach(day.dated, id: \.id) { DatedLine(row: $0, edge: edge) }
            if let ahead = day.ahead {
                SectionLine(title: CalendarTexts.shared.AHEAD, end: day.aheadIn)
                    .padding(.horizontal, edge).padding(.top, 20).padding(.bottom, 4)
                DatedLine(row: ahead, edge: edge)
            }
        }
        .padding(.top, 8)
    }

    private var nothing: some View {
        VStack(spacing: 6) {
            Text(CalendarTexts.shared.NOTHING).font(Face.emptyTitle).tracking(-0.7).foregroundStyle(Palette.text)
            Text(emptyHint).font(Face.emptyHint).foregroundStyle(Palette.muted)
        }
        .multilineTextAlignment(.center)
        .frame(maxWidth: .infinity)
        .padding(.horizontal, 24)
        .padding(.top, 44)
        .padding(.bottom, 40)
        .accessibilityElement(children: .combine)
    }
}

private struct DayRow: View {
    let calls: CalendarCalls
    let row: TimedRow
    let edge: CGFloat
    let first: Bool
    let last: Bool

    var body: some View {
        TimedLine(clock: row.time, title: row.title, words: row.line, kind: row.kind, edge: edge, first: first, last: last, now: row.now) {
            calls.open(row)
        } inside: {
            if row.now { Mark(label: CalendarTexts.shared.NOW, ground: Palette.tick, ink: .white) }
        } beside: {
            if row.kind == .deadline { add }
        }
    }

    /// 40 to look at, 44 to touch.
    private var add: some View {
        Button { calls.ask(.add(row.target)) } label: {
            Image("calendar-add").resizable().frame(width: 20, height: 20).foregroundStyle(Palette.text)
                .frame(width: 40, height: 40)
                .background(Palette.card, in: .circle)
                .frame(width: 44, height: 44)
                .contentShape(.rect)
        }
        .buttonStyle(PressStyle())
        // The larger touch area reaches past the edge, so the circle itself stays on it.
        .padding(.trailing, -2)
        .accessibilityLabel("Tambah \(row.title) ke kalender")
    }
}

/// One moment on the line of a day: its time, its dot, its words, a mark `inside` the button and a button `beside` it.
struct TimedLine<Inside: View, Beside: View>: View {
    let clock: String
    let title: String
    let words: String
    let kind: TimedKind
    let edge: CGFloat
    let first: Bool
    let last: Bool
    var now = false
    let action: () -> Void
    @ViewBuilder let inside: Inside
    @ViewBuilder let beside: Beside
    private let inset: CGFloat = 12
    @Environment(\.dynamicTypeSize) private var size
    /// Grows with the words in it; the dot and the title keep their distance to it.
    @ScaledMetric(relativeTo: .subheadline) private var time: CGFloat = 50

    init(
        clock: String, title: String, words: String, kind: TimedKind, edge: CGFloat, first: Bool, last: Bool, now: Bool = false,
        action: @escaping () -> Void, @ViewBuilder inside: () -> Inside, @ViewBuilder beside: () -> Beside
    ) {
        (self.clock, self.title, self.words, self.kind, self.edge) = (clock, title, words, kind, edge)
        (self.first, self.last, self.now, self.action) = (first, last, now, action)
        self.inside = inside()
        self.beside = beside()
    }

    var body: some View {
        HStack(spacing: 0) {
            Button { action() } label: {
                HStack(spacing: 0) {
                    Text(clock).font(Face.tab).foregroundStyle(Palette.text).lineLimit(1).frame(width: time, alignment: .leading)
                    VStack(alignment: .leading, spacing: 1) {
                        Text(title).font(Face.row).tracking(-0.3).foregroundStyle(Palette.text).lineLimit(2)
                        if !words.isEmpty { Text(words).font(Face.caption).foregroundStyle(Palette.muted).lineLimit(size.large ? 2 : 1) }
                        // Beside large words it would leave them no room.
                        if size.large { inside.padding(.top, 5) }
                    }
                    .multilineTextAlignment(.leading)
                    .padding(.vertical, 6)
                    .padding(.leading, 34)
                    .padding(.trailing, 10)
                    Spacer(minLength: 0)
                    if !size.large { inside }
                }
                .frame(minHeight: 56)
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            beside
        }
        .padding(.horizontal, inset)
        .background(alignment: .leading) { rail.padding(.leading, inset + time + 3) }
        .background { if now { RoundedRectangle(cornerRadius: 20, style: .continuous).fill(Palette.nowGround) } }
        .padding(.horizontal, edge - inset)
    }

    /// The dot, 13 after the time, on the line that joins it to its neighbours.
    private var rail: some View {
        ZStack {
            VStack(spacing: 0) {
                Rectangle().fill(first ? .clear : Palette.dash)
                Rectangle().fill(last ? .clear : Palette.dash)
            }
            .frame(width: 2)
            Circle().fill(Palette.page).frame(width: 20, height: 20)
            Circle().fill(kind == .deadline ? Palette.due : Palette.point).frame(width: 12, height: 12)
        }
        .frame(width: 20)
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

struct DatedLine: View {
    let row: DatedRow
    let edge: CGFloat

    var body: some View {
        HStack(spacing: 13) {
            Image("calendar-glass").resizable().frame(width: 46, height: 46).accessibilityHidden(true)
            TwoLines(title: row.title, hint: row.line).padding(.vertical, 6)
            Spacer(minLength: 0)
        }
        .frame(minHeight: 62)
        .padding(.horizontal, edge)
    }
}

/// The shape of a few days while nothing has been read yet.
struct DayBones: View {
    let edge: CGFloat
    let days: Int
    let spoken: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            ForEach(Array(CalendarSkeleton.shared.days.prefix(days).enumerated()), id: \.offset) { i, day in
                HStack {
                    bone(CGFloat(day.title), 13)
                    Spacer(minLength: 0)
                    bone(CGFloat(day.date), 10.4)
                }
                .frame(height: 22)
                .padding(.top, i == 0 ? 0 : 14)
                .padding(.bottom, 8)
                ForEach(Array(day.rows.enumerated()), id: \.offset) { _, row in line(row) }
            }
        }
        .padding(.horizontal, edge)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(CalendarTexts.shared.LOADING)
        .accessibilityHidden(!spoken)
    }

    private func line(_ row: CalendarBones) -> some View {
        HStack(spacing: 0) {
            bone(38, 10.8).frame(width: 57, alignment: .leading)
            bone(12, 12)
            VStack(alignment: .leading, spacing: 8) {
                bone(CGFloat(row.name), 11.9)
                bone(CGFloat(row.line), 10.1)
            }
            .padding(.leading, 15)
            Spacer(minLength: 0)
            if row.pill { bone(83, 29) }
            if row.button { bone(40, 40) }
        }
        .frame(height: 56)
    }

    private func bone(_ width: CGFloat, _ height: CGFloat) -> Bone {
        Bone(width: width, height: height, tone: Palette.bone, light: Palette.boneLight)
    }
}
