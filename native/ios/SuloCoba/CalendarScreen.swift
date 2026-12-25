import Shared
import SwiftUI

/// What the calendar can open. A class that no SIKOLA course has claimed asks first.
struct CalendarCalls {
    let model: CalendarModel
    let toTask: (String) -> Void
    let toCourse: (String) -> Void
    let ask: (CalendarQuestion) -> Void

    func open(_ row: TimedRow) { open(row.opens, row.target) }

    func open(_ opens: RowOpens, _ target: String) {
        switch opens {
        case .task: toTask(target)
        case .course: toCourse(target)
        case .link: ask(.link(target))
        default: break
        }
    }
}

/// "Kalender" alone on an iPhone: its sky, title and controls stay on top.
struct CalendarScreen: View {
    let calls: CalendarCalls
    let onMissing: (String) -> Void
    private var model: CalendarModel { calls.model }
    private var state: CalendarState { model.state }

    var body: some View {
        Group {
            if state.view == .list {
                CalendarListSpace(calls: calls, edge: 22)
            } else {
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        MonthPager(model: model, edge: 22, size: .phone)
                        Arriving(loading: state.loading) { DayBones(edge: 22, days: 1, spoken: true) } content: {
                            VStack(alignment: .leading, spacing: 0) {
                                DayHeading(title: state.day.title).padding(.horizontal, 22)
                                DayRows(calls: calls, day: state.day, emptyHint: state.emptyHint, edge: 22)
                            }
                        }
                        .padding(.top, 14)
                    }
                    .padding(.top, 14)
                    .padding(.bottom, 16)
                }
                .refreshable { await model.refresh() }
            }
        }
        .safeAreaInset(edge: .top, spacing: 0) {
            SkyHead(gap: 23) {
                CalendarTitle(state: state, avatar: true, onAcademic: { calls.ask(.academic) }, onMissing: onMissing).padding(.leading, 24).padding(.trailing, 20)
            } controls: {
                CalendarControls(model: model).padding(.horizontal, 22)
            }
        }
        .background(Palette.page)
        .task { await model.watch() }
    }
}

/// The iPad's left sheet: the month or the list. Its title stands on the sky above it.
struct CalendarPanel: View {
    let calls: CalendarCalls

    var body: some View {
        VStack(spacing: 0) {
            CalendarControls(model: calls.model).padding(.horizontal, 24).padding(.top, 24)
            if calls.model.state.view == .list {
                CalendarListSpace(calls: calls, edge: 28)
            } else {
                ScrollView {
                    MonthPager(model: calls.model, edge: 24, size: .pad).padding(.top, 18).padding(.bottom, 24)
                }
                .refreshable { await calls.model.refresh() }
            }
        }
        .frame(maxHeight: .infinity, alignment: .top)
        .background(Palette.page)
        .task { await calls.model.watch() }
    }
}

/// The iPad's right sheet: the chosen day.
struct DayPanel: View {
    let calls: CalendarCalls

    var body: some View {
        let state = calls.model.state
        ScrollView {
            Arriving(loading: state.loading) { DayBones(edge: 28, days: 1, spoken: false) } content: {
                VStack(alignment: .leading, spacing: 0) {
                    DayHeading(title: state.day.title).padding(.horizontal, 28)
                    DayRows(calls: calls, day: state.day, emptyHint: state.emptyHint, edge: 28)
                }
            }
            .padding(.top, 28)
            .padding(.bottom, 24)
        }
        .background(Palette.page)
    }
}

struct CalendarTitle: View {
    let state: CalendarState
    let avatar: Bool
    let onAcademic: () -> Void
    let onMissing: (String) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(state.title).font(Face.large).tracking(-2).lineLimit(1).minimumScaleFactor(0.7).accessibilityAddTraits(.isHeader)
                // Figma sets the line as tall as the letters; the font asks for 9 points more.
                .padding(.vertical, -4.5)
                .padding(.trailing, avatar ? 104 : 52)
            Arriving(loading: state.loading) { CountSkeleton(width: 190) } content: {
                // Kept as tall as a line, so nothing below moves when there is nothing to say.
                Text(state.line.isEmpty ? " " : state.line).font(Face.count)
            }
        }
        .foregroundStyle(Palette.text)
        .frame(maxWidth: .infinity, alignment: .leading)
        // Over the title's end: the line under it has the whole width.
        .overlay(alignment: .topTrailing) {
            HStack(spacing: 8) {
                GlassButton(icon: "calendar-add", label: CalendarTexts.shared.ACADEMIC, action: onAcademic)
                if avatar { YouAvatar() }
            }
        }
    }
}

