import ActivityKit
import Shared
import SwiftUI

/// Starts, changes and ends the class on the Lock Screen. iOS lets an app start one only while it is on the screen; the
/// countdown then goes on without Sulo.
@MainActor
@Observable
final class ClassLiveModel {
    /// Kept on this device only: other phones have nothing like it.
    private(set) var isOn = UserDefaults.standard.object(forKey: "kelas-live") as? Bool ?? true
    /// The last one started. Swiped away, it does not come back during the same class.
    @ObservationIgnored private var started = UserDefaults.standard.string(forKey: "kelas-live-terakhir")
    @ObservationIgnored private var last: Task<Void, Never>?

    func turn(_ on: Bool, _ now: ClassNow?) {
        isOn = on
        UserDefaults.standard.set(on, forKey: "kelas-live")
        remember(nil)
        show(now)
    }

    /// Nil: nothing may be there.
    func show(_ now: ClassNow?) {
        let now = isOn && ActivityAuthorizationInfo().areActivitiesEnabled ? now : nil
        let key = now?.key
        let state = now.map {
            ClassLive.ContentState(
                title: $0.title, initials: $0.initials, room: $0.room, until: $0.until,
                start: Date(timeIntervalSince1970: Double($0.start)), end: Date(timeIntervalSince1970: Double($0.end)), scan: $0.scan
            )
        }
        last = Task { [last] in
            await last?.value
            let (isThere, ended) = await ClassLiveModel.settle(key, state)
            // Taken away by Sulo and not by the student: it may come back.
            if ended { remember(nil) }
            guard let key, let state, !isThere, started != key else { return }
            do {
                _ = try Activity.request(attributes: ClassLive(key: key), content: ActivityContent(state: state, staleDate: state.end))
                remember(key)
            } catch {
                // Not on the screen any more, or iOS holds too many: the next look tries again.
                NSLog("class on the Lock Screen: not started")
            }
        }
    }

    /// Everything of the account goes.
    func forget() {
        remember(nil)
        show(nil)
    }

    private func remember(_ key: String?) {
        started = key
        UserDefaults.standard.set(key, forKey: "kelas-live-terakhir")
    }

    /// Ends what is over or another class, and brings the right one up to date. Whether that one is there, and whether one was ended.
    nonisolated private static func settle(_ key: String?, _ state: ClassLive.ContentState?) async -> (Bool, Bool) {
        var isThere = false
        var ended = false
        for one in Activity<ClassLive>.activities {
            if let state, one.attributes.key == key, !isThere, [.active, .stale].contains(one.activityState) {
                isThere = true
                if one.content.state != state { await one.update(ActivityContent(state: state, staleDate: state.end)) }
            } else {
                if one.activityState == .active || one.activityState == .stale { ended = true }
                await one.end(nil, dismissalPolicy: .immediate)
            }
        }
        return (isThere, ended)
    }
}

/// Follows the page: a class begins or ends, the lock or the privacy mode is turned on.
struct FollowsClass: ViewModifier {
    let model: TaskListModel

    func body(content: Content) -> some View {
        let state = model.today.state
        content.onChange(of: [state.loading ? "" : "\(state.hero.kind)", state.hero.title, state.hero.line, "\(model.you.state.settings.lock)", "\(model.you.state.settings.privacy)"], initial: true) {
            if !model.today.state.loading { model.classLive.show(model.classNow) }
        }
    }
}
