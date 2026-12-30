import Shared
import SwiftUI

private let places = ["Hari ini", "Tugas", "Kalender", "Kuliah"]
/// Drawn in outline; the open tab has the filled one, "today-filled" and so on.
private let icons = ["today", "tasks", "calendar", "courses"]
let todayPlace = 0
let tasksPlace = 1
let calendarPlace = 2
let coursesPlace = 3

/// Started with "-tempat tugas", "kalender" or "kuliah" the trial opens in that tab.
private func firstPlace() -> Int {
    switch UserDefaults.standard.string(forKey: "tempat") {
    case "kuliah", "studi", "simulasi": coursesPlace
    case "kalender": calendarPlace
    case "tugas": tasksPlace
    default: todayPlace
    }
}

/// A page of the Kuliah tab, or one opened from the calendar.
private enum StudyPlace: Hashable {
    case course(String), task(String), others, news, study, simulation
    /// A course's page with one of its tabs open.
    case part(String, CourseTab)
    case you, setting(YouPage)
}

/// "-tempat studi" and "simulasi" start on the grades, inside Kuliah.
@MainActor private let startsInStudy: [StudyPlace] = switch UserDefaults.standard.string(forKey: "tempat") {
case "studi": [.study]
case "simulasi": [.study, .simulation]
default: []
}

/// "-tempat kabar" starts with Kabar over Hari ini.
private let startsInNews = UserDefaults.standard.string(forKey: "tempat") == "kabar"

/// "-tempat kamu" starts with Kamu, "-tempat kamu-reminders" with that page behind it.
private let startsInPage = YouPage.allCases.first { "kamu-\($0.rawValue)" == UserDefaults.standard.string(forKey: "tempat") }
private let startsInYou = startsInPage != nil || UserDefaults.standard.string(forKey: "tempat") == "kamu"

struct RootView: View {
    let model: TaskListModel
    @Environment(\.horizontalSizeClass) private var width
    @State private var tab = firstPlace()
    @State private var missing: String?
    @State private var todayPath: [StudyPlace] = startsInNews ? [.news] : startsInYou ? [.you] + (startsInPage.map { [.setting($0)] } ?? []) : []
    @State private var taskPath: [StudyPlace] = []
    @State private var studyPath = startsInStudy
    @State private var calendarPath: [StudyPlace] = []

    var body: some View {
        let open = model.entry.state.open
        ZStack {
            if open { everything.modifier(FollowsClass(model: model)).modifier(FeedsWidgets(model: model)).transition(.opacity) } else { EntryScreen(model: model).transition(.opacity) }
        }
        .animation(.easeInOut(duration: 0.32), value: open)
        .modifier(NoticeSheets(model: model, shows: open && model.entry.opening.over && model.notices.state.gate == nil && model.welcome.state == nil))
        .modifier(SignIn(entry: model.entry, lock: model.lock))
        .modifier(AutoLayer(model: model))
        .modifier(KnowsStillness(entry: model.entry))
        .environment(model.sky)
        .suloLook(model.you)
    }

    private var everything: some View {
        Group {
            if width == .regular {
                SideBySideView(model: model, tab: $tab) { missing = $0 }
            } else {
                tabs
            }
        }
        .modifier(ScanSpace(scan: model.scan, onSignIn: { model.entry.openSignIn(.sikola) }) { missing = $0 })
        .environment(model.scan)
        // Everything is gone, so there is no page to come back to either.
        .onChange(of: model.you.left) {
            (todayPath, taskPath, studyPath, calendarPath) = ([], [], [], [])
            tab = todayPlace
        }
        .task { await everyMinute(model.look) }
        .alert("\(missing ?? "") belum ada di percobaan ini.", isPresented: Binding(get: { missing != nil }, set: { if !$0 { missing = nil } })) {
            Button("Oke") {}
        }
    }

