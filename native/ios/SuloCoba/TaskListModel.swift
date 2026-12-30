import Foundation
import Observation
import Shared
import UIKit

private final class PhoneClock: SuloClock {
    func now() -> Int64 { Int64(Date().timeIntervalSince1970) }
}

/// The one place that talks to Kotlin for this screen: Kotlin decides, SwiftUI draws `state`.
@MainActor
@Observable
final class TaskListModel {
    private(set) var state: TaskListState
    let submit: SubmitModel
    let share: ShareModel
    let study: CourseModel
    let calendar: CalendarModel
    let news: NewsModel
    let notices: NoticeModel
    let today: TodayModel
    let grades: StudyModel
    let scan: ScanModel
    let sky: SkyModel
    let you: YouModel
    let entry: EntryModel
    let auto: AutoModel
    let lock: LockModel
    let welcome: WelcomeModel
    let classLive = ClassLiveModel()
    let widgets = WidgetDesk()
    @ObservationIgnored private let store: TaskListStore
    @ObservationIgnored private var subscription: Subscription?

    init() {
        // Started with "-keadaan kosong" the trial opens an empty list, and so on: see SampleStart.
        let start = sulo != nil ? SampleStart.nothing : SampleStart.companion.of(word: UserDefaults.standard.string(forKey: "keadaan"))
        // "-jam 2026-11-16T13:48" starts at that moment.
        let clock: any SuloClock = sulo?.live.clock ?? SampleClock.shared.of(start: UserDefaults.standard.string(forKey: "jam"), real: PhoneClock())
        let store = sulo?.live.tasks ?? TaskListStore.companion.sample(clock: clock, start: start)
        self.store = store
        self.state = store.current()
        self.submit = SubmitModel(tasks: store, clock: clock)
        self.share = ShareModel(tasks: store, submit: submit.store, clock: clock)
        self.study = CourseModel(tasks: store, clock: clock, start: start)
        self.calendar = CalendarModel(tasks: store, courses: study.store, clock: clock, start: start)
        self.news = NewsModel(tasks: store, courses: study.store, clock: clock, start: start)
        self.notices = NoticeModel(tasks: store, news: news.store, clock: clock)
        // One cover: shown on one page, the grades are shown on the other too.
        let cover = sulo?.live.cover ?? GradeCover()
        self.today = TodayModel(tasks: store, courses: study.store, calendar: calendar.store, news: news.store, clock: clock, start: start, cover: cover, notices: notices.store)
        self.grades = StudyModel(clock: clock, start: start, cover: cover)
        self.scan = ScanModel(courses: study.store, calendar: calendar.store, clock: clock)
        self.sky = SkyModel(clock: clock)
        let stores = SuloStores(
            tasks: store, courses: study.store, calendar: calendar.store, news: news.store, today: today.store, study: grades.store, cover: cover,
            submit: submit.store, share: share.store, notices: notices.store
        )
        self.you = YouModel(stores: stores, clock: clock, start: start)
        self.entry = EntryModel(stores: stores, you: you, clock: clock, start: start)
        self.auto = AutoModel(you: you)
        entry.auto = auto
        self.lock = LockModel(you: you)
        // "-kembali kabar" opens after 17 days away: see SampleWelcome.
        let entered = entry.store
        self.welcome = WelcomeModel(store: sulo.map { $0.live.welcome(entry: entered, lastOpened: $0.lastOpened()) } ?? WelcomeStore.companion.sample(
            tasks: store, news: news.store, notices: notices.store, entry: entry.store, clock: clock, start: SampleWelcome.companion.of(word: UserDefaults.standard.string(forKey: "kembali"))
        ))
        entry.leave = you.signOut
        submit.entry = entry
        // Also a file whose transfer is still going on: shared files outlive the sheet that handed them over.
        you.eraseFiles = { [share, auto, classLive, widgets] in
            classLive.forget()
            widgets.show(WidgetPack(kind: .empty), atOnce: true)
            auto.store.forget()
            share.close()
            PickedFiles.empty()
        }
        // The store lives on the main thread and calls back there.
        subscription = store.observe { [weak self] next in
            MainActor.assumeIsolated { self?.state = next }
        }
    }

    @ObservationIgnored private var watching: Task<Void, Never>?

    /// Whenever Sulo comes to the screen: first what the phone holds, then what is new.
    func cameToScreen() {
        guard let sulo else { return }
        sky.bring(sulo.skies())
        NoticeDesk.one.isOpen = true
        phoneAllows()
        watching?.cancel()
        watching = Task { [entry, widgets] in
            try? await sulo.start()
            if entry.state.open { try? await sulo.opened() } else { widgets.show(WidgetPack(kind: .empty)) }
            guard !Task.isCancelled else { return }
            try? await sulo.whileOpen { KotlinBoolean(bool: MainActor.assumeIsolated { entry.state.open }) }
        }
    }

    func leftScreen() {
        watching?.cancel()
        watching = nil
        NoticeDesk.one.isOpen = false
        widgets.leave()
        sulo?.left()
    }

    // Notifications

    /// Where a tap on one leads, once the pages know what it is about. Whoever leads there empties it.
    var led: NoticeTap?
    /// "Kumpulkan" on a notification: the task whose page opens the file picker at once.
    var handsIn: String?
    @ObservationIgnored private var following: Task<Void, Never>?

