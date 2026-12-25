import SwiftUI
import UIKit

/// Shows what another app shared, over whatever was open. In a window of its own, because a page that already has a sheet cannot
/// open another one.
@MainActor
final class ShareWindow {
    private let model: TaskListModel
    private weak var main: UIWindow?
    private var window: UIWindow?

    init(model: TaskListModel, over main: UIWindow) {
        self.model = model
        self.main = main
        follow()
    }

    /// Not over the camera, nor over the result of a scan: it comes right after.
    private var due: Bool {
        let scan = model.scan.state
        return model.share.sheet != nil && scan.camera == nil && scan.moment == nil && scan.sheet == nil
    }

    private func follow() {
        withObservationTracking { _ = due } onChange: { [weak self] in
            Task { @MainActor in
                self?.follow()
                self?.show()
            }
        }
    }

    private func show() {
        guard due, window == nil, let scene = main?.windowScene else { return }
        let window = UIWindow(windowScene: scene)
        window.windowLevel = .normal + 1
        window.backgroundColor = .clear
        window.overrideUserInterfaceStyle = model.you.style
        window.rootViewController = ShareHost(sky: model.sky, rootView: AnyView(ShareSpace(share: model.share) { [weak self] in self?.gone($0) }.suloLook(model.you)))
        window.makeKeyAndVisible()
        self.window = window
    }

    private func gone(_ task: String?) {
        window?.isHidden = true
        window = nil
        main?.makeKeyAndVisible()
        guard let task else { return show() }
        // What stood open under it would keep the task's own sheet from coming.
        if let page = main?.rootViewController, page.presentedViewController != nil { page.dismiss(animated: false) }
        model.submit.onLeave(task)
        Task {
            // A sheet opened while its page is still arriving would be dropped.
            try? await Task.sleep(for: .milliseconds(400))
            model.share.proceed()
        }
    }
}

/// Keeps the clock as light or dark as the page below has it.
private final class ShareHost: UIHostingController<AnyView> {
    private let sky: SkyModel

    init(sky: SkyModel, rootView: AnyView) {
        self.sky = sky
        super.init(rootView: rootView)
        view.backgroundColor = .clear
    }

    @available(*, unavailable) required init?(coder: NSCoder) { fatalError("Not from a storyboard") }

    override var childForStatusBarStyle: UIViewController? { nil }
    override var preferredStatusBarStyle: UIStatusBarStyle { sky.lightClock ? .lightContent : .default }
}
