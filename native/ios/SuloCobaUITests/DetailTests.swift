import XCTest

/// What a person can do inside one task: steps, the note, the menu, a task of their own, and a hidden grade.
@MainActor
final class DetailTests: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() async throws {
        continueAfterFailure = false
        await turn()
        app.launchArguments = ["-tempat", "tugas"]
        app.launch()
        XCTAssertTrue(app.staticTexts["Refleksi mingguan"].firstMatch.waitForExistence(timeout: 20))
    }

    private func keep(_ name: String) {
        let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        shot.name = name
        shot.lifetime = .keepAlways
        add(shot)
    }

    private func openTask(_ name: String) {
        app.staticTexts[name].firstMatch.tap()
        XCTAssertTrue(app.buttons["Pilihan lainnya"].waitForExistence(timeout: 12))
    }

    func testStepsAndNote() {
        openTask("Laporan praktikum aliran pipa")
        XCTAssertTrue(app.staticTexts["1 dari 3"].exists)
        app.swipeUp()
        app.buttons["Tambah langkah"].tap()
        app.typeText("Cek ejaan\nCetak\n")
        XCTAssertTrue(app.staticTexts["1 dari 5"].waitForExistence(timeout: 12))
        // The same words again are a step of their own.
        app.typeText("Cetak\n")
        XCTAssertTrue(app.staticTexts["1 dari 6"].waitForExistence(timeout: 12))
        app.typeText("\n")
        keep("rincian-langkah")
    }

    func testSnooze() {
        openTask("Kuis pekan 5")
        app.buttons["Pilihan lainnya"].tap()
        XCTAssertTrue(app.buttons["Tunda pengingat, Diingatkan lagi nanti"].waitForExistence(timeout: 12))
        keep("rincian-menu")
        app.buttons["Tunda pengingat, Diingatkan lagi nanti"].tap()
        // The time it will be stands behind it.
        let hour = app.buttons.matching(NSPredicate(format: "label BEGINSWITH '1 jam lagi, '")).firstMatch
        XCTAssertTrue(hour.waitForExistence(timeout: 12))
        keep("rincian-tunda")
        hour.tap()
        XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label BEGINSWITH 'Pengingat ditunda'")).firstMatch.waitForExistence(timeout: 12))
    }

    func testAddOwnTask() {
        app.buttons["Tambah tugas"].tap()
        let title = app.textFields["Judul"]
        XCTAssertTrue(title.waitForExistence(timeout: 12))
        XCTAssertFalse(app.buttons["Simpan"].isEnabled)
        title.tap()
        title.typeText("Beli kertas A3\n")
        keep("tambah-tugas")
        app.buttons["Simpan"].tap()
        XCTAssertTrue(app.staticTexts["Tugas ditambahkan"].waitForExistence(timeout: 12))
    }

    func testGradeStartsHidden() {
        app.buttons["Selesai"].firstMatch.tap()
        openTask("Logbook pekan 2")
        XCTAssertFalse(app.staticTexts.matching(NSPredicate(format: "label CONTAINS '85,5'")).firstMatch.exists)
        app.buttons["Lihat nilai"].tap()
        XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label CONTAINS '85,5'")).firstMatch.waitForExistence(timeout: 12))
    }
}
