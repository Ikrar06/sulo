import Foundation
import Observation
import Shared
import SwiftUI
import UIKit

/// Handing in, for SwiftUI: Kotlin decides every step, this only carries it over.
@MainActor
@Observable
final class SubmitModel {
    private(set) var state: SubmitState
    /// Set the moment the files are there, while their sheet still stands.
    private(set) var arrived: Arrived?
    /// Where each file's icon stood in the sheet, by its place in the list: "Terkumpul" takes them over from there.
    @ObservationIgnored var icons: [Int: CGPoint] = [:]
    @ObservationIgnored let pictures = WayPictures()
    @ObservationIgnored let sound = StageSound()
    /// Whether the window is as wide as an iPad's.
    @ObservationIgnored var wide = false
    @ObservationIgnored var window: UIWindow?
    /// Changes the page under "Terkumpul".
    @ObservationIgnored var onLeave: (String?) -> Void = { _ in }
    @ObservationIgnored let store: SubmitStore
    @ObservationIgnored private let clock: SuloClock
    /// The sky the files fly through.
    var hour: SkyMood { SkyMood.companion.at(now: clock.now(), dark: false) }
    @ObservationIgnored private var subscription: Subscription?

    struct Open: Identifiable {
        let sheet: SubmitSheet
        var id: String { sheet.taskId }
    }

    struct Arrived: Identifiable {
        let receipt: Receipt
        var id: String { receipt.taskId }
    }

    init(tasks: TaskListStore, clock: SuloClock) {
        // Started with "-kiriman putus" the trial loses a file on its way, and so on: see SampleSend.
        let play = SampleSend.companion.of(word: UserDefaults.standard.string(forKey: "kiriman"))
        let store = SubmitStore.companion.sample(tasks: tasks, clock: clock, play: play)
        self.store = store
        self.clock = clock
        self.state = store.current()
        subscription = store.observe { [weak self] next in
            MainActor.assumeIsolated { self?.show(next) }
        }
    }

    private func show(_ next: SubmitState) {
        if let receipt = next.receipt, arrived == nil { arrived = Arrived(receipt: receipt) }
        state = next
    }

    /// The trial's own files; none when the phone's picker should open.
    func sample(more: Bool) -> [PickedFile] { store.sample(more: more) }

    func open(_ taskId: String) -> Open? {
        guard let sheet = state.sheet, sheet.taskId == taskId else { return nil }
        return Open(sheet: sheet)
    }

    func pick(_ taskId: String, _ files: [PickedFile]) { store.pick(taskId: taskId, files: files) }
    func add(_ files: [PickedFile]) { store.add(files: files) }
    func remove(_ place: Int) { store.remove(place: Int32(place)) }
    func ask(_ what: SubmitAsk) { store.ask(what: what) }
    func close() { store.close() }
    func finish(_ taskId: String) { store.finish(taskId: taskId) }
    func startRename(_ place: Int32) { store.startRename(place: place) }
    func nameHint(_ text: String) -> String { store.nameHint(text: text) }
    func nameReady(_ text: String) -> Bool { store.nameReady(text: text) }
    func rename(_ text: String) { store.rename(text: text) }
    func resume(_ taskId: String) { store.resume(taskId: taskId) }

    /// It has faded out by itself already.
    func leaveReceipt() {
        window?.isHidden = true
        window = nil
        arrived = nil
        icons = [:]
        pictures.empty()
        sound.empty()
        store.leaveReceipt()
    }
}

/// Name and size only, off the main thread: a file in iCloud may have to be asked for. Without a size it cannot be read.
private func look(at url: URL) async -> (String, Int64?) {
    let allowed = url.startAccessingSecurityScopedResource()
    defer { if allowed { url.stopAccessingSecurityScopedResource() } }
    let size = try? url.resourceValues(forKeys: [.fileSizeKey]).fileSize
    return (url.lastPathComponent, size.map(Int64.init))
}

/// What the picker gave, in the order it was chosen.
func read(_ urls: [URL]) async -> [PickedFile] {
    var files: [PickedFile] = []
    for url in urls {
        let (name, bytes) = await Task.detached { await look(at: url) }.value
        files.append(PickedFile(name: name, bytes: bytes.map { KotlinLong(value: $0) }, type: "", source: ""))
    }
    return files
}
