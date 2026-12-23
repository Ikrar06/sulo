import SwiftUI
import Capacitor

/// The web app in SwiftUI's window: Sulo's own bridge controller, which registers Sulo's plugins and holds the page still.
public struct CapacitorView: UIViewControllerRepresentable {
    public func makeUIViewController(context: Context) -> CAPBridgeViewController {
        SuloBridgeViewController()
    }

    public func updateUIViewController(_ vc: CAPBridgeViewController, context: Context) {}
}