    private var tabs: some View {
        TabView(selection: $tab) {
            ForEach(places.indices, id: \.self) { i in
                Group {
                    switch i {
                    case tasksPlace: TasksTab(model: model, path: $taskPath, toTab: show) { missing = $0 }
                    case calendarPlace: CalendarTab(model: model, path: $calendarPath, toTab: show) { missing = $0 }
                    case coursesPlace: CoursesTab(model: model, path: $studyPath, toTab: show) { missing = $0 }
                    default: TodayTab(model: model, path: $todayPath, toTab: show) { missing = $0 }
                    }
                }
                .tabItem { Label(places[i], image: i == tab ? "\(icons[i])-filled" : icons[i]) }
                .tag(i)
            }
        }
        .tint(Palette.text)
        // Here and not in a tab: a file can be handed in from both, and only one of them may open "Terkumpul".
        .modifier(ReceiptCover(submit: model.submit) { next in
            tab = tasksPlace
            todayPath = []
            studyPath = []
            calendarPath = []
            taskPath = next.map { [.task($0)] } ?? []
        })
        .onWelcome(model) { act in
            (tab, todayPath, taskPath) = act == .news ? (todayPlace, [.news], taskPath) : (tasksPlace, todayPath, [])
        }
        .onNotice(model, go: lead)
    }

    /// Where a tap on a notification leads: the page of its own tab, with nothing over it.
    private func lead(_ place: NoticeLead) {
        switch place {
        case .today: (tab, todayPath) = (todayPlace, [])
        case .tasks: (tab, taskPath) = (tasksPlace, [])
        case .task(let id): (tab, taskPath) = (tasksPlace, [.task(id)])
        case .news: (tab, todayPath) = (todayPlace, [.news])
        case .course(let id, let part): (tab, studyPath) = (coursesPlace, [.part(id, part)])
        case .calendar: show(calendarPlace)
        case .study: (tab, studyPath) = (coursesPlace, [.study])
        case .you(let page): (tab, todayPath) = (todayPlace, [.you] + (page.map { [.setting($0)] } ?? []))
        }
    }

    /// Led there from another tab: a day of the calendar is on its first page.
    private func show(_ place: Int) {
        if place == calendarPlace { calendarPath = [] }
        tab = place
    }
}

/// The way in moves by itself, so it has to know when nothing should. Nothing to wait for either on any later day.
private struct KnowsStillness: ViewModifier {
    let entry: EntryModel
    @Environment(\.still) private var still

    func body(content: Content) -> some View {
        content.onChange(of: still, initial: true) {
            entry.still = still
            if entry.state.open { entry.opening.run(still: still) }
        }
    }
}

private extension View {
    /// Where "Selamat datang kembali" leads: Kabar or Tugas. Signing in and staying are the same on every device.
    func onWelcome(_ model: TaskListModel, go: @escaping (WelcomeAct) -> Void) -> some View {
        onChange(of: model.welcome.lead) { _, act in
            guard let act else { return }
            model.welcome.lead = nil
            switch act {
            case .news, .tasks: go(act)
            case .signIn: model.entry.signIn(.sikola)
            default: break
            }
        }
    }

    /// A tap on a notification, turned into a place. Signing in is the same on every device.
    func onNotice(_ model: TaskListModel, go: @escaping (NoticeLead) -> Void) -> some View {
        onChange(of: model.led, initial: true) { _, tap in
            guard let tap else { return }
            model.led = nil
            if tap.to == .signIn, let account = Account.entries.first(where: { $0.name == tap.id }) { return model.entry.signIn(account) }
            go(NoticeLead(tap, model))
        }
    }

    /// Every page draws its own back button; a task also takes the tab bar's place.
    func ownBar(hidesTabs: Bool) -> some View {
        navigationBarBackButtonHidden()
            .toolbarBackground(.hidden, for: .navigationBar)
            .toolbar(hidesTabs ? .hidden : .automatic, for: .tabBar)
    }
}

/// A place in Sulo that a notification may be about.
private enum NoticeLead {
    case today, tasks, task(String), news, course(String, CourseTab), calendar, study, you(YouPage?)

    @MainActor
    init(_ tap: NoticeTap, _ model: TaskListModel) {
        self = switch tap.to {
        case .task: Self.task(tap.id, model)
        case .tasks: .tasks
        case .news: Self.about(tap.id, model)
        case .allNews: .news
        case .course: Self.course(tap.id, model)
        case .calendar: Self.day(tap.id, model)
        case .signIn, .accounts: .you(nil)
        case .neosia: .you(.neosia)
        default: .today
        }
    }

    /// Gone from SIKOLA since: then the list.
    @MainActor
    private static func task(_ id: String, _ model: TaskListModel) -> NoticeLead { model.detail(id) == nil ? .tasks : .task(id) }

    @MainActor
    private static func course(_ id: String, _ model: TaskListModel, _ part: CourseTab = .materials) -> NoticeLead {
        model.study.opened(id)
        return .course(id, part)
    }

