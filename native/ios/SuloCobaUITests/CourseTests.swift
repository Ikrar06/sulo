import XCTest

/// Kuliah and one course, with made-up courses: the four tabs, a file, a nickname and the courses left out.
@MainActor
final class CourseTests: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() async throws { continueAfterFailure = false; await turn() }

    private func start(_ state: String = "penuh") {
        app.launchArguments = ["-tempat", "kuliah", "-keadaan", state]
        app.launch()
        XCTAssertTrue(app.staticTexts["Kuliah"].firstMatch.waitForExistence(timeout: 20))
    }

    private func openCourse() {
        start()
        let course = app.buttons.containing(NSPredicate(format: "label CONTAINS 'Mekanika Fluida'")).firstMatch
        XCTAssertTrue(course.waitForExistence(timeout: 12))
        course.tap()
        XCTAssertTrue(app.staticTexts["Pekan ke-12"].waitForExistence(timeout: 12))
    }

    private func keep(_ name: String) {
        let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        shot.name = name
        shot.lifetime = .keepAlways
        add(shot)
    }

    func testTheFourTabs() {
        openCourse()
        keep("kuliah-materi")
        app.buttons["Presensi"].tap()
        XCTAssertTrue(app.staticTexts["Pertemuan"].waitForExistence(timeout: 12))
        keep("kuliah-presensi")
        app.buttons["Nilai"].tap()
        XCTAssertTrue(app.staticTexts["Nilai disembunyikan"].firstMatch.waitForExistence(timeout: 12))
        XCTAssertFalse(app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS '92,5'")).firstMatch.exists)
        keep("kuliah-nilai")
        app.buttons["Tampilkan"].tap()
        XCTAssertTrue(app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS '92,5'")).firstMatch.waitForExistence(timeout: 12))
    }

    func testAFileIsSaved() {
        openCourse()
        app.buttons["Simpan, Slide bilangan Reynolds"].tap()
        // A slow computer may look only after the ring has gone, so it is the way out of "Simpan" that counts.
        XCTAssertTrue(app.buttons["Simpan, Slide bilangan Reynolds"].waitForNonExistence(timeout: 12))
        XCTAssertTrue(app.buttons["Batal, Slide bilangan Reynolds"].waitForNonExistence(timeout: 12))
        XCTAssertFalse(app.buttons["Simpan, Slide bilangan Reynolds"].exists)
    }

    func testALargeFileAsksFirst() {
        openCourse()
        let save = app.buttons["Simpan, Rekaman praktikum.mp4"]
        while !save.isHittable { app.swipeUp() }
        save.tap()
        XCTAssertTrue(app.alerts["File ini 41 MB"].waitForExistence(timeout: 12))
        app.alerts.buttons["Batal"].tap()
        XCTAssertTrue(save.waitForExistence(timeout: 12))
    }

    func testANickname() {
        openCourse()
        app.buttons["Atur mata kuliah"].tap()
        let field = app.textFields["Nama panggilan"]
        XCTAssertTrue(field.waitForExistence(timeout: 12))
        field.tap()
        field.typeText("Mekflu")
        keep("kuliah-atur")
        app.buttons["Selesai"].firstMatch.tap()
        XCTAssertTrue(app.staticTexts["Mekflu"].firstMatch.waitForExistence(timeout: 12))
    }

    func testACourseComesBack() {
        start("kosong")
        keep("kuliah-kosong")
        app.buttons["Pilih mata kuliah"].tap()
        let first = app.switches.containing(NSPredicate(format: "label CONTAINS 'Statistika'")).firstMatch
        XCTAssertTrue(first.waitForExistence(timeout: 12))
        keep("kuliah-tidak-dipantau")
    }

    func testLoading() {
        start("memuat")
        XCTAssertTrue(app.descendants(matching: .any)["Memuat mata kuliah"].firstMatch.waitForExistence(timeout: 12))
        keep("kuliah-memuat")
    }
}
