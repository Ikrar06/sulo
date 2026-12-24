import Shared
import SwiftUI

private let places = ["Hari ini", "Tugas", "Kalender", "Kuliah"]
/// Drawn in outline; the open tab has the filled one, "today-filled" and so on.
private let icons = ["today", "tasks", "calendar", "courses"]
private let tasksPlace = 1
private let calendarPlace = 2
private let coursesPlace = 3

/// Started with "-tempat kuliah" or "-tempat kalender" the trial opens in that tab.
private func firstPlace() -> Int {
    switch UserDefaults.standard.string(forKey: "tempat") {
    case "kuliah": coursesPlace
    case "kalender": calendarPlace
    default: tasksPlace
    }
}

/// A page of the Kuliah tab, or one opened from the calendar.
private enum StudyPlace: Hashable {
    case course(String), task(String), others
}

struct RootView: View {
    let model: TaskListModel
    @Environment(\.horizontalSizeClass) private var width
    @State private var tab = firstPlace()
    @State private var missing: String?
    @State private var taskPath: [String] = []
    @State private var studyPath: [StudyPlace] = []
    @State private var calendarPath: [StudyPlace] = []

    var body: some View {
        Group {
            if width == .regular {
                SideBySideView(model: model, tab: $tab) { missing = $0 }
            } else {
                tabs
            }
        }
        .alert("\(missing ?? "") belum ada di percobaan ini.", isPresented: Binding(get: { missing != nil }, set: { if !$0 { missing = nil } })) {
            Button("Oke") {}
        }
    }

    private var tabs: some View {
        TabView(selection: $tab) {
            ForEach(places.indices, id: \.self) { i in
                Group {
                    switch i {
                    case tasksPlace: TasksTab(model: model, path: $taskPath) { missing = $0 }
                    case calendarPlace: CalendarTab(model: model, path: $calendarPath) { missing = $0 }
                    case coursesPlace: CoursesTab(model: model, path: $studyPath) { missing = $0 }
                    default: empty(places[i])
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
            studyPath = []
            calendarPath = []
            taskPath = next.map { [$0] } ?? []
        })
    }

    private func empty(_ name: String) -> some View {
        Text("\(name) belum ada di percobaan ini.")
            .font(Face.body)
            .foregroundStyle(Palette.muted)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(Palette.page)
    }
}

private extension View {
    /// Every page draws its own back button; a task also takes the tab bar's place.
    func ownBar(hidesTabs: Bool) -> some View {
        navigationBarBackButtonHidden()
            .toolbarBackground(.hidden, for: .navigationBar)
            .toolbar(hidesTabs ? .hidden : .automatic, for: .tabBar)
    }
}

private struct TasksTab: View {
    let model: TaskListModel
    @Binding var path: [String]
    let onMissing: (String) -> Void

    var body: some View {
        NavigationStack(path: $path) {
            TaskListScreen(model: model, onOpen: { path.append($0) }, onMissing: onMissing)
                .toolbar(.hidden, for: .navigationBar)
                .navigationDestination(for: String.self) { id in
                    TaskDetailScreen(model: model, id: id, onMissing: onMissing).ownBar(hidesTabs: true)
                }
        }
    }
}

private struct CoursesTab: View {
    let model: TaskListModel
    @Binding var path: [StudyPlace]
    let onMissing: (String) -> Void

    var body: some View {
        NavigationStack(path: $path) {
            CourseListScreen(model: model.study, onOpen: {
                model.study.opened($0)
                path.append(.course($0))
            }, onOthers: { path.append(.others) }, onMissing: onMissing)
                .toolbar(.hidden, for: .navigationBar)
                .navigationDestination(for: StudyPlace.self) { StudyPage(model: model, place: $0, path: $path, onMissing: onMissing) }
        }
    }
}

private struct CalendarTab: View {
    let model: TaskListModel
    @Binding var path: [StudyPlace]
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
                .navigationDestination(for: StudyPlace.self) { StudyPage(model: model, place: $0, path: $path, onMissing: onMissing) }
        }
    }
}

/// A course, a task or the courses left out, pushed over the tab that opened it.
private struct StudyPage: View {
    let model: TaskListModel
    let place: StudyPlace
    @Binding var path: [StudyPlace]
    let onMissing: (String) -> Void

    var body: some View {
        switch place {
        case .course(let id):
            CourseScreen(model: model, id: id, onTask: { path.append(.task($0)) }, onMissing: onMissing).ownBar(hidesTabs: false)
        case .task(let id):
            TaskDetailScreen(model: model, id: id, onMissing: onMissing).ownBar(hidesTabs: true)
        case .others:
            OthersScreen(model: model.study).ownBar(hidesTabs: true)
        }
    }
}

/// iPad: the four places on top, then two sheets floating over one sky.
private struct SideBySideView: View {
    let model: TaskListModel
    @Binding var tab: Int
    let onMissing: (String) -> Void
    @State private var chosen: String?
    @State private var study: StudyPlace?
    @State private var asked: CalendarQuestion?

    var body: some View {
        GeometryReader { space in
            // 394 on a landscape iPad; narrower only when the page beside it would get too thin.
            let listWidth = min(394, space.size.width * 0.38)
            VStack(spacing: 16) {
                TopTabs(tab: $tab, onMissing: onMissing)
                switch tab {
                case coursesPlace: courses(listWidth)
                // Here the month is the wide one: 648 beside 482 on a landscape iPad.
                case calendarPlace: calendar(min(648, space.size.width * 0.543))
                default: tasks(listWidth)
                }
            }
            .padding(.horizontal, 24)
            .padding(.top, 8)
            .padding(.bottom, 12)
        }
        .background { Color.clear.overlay { Image("SkyWide").resizable().scaledToFill() }.clipped().ignoresSafeArea() }
        .modifier(ReceiptCover(submit: model.submit) {
            tab = tasksPlace
            chosen = $0
        })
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
            }, onOthers: { study = .others }, onMissing: onMissing)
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
private struct TwoSheets<Title: View, List: View, Page: View>: View {
    let listWidth: CGFloat
    let alone: Bool
    @ViewBuilder let title: Title
    @ViewBuilder let list: List
    @ViewBuilder let page: Page

    var body: some View {
        HStack(alignment: .top, spacing: 16) {
            VStack(spacing: 11) {
                title
                list.clipShape(.rect(cornerRadius: 32, style: .continuous))
            }
            .frame(width: alone ? nil : listWidth)
            if !alone { page.clipShape(.rect(cornerRadius: 32, style: .continuous)) }
        }
    }
}

private struct TopTabs: View {
    @Binding var tab: Int
    let onMissing: (String) -> Void

    var body: some View {
        ZStack {
            HStack(spacing: 2) {
                ForEach(places.indices, id: \.self) { i in
                    let chosen = i == tab
                    Button { if i == 0 { onMissing(places[i]) } else { tab = i } } label: {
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
                GlassButton(icon: "bell", label: "Kabar, ada yang baru") { onMissing("Kabar") }
                    .overlay(alignment: .topTrailing) {
                        Circle().fill(Palette.dot).frame(width: 10, height: 10)
                            .background { Circle().inset(by: -2).fill(.white) }
                            .offset(x: -11, y: 10)
                            .allowsHitTesting(false)
                    }
                Avatar(initial: "I") { onMissing("Halaman Kamu") }
            }
        }
    }
}
