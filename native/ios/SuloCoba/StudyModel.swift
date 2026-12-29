import Observation
import Shared

/// The same bridge as `TaskListModel`, for "Nilai dan studi" and its simulation.
@MainActor
@Observable
final class StudyModel {
    private(set) var state: StudyState
    @ObservationIgnored let store: StudyStore
    @ObservationIgnored private var subscription: Subscription?

    init(clock: SuloClock, start: SampleStart, cover: GradeCover) {
        let store = sulo?.live.study ?? StudyStore.companion.sample(clock: clock, start: start, cover: cover)
        self.store = store
        self.state = store.current()
        // The store lives on the main thread and calls back there.
        subscription = store.observe { [weak self] next in
            MainActor.assumeIsolated { self?.state = next }
        }
    }

    func look() { store.look() }
    /// Covers or uncovers every grade in Sulo.
    func toggle() { store.toggle() }
    func choose(_ semester: String) { store.choose(semester: semester) }
    func grade(_ id: String, _ letter: String) { store.grade(id: id, letter: letter) }
    func remove(_ id: String) { store.remove(id: id) }
    func add(_ name: String, _ credits: Int) { store.add(name: name, credits: Int32(credits)) }
    func again(_ id: String) { store.repeat(id: id) }
    func reset() { store.reset() }
}
