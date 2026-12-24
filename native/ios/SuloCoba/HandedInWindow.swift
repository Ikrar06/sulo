import Shared
import SwiftUI
import UIKit

/// Opens "Terkumpul" over everything. `onLeave` is given the task that comes next, or nothing for the list.
///
/// It stands in a window of its own: iOS opens no page while a sheet is still going away, and here the files have to leave
/// that sheet while it sinks.
struct ReceiptCover: ViewModifier {
    let submit: SubmitModel
    let onLeave: (String?) -> Void
    @State private var place = Place()

    func body(content: Content) -> some View {
        content
            .background { PlaceReader(place: place).accessibilityHidden(true) }
            .onGeometryChange(for: Bool.self) { $0.size.width >= Way.wideFrom } action: { submit.wide = $0 }
            // Another layout has another page to go back to.
            .onAppear { submit.onLeave = onLeave }
            .onChange(of: submit.arrived?.id) { open() }
    }

    private func open() {
        guard let receipt = submit.arrived?.receipt, submit.window == nil, let scene = place.view?.window?.windowScene else { return }
        let window = UIWindow(windowScene: scene)
        window.windowLevel = .normal + 1
        window.backgroundColor = .clear
        let hour = SkyMood.companion.at(now: Int64(Date().timeIntervalSince1970), dark: false)
        // The night looks the same in light mode, so its cards and words are the dark ones.
        window.overrideUserInterfaceStyle = hour == .night ? .dark : .unspecified
        let page = UIHostingController(rootView: HandedInView(submit: submit, receipt: receipt, hour: hour))
        page.view.backgroundColor = .clear
        page.view.accessibilityViewIsModal = true
        window.rootViewController = page
        window.makeKeyAndVisible()
        submit.window = window
        UIAccessibility.post(notification: .screenChanged, argument: nil)
    }
}

@MainActor
private final class Place {
    weak var view: UIView?
}

/// Only to know which window the page is in.
private struct PlaceReader: UIViewRepresentable {
    let place: Place

    func makeUIView(context: Context) -> UIView {
        let view = UIView()
        view.isUserInteractionEnabled = false
        place.view = view
        return view
    }

    func updateUIView(_ view: UIView, context: Context) { place.view = view }
}
