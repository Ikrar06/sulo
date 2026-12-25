import XCTest

/// Sharing into Sulo from an address nobody stands behind. The real way in needs a second app, so it is checked by hand.
@MainActor
final class ShareTests: XCTestCase {
    func testAnAddressWithNobodyBehindItBringsNoFiles() throws {
        let app = XCUIApplication()
        app.launch()
        app.open(try XCTUnwrap(URL(string: "sulocoba://bagikan?p=4&k=x")))
        XCTAssertFalse(app.staticTexts["Untuk tugas yang mana?"].waitForExistence(timeout: 2))
        let key = String(repeating: "a", count: 64)
        app.open(try XCTUnwrap(URL(string: "sulocoba://bagikan?p=50123&k=\(key)")))
        XCTAssertTrue(app.staticTexts["Filenya belum sampai"].waitForExistence(timeout: 14))
        XCTAssertFalse(app.buttons["Lanjut"].exists)
    }
}
