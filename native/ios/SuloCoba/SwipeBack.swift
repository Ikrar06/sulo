import SwiftUI
import UIKit

/// iOS turns its swipe from the left edge off when the back button is drawn by the app. This turns it on again.
struct SwipeBack: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController { Keeper() }
    func updateUIViewController(_ controller: UIViewController, context: Context) {}

    private final class Keeper: UIViewController {
        override func viewWillAppear(_ animated: Bool) {
            super.viewWillAppear(animated)
            guard let navigation = navigationController, let swipe = navigation.interactivePopGestureRecognizer else { return }
            Gate.shared.navigation = navigation
            swipe.delegate = Gate.shared
            swipe.isEnabled = true
        }
    }

    /// Lets the swipe begin only when there is a page to go back to; on the first page it would freeze the app.
    private final class Gate: NSObject, UIGestureRecognizerDelegate {
        static let shared = Gate()
        weak var navigation: UINavigationController?

        func gestureRecognizerShouldBegin(_ recognizer: UIGestureRecognizer) -> Bool {
            (navigation?.viewControllers.count ?? 0) > 1
        }
    }
}