    @MainActor
    private static func day(_ key: String, _ model: TaskListModel) -> NoticeLead {
        model.calendar.lookAt(key)
        return .calendar
    }

    /// To what the news is about; what is read inside Kabar is found there.
    @MainActor
    private static func about(_ id: String, _ model: TaskListModel) -> NoticeLead {
        guard let row = model.news.store.find(id: id) else { return .news }
        let place: NoticeLead = switch row.opens {
        case .task: task(row.target, model)
        case .course: course(row.target, model, row.tab)
        case .calendar: day(row.target, model)
        case .study: .study
        default: .news
        }
        if case .news = place { return place }
        model.news.open(id)
        return place
    }
}

private struct TodayTab: View {
    let model: TaskListModel
    @Binding var path: [StudyPlace]
    let toTab: (Int) -> Void
    let onMissing: (String) -> Void
    @State private var reading: String?

    var body: some View {
        NavigationStack(path: $path) {
            TodaySpace(model: model, toTask: { path.append(.task($0)) }, toCourse: {
                model.study.opened($0)
                path.append(.course($0))
            }, toTab: toTab, toNews: { row in
                if let row { openNews(row, model: model, path: $path, reading: $reading, toTab, onMissing) } else { path.append(.news) }
            }, toStudy: { path.append(.study) }, onMissing: onMissing) { TodayScreen(calls: $0) }
                .modifier(NewsReading(model: model.news, reading: $reading, onMissing: onMissing))
                .toolbar(.hidden, for: .navigationBar)
                .navigationDestination(for: StudyPlace.self) { StudyPage(model: model, place: $0, path: $path, toTab: toTab, onMissing: onMissing) }
        }
        .environment(\.openYou, YouDoor { path.append(.you) })
    }
}

/// What a tap on a row of news does on an iPhone, in Kabar and in Hari ini.
@MainActor
private func openNews(_ row: NewsRow, model: TaskListModel, path: Binding<[StudyPlace]>, reading: Binding<String?>, _ toTab: (Int) -> Void, _ onMissing: (String) -> Void) {
    model.news.open(row.id)
    switch row.opens {
    case .task: path.wrappedValue.append(.task(row.target))
    case .course:
        model.study.opened(row.target)
        path.wrappedValue.append(.part(row.target, row.tab))
    case .article: reading.wrappedValue = row.id
    case .link: openOnSikola(row.target, onMissing)
    case .calendar:
        model.calendar.lookAt(row.target)
        toTab(calendarPlace)
    case .study: path.wrappedValue.append(.study)
    default: break
    }
}

private struct TasksTab: View {
    let model: TaskListModel
    @Binding var path: [StudyPlace]
    let toTab: (Int) -> Void
    let onMissing: (String) -> Void

    var body: some View {
        NavigationStack(path: $path) {
            TaskListScreen(model: model, onOpen: { path.append(.task($0)) }, onMissing: onMissing)
                .toolbar(.hidden, for: .navigationBar)
                .navigationDestination(for: StudyPlace.self) { StudyPage(model: model, place: $0, path: $path, toTab: toTab, onMissing: onMissing) }
        }
        .environment(\.openYou, YouDoor { path.append(.you) })
    }
}

private struct CoursesTab: View {
    let model: TaskListModel
    @Binding var path: [StudyPlace]
    let toTab: (Int) -> Void
    let onMissing: (String) -> Void

    var body: some View {
        NavigationStack(path: $path) {
            CourseListScreen(model: model.study, onOpen: {
                model.study.opened($0)
                path.append(.course($0))
            }, onOthers: { path.append(.others) }, onStudy: { path.append(.study) }, onMissing: onMissing)
                .toolbar(.hidden, for: .navigationBar)
                .navigationDestination(for: StudyPlace.self) { StudyPage(model: model, place: $0, path: $path, toTab: toTab, onMissing: onMissing) }
        }
        .environment(\.openYou, YouDoor { path.append(.you) })
    }
}

private struct CalendarTab: View {
    let model: TaskListModel
    @Binding var path: [StudyPlace]
    let toTab: (Int) -> Void
    let onMissing: (String) -> Void
    @State private var asked: CalendarQuestion?

