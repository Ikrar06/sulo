import Shared
import SwiftUI
import UIKit

/// The opening, the lock and "Sulo perlu diperbarui", in a window of their own above every sheet and camera: under a lock nothing else may stand out.
@MainActor
final class CoverWindow {
    private let model: TaskListModel
    private weak var main: UIWindow?
    private let window: UIWindow

    init(model: TaskListModel, over main: UIWindow, scene: UIWindowScene) {
        self.model = model
        self.main = main
        window = UIWindow(windowScene: scene)
        window.windowLevel = .statusBar - 1
        window.backgroundColor = .clear
        let cover = Cover(model: model, phoneDark: scene.traitCollection.userInterfaceStyle == .dark)
        window.rootViewController = ClockHost(sky: model.sky, rootView: AnyView(cover.environment(model.sky).suloLook(model.you)))
        window.isHidden = false
        follow()
    }

    private func follow() {
        withObservationTracking(show) { [weak self] in
            Task { @MainActor in self?.follow() }
        }
    }

    private func show() {
        let film = model.entry.opening
        let locked = model.lock.state.shows != .open || model.notices.state.gate != nil
        window.overrideUserInterfaceStyle = model.you.style
        // Every day after the first, Sulo is out of the way before anyone would touch what is under it.
        window.isUserInteractionEnabled = locked || (!film.film.brief && !film.onHand)
        window.isHidden = !locked && film.over
        // A field that is still being written in would keep its keyboard over the lock.
        if locked { main?.endEditing(true) }
        model.sky.opensOnPlain = film.covers && !film.over
        model.sky.locked = locked
    }
}

private struct Cover: View {
    let model: TaskListModel
    let phoneDark: Bool

    var body: some View {
        let film = model.entry.opening
        ZStack {
            if let gate = model.notices.state.gate { UpdateGateScreen(gate: gate, onPress: model.press).transition(.opacity) }
            if model.lock.state.shows != .open {
                LockScreen(lock: model.lock, asks: film.over) { model.you.signOut() }.transition(.opacity)
            }
            Opening(clock: film, phoneDark: phoneDark, hour: model.sky.hour)
        }
        .animation(.easeOut(duration: 0.22), value: model.lock.state.shows == .open)
        .animation(.easeOut(duration: 0.22), value: model.notices.state.gate == nil)
    }
}
