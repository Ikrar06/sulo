import Shared
import SwiftUI

/// Figma's two sizes of the same grid. Number and dots are placed from the middle of the cell.
struct GridSize {
    let cell: CGFloat, number: CGFloat, dots: CGFloat, dot: CGFloat, dotGap: CGFloat, round: CGFloat, tile: CGFloat, head: CGFloat
    let face: Font, headFace: Font

    @MainActor static let phone = GridSize(cell: 45, number: -3.5, dots: 14, dot: 5, dotGap: 3, round: 15, tile: 42, head: 25, face: Face.heading, headFace: Face.mark)
    @MainActor static let pad = GridSize(cell: 78, number: -4, dots: 29, dot: 8.7, dotGap: 5, round: 26, tile: 72.8, head: 39, face: Face.figure, headFace: Face.tab)
}

/// The months side by side, so the next one can be pulled in with a finger.
struct MonthPager: View {
    let model: CalendarModel
    let edge: CGFloat
    let size: GridSize
    @Environment(\.still) private var still
    /// Grows with the text size chosen in iOS.
    @ScaledMetric(relativeTo: .body) private var grown: CGFloat = 1
    @State private var shown: Int?
    private let months: ClosedRange<Int>

    init(model: CalendarModel, edge: CGFloat, size: GridSize) {
        self.model = model
        self.edge = edge
        self.size = size
        // Far more months than anyone turns, counted from this one.
        let now = Calendar(identifier: .gregorian).dateComponents([.year, .month], from: Date())
        let middle = (now.year ?? 0) * 12 + (now.month ?? 1) - 1
        months = (middle - 240) ... (middle + 240)
        _shown = State(initialValue: Int(model.state.month))
    }

    var body: some View {
        let cell = size.cell * grown
        VStack(spacing: 0) {
            HStack(spacing: 0) {
                ForEach(CalendarTexts.shared.weekdays, id: \.self) { name in
                    Text(name).font(size.headFace).foregroundStyle(Palette.muted).lineLimit(1).minimumScaleFactor(0.6).frame(maxWidth: .infinity)
                        // Seven names share one row, so they stop growing before they touch.
                        .dynamicTypeSize(...DynamicTypeSize.xLarge)
                }
            }
            .frame(height: size.head * grown, alignment: .top)
            .padding(.horizontal, edge)
            .accessibilityHidden(true)
            ScrollView(.horizontal) {
                LazyHStack(alignment: .top, spacing: 0) {
                    ForEach(months, id: \.self) { month in
                        MonthGrid(weeks: model.weeks(of: month), size: size, cell: cell, onChoose: model.choose)
                            .padding(.horizontal, edge)
                            .containerRelativeFrame(.horizontal)
                            .accessibilityHidden(month != Int(model.state.month))
                    }
                }
                .scrollTargetLayout()
            }
            .scrollIndicators(.hidden)
            .scrollTargetBehavior(.paging)
            .scrollPosition(id: $shown)
            .frame(height: cell * CGFloat(model.state.weeks.count), alignment: .top)
            .clipped()
            .animation(still ? nil : .smooth(duration: 0.3), value: model.state.weeks.count)
        }
        // The finger decided.
        .onChange(of: shown) { _, month in
            if let month, month != Int(model.state.month) { model.turn(to: month) }
        }
        // The arrows, "Hari ini" or a day of the month beside it decided.
        .onChange(of: model.state.month) { _, month in
            guard shown != Int(month) else { return }
            withAnimation(still ? nil : .smooth(duration: 0.35)) { shown = Int(month) }
        }
    }
}

private struct MonthGrid: View {
    let weeks: [[DayCell]]
    let size: GridSize
    let cell: CGFloat
    let onChoose: (String) -> Void

    var body: some View {
        VStack(spacing: 0) {
            ForEach(weeks.indices, id: \.self) { i in
                HStack(spacing: 0) {
                    ForEach(weeks[i], id: \.key) { day in
                        Button { onChoose(day.key) } label: { DayTile(day: day, size: size, cell: cell) }
                            .buttonStyle(.plain)
                            .accessibilityLabel(day.spoken)
                            .accessibilityAddTraits(day.chosen ? .isSelected : [])
                    }
                }
            }
        }
    }
}

private struct DayTile: View {
    let day: DayCell
    let size: GridSize
    let cell: CGFloat

    var body: some View {
        let grown = cell / size.cell
        let shape = RoundedRectangle(cornerRadius: size.round, style: .continuous)
        ZStack {
            if day.chosen {
                shape.fill(Palette.chosenDay).frame(maxWidth: size.tile * grown)
            } else if day.today {
                shape.strokeBorder(Palette.point, lineWidth: 1.5).frame(maxWidth: size.tile * grown)
            }
            Text(day.number).font(size.face).foregroundStyle(ink).lineLimit(1).fixedSize().offset(y: size.number * grown)
            HStack(spacing: size.dotGap) {
                ForEach(0 ..< Int(day.dots), id: \.self) { _ in
                    Circle().fill(day.chosen ? .white : Palette.due).frame(width: size.dot, height: size.dot)
                }
            }
            .offset(y: size.dots * grown)
        }
        .frame(maxWidth: .infinity)
        .frame(height: cell)
        .background { band }
        .contentShape(.rect)
    }

    private var ink: Color {
        if day.chosen { return .white }
        if day.today { return Palette.link }
        if day.band != Band.none { return Palette.examInk }
        if day.holiday { return Palette.late }
        return day.inMonth ? Palette.text : Palette.muted
    }

    @ViewBuilder private var band: some View {
        if day.band != Band.none {
            let left = day.band == .first || day.band == .alone ? size.round : 0
            let right = day.band == .last || day.band == .alone ? size.round : 0
            UnevenRoundedRectangle(topLeadingRadius: left, bottomLeadingRadius: left, bottomTrailingRadius: right, topTrailingRadius: right, style: .continuous)
                .fill(Palette.examGround)
        }
    }
}
