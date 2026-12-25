import Shared
import SwiftUI

private let chartHeight: CGFloat = 236
private let axisWidth: CGFloat = 28
private let cardGap: CGFloat = 8
private let capsuleGap: CGFloat = 4
/// Up to here every semester has its capsule on a phone's width; more of them scroll.
private let mostCapsules = 10
private let capsuleWidth: CGFloat = 28.4

/// The line of the IPK with the semesters under it. Every point stands over the middle of its semester.
struct GradeChart: View {
    let state: StudyState
    let wide: Bool
    let onChoose: (String) -> Void
    let onShow: () -> Void

    var body: some View {
        if state.covered {
            VStack(spacing: 14) {
                CoveredChart(onShow: onShow)
                SemesterPicker(state: state, wide: wide, onChoose: onChoose)
            }
        } else if state.narrow, !wide, state.semesters.count > mostCapsules {
            ScrollView(.horizontal) {
                line.frame(width: axisWidth + (capsuleWidth + capsuleGap) * CGFloat(state.semesters.count))
            }
            .scrollIndicators(.hidden)
            // The newest semester is the one people come for.
            .defaultScrollAnchor(.trailing)
        } else {
            line
        }
    }

    private var line: some View {
        VStack(spacing: 0) {
            GradeLine(semesters: state.semesters, axis: state.axis, onlyChosen: state.narrow, capsules: state.narrow && !wide, onChoose: onChoose)
            SemesterPicker(state: state, wide: wide, onChoose: onChoose)
        }
    }
}

private struct GradeLine: View {
    let semesters: [SemesterPick]
    let axis: GradeAxis
    let onlyChosen: Bool
    let capsules: Bool
    let onChoose: (String) -> Void

    private struct Point {
        let at: CGPoint
        let label: String
        let chosen: Bool
    }

    var body: some View {
        GeometryReader { space in
            let points = points(in: space.size)
            ZStack {
                Canvas { context, size in drawGrid(&context, size) }
                FillOnce("study line") { fill in
                    Canvas { context, size in drawLine(&context, size, points) }
                        .mask(alignment: .leading) { Rectangle().scaleEffect(x: fill, anchor: .leading) }
                }
            }
            .contentShape(.rect)
            .onTapGesture { at in
                let near = semesters.indices.min { abs(middle($0, space.size.width) - at.x) < abs(middle($1, space.size.width) - at.x) }
                if let near { onChoose(semesters[near].id) }
            }
        }
        .frame(height: chartHeight)
        // The semesters under it say every number.
        .accessibilityHidden(true)
    }

    private func middle(_ i: Int, _ width: CGFloat) -> CGFloat {
        let from = capsules ? axisWidth : 0
        let gap = capsules ? capsuleGap : cardGap
        let each = (width - from - gap * CGFloat(semesters.count - 1)) / CGFloat(max(semesters.count, 1))
        return from + each / 2 + (each + gap) * CGFloat(i)
    }

    private func height(_ share: CGFloat, _ size: CGSize) -> CGFloat {
        let bottom = size.height - 22
        return bottom - (bottom - 34) * share
    }

    private func points(in size: CGSize) -> [Point] {
        semesters.enumerated().compactMap { i, semester in
            semester.point.map { Point(at: CGPoint(x: middle(i, size.width), y: height(CGFloat(axis.share(value: $0.value)), size)), label: $0.label, chosen: semester.chosen) }
        }
    }

    private func drawGrid(_ context: inout GraphicsContext, _ size: CGSize) {
        for (i, label) in axis.labels.enumerated() {
            let y = height(CGFloat(i) / CGFloat(max(axis.labels.count - 1, 1)), size)
            context.draw(Text(label).font(Face.axis).foregroundStyle(Palette.muted), at: CGPoint(x: 0, y: y), anchor: .leading)
            context.stroke(Path { $0.move(to: CGPoint(x: axisWidth, y: y)); $0.addLine(to: CGPoint(x: size.width, y: y)) }, with: .color(Palette.rule), lineWidth: 1)
        }
    }

    private func drawLine(_ context: inout GraphicsContext, _ size: CGSize, _ points: [Point]) {
        if let chosen = points.first(where: \.chosen) {
            let drop = Path { $0.move(to: chosen.at); $0.addLine(to: CGPoint(x: chosen.at.x, y: size.height)) }
            context.stroke(drop, with: .color(Palette.radio.opacity(0.7)), style: StrokeStyle(lineWidth: 1.5, dash: [3, 5]))
        }
        context.stroke(Path { $0.addLines(points.map(\.at)) }, with: .color(Palette.radio), style: StrokeStyle(lineWidth: 3, lineCap: .round, lineJoin: .round))
        for point in points {
            let ring: CGFloat = point.chosen || !onlyChosen ? 3 : 2
            let outer: CGFloat = point.chosen ? 9 : onlyChosen ? 5 : 6
            context.fill(circle(point.at, outer + ring / 2), with: .color(Palette.page))
            context.fill(circle(point.at, outer - ring / 2), with: .color(Palette.radio))
            guard point.chosen || !onlyChosen else { continue }
            let words = context.resolve(Text(point.label).font(point.chosen ? Face.pointChosen : Face.time).foregroundStyle(point.chosen ? Palette.text : Palette.muted))
            let taken = words.measure(in: size)
            let x = min(max(point.at.x - taken.width / 2, 0), max(size.width - taken.width, 0))
            context.draw(words, at: CGPoint(x: x, y: point.at.y - (point.chosen ? 13 : 10)), anchor: .bottomLeading)
        }
    }

