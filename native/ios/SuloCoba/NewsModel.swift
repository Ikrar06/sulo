import Observation
import Shared

/// The same bridge as `TaskListModel`, for "Kabar".
@MainActor
@Observable
final class NewsModel {
    private(set) var state: NewsState
    @ObservationIgnored let store: NewsStore
    @ObservationIgnored private var subscription: Subscription?

    init(tasks: TaskListStore, courses: CourseStore, clock: SuloClock, start: SampleStart) {
        let store = sulo?.live.news ?? NewsStore.companion.sample(tasks: tasks, courses: courses, clock: clock, start: start)
        self.store = store
        self.state = store.current()
        // The store lives on the main thread and calls back there.
        subscription = store.observe { [weak self] next in
            MainActor.assumeIsolated { self?.state = next }
        }
    }

    func open(_ id: String) { store.open(id: id) }
    func markRead(_ id: String) { store.markRead(id: id) }
    func markAll() { store.markAll() }
    func undo() { store.undo() }
    func filter(_ category: NewsCategory?, _ course: String?) { store.filter(category: category, courseId: course) }
    func notify(_ category: NewsCategory, _ on: Bool) { store.notify(category: category, on: on) }

    func article(_ id: String) -> NewsArticle? {
        _ = state
        return store.article(id: id)
    }

    /// Returns when the refresh is over, because the system's spinner stays for as long as this runs.
    func refresh() async {
        store.refresh()
        while state.refreshing, !Task.isCancelled {
            try? await Task.sleep(for: .milliseconds(60))
        }
    }
}
