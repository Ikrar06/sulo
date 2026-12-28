import Foundation
import Observation
import Shared

/// The same bridge as `SubmitModel`, for files another app shared to Sulo.
@MainActor
@Observable
final class ShareModel {
    private(set) var sheet: ShareSheet?
    @ObservationIgnored let store: ShareStore
    @ObservationIgnored private var subscription: Subscription?
    @ObservationIgnored private var taking: Task<Void, Never>?

    init(tasks: TaskListStore, submit: SubmitStore, clock: SuloClock) {
        let store = ShareStore.companion.sample(tasks: tasks, submit: submit, clock: clock)
        self.store = store
        self.sheet = store.current()
        SharedFiles.empty()
        // The store lives on the main thread and calls back there.
        subscription = store.observe { [weak self] next in
            MainActor.assumeIsolated { self?.sheet = next }
        }
    }

    /// False when the address is not one of the share extension's.
    @discardableResult
    func receive(_ url: URL) -> Bool {
        guard let (port, key) = Handover.read(url) else { return false }
        taking?.cancel()
        store.coming()
        taking = Task {
            let items = (try? await SharedFiles.take(port: port, key: key)) ?? []
            guard !Task.isCancelled else { return }
            store.receive(files: items.map { PickedFile(name: ($0.name as NSString).lastPathComponent, bytes: $0.bytes.map { KotlinLong(value: Int64($0)) }, type: "", source: "") })
        }
        return true
    }

    func choose(_ id: String) { store.choose(id: id) }
    var chosen: String? { sheet?.rows.first { $0.chosen }?.id }
    /// Hands them over to the usual sheet of the chosen task.
    func proceed() { _ = store.proceed() }

    func close() {
        taking?.cancel()
        store.close()
        SharedFiles.empty()
    }
}
