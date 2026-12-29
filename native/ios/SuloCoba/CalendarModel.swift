import Observation
import Shared

/// The same bridge as `TaskListModel`, for the calendar.
@MainActor
@Observable
final class CalendarModel {
    private(set) var state: CalendarState
    /// The first page reads the days from the same store.
    @ObservationIgnored let store: CalendarStore
    @ObservationIgnored private var subscription: Subscription?

    init(tasks: TaskListStore, courses: CourseStore, clock: SuloClock, start: SampleStart) {
        let store = sulo?.live.calendar ?? CalendarStore.companion.sample(tasks: tasks, courses: courses, clock: clock, start: start)
        self.store = store
        self.state = store.current()
        // The store lives on the main thread and calls back there.
        subscription = store.observe { [weak self] next in
            MainActor.assumeIsolated { self?.state = next }
        }
    }

    /// Opens a day in the month, when something led there.
    func lookAt(_ key: String) {
        guard !key.isEmpty else { return }
        select(CalendarView.month)
        choose(key)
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
        await everyMinute { store.look() }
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