    func follow(_ tap: NoticeTap, handsIn: Bool) {
        welcome.leave()
        if scan.state.camera != nil { scan.close() }
        following?.cancel()
        following = Task {
            while !entry.state.open || store.isLoading() {
                try? await Task.sleep(for: .milliseconds(60))
                if Task.isCancelled { return }
            }
            self.handsIn = handsIn && tap.to == .task ? tap.id : nil
            led = tap
        }
    }

    /// What the phone forbids, for the calm lines about it. The trial shows its own.
    private func phoneAllows() {
        Task { you.store.phoneAllows(notices: await NoticeDesk.one.isAllowed(), checks: Watching.one.isAllowed) }
    }

    /// iOS asks once; later only its own settings can say yes.
    func allowNotices() async {
        if await !askForNotices() { openLink(UIApplication.openNotificationSettingsURLString) }
    }

    /// False when iOS will not ask any more, because it did before.
    @discardableResult
    func askForNotices() async -> Bool {
        guard let sulo, await NoticeDesk.one.ask() else { return false }
        phoneAllows()
        // What is due may come now.
        try? await sulo.remind()
        return true
    }

    /// Back in view, or a minute later: every page tells how long ago SIKOLA was read.
    func look() {
        sky.look()
        store.look()
        notices.look()
        today.look()
        grades.look()
        you.look()
    }

    /// Files from another app, through the share extension. A camera that is still open makes way.
    func receive(_ urls: Set<UIOpenURLContext>) {
        guard let url = urls.first?.url else { return }
        if ScanShortcut.isMeant(url) { return scanAtOnce() }
        if let (place, id) = WidgetLink.read(url) { return follow(NoticeTap(to: place.notice, id: id), handsIn: false) }
        guard share.receive(url) else { return }
        // The file is what they came for.
        welcome.leave()
        if scan.state.camera != nil { scan.close() }
    }

    /// "Pindai presensi" from a widget: as the button in Kuliah, once the pages are there and Sulo is unlocked.
    func scanAtOnce() {
        welcome.leave()
        following?.cancel()
        following = Task {
            while !entry.state.open || store.isLoading() || lock.state.shows != .open {
                try? await Task.sleep(for: .milliseconds(60))
                if Task.isCancelled { return }
            }
            scan.scan("")
        }
    }

    /// What the Lock Screen may show. With Sulo's own lock on: nothing.
    var classNow: ClassNow? { entry.state.open && !you.state.settings.lock ? today.store.classNow() : nil }

    /// Null while nothing is read yet.
    var widgetPack: WidgetPack? {
        guard entry.state.open else { return nil }
        return you.state.settings.lock ? WidgetPack(kind: .locked) : today.store.widgets().map(WidgetPack.init)
    }

    func select(_ filter: TaskFilter) { store.select(filter: filter) }
    func toggle(_ id: String) { store.toggleDone(id: id) }
    func undo() { store.undo() }
    func openSearch() { store.openSearch() }
    func closeSearch() { store.closeSearch() }
    func search(_ query: String) { store.search(query: query) }

    /// Reads `state` on purpose: a view that shows a detail redraws when the list changes.
    func detail(_ id: String) -> TaskDetail? {
        _ = state
        return store.detail(id: id)
    }

    func toggleStep(_ id: String, _ step: String) { store.toggleStep(id: id, stepId: step) }
    func removeStep(_ id: String, _ step: String) { store.removeStep(id: id, stepId: step) }
    func addStep(_ id: String, _ text: String) { store.addStep(id: id, text: text) }
    func setNote(_ id: String, _ note: String) { store.setNote(id: id, note: note) }
    func snooze(_ id: String, until: Int64?) { store.snooze(id: id, until: until.map { KotlinLong(value: $0) }) }
    func snoozeOptions(_ id: String) -> [SnoozeOption] { store.snoozeOptions(id: id) }
    func snoozeQuestion(_ id: String) -> String { store.snoozeQuestion(id: id) }
    func setPersonalDue(_ id: String, _ at: Int64?) { store.setPersonalDue(id: id, at: at.map { KotlinLong(value: $0) }) }
    func calendarEvent(_ id: String) -> CalendarEvent? { store.calendarEvent(id: id) }
    func addQuestion(_ id: String) -> AddQuestion? { store.addQuestion(id: id) }
    func courses() -> [String] { store.courses() }
    func draft(_ id: String?) -> OwnTaskDraft { store.draft(id: id) }
    func saveOwn(_ id: String?, _ draft: OwnTaskDraft) { store.saveOwn(id: id, draft: draft) }
    func removeOwn(_ id: String) { store.removeOwn(id: id) }

    /// Returns when the refresh is over, because the system's spinner stays for as long as this runs.
    func refresh() async {
        store.refresh()
        while state.refreshing, !Task.isCancelled {
            try? await Task.sleep(for: .milliseconds(60))
        }
    }
}

private extension WidgetLink.Place {
    var notice: NoticePlace {
        switch self {
        case .task: .task
        case .tasks: .tasks
        case .course: .course
        case .calendar: .calendar
        case .today: .today
        case .neosia: .neosia
        }
    }
}
