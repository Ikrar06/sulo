import XCTest

/// Every state the task list can be in, opened directly, plus the search.
@MainActor
final class StateTests: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() async throws { continueAfterFailure = false; await turn() }

    private func open(_ state: String) {
        app.launchArguments = ["-tempat", "tugas", "-keadaan", state]
        app.launch()
    }

    private func keep(_ name: String) {
        let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        shot.name = name
        shot.lifetime = .keepAlways
        add(shot)
    }

    func testLoading() {
        open("memuat")
        XCTAssertTrue(app.descendants(matching: .any)["Memuat tugas"].firstMatch.waitForExistence(timeout: 20))
        XCTAssertFalse(app.staticTexts["Belum ada tugas"].exists)
        keep("memuat")
    }

    func testNoneYet() {
        open("kosong")
        XCTAssertTrue(app.staticTexts["Belum ada tugas"].waitForExistence(timeout: 20))
        XCTAssertTrue(app.buttons["Tambah tugas"].isHittable)
        keep("kosong")
    }

    func testAllClear() {
        open("beres")
        XCTAssertTrue(app.staticTexts["Semua beres"].waitForExistence(timeout: 20))
        keep("beres")
        app.buttons["Selesai"].firstMatch.tap()
        XCTAssertTrue(app.staticTexts["Semua beres"].waitForNonExistence(timeout: 12))
    }

    func testSearch() {
        open("penuh")
        XCTAssertTrue(app.buttons["Cari tugas"].waitForExistence(timeout: 20))
        app.buttons["Cari tugas"].tap()
        let field = app.textFields["Cari tugas"]
        XCTAssertTrue(field.waitForExistence(timeout: 12))
        field.typeText("aliran")
        XCTAssertTrue(app.staticTexts["Laporan praktikum aliran pipa"].firstMatch.waitForExistence(timeout: 12))
        XCTAssertFalse(app.staticTexts["Kuis pekan 5"].exists)
        keep("cari-ada")
        field.typeText(" 9")
        XCTAssertTrue(app.staticTexts["Tidak ada yang cocok"].waitForExistence(timeout: 12))
        keep("cari-kosong")
        app.buttons["Batal"].tap()
        XCTAssertTrue(app.staticTexts["Refleksi mingguan"].firstMatch.waitForExistence(timeout: 12))
    }
}
