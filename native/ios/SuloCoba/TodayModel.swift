import Observation
import Shared

/// The same bridge as `TaskListModel`, for the first page.
@MainActor
@Observable
final class TodayModel {
    private(set) var state: TodayState
    @ObservationIgnored let store: TodayStore
    @ObservationIgnored private var subscription: Subscription?

    init(tasks: TaskListStore, courses: CourseStore, calendar: CalendarStore, news: NewsStore, clock: SuloClock, start: SampleStart, cover: GradeCover, notices: NoticeStore) {
        let store = sulo?.live.today(notices: notices) ?? TodayStore.companion.sample(tasks: tasks, courses: courses, calendar: calendar, news: news, clock: clock, start: start, cover: cover, notices: notices)
        self.store = store
        self.state = store.current()
        // The store lives on the main thread and calls back there.
        subscription = store.observe { [weak self] next in
            MainActor.assumeIsolated { self?.state = next }
        }
    }

    func waveHeld() { store.waveHeld() }
    func look() { store.look() }
    func toggleStudy() { store.toggleStudy() }
    func finish(_ id: String) { store.finish(id: id) }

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
