import XCTest

/// Every page with names far too long: each keeps its beginning and its end, and the pictures are looked at.
@MainActor
final class LongNameTests: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() async throws {
        continueAfterFailure = false
        await turn()
    }

    private func open(_ place: String, _ hour: String = "2026-11-16T15:07", _ more: [String] = []) {
        app.launchArguments = ["-keadaan", "panjang", "-tempat", place, "-jam", hour] + more
        app.launch()
        Thread.sleep(forTimeInterval: 2.5)
    }

    private func name(_ start: String) -> XCUIElement {
        app.staticTexts.matching(NSPredicate(format: "label BEGINSWITH %@", start)).firstMatch
    }

    private func keep(_ name: String) {
        let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        shot.name = name
        shot.lifetime = .keepAlways
        add(shot)
    }

    func testTabs() {
        open("", "2026-11-16T09:07")
        keep("panjang-1-hari-ini")
        open("tugas")
        keep("panjang-2-tugas")
        open("kalender")
        keep("panjang-3-kalender")
        open("kuliah")
        keep("panjang-4-kuliah")
    }

    func testCourse() {
        open("kuliah")
        app.descendants(matching: .any).matching(NSPredicate(format: "label BEGINSWITH 'Mekanika Fluida'")).firstMatch.tap()
        Thread.sleep(forTimeInterval: 2)
        keep("panjang-5-mata-kuliah")
    }

    func testHandingIn() {
        open("tugas", "2026-11-16T15:07", ["-kiriman", "panjang"])
        name("Laporan praktikum aliran pipa").tap()
        let button = app.buttons["Pilih file dan kumpulkan"]
        XCTAssertTrue(button.waitForExistence(timeout: 12))
        keep("panjang-6-rincian")
        button.tap()
        let send = app.buttons["Kirim ke SIKOLA"]
        XCTAssertTrue(send.waitForExistence(timeout: 12))
        Thread.sleep(forTimeInterval: 1)
        keep("panjang-7-konfirmasi")
        send.tap()
        XCTAssertTrue(app.staticTexts["Terkumpul"].waitForExistence(timeout: 20))
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.3)).tap()
        Thread.sleep(forTimeInterval: 1.5)
        keep("panjang-8-terkumpul")
    }
}
