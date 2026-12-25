import LocalAuthentication
import Observation
import Shared
import UIKit

extension LockWay {
    /// What this iPhone or iPad unlocks with. Only asks what is there; nothing is shown to the student.
    static var here: LockWay {
        let context = LAContext()
        guard context.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: nil) else { return .passcode }
        return switch context.biometryType {
        case .faceID, .opticID: .faceId
        case .touchID: .touchId
        default: .passcode
        }
    }
}

/// Counts on while the device sleeps, which `systemUptime` does not, and is not moved by setting the date.
private final class BootClock: SecondsSinceBoot {
    func now() -> Int64 { Int64(clock_gettime_nsec_np(CLOCK_MONOTONIC_RAW) / 1_000_000_000) }
}

/// Sulo behind the lock of the iPhone or iPad itself. The system asks and answers; no code or face ever comes here.
@MainActor
@Observable
final class LockModel {
    private(set) var state: LockState
    /// The switch was pressed on a device that has no passcode.
    var lacksPasscode = false
    @ObservationIgnored private let store: LockStore
    @ObservationIgnored private let you: YouModel
    @ObservationIgnored private var subscription: Subscription?
    /// Its question goes away with it, so it is kept until the answer.
    @ObservationIgnored private var asking: LAContext?

    init(you: YouModel) {
        self.you = you
        store = LockStore(you: you.store, sinceBoot: BootClock())
        // "-kunci nyala" starts with the lock on.
        if UserDefaults.standard.string(forKey: "kunci") == "nyala" {
            you.lock(true)
            store.ask()
        }
        state = store.current()
        subscription = store.observe { [weak self] next in
            MainActor.assumeIsolated { self?.state = next }
        }
    }

    func away() {
        store.away()
        state = store.current()
    }

    func back() {
        store.back()
        state = store.current()
    }

    func again() { store.ask() }

    func open() {
        ask(EntryTexts.shared.LOCKED) { [store] right, there in store.answered(right: right, hasLock: there) }
    }

    /// Turning it off asks too: else whoever holds the open phone could.
    func turn(_ on: Bool) {
        ask(YouTexts.shared.APP_LOCK) { [weak self] right, there in
            guard let self else { return }
            if !there { lacksPasscode = true } else if right { you.lock(on) }
        }
    }

    private func ask(_ reason: String, _ answer: @escaping @MainActor (_ right: Bool, _ there: Bool) -> Void) {
        guard asking == nil else { return }
        let context = LAContext()
        guard context.canEvaluatePolicy(.deviceOwnerAuthentication, error: nil) else { return answer(false, false) }
        asking = context
        context.evaluatePolicy(.deviceOwnerAuthentication, localizedReason: reason) { [weak self] right, _ in
            Task { @MainActor in
                self?.asking = nil
                answer(right, true)
            }
        }
    }
}
