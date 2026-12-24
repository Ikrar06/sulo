import XCTest

/// Every test starts the same way up, whatever the one before it did. SULO_ARAH=mendatar runs them all on their side.
@MainActor
func turn() {
    guard UIDevice.current.userInterfaceIdiom == .pad else { return }
    XCUIDevice.shared.orientation = ProcessInfo.processInfo.environment["SULO_ARAH"] == "mendatar" ? .landscapeLeft : .portrait
}
