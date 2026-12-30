import AppIntents
import Foundation

/// "Pindai presensi" from outside Sulo: a widget, the Lock Screen or Control Center. It only opens the camera page, as the
/// button inside Sulo does. Part of both the app and its widgets.
enum ScanShortcut {
    /// A widget's address goes to its own app and to nobody else.
    static let address = URL(string: "sulocoba://pindai")!

    static func isMeant(_ url: URL) -> Bool { url.scheme == address.scheme && url.host() == address.host() }

    /// What the app does about it.
    @MainActor static var open: () -> Void = {}
}

/// Runs in the app, once the phone is unlocked and Sulo is on the screen.
struct OpenScan: AppIntent {
    static let title: LocalizedStringResource = "Pindai presensi"
    static let openAppWhenRun = true

    @MainActor func perform() async throws -> some IntentResult {
        ScanShortcut.open()
        return .result()
    }
}