private struct CalendarControls: View {
    let model: CalendarModel
    @Environment(\.horizontalSizeClass) private var width

    var body: some View {
        // With the largest letters both views no longer fit beside the arrows.
        ViewThatFits(in: .horizontal) {
            HStack(spacing: 8) {
                views.frame(maxWidth: width == .regular ? 212 : .infinity)
                if width == .regular { Spacer(minLength: 0) }
                turns
            }
            VStack(spacing: 8) {
                views
                HStack(spacing: 8) {
                    turns
                    Spacer(minLength: 0)
                }
            }
        }
    }

    private var views: some View {
        let views = CalendarView.entries
        return SlidingTabs(labels: views.map { CalendarTexts.shared.label(view: $0) }, chosen: Int(model.state.view.ordinal)) { model.select(views[$0]) }
    }

    private var turns: some View {
        Group {
            Button { model.goToday() } label: {
                Text(CalendarTexts.shared.TODAY).font(Face.time).foregroundStyle(Palette.text)
                    .padding(.horizontal, 14)
                    .frame(minHeight: 44)
                    .background(Palette.card, in: .capsule)
                    .contentShape(.capsule)
            }
            .buttonStyle(PressStyle())
            .fixedSize()
            .accessibilityLabel(CalendarTexts.shared.TODAY_SPOKEN)
            turn("back", CalendarTexts.shared.PREVIOUS) { model.previous() }
            turn("next", CalendarTexts.shared.NEXT) { model.next() }
        }
    }

    private func turn(_ icon: String, _ label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(icon).resizable().frame(width: 18, height: 18).foregroundStyle(Palette.text)
                .frame(width: 44, height: 44)
                .background(Palette.card, in: .circle)
                .contentShape(.circle)
        }
        .buttonStyle(PressStyle())
        .accessibilityLabel(label)
    }
}

/// The filters, then the days with something in them.
private struct CalendarListSpace: View {
    let calls: CalendarCalls
    let edge: CGFloat
    private var state: CalendarState { calls.model.state }

    var body: some View {
        VStack(spacing: 0) {
            ScrollView(.horizontal) {
                HStack(spacing: 6) {
                    ForEach(CalendarFilter.entries, id: \.self) { filter in
                        FilterPill(label: CalendarTexts.shared.label(filter: filter), chosen: filter == state.filter) { calls.model.select(filter) }
                    }
                }
                .padding(.horizontal, edge)
            }
            .scrollIndicators(.hidden)
            .fixedSize(horizontal: false, vertical: true)
            .padding(.top, 10)
            Arriving(loading: state.loading) {
                // The bars are only laid over the free space, so a short screen cuts them instead of growing.
                Color.clear.overlay(alignment: .top) { DayBones(edge: edge, days: 3, spoken: true).padding(.top, 14) }.clipped()
            } content: {
                if state.sections.isEmpty { empty } else { days }
            }
        }
    }

    private var days: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                ForEach(state.sections, id: \.key) { day in
                    SectionLine(title: day.title, end: day.date).padding(.horizontal, edge).padding(.top, 14)
                    DayRows(calls: calls, day: day, emptyHint: "", edge: edge)
                }
            }
            .padding(.bottom, 16)
        }
        .refreshable { await calls.model.refresh() }
        // Another month or another filter is another list, read from its top.
        .id("\(state.month) \(state.filter.name)")
    }

    private var empty: some View {
        GeometryReader { space in
            ScrollView {
                EmptyWords(art: "calendar-glass", title: CalendarTexts.shared.listEmpty(filter: state.filter), hint: CalendarTexts.shared.LIST_EMPTY_HINT) { EmptyView() }
                    .padding(.horizontal, 24)
                    .padding(.vertical, 16)
                    .frame(maxWidth: .infinity, minHeight: space.size.height)
            }
            .scrollBounceBehavior(.always)
            .refreshable { await calls.model.refresh() }
        }
    }
}