    var body: some View {
        NavigationStack(path: $path) {
            CalendarScreen(calls: CalendarCalls(model: model.calendar, toTask: { path.append(.task($0)) }, toCourse: {
                model.study.opened($0)
                path.append(.course($0))
            }, ask: { asked = $0 }), onMissing: onMissing)
                .modifier(CalendarSheets(model: model.calendar, tasks: model, asked: $asked))
                .toolbar(.hidden, for: .navigationBar)
                .navigationDestination(for: StudyPlace.self) { StudyPage(model: model, place: $0, path: $path, toTab: toTab, onMissing: onMissing) }
        }
        .environment(\.openYou, YouDoor { path.append(.you) })
    }
}

/// A course, a task or the courses left out, pushed over the tab that opened it.
private struct StudyPage: View {
    let model: TaskListModel
    let place: StudyPlace
    @Binding var path: [StudyPlace]
    let toTab: (Int) -> Void
    let onMissing: (String) -> Void
    @State private var reading: String?

    var body: some View {
        switch place {
        case .part(let id, let tab):
            CourseScreen(model: model, id: id, first: tab, onTask: { path.append(.task($0)) }, onMissing: onMissing).ownBar(hidesTabs: false)
        case .news:
            NewsScreen(model: model.news) { openNews($0, model: model, path: $path, reading: $reading, toTab, onMissing) }
                .modifier(NewsReading(model: model.news, reading: $reading, onMissing: onMissing))
                .ownBar(hidesTabs: true)
        case .course(let id):
            CourseScreen(model: model, id: id, onTask: { path.append(.task($0)) }, onMissing: onMissing).ownBar(hidesTabs: false)
        case .task(let id):
            TaskDetailScreen(model: model, id: id, onMissing: onMissing).ownBar(hidesTabs: true)
        case .others:
            OthersScreen(model: model.study).ownBar(hidesTabs: true)
        case .study:
            StudyScreen(model: model.grades, onSimulate: { path.append(.simulation) }, onMissing: onMissing).ownBar(hidesTabs: true)
        case .you:
            YouScreen(model: model, onOpen: { path.append(.setting($0)) }, onMissing: onMissing).ownBar(hidesTabs: true)
        case .setting(let page):
            YouPageScreen(model: model, page: page, onOpen: { path.append(.setting($0)) }, onMissing: onMissing).ownBar(hidesTabs: true)
        case .simulation:
            SimulationScreen(model: model.grades).ownBar(hidesTabs: true)
        }
    }
}

/// iPad: the four places on top, then two sheets floating over one sky.
private struct SideBySideView: View {
    let model: TaskListModel
    @Binding var tab: Int
    let onMissing: (String) -> Void
    @State private var chosen: String?
    @State private var study = startsInStudy.first
    @State private var asked: CalendarQuestion?
    /// Kabar takes the place of the open tab until one is chosen again.
    @State private var news = startsInNews
    @State private var newsRow: NewsRow?
    /// So does Kamu, with one of its pages open.
    @State private var you = startsInYou
    @State private var setting = startsInPage ?? .reminders

    var body: some View {
        GeometryReader { space in
            // 394 on a landscape iPad; narrower only when the page beside it would get too thin.
            let listWidth = min(394, space.size.width * 0.38)
            VStack(spacing: 16) {
                TopTabs(tab: Binding(get: { news || you ? -1 : tab }, set: choose), unread: model.today.state.unread, onNews: { openNews(nil) }, onMissing: onMissing)
                if you {
                    YouBeside(model: model, listWidth: listWidth, page: $setting, onMissing: onMissing)
                } else if news { newsBeside(listWidth) } else { switch tab {
                case coursesPlace:
                    if study == .study { StudyBeside(model: model.grades, onBack: { study = nil }, onMissing: onMissing) } else { courses(listWidth) }
                // Here the month is the wide one: 648 beside 482 on a landscape iPad.
                case calendarPlace: calendar(min(648, space.size.width * 0.543))
                case tasksPlace: tasks(listWidth)
                default: today
                } }
            }
            .padding(.horizontal, 24)
            .padding(.top, 8)
            .padding(.bottom, 12)
        }
        .background { Sky(shape: .wide).ignoresSafeArea() }
        .environment(\.openYou, YouDoor {
            you = true
            setting = .reminders
        })
        .onChange(of: model.you.left) { (you, news, newsRow, chosen, study, setting) = (false, false, nil, nil, nil, .reminders) }
        .modifier(ReceiptCover(submit: model.submit) {
            show(tasksPlace)
            chosen = $0
        })
        .onWelcome(model) { if $0 == .news { openNews(nil) } else { show(tasksPlace) } }
        .onNotice(model, go: lead)
    }

