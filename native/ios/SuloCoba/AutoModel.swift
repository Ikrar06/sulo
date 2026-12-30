import Observation
import Shared
import SwiftUI

/// The bridge to "Masuk otomatis". A password only passes through here, on its way to Kotlin.
@MainActor
@Observable
final class AutoModel {
    private(set) var state: AutoState
    /// Whose password "Matikan masuk otomatis?" is about.
    var turningOff: Account?
    @ObservationIgnored let store: AutoStore
    @ObservationIgnored private var subscription: Subscription?

    init(you: YouModel) {
        let store = sulo?.live.auto_ ?? AutoStore.companion.sample {
            nonisolated(unsafe) var connected: Set<Account> = []
            MainActor.assumeIsolated { connected = Set(Account.entries.filter { you.state.row(account: $0).status != .notConnected }) }
            return connected
        }
        self.store = store
        state = store.current()
        // The store lives on the main thread and calls back there.
        subscription = store.observe { [weak self] next in
            MainActor.assumeIsolated { self?.state = next }
        }
    }

    func turn(_ account: Account, _ on: Bool) {
        // Switched off from afar it can only be deleted.
        if on, state.row(account: account).isAllowed { store.open(account: account) } else { turningOff = account }
    }

    /// The first account whose password was refused and is gone.
    var needsPassword: Account? { state.rows.first { $0.isAllowed && $0.stands == .refused }?.account }
}
