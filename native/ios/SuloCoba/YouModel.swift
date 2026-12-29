import Observation
import Shared
import UIKit

/// The same bridge as `TaskListModel`, for "Kamu" and every setting behind it.
@MainActor
@Observable
final class YouModel {
    private(set) var state: YouState
    /// Goes up each time someone leaves Sulo, so every page can go back to its beginning.
    private(set) var left = 0
    /// What Kotlin cannot reach: files on this phone that are not in any store.
    @ObservationIgnored var eraseFiles: () -> Void = {}
    @ObservationIgnored let store: YouStore
    @ObservationIgnored private var subscription: Subscription?

    init(stores: SuloStores, clock: SuloClock, start: SampleStart) {
        let store = sulo.map { $0.live.you(stores: stores, phone: .here, isKnown: $0.isKnown(), settings: $0.settings()) } ?? YouStore.companion.sample(stores: stores, phone: .here, clock: clock, start: start)
        // "-teks sangat-besar" starts with the largest letters, and so on.
        let asked = UserDefaults.standard.string(forKey: "teks")
        if let size = TextSize.entries.first(where: { $0.label.lowercased().replacingOccurrences(of: " ", with: "-") == asked }) { store.textSize(size: size) }
        self.store = store
        self.state = store.current()
        // The store lives on the main thread and calls back there.
        subscription = store.observe { [weak self] next in
            MainActor.assumeIsolated { self?.show(next) }
        }
        show(store.current())
    }

    private func show(_ next: YouState) {
        state = next
        StageSound.on = next.settings.appSounds
    }

    /// Whether grades stand open the first time a page shows them.
    var opensGrades: Bool { state.settings.showsGrades && !state.settings.privacy }

    /// For the windows: SwiftUI alone would leave the system's own menus and pickers in the phone's look.
    var style: UIUserInterfaceStyle {
        switch state.settings.theme {
        case .light: .light
        case .dark: .dark
        default: .unspecified
        }
    }

    func look() { store.look() }
    func refresh() { store.refresh() }
    func saveProfile(_ name: String, _ year: Int?) { store.saveProfile(nickname: name, year: year.map { KotlinInt(int: Int32($0)) }) }
    var years: [Int] { store.years().map(\.intValue) }

    func theme(_ choice: ThemeChoice) { store.theme(choice: choice) }
    func language(_ choice: LanguageChoice) { store.language(choice: choice) }
    func textSize(_ size: TextSize) { store.textSize(size: size) }
    func motion(_ choice: MotionChoice) { store.motion(choice: choice) }
    func countdown(_ on: Bool) { store.countdown(on: on) }
    func appSounds(_ on: Bool) { store.appSounds(on: on) }

    func remind(_ on: Bool) { store.remind(on: on) }
    func toggleStage(_ stage: ReminderStage) { store.toggleStage(stage: stage) }
    func quiet(_ on: Bool) { store.quiet(on: on) }
    func quietTimes(_ from: Int, _ until: Int) { store.quietTimes(from: Int32(from), until: Int32(until)) }
    func lastAtNight(_ on: Bool) { store.lastAtNight(on: on) }
    func morningAt(_ minute: Int) { store.morningAt(minute: Int32(minute)) }
    func morningSummary(_ on: Bool) { store.morningSummary(on: on) }
    func watch(_ on: Bool) { store.watch(on: on) }
    func sound(_ sound: NoticeSound) { store.sound(sound: sound) }
    func campus(_ group: CampusGroup, _ on: Bool) { store.campus(group: group, on: on) }

    func lock(_ on: Bool) { store.lock(on: on) }
    func showGrades(_ on: Bool) { store.showGrades(on: on) }
    func privacy(_ on: Bool) { store.privacy(on: on) }
    func ticksOnSikola(_ on: Bool) { store.ticksOnSikola(on: on) }
    func ownOnSikola(_ on: Bool) { store.ownOnSikola(on: on) }

    func neosiaAuto(_ on: Bool) { store.neosiaAuto(on: on) }
    func mkpkReminders(_ on: Bool) { store.mkpkReminders(on: on) }
    func targetReady(_ text: String) -> Bool { store.targetReady(text: text) }
    func target(_ text: String) { store.target(text: text) }
    func mkpkLoad(_ load: Int?) { store.mkpkLoad(load: load.map { KotlinInt(int: Int32($0)) }) }

    func disconnect(_ account: Account) { store.disconnect(account: account) }
    func forgetSaved() { store.forgetSaved() }
    func signOut() {
        if let sulo {
            // Off the screen at once, and said to be gone when it is.
            store.leave()
            Task { store.left(isAllGone: (try? await sulo.wipe())?.boolValue ?? false) }
        } else {
            store.signOut()
        }
        eraseFiles()
        left += 1
    }

    func report() -> [String] { store.report(system: "\(onPad ? "iPadOS" : "iOS") \(UIDevice.current.systemVersion)") }
}

extension PhoneKind {
    /// Which of the two this is, for the few sentences that name it.
    @MainActor static var here: PhoneKind { UIDevice.current.userInterfaceIdiom == .pad ? .ipad : .iphone }
}
