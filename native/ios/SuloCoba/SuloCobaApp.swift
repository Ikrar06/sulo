import Observation
import Shared
import SwiftUI
import UIKit

@main
final class SuloCobaApp: UIResponder, UIApplicationDelegate {
    static let model = TaskListModel()

    func application(_: UIApplication, didFinishLaunchingWithOptions _: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        NoticeDesk.one.start()
        Watching.one.start()
        ScanShortcut.open = { Self.model.scanAtOnce() }
        return true
    }
}

/// Named in Info.plist and not in code: the system remembers a scene's delegate across updates of the app, and asks only for new scenes.
final class SceneDelegate: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?
    private var shared: ShareWindow?
    private var cover: CoverWindow?

    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options: UIScene.ConnectionOptions) {
        guard let scene = scene as? UIWindowScene else { return }
        let window = UIWindow(windowScene: scene)
        window.rootViewController = SkyHost(model: SuloCobaApp.model)
        window.makeKeyAndVisible()
        self.window = window
        shared = ShareWindow(model: SuloCobaApp.model, over: window)
        cover = CoverWindow(model: SuloCobaApp.model, over: window, scene: scene)
        SuloCobaApp.model.receive(options.urlContexts)
        follow()
        #if LATIHAN
        // "-masuk sikola" opens that site's own page at once.
        let asked = UserDefaults.standard.string(forKey: "masuk")
        if let account = Account.entries.first(where: { $0.name.lowercased() == asked }) { SuloCobaApp.model.entry.openSignIn(account) }
        #endif
    }

    /// Light, dark or as the phone has it, for everything in the window at once.
    private func follow() {
        withObservationTracking { window?.overrideUserInterfaceStyle = SuloCobaApp.model.you.style } onChange: { [weak self] in
            Task { @MainActor in self?.follow() }
        }
    }

    /// Shared while Sulo was open already.
    func scene(_ scene: UIScene, openURLContexts contexts: Set<UIOpenURLContext>) {
        SuloCobaApp.model.receive(contexts)
    }

    /// Covered at once: this is the moment the system takes the picture for its list of apps.
    func sceneWillResignActive(_ scene: UIScene) { SuloCobaApp.model.lock.away() }
    func sceneDidBecomeActive(_ scene: UIScene) { SuloCobaApp.model.lock.back() }

    /// Hours may have passed since the last look.
    func sceneWillEnterForeground(_ scene: UIScene) {
        SuloCobaApp.model.look()
        SuloCobaApp.model.welcome.store.back()
        SuloCobaApp.model.cameToScreen()
    }

    func sceneDidEnterBackground(_ scene: UIScene) {
        SuloCobaApp.model.welcome.store.away()
        SuloCobaApp.model.leftScreen()
    }
}

/// Holds the whole app for one reason: SwiftUI cannot make the system's clock light on a night sky in light mode.
private final class SkyHost: UIHostingController<RootView> {
    private let sky: SkyModel

    init(model: TaskListModel) {
        sky = model.sky
        super.init(rootView: RootView(model: model))
        follow()
    }

    @available(*, unavailable) required init?(coder: NSCoder) { fatalError("Not from a storyboard") }

    override var childForStatusBarStyle: UIViewController? { nil }
    override var preferredStatusBarStyle: UIStatusBarStyle { sky.lightClock ? .lightContent : .default }

    private func follow() {
        withObservationTracking { _ = sky.lightClock } onChange: { [weak self] in
            Task { @MainActor in
                guard let self else { return }
                self.follow()
                UIView.animate(withDuration: 0.14) { self.setNeedsStatusBarAppearanceUpdate() }
            }
        }
    }
}
