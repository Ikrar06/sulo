import Observation
import Shared

/// The same bridge as `TaskListModel`, for the courses.
@MainActor
@Observable
final class CourseModel {
    private(set) var state: CourseListState
    /// The calendar reads the classes from the same store.
    @ObservationIgnored let store: CourseStore
    @ObservationIgnored private var subscription: Subscription?

    init(tasks: TaskListStore, clock: SuloClock, start: SampleStart) {
        let store = sulo?.live.courses ?? CourseStore.companion.sample(tasks: tasks, clock: clock, start: start)
        self.store = store
        self.state = store.current()
        // The store lives on the main thread and calls back there.
        subscription = store.observe { [weak self] next in
            MainActor.assumeIsolated { self?.state = next }
        }
    }

    /// These read `state` on purpose: a view that shows one of them redraws when a course changes.
    func detail(_ id: String) -> CourseDetail? {
        _ = state
        return store.detail(id: id)
    }

    func settings(_ id: String) -> CourseSettings? {
        _ = state
        return store.settings(id: id)
    }

    /// `list` is there only to be read: a tick changes the task list, not the courses.
    func tasks(_ id: String, list: TaskListState) -> CourseTasks {
        _ = state
        return store.tasksOf(id: id)
    }

    func look(_ id: String, _ tab: CourseTab) { store.look(id: id, tab: tab) }
    func opened(_ id: String) { store.opened(id: id) }
    func rename(_ id: String, _ nickname: String) { store.rename(id: id, nickname: nickname) }
    func recolor(_ id: String, _ color: CourseColor?) { store.recolor(id: id, color: color) }
    func follow(_ id: String, _ followed: Bool) { store.follow(id: id, followed: followed) }
    func openOthers() { store.openOthers() }
    func closeOthers() { store.closeOthers() }
    func save(_ id: String, _ file: String) { store.save(courseId: id, fileId: file) }
    func confirmSave() { store.confirmSave() }
    func dismissQuestion() { store.dismissQuestion() }
    func cannotOpen() { store.cannotOpen() }
    func cancelSave() { store.cancelSave() }

    /// Returns when the refresh is over, because the system's spinner stays for as long as this runs.
    func refresh() async {
        store.refresh()
        while state.refreshing, !Task.isCancelled {
            try? await Task.sleep(for: .milliseconds(60))
        }
    }
}
