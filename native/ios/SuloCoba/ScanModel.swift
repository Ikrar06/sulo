import Foundation
import Observation
import Shared

/// The same bridge as `TaskListModel`, for "Pindai presensi".
@MainActor
@Observable
final class ScanModel {
    private(set) var state: ScanState
    /// What the trial cannot open yet.
    @ObservationIgnored var missing: (String) -> Void = { _ in }
    @ObservationIgnored private let store: ScanStore
    @ObservationIgnored private var subscription: Subscription?

    init(courses: CourseStore, calendar: CalendarStore, clock: SuloClock) {
        // "-pindai tercatat" lets the camera find a made-up code: see SampleScan.
        let play = SampleScan.companion.of(word: UserDefaults.standard.string(forKey: "pindai"))
        let store = sulo?.live.scan ?? ScanStore.companion.sample(courses: courses, calendar: calendar, clock: clock, play: play, slowness: Int32(max(1, UserDefaults.standard.integer(forKey: "lambat"))))
        self.store = store
        self.state = store.current()
        // The store lives on the main thread and calls back there.
        subscription = store.observe { [weak self] next in
            MainActor.assumeIsolated { self?.state = next }
        }
    }

    /// The trial shows this screen even where there is no camera, as on a simulator.
    var plays: Bool { store.plays }

    func scan(_ courseId: String) { store.scan(courseId: courseId) }
    /// The page itself comes with SIKOLA's session.
    func code(_ courseId: String) { if courseId.isEmpty { store.askCode() } else { missing(ScanTexts.shared.PAGE) } }
    func again() { store.again() }
    func proceed() { store.proceed() }
    func askCode() { store.askCode() }
    func close() { store.close() }
    func refusedPermission() { store.refusedPermission() }
    func noCamera() { store.noCamera() }
    func read(_ text: String) -> Bool { store.read(text: text) == .taken }
}
