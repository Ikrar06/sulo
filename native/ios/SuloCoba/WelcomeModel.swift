import Observation
import Shared

/// The same bridge as `TaskListModel`, for "Selamat datang kembali".
@MainActor
@Observable
final class WelcomeModel {
    private(set) var state: WelcomeState?
    /// Where its button leads, until the page that can go there has gone.
    var lead: WelcomeAct?
    @ObservationIgnored let store: WelcomeStore
    @ObservationIgnored private var subscription: Subscription?

    init(store: WelcomeStore) {
        self.store = store
        self.state = store.current()
        // The store lives on the main thread and calls back there.
        subscription = store.observe { [weak self] next in
            MainActor.assumeIsolated { self?.state = next }
        }
    }

    func leave(_ act: WelcomeAct? = nil) {
        store.leave()
        lead = act
    }
}