    private func lead(_ place: NoticeLead) {
        switch place {
        case .today: show(todayPlace)
        case .tasks: show(tasksPlace)
        case .task(let id):
            chosen = id
            show(tasksPlace)
        case .news: openNews(nil)
        case .course(let id, _):
            study = .course(id)
            show(coursesPlace)
        case .calendar: show(calendarPlace)
        case .study: showStudy()
        case .you(let page):
            you = true
            setting = page ?? .reminders
        }
    }

    private var today: some View {
        TodaySpace(model: model, toTask: {
            chosen = $0
            tab = tasksPlace
        }, toCourse: {
            model.study.opened($0)
            study = .course($0)
            tab = coursesPlace
        }, toTab: { tab = $0 }, toNews: openNews, toStudy: showStudy, onMissing: onMissing) { TodayBeside(calls: $0) }
            // As far from the edge as the words of Figma.
            .padding(.leading, 20)
    }

    private func show(_ place: Int) {
        news = false
        you = false
        tab = place
    }

    /// From the tabs on top: always that place's own page, not the grades last open in Kuliah.
    private func choose(_ place: Int) {
        if study == .study { study = nil }
        show(place)
    }

    private func showStudy() {
        study = .study
        show(coursesPlace)
    }

    private func openNews(_ row: NewsRow?) {
        guard let row, !row.opens.beside else {
            newsRow = row
            if let row { model.news.open(row.id) }
            you = false
            news = true
            return
        }
        leave(for: row)
    }

    /// News whose page is not one beside the list.
    private func leave(for row: NewsRow) {
        model.news.open(row.id)
        switch row.opens {
        case .link: openOnSikola(row.target, onMissing)
        case .calendar:
            model.calendar.lookAt(row.target)
            show(calendarPlace)
        case .study: showStudy()
        default: break
        }
    }

    private func newsBeside(_ listWidth: CGFloat) -> some View {
        let state = model.news.state
        let rows = state.sections.flatMap(\.rows)
        // A filter that hides the open one leaves it standing beside the list.
        let open = rows.first { $0.id == newsRow?.id } ?? newsRow ?? rows.first { $0.opens.beside }
        return TwoSheets(listWidth: listWidth, alone: state.shows == .noneYet) {
            NewsTitle(state: state).frame(maxWidth: .infinity, alignment: .leading).padding(.leading, 16).padding(.trailing, 12)
        } list: {
            NewsPanel(model: model.news, chosen: open?.id) { row in
                if row.opens.beside { openNews(row) } else { leave(for: row) }
            }
        } page: {
            Arriving(loading: state.shows == .loading) { DetailBones() } content: { newsPage(open) }
        }
        // The first one was only shown, not chosen; it is kept too once a filter hides it.
        .onChange(of: open?.id, initial: true) { if newsRow == nil { newsRow = open } }
    }

    @ViewBuilder private func newsPage(_ row: NewsRow?) -> some View {
        switch row?.opens {
        case .task: TaskDetailPanel(model: model, id: row!.target, onRemoved: { newsRow = nil }, onMissing: onMissing).id(row!.id)
        case .course:
            CoursePanel(model: model, id: row!.target, first: row!.tab, onTask: {
                chosen = $0
                show(tasksPlace)
            }, onMissing: onMissing).id(row!.id)
        case .article:
            if let article = model.news.article(row!.id) { NewsArticlePanel(article: article, onMissing: onMissing) } else { Palette.page }
        default: Palette.page
        }
    }

    private func tasks(_ listWidth: CGFloat) -> some View {
        let open = chosen ?? model.state.sections.first?.rows.first?.id
        // With no list there is nothing to open beside it: one wide sheet.
        let alone = model.state.shows == .noneYet || model.state.shows == .allClear
        return TwoSheets(listWidth: listWidth, alone: alone) {
            if model.state.searching {
                SearchBar(model: model).frame(minHeight: 65)
            } else {
                ListTitle(state: model.state, avatar: false, onSearch: model.openSearch, onMissing: onMissing).padding(.leading, 16).padding(.trailing, 12)
            }
        } list: {
            TaskListPanel(model: model, chosen: open, alone: alone, onOpen: { chosen = $0 })
        } page: {
            Arriving(loading: model.state.shows == .loading) { DetailBones() } content: {
                if let open {
                    TaskDetailPanel(model: model, id: open, onRemoved: { chosen = nil }, onMissing: onMissing).id(open)
                } else {
                    Palette.page
                }
            }
        }
    }

