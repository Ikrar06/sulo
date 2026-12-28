import Shared
import SwiftUI

/// Everything the page can open.
@MainActor
struct TodayCalls {
    let model: TaskListModel
    let calendar: CalendarCalls
    let handIn: (String) -> Void
    let toTab: (Int) -> Void
    /// Nil: all of them.
    let toNews: (NewsRow?) -> Void
    let toStudy: () -> Void
    let missing: (String) -> Void

    func press(_ button: NoticeButton) {
        model.press(button)
        if button.act == .openCourses { toTab(coursesPlace) }
    }

    func press(_ button: TodayButton) { act(button.action, button.target, button.label) }

    func act(_ action: TodayAction, _ target: String = "", _ label: String = "") {
        switch action {
        case .course: calendar.toCourse(target)
        case .task: calendar.toTask(target)
        case .handIn: handIn(target)
        case .connectNeosia, .openNeosia: missing("NEOSIA")
        case .openSipakamase: missing("SIPAKAMASE")
        case .scan: model.scan.scan("")
        case .code: model.scan.code(target)
        default: missing(label)
        }
    }

    func openDay(_ key: String) {
        model.calendar.select(CalendarView.month)
        model.calendar.choose(key)
        toTab(calendarPlace)
    }
}

/// Hands the page its calls, and carries what they open: the file picker, the hand-in sheet, a class without a course.
struct TodaySpace<Page: View>: View {
    let model: TaskListModel
    let toTask: (String) -> Void
    let toCourse: (String) -> Void
    let toTab: (Int) -> Void
    let toNews: (NewsRow?) -> Void
    let toStudy: () -> Void
    let onMissing: (String) -> Void
    @ViewBuilder let page: (TodayCalls) -> Page
    @State private var asked: CalendarQuestion?
    @State private var handing = ""
    @State private var picking = false
    @Environment(\.openURL) private var openURL

    var body: some View {
        page(TodayCalls(
            model: model,
            calendar: CalendarCalls(model: model.calendar, toTask: toTask, toCourse: toCourse, ask: { asked = $0 }),
            handIn: {
                handing = $0
                picking = true
            },
            toTab: toTab,
            toNews: toNews,
            toStudy: toStudy,
            missing: onMissing
        ))
        .modifier(CalendarSheets(model: model.calendar, tasks: model, asked: $asked))
        .modifier(Submitting(submit: model.submit, taskId: handing, picking: $picking, onSikola: toSikola))
        // The task's own page may show the same sheet, and only one of them can.
        .onDisappear { handing = "" }
        .task { await everyMinute(model.today.look) }
    }

    private func toSikola() {
        if let url = URL(string: model.detail(handing)?.link ?? ""), url.scheme != nil { openURL(url) } else { onMissing(Texts.shared.OPEN_SIKOLA) }
    }
}

private let sheetRound: CGFloat = 32

/// From the header's top to the card's lower edge, however much the card holds, so the sheet always starts at one height.
private let leadHeight: CGFloat = 378

/// "Hari ini" on an iPhone: what matters now stands on the sky, the rest on a sheet over it.
struct TodayScreen: View {
    let calls: TodayCalls
    @State private var covered = false
    private var state: TodayState { calls.model.today.state }

    var body: some View {
        GeometryReader { space in
            let inset = space.safeAreaInsets.top
            ScrollView {
                VStack(spacing: 0) {
                    head.background { sky(inset) }
                    sheet.coversSky(inset, $covered).padding(.top, -sheetRound)
                }
            }
            .refreshable { await calls.model.today.refresh() }
        }
        .background(Palette.page)
        .overlay(alignment: .top) {
            TodayHeader(state: state, calls: calls)
                .padding(.vertical, 7)
                .background { Palette.page.ignoresSafeArea(edges: .top) }
                .opacity(covered ? 1 : 0)
                .animation(.easeOut(duration: 0.14), value: covered)
                .allowsHitTesting(covered)
                .accessibilityHidden(!covered)
        }
        .overlay(alignment: .bottom) { 
            Group {
                let said = calls.model.you.state.notice
                if said.isEmpty { TakeBackBar(model: calls.model) } else { NoticeBar(words: said, onUndo: nil) }
            }
            .padding(.horizontal, 22).padding(.bottom, 14)
        }
        .coveringSky(covered)
    }

    private var head: some View {
        VStack(spacing: 0) {
            TodayHeader(state: state, calls: calls)
            Spacer(minLength: 12)
            Arriving(loading: state.loading, alignment: .bottomLeading) { LeadBones(edge: 24) } content: {
                Lead(state: state, calls: calls, edge: 24, cardEdge: 16)
            }
        }
        .frame(minHeight: leadHeight)
        .padding(.top, 11)
        .padding(.bottom, 14 + sheetRound)
        .onSky()
    }

