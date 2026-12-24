import Foundation
import Observation
import Shared

/// The same bridge as `TaskListModel`, for the calendar.
@MainActor
@Observable
final class CalendarModel {
    private(set) var state: CalendarState
    @ObservationIgnored private let store: CalendarStore
    @ObservationIgnored private var subscription: Subscription?

    init(tasks: TaskListStore, courses: CourseStore, clock: SuloClock) {
        let store = CalendarStore.companion.sample(tasks: tasks, courses: courses, clock: clock)
        self.store = store
        self.state = store.current()
        // The store lives on the main thread and calls back there.
        subscription = store.observe { [weak self] next in
            MainActor.assumeIsolated { self?.state = next }
        }
    }

    func select(_ view: CalendarView) { store.select(view: view) }
    func select(_ filter: CalendarFilter) { store.select(filter: filter) }
    func previous() { store.previous() }
    func next() { store.next() }
    func goToday() { store.goToday() }
    func choose(_ key: String) { store.choose(key: key) }
    func turn(to month: Int) { store.turnTo(index: Int32(month)) }

    /// Reads `state` on purpose: a month beside the open one changes with the tasks too.
    func weeks(of month: Int) -> [[DayCell]] { month == Int(state.month) ? state.weeks : store.month(index: Int32(month)) }

    func linkQuestion(_ classId: String) -> LinkQuestion? { store.linkQuestion(classId: classId) }
    func link(_ classId: String, to course: String?) { store.link(classId: classId, courseId: course) }

    /// Looks again as the minutes pass: a class begins, a day ends.
    func watch() async {
        while !Task.isCancelled {
            store.look()
            let second = Date().timeIntervalSince1970.truncatingRemainder(dividingBy: 60)
            try? await Task.sleep(for: .seconds(60 - second))
        }
    }

    /// Returns when the refresh is over, because the system's spinner stays for as long as this runs.
    func refresh() async {
        // Nothing to pull while the first read is still running.
        guard !state.loading else { return }
        store.refresh()
        while state.refreshing, !Task.isCancelled {
            try? await Task.sleep(for: .milliseconds(60))
        }
    }
}