    private func calendar(_ monthWidth: CGFloat) -> some View {
        // What a row opens has its own place on an iPad: its tab, open beside the list there.
        let calls = CalendarCalls(model: model.calendar, toTask: {
            chosen = $0
            tab = tasksPlace
        }, toCourse: {
            model.study.opened($0)
            study = .course($0)
            tab = coursesPlace
        }, ask: { asked = $0 })
        return TwoSheets(listWidth: monthWidth, alone: false) {
            CalendarTitle(state: model.calendar.state, avatar: false, onAcademic: { asked = .academic }, onMissing: onMissing).padding(.horizontal, 12)
        } list: {
            CalendarPanel(calls: calls)
        } page: {
            DayPanel(calls: calls)
        }
        .modifier(CalendarSheets(model: model.calendar, tasks: model, asked: $asked))
    }

    private func courses(_ listWidth: CGFloat) -> some View {
        let state = model.study.state
        let open = openCourse
        return TwoSheets(listWidth: listWidth, alone: state.shows == .noneYet && study == nil) {
            CourseListTitle(state: state, avatar: false, onMissing: onMissing).padding(.leading, 16).padding(.trailing, 12)
        } list: {
            CourseListPanel(model: model.study, chosen: open, othersChosen: study == .others, onOpen: {
                model.study.opened($0)
                study = .course($0)
            }, onOthers: { study = .others }, onStudy: showStudy, onMissing: onMissing)
        } page: {
            if study == .others {
                OthersPanel(model: model.study)
            } else if state.shows == .loading {
                CourseBodySkeleton().padding(.horizontal, 32).frame(maxHeight: .infinity, alignment: .top).background(Palette.page).clipped()
            } else if let open {
                // A task has its own place on an iPad: the Tugas tab, open beside its list.
                CoursePanel(model: model, id: open, onTask: {
                    chosen = $0
                    tab = tasksPlace
                }, onMissing: onMissing).id(open)
            } else {
                Palette.page
            }
        }
    }

    private var openCourse: String? {
        switch study {
        case .course(let id): id
        case .others: nil
        default: model.study.state.rows.first?.id
        }
    }
}

/// A title on the sky with the list's sheet under it, and the open page's sheet at the right.
struct TwoSheets<Title: View, List: View, Page: View>: View {
    let listWidth: CGFloat
    let alone: Bool
    @ViewBuilder let title: Title
    @ViewBuilder let list: List
    @ViewBuilder let page: Page

    var body: some View {
        HStack(alignment: .top, spacing: 16) {
            VStack(spacing: 11) {
                title.onSky()
                list.clipShape(.rect(cornerRadius: 32, style: .continuous))
            }
            .frame(width: alone ? nil : listWidth)
            if !alone { page.clipShape(.rect(cornerRadius: 32, style: .continuous)) }
        }
    }
}

private struct TopTabs: View {
    @Binding var tab: Int
    let unread: Bool
    let onNews: () -> Void
    let onMissing: (String) -> Void

    var body: some View {
        ZStack {
            HStack(spacing: 2) {
                ForEach(places.indices, id: \.self) { i in
                    let chosen = i == tab
                    Button { tab = i } label: {
                        Text(places[i]).font(Face.tab).foregroundStyle(chosen ? Palette.onChosen : Palette.text)
                            .padding(.horizontal, 18)
                            .frame(minHeight: 36)
                            .background { if chosen { Capsule().fill(Palette.chosen) } }
                            .contentShape(.rect)
                    }
                    .buttonStyle(.plain)
                    .accessibilityAddTraits(chosen ? .isSelected : [])
                }
            }
            .padding(5)
            .background(Palette.tabs, in: .capsule)
            .overlay { Capsule().strokeBorder(Palette.tabsLine, lineWidth: 1) }
            .shade(Capsule(), Palette.railShade, 0.14, y: 8, blur: 24, spread: 0)
            HStack(spacing: 8) {
                Spacer()
                Bell(unread: unread, action: onNews)
                YouAvatar()
            }
            .onSky()
        }
    }
}
