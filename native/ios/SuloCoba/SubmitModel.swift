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
    /// To sign in again without losing the sheet.
    @ObservationIgnored weak var entry: EntryModel?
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
        let store = sulo?.live.submit ?? SubmitStore.companion.sample(tasks: tasks, clock: clock, play: play)
        self.store = store
        self.clock = clock
        self.state = store.current()
        PickedFiles.empty()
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
    /// Another file in the place of [old], which is handed in.
    func replace(_ taskId: String, _ old: TaskFile, _ files: [PickedFile]) { store.replace(taskId: taskId, old: old, files: files) }
    func removeHandedIn(_ taskId: String, _ old: TaskFile) { store.removeHandedIn(taskId: taskId, old: old) }
    /// Only asks; nothing goes to SIKOLA yet.
    func askTakeBack(_ taskId: String) { store.askTakeBack(taskId: taskId) }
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
