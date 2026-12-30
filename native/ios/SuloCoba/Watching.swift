import BackgroundTasks
import Shared
import UIKit

/// "Pantau tugas baru" while Sulo is closed: one look, which plans the next. iOS decides when it really happens, often
/// much later than asked, and not at all once the student swiped Sulo away.
@MainActor
final class Watching {
    static let one = Watching()

    private let name = "\(Bundle.main.bundleIdentifier ?? "").pantau"
    /// Asked for before a look begins, in case iOS ends it before the next one is planned.
    private let fallback = 3_600
    #if LATIHAN
    private var hasTried = false
    #endif

    /// False when "Background App Refresh" is off for Sulo or for the whole phone.
    var isAllowed: Bool { UIApplication.shared.backgroundRefreshStatus == .available }

    /// iOS wants to know this before the app has finished launching.
    func start() {
        guard let sulo else { return }
        sulo.watchWith { seconds in
            MainActor.assumeIsolated { Watching.one.plan(seconds?.intValue) }
        }
        BGTaskScheduler.shared.register(forTaskWithIdentifier: name, using: .main) { task in
            MainActor.assumeIsolated { Watching.one.look(Woken(task)) }
        }
    }

    private func plan(_ seconds: Int?) {
        guard let seconds else { return BGTaskScheduler.shared.cancel(taskRequestWithIdentifier: name) }
        let request = BGAppRefreshTaskRequest(identifier: name)
        request.earliestBeginDate = Date(timeIntervalSinceNow: TimeInterval(seconds))
        #if LATIHAN
        // The simulator never wakes an app. "-pantau 2" looks two seconds after Sulo left the screen, once.
        NSLog("PANTAU berikutnya dalam %d detik", seconds)
        let soon = UserDefaults.standard.integer(forKey: "pantau")
        if soon > 0, !hasTried {
            hasTried = true
            let held = UIApplication.shared.beginBackgroundTask()
            Task {
                defer { UIApplication.shared.endBackgroundTask(held) }
                try? await Task.sleep(for: .seconds(soon))
                NSLog("PANTAU mulai")
                try? await sulo?.lookInBackground()
                NSLog("PANTAU selesai")
            }
        }
        #endif
        // Refused in the simulator and when the student switched it off, which "Kamu" tells calmly.
        try? BGTaskScheduler.shared.submit(request)
    }

    private func look(_ woken: Woken) {
        plan(fallback)
        // A request on its way still gets its few seconds: SIKOLA would end the session if it were cut off.
        woken.task.expirationHandler = { Task { @MainActor in woken.end(false) } }
        Task {
            do {
                try await sulo?.lookInBackground()
                if let pack = SuloCobaApp.model.widgetPack { await SuloCobaApp.model.widgets.deliver(pack) }
                woken.end(true)
            } catch {
                woken.end(false)
            }
        }
    }
}

/// iOS wants to hear once, and only once, that the look is over.
@MainActor
private final class Woken {
    let task: BGTask
    private var isOver = false

    init(_ task: BGTask) { self.task = task }

    func end(_ isDone: Bool) {
        guard !isOver else { return }
        isOver = true
        task.setTaskCompleted(success: isDone)
    }
}
