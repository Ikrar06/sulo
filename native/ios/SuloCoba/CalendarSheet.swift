import EventKit
import EventKitUI
import Shared
import SwiftUI

/// The system's own "new event" screen, filled in. It runs outside the app from iOS 17 on, so it needs no permission.
struct CalendarSheet: UIViewControllerRepresentable {
    let event: CalendarEvent
    @Environment(\.dismiss) private var dismiss

    func makeUIViewController(context: Context) -> EKEventEditViewController {
        let store = EKEventStore()
        let entry = EKEvent(eventStore: store)
        entry.title = event.title
        entry.startDate = Date(timeIntervalSince1970: TimeInterval(event.startAt))
        entry.endDate = Date(timeIntervalSince1970: TimeInterval(event.endAt))
        entry.notes = event.notes
        let screen = EKEventEditViewController()
        screen.eventStore = store
        screen.event = entry
        screen.editViewDelegate = context.coordinator
        return screen
    }

    func updateUIViewController(_ screen: EKEventEditViewController, context: Context) {}

    func makeCoordinator() -> Coordinator { Coordinator { dismiss() } }

    @MainActor
    final class Coordinator: NSObject, @preconcurrency EKEventEditViewDelegate {
        private let close: () -> Void

        init(close: @escaping () -> Void) { self.close = close }

        func eventEditViewController(_ controller: EKEventEditViewController, didCompleteWith action: EKEventEditViewAction) { close() }
    }
}