    private func circle(_ at: CGPoint, _ radius: CGFloat) -> Path {
        Path(ellipseIn: CGRect(x: at.x - radius, y: at.y - radius, width: radius * 2, height: radius * 2))
    }
}

/// A semester each: a card with its IPS while there is room, otherwise only its number.
private struct SemesterPicker: View {
    let state: StudyState
    let wide: Bool
    let onChoose: (String) -> Void

    var body: some View {
        let capsules = state.narrow && !wide
        HStack(spacing: capsules ? capsuleGap : cardGap) {
            if capsules {
                Text(StudyTexts.shared.SEMESTER_SHORT).font(Face.rail).foregroundStyle(Palette.muted).lineLimit(1).fixedSize()
                    .dynamicTypeSize(...DynamicTypeSize.large)
                    .frame(width: axisWidth - capsuleGap, alignment: .leading)
                    .accessibilityHidden(true)
            }
            ForEach(state.semesters, id: \.id) { semester in
                let shape = RoundedRectangle(cornerRadius: capsules ? 13 : 18, style: .continuous)
                Button { onChoose(semester.id) } label: {
                    face(semester).background(semester.chosen ? Palette.chosen : Palette.card, in: shape).contentShape(shape)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(semester.spoken)
                .accessibilityAddTraits(semester.chosen ? .isSelected : [])
            }
        }
        .fixedSize(horizontal: false, vertical: true)
        .sensoryFeedback(.selection, trigger: state.semesters.first(where: \.chosen)?.id)
    }

    @ViewBuilder private func face(_ semester: SemesterPick) -> some View {
        let ink = semester.chosen ? Palette.onChosen : Palette.text
        let hint = semester.chosen ? Palette.onChosenHint : Palette.muted
        if state.narrow {
            Text(semester.number).font(Face.heading).foregroundStyle(ink).lineLimit(1)
                .dynamicTypeSize(...DynamicTypeSize.xLarge)
                .frame(maxWidth: .infinity, minHeight: 48)
        } else if wide {
            HStack {
                VStack(alignment: .leading, spacing: 7) {
                    Text(semester.name).font(Face.pill).foregroundStyle(ink)
                    Text(semester.credits).font(Face.axis).foregroundStyle(hint)
                }
                Spacer(minLength: 4)
                VStack(alignment: .trailing, spacing: 2) {
                    Text(StudyTexts.shared.AVERAGE).font(Face.axis).foregroundStyle(hint)
                    CardValue(semester: semester, ink: ink, side: .trailing)
                }
            }
            .lineLimit(1)
            .padding(.horizontal, 14).padding(.vertical, 13)
            .frame(maxWidth: .infinity, minHeight: 77, maxHeight: .infinity)
        } else {
            VStack(spacing: 2) {
                Text(semester.short_).font(Face.dayName).foregroundStyle(hint).lineLimit(1).dynamicTypeSize(...DynamicTypeSize.xLarge)
                CardValue(semester: semester, ink: ink)
            }
            .padding(.vertical, 11)
            .frame(maxWidth: .infinity, minHeight: 68, maxHeight: .infinity)
        }
    }
}

private struct CardValue: View {
    let semester: SemesterPick
    let ink: Color
    var side: Alignment = .center

    var body: some View {
        // As tall as the number, so nothing moves when it comes.
        Text(semester.average.isEmpty ? " " : semester.average).font(Face.section).tracking(-0.4).foregroundStyle(ink).lineLimit(1)
            .overlay(alignment: side) { if semester.average.isEmpty { Dots(count: 2, size: 6, gap: 4.2, ink: ink) } }
    }
}

/// What stands for a number that is covered.
struct Dots: View {
    let count: Int
    let size: CGFloat
    let gap: CGFloat
    let ink: Color

    var body: some View {
        HStack(spacing: gap) { ForEach(0 ..< count, id: \.self) { _ in Circle().fill(ink).frame(width: size, height: size) } }.fixedSize()
    }
}

private struct CoveredChart: View {
    let onShow: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            Image("lock-glass").resizable().frame(width: 54, height: 54).accessibilityHidden(true)
            Text(StudyTexts.shared.COVERED_TITLE).font(Face.section).tracking(-0.4).foregroundStyle(Palette.text).padding(.top, 10)
            Text(StudyTexts.shared.COVERED_HINT).font(Face.fact).foregroundStyle(Palette.muted).fixedSize(horizontal: false, vertical: true).padding(.top, 3).padding(.bottom, 12)
            ShowButton(action: onShow)
        }
        .multilineTextAlignment(.center)
        .padding(.horizontal, 20).padding(.vertical, 18)
        .frame(maxWidth: .infinity, minHeight: chartHeight)
        .background(Palette.veil, in: .rect(cornerRadius: 22, style: .continuous))
    }
}

/// Uncovers every grade in Sulo.
struct ShowButton: View {
    let action: () -> Void

    var body: some View {
        SoftButton(label: StudyTexts.shared.SHOW, ground: Palette.chosen, ink: Palette.onChosen, height: 47, action: action).frame(minWidth: 172).fixedSize(horizontal: true, vertical: false)
    }
}
