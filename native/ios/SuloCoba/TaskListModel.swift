import Foundation
import Observation
import Shared

private final class PhoneClock: SuloClock {
    func now() -> Int64 { Int64(Date().timeIntervalSince1970) }
}

/// The one place that talks to Kotlin for this screen: Kotlin decides, SwiftUI draws `state`.
@MainActor
@Observable
final class TaskListModel {
    private(set) var state: TaskListState
    let submit: SubmitModel
    let study: CourseModel
    let calendar: CalendarModel
    @ObservationIgnored private let store: TaskListStore
    @ObservationIgnored private var subscription: Subscription?

    init() {
        // Started with "-keadaan kosong" the trial opens an empty list, and so on: see SampleStart.
        let start = SampleStart.companion.of(word: UserDefaults.standard.string(forKey: "keadaan"))
        let clock = PhoneClock()
        let store = TaskListStore.companion.sample(clock: clock, start: start)
        self.store = store
        self.state = store.current()
        self.submit = SubmitModel(tasks: store, clock: clock)
        self.study = CourseModel(tasks: store, clock: clock, start: start)
        self.calendar = CalendarModel(tasks: store, courses: study.store, clock: clock)
        // The store lives on the main thread and calls back there.
        subscription = store.observe { [weak self] next in
            MainActor.assumeIsolated { self?.state = next }
        }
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
