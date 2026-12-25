import Shared
import SwiftUI

/// IPK and MKPK, covered until the student asks. On an iPad the semester's two numbers stand in the same row.
struct StudyPart: View {
    let state: TodayState
    let calls: TodayCalls
    let edge: CGFloat
    let wide: Bool
    let inFour: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            LineWithLink(title: TodayTexts.shared.STUDY, link: TodayTexts.shared.ALL, edge: edge) { calls.toStudy() }
            let more = wide ? state.semester?.tiles ?? [] : []
            Group {
                if inFour {
                    HStack(spacing: 12) {
                        study
                        ForEach(more, id: \.label) { SemesterTileView(tile: $0) }
                    }
                    .fixedSize(horizontal: false, vertical: true)
                } else {
                    VStack(spacing: 12) {
                        HStack(spacing: 12) { study }.fixedSize(horizontal: false, vertical: true)
                        if !more.isEmpty { HStack(spacing: 12) { ForEach(more, id: \.label) { SemesterTileView(tile: $0) } }.fixedSize(horizontal: false, vertical: true) }
                    }
                }
            }
            .padding(.horizontal, edge)
        }
    }

    private var study: some View {
        ForEach(Array(state.study.enumerated()), id: \.element.label) { i, tile in
            StudyTileView(tile: tile, eye: i == 0, shown: state.studyShown, onEye: calls.model.today.toggleStudy)
        }
    }
}

private struct StudyTileView: View {
    let tile: StudyTile
    let eye: Bool
    let shown: Bool
    let onEye: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            VStack(alignment: .leading, spacing: 0) {
                Text(tile.label).font(Face.tileLabel).foregroundStyle(Palette.muted).lineLimit(1)
                if tile.value.isEmpty { covered } else { BigNumber(value: tile.value) }
                Text(tile.line).font(Face.caption).foregroundStyle(Palette.muted).lineLimit(2)
            }
            .accessibilityElement(children: .combine)
            Spacer(minLength: 11)
            GeometryReader { space in
                Capsule().fill(Palette.dash)
                if tile.share > 0 { Capsule().fill(Palette.tileFill).frame(width: max(space.size.height, space.size.width * CGFloat(min(tile.share, 1)))) }
            }
            .frame(height: 7)
            .accessibilityHidden(true)
        }
        .padding(EdgeInsets(top: 15, leading: 17, bottom: 17, trailing: 17))
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .background(Palette.card, in: .rect(cornerRadius: 26))
        .overlay(alignment: .topTrailing) {
            if eye {
                Button(action: onEye) {
                    Image(shown ? "show" : "hide").resizable().frame(width: 19, height: 19).foregroundStyle(Palette.text).frame(width: 48, height: 48).contentShape(.rect)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(shown ? TodayTexts.shared.HIDE : TodayTexts.shared.SHOW)
            }
        }
    }

    /// Three dots where the number will be, as tall as it is, so nothing moves when it comes.
    private var covered: some View {
        Text(" ").font(Face.tileValue).padding(.vertical, 1)
            .overlay(alignment: .leading) { HStack(spacing: 6) { ForEach(0 ..< 3, id: \.self) { _ in Circle().fill(Palette.text).frame(width: 10, height: 10) } }.fixedSize() }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(tile.spoken)
    }
}

/// "8 SKS": the number large, its unit small beside it.
private struct BigNumber: View {
    let value: String

    var body: some View {
        let parts = value.split(separator: " ", maxSplits: 1).map(String.init)
        // "Sekarang" is a word, not a number: at this size it would not fit.
        let number = value.first?.isNumber == true
        (Text(parts[0]).font(number ? Face.tileValue : Face.figure).tracking(number ? -1.2 : -0.6)
            + Text(parts.count > 1 ? " " + parts[1] : "").font(Face.tileUnit))
            .foregroundStyle(Palette.text)
            .lineLimit(1)
            .minimumScaleFactor(0.7)
            .padding(.vertical, 1)
    }
}

private struct SemesterTileView: View {
    let tile: SemesterTile

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(tile.label).font(Face.tileLabel).foregroundStyle(Palette.muted).lineLimit(1)
            BigNumber(value: tile.value)
            Text(tile.line).font(Face.caption).foregroundStyle(Palette.muted).lineLimit(3)
            if !tile.more.isEmpty { Text(tile.more).font(Face.caption).foregroundStyle(Palette.muted).lineLimit(2) }
        }
        .padding(EdgeInsets(top: 15, leading: 17, bottom: 17, trailing: 17))
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .background(Palette.card, in: .rect(cornerRadius: 26))
        .accessibilityElement(children: .combine)
    }
}

/// The weeks as blocks: gone, now, to come, with an orange foot under the exam weeks.
struct SemesterView: View {
    let part: SemesterPart
    let tiles: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            SectionLine(title: TodayTexts.shared.SEMESTER, end: part.count).padding(.bottom, 10)
            // The words at the end of the heading say the same.
            HStack(spacing: 4) {
                ForEach(Array(part.weeks.enumerated()), id: \.offset) { _, week in
                    Rectangle().fill(ground(week.part))
                        .overlay(alignment: .bottom) { if week.exam { Rectangle().fill(Palette.due).frame(height: 6) } }
                        .clipShape(.rect(cornerRadius: 6, style: .continuous))
                }
            }
            .frame(height: 22)
            .accessibilityHidden(true)
            if tiles {
                HStack(spacing: 12) { ForEach(part.tiles, id: \.label) { SemesterTileView(tile: $0) } }
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.top, 12)
            }
        }
    }

    private func ground(_ part: WeekPart) -> Color {
        switch part {
        case .past: Palette.weekPast
        case .now: Palette.weekNow
        default: Palette.weekAhead
        }
    }
}

struct DaysPart: View {
    let state: TodayState
    let calls: TodayCalls

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            SectionLine(title: TodayTexts.shared.DAYS, end: state.daysCount)
            HStack(spacing: 6) { ForEach(state.days, id: \.key) { day in DayTileView(day: day) { calls.openDay(day.key) } } }
        }
    }
}

private struct DayTileView: View {
    let day: DayTile
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            VStack(spacing: 1) {
                Text(day.name).font(Face.dayName).foregroundStyle(day.today ? Palette.onChosenHint : Palette.muted)
                Text(day.number).font(Face.section).foregroundStyle(day.today ? Palette.onChosen : Palette.text)
                HStack(spacing: 4) { ForEach(0 ..< Int(day.dots), id: \.self) { _ in Circle().fill(Palette.dayDot).frame(width: 6, height: 6) } }
                    .frame(height: 6)
                    .padding(.top, 5)
            }
            .lineLimit(1)
            // A seventh of the width has no room for more; the whole date is spoken.
            .dynamicTypeSize(...DynamicTypeSize.xLarge)
            .frame(maxWidth: .infinity, minHeight: 74)
            .background(day.today ? Palette.chosen : Palette.card, in: .rect(cornerRadius: 16))
            .contentShape(.rect)
        }
        .buttonStyle(PressStyle())
        .accessibilityLabel(day.spoken)
    }
}