    /// Reaches up behind the status bar, and grows while the page is pulled down.
    private func sky(_ inset: CGFloat) -> some View {
        GeometryReader { place in
            let pulled = max(0, place.frame(in: .global).minY - inset)
            Sky(shape: .tall).frame(height: place.size.height + inset + pulled).offset(y: -inset - pulled)
        }
    }

    private var sheet: some View {
        let shape = UnevenRoundedRectangle(topLeadingRadius: sheetRound, topTrailingRadius: sheetRound, style: .continuous)
        return Arriving(loading: state.loading) { SectionBones(edge: 22) } content: { TodaySections(state: state, calls: calls, edge: 22, wide: false) }
            .frame(maxWidth: .infinity, alignment: .topLeading)
            .padding(.top, 20)
            .padding(.bottom, 24)
            .background(Palette.page, in: shape)
            .shade(shape, Palette.pageShade, 0.4, y: -18, blur: 40, spread: -22)
    }
}

private struct TodayHeader: View {
    let state: TodayState
    let calls: TodayCalls

    var body: some View {
        HStack(spacing: 8) {
            DayAndRead(state: state).frame(maxWidth: .infinity, alignment: .leading)
            Bell(unread: state.unread) { calls.toNews(nil) }
            YouAvatar()
        }
        .padding(.leading, 24)
        .padding(.trailing, 20)
    }
}

/// The day, and under it how long ago SIKOLA was read.
private struct DayAndRead: View {
    let state: TodayState

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(state.date).font(Face.heading)
            if !state.updated.isEmpty { Text(state.updated).font(Face.caption) }
        }
        .foregroundStyle(Palette.text)
    }
}

struct Bell: View {
    let unread: Bool
    let action: () -> Void

    var body: some View {
        GlassButton(icon: "bell", label: unread ? TodayTexts.shared.BELL_NEW : TodayTexts.shared.BELL, action: action)
            .overlay(alignment: .topTrailing) {
                if unread {
                    Circle().fill(Palette.dot).frame(width: 10, height: 10)
                        .background { Circle().inset(by: -2).fill(.white) }
                        .offset(x: -11, y: 10)
                        .allowsHitTesting(false)
                }
            }
    }
}

/// What matters now, and what to do about it.
private struct Lead: View {
    let state: TodayState
    let calls: TodayCalls
    let edge: CGFloat
    let cardEdge: CGFloat
    var scale: CGFloat = 1

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HeroWords(hero: state.hero, scale: scale).padding(.horizontal, edge)
            if let card = state.card {
                HeroCard(card: card, calls: calls, scale: scale).padding(.horizontal, cardEdge).padding(.top, (state.hero.progress == nil ? 27 : 19) * scale)
            }
        }
    }
}

/// iPad: now and the week on the sky at the left, everything else on one sheet at the right.
struct TodayBeside: View {
    let calls: TodayCalls
    private var state: TodayState { calls.model.today.state }

    var body: some View {
        GeometryReader { space in
            // 484 beside 610 on a landscape iPad, where the left side is drawn a quarter larger.
            let left = (space.size.width - 24) * 484 / 1094
            let scale: CGFloat = left > 440 ? 1.25 : 1
            HStack(alignment: .top, spacing: 24) {
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        DayAndRead(state: state).frame(minHeight: 44)
                        Arriving(loading: state.loading) { LeadBones(edge: 0, scale: scale) } content: {
                            Lead(state: state, calls: calls, edge: 0, cardEdge: 0, scale: scale)
                        }
                        .padding(.top, 10)
                        if !state.loading {
                            DaysPart(state: state, calls: calls).padding(16)
                                .background(Palette.cardGlass, in: .rect(cornerRadius: 28))
                                .padding(.top, 20)
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.bottom, 8)
                    .onSky()
                }
                .scrollBounceBehavior(.basedOnSize)
                .frame(width: left)
                ScrollView {
                    Arriving(loading: state.loading) { SectionBones(edge: 24) } content: {
                        TodaySections(state: state, calls: calls, edge: 24, wide: true, inFour: space.size.width - left - 24 >= 520)
                    }
                    .frame(maxWidth: .infinity, alignment: .topLeading)
                    .padding(.top, 20)
                    .padding(.bottom, 24)
                }
                .refreshable { await calls.model.today.refresh() }
                .background(Palette.page)
                .overlay(alignment: .bottom) { TakeBackBar(model: calls.model).padding(20) }
                .clipShape(.rect(cornerRadius: 32, style: .continuous))
            }
        }
    }
}

/// A ticked task and a swiped row of news can be taken back here too. One bar for both, so that it comes and goes the same way.
private struct TakeBackBar: View {
    let model: TaskListModel

    var body: some View {
        let isTask = model.state.canUndo
        NoticeBar(
            words: isTask ? model.state.notice : model.news.state.notice,
            onUndo: isTask ? { model.undo() } : model.news.state.canUndo ? { model.news.undo() } : nil
        )
    }
}
