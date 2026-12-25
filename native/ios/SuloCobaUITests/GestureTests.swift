import XCTest

/// The five gestures the trial has to prove, each on the real app.
@MainActor
final class GestureTests: XCTestCase {
    private let app = XCUIApplication()
    private let first = "Refleksi mingguan"

    override func setUp() async throws {
        continueAfterFailure = false
        await turn()
        app.launchArguments = ["-tempat", "tugas"]
        app.launch()
        XCTAssertTrue(app.staticTexts[first].firstMatch.waitForExistence(timeout: 20))
    }

    private var isPad: Bool { UIDevice.current.userInterfaceIdiom == .pad }

    private func keep(_ name: String) {
        let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        shot.name = name
        shot.lifetime = .keepAlways
        add(shot)
    }

    func testOpenAndSwipeBack() throws {
        try XCTSkipIf(isPad, "The iPad shows both at once")
        app.staticTexts[first].tap()
        XCTAssertTrue(app.buttons["Tandai selesai"].waitForExistence(timeout: 12))
        keep("detail")
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.0, dy: 0.6))
            .press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.9, dy: 0.6)))
        XCTAssertTrue(app.buttons["Tandai \(first) selesai"].waitForExistence(timeout: 12))
        XCTAssertFalse(app.buttons["Tandai selesai"].exists)
    }

    func testTwoPanels() throws {
        try XCTSkipUnless(isPad, "Only the iPad has two panels")
        XCUIDevice.shared.orientation = .landscapeLeft
        app.staticTexts["Kuis pekan 5"].firstMatch.tap()
        // Once in the list, once as the title of the panel beside it.
        XCTAssertEqual(app.staticTexts.matching(identifier: "Kuis pekan 5").count, 2)
        XCTAssertTrue(app.buttons["Tandai selesai"].exists)
        keep("panels")
    }

    func testTickAndUndo() {
        app.buttons["Tandai \(first) selesai"].tap()
        XCTAssertTrue(app.buttons["Urungkan"].waitForExistence(timeout: 12))
        XCTAssertTrue(app.staticTexts[first].waitForNonExistence(timeout: 12))
        keep("undo")
        app.buttons["Urungkan"].tap()
        XCTAssertTrue(app.staticTexts[first].waitForExistence(timeout: 12))
    }

    func testSwipeRow() {
        app.staticTexts[first].firstMatch.swipeLeft()
        XCTAssertTrue(app.buttons["Selesai"].firstMatch.waitForExistence(timeout: 12))
        keep("swipe")
    }

    func testPullToRefresh() {
        let row = app.staticTexts[first].firstMatch
        let start = row.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5))
        start.press(forDuration: 0.05, thenDragTo: start.withOffset(CGVector(dx: 0, dy: 420)))
        keep("refresh")
        XCTAssertTrue(row.waitForExistence(timeout: 12))
        XCTAssertTrue(row.isHittable)
    }
}
