import XCTest

/// Kalender: the month, the chosen day, the list, and the sheets that ask something.
@MainActor
final class CalendarTests: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() async throws { continueAfterFailure = false; await turn() }

    private func start(_ state: String = "kelas") {
        app.launchArguments = ["-tempat", "kalender", "-keadaan", state]
        app.launch()
        XCTAssertTrue(app.buttons["Bulan berikutnya"].waitForExistence(timeout: 20))
    }

    private func keep(_ name: String) {
        let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        shot.name = name
        shot.lifetime = .keepAlways
        add(shot)
    }

    private func button(_ words: String) -> XCUIElement {
        app.buttons.matching(NSPredicate(format: "label CONTAINS %@", words)).firstMatch
    }

    /// The month's name stands in the title; the tests may run in any month.
    private func title(_ months: Int) -> XCUIElement {
        let calendar = Calendar(identifier: .gregorian)
        let start = calendar.date(from: calendar.dateComponents([.year, .month], from: Date()))!
        let day = calendar.date(byAdding: .month, value: months, to: start)!
        let words = DateFormatter()
        words.locale = Locale(identifier: "id_ID")
        words.dateFormat = calendar.component(.year, from: day) == calendar.component(.year, from: Date()) ? "MMMM" : "MMM yyyy"
        return app.staticTexts[words.string(from: day)]
    }

    func testTheMonthTurns() {
        start()
        XCTAssertTrue(app.staticTexts["Sekarang"].firstMatch.waitForExistence(timeout: 12) || button("Sekarang").exists)
        keep("kalender-bulan")
        app.buttons["Bulan berikutnya"].tap()
        XCTAssertTrue(title(1).waitForExistence(timeout: 12))
        keep("kalender-bulan-depan")
        app.buttons["Bulan sebelumnya"].tap()
        XCTAssertTrue(title(0).waitForExistence(timeout: 12))
        // Two quick taps are two months, and "Hari ini" comes all the way back.
        app.buttons["Bulan berikutnya"].doubleTap()
        XCTAssertTrue(title(2).waitForExistence(timeout: 12))
        app.buttons["Hari ini di kalender"].tap()
        XCTAssertTrue(title(0).waitForExistence(timeout: 12))
    }

    func testAFingerTurnsTheMonth() {
        start()
        // Two weeks under the arrows: on the grid of an iPhone and of an iPad.
        let right = app.buttons["Bulan berikutnya"].coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).withOffset(CGVector(dx: 0, dy: 150))
        let left = right.withOffset(CGVector(dx: -280, dy: 0))
        right.press(forDuration: 0.05, thenDragTo: left)
        XCTAssertTrue(title(1).waitForExistence(timeout: 12))
        keep("kalender-geser")
        left.press(forDuration: 0.05, thenDragTo: right)
        XCTAssertTrue(title(0).waitForExistence(timeout: 12))
    }

    /// The campus's own dates are not marked in the grid; a day inside them names them.
    func testADayInTheEnrolmentWeeks() {
        start()
        let calendar = Calendar(identifier: .iso8601)
        let monday = calendar.date(from: calendar.dateComponents([.yearForWeekOfYear, .weekOfYear], from: Date()))!
        let day = calendar.date(byAdding: .day, value: 57, to: monday)!
        let months = calendar.dateComponents([.month], from: calendar.dateInterval(of: .month, for: Date())!.start, to: calendar.dateInterval(of: .month, for: day)!.start).month!
        for month in 1 ... months {
            app.buttons["Bulan berikutnya"].tap()
            XCTAssertTrue(title(month).waitForExistence(timeout: 12))
        }
        let words = DateFormatter()
        words.locale = Locale(identifier: "id_ID")
        words.dateFormat = "EEEE, d MMMM"
        button(words.string(from: day)).tap()
        XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label CONTAINS 'Pengisian KRS'")).firstMatch.waitForExistence(timeout: 12))
        keep("kalender-krs")
    }

    func testTheList() {
        start()
        app.buttons["Daftar"].tap()
        XCTAssertTrue(app.staticTexts["Besok"].waitForExistence(timeout: 12))
        keep("kalender-daftar")
        app.buttons["Akademik"].tap()
        XCTAssertTrue(app.staticTexts["Pembayaran UKT semester akhir"].firstMatch.waitForExistence(timeout: 12))
        keep("kalender-akademik-daftar")
        app.buttons["Ujian"].tap()
        XCTAssertTrue(app.staticTexts["Ujian final semester"].firstMatch.waitForExistence(timeout: 12))
        keep("kalender-ujian")
    }

    func testADeadlineGoesToACalendar() {
        start()
        button("Tambah Logbook pekan 3 ke kalender").tap()
        XCTAssertTrue(app.staticTexts["Tambah ke kalender"].waitForExistence(timeout: 12))
        keep("kalender-tambah")
        app.buttons[UIDevice.current.userInterfaceIdiom == .pad ? "Kalender perangkat" : "Kalender HP"].tap()
        XCTAssertTrue(app.staticTexts["Tambah ke kalender"].waitForNonExistence(timeout: 12))
        // Another app draws that screen, so only the picture can tell.
        sleep(20)
        keep("kalender-sistem")
    }

    func testTheCampusCalendar() {
        start()
        app.buttons["Kalender akademik"].tap()
        XCTAssertTrue(app.buttons["Tambah ke Google Kalender"].waitForExistence(timeout: 12))
        button("Wisuda").tap()
        XCTAssertTrue(button("Wisuda").isSelected)
        keep("kalender-akademik")
    }

    func testALooseClassFindsItsCourse() {
        start()
        app.buttons["Daftar"].tap()
        let loose = button("belum terhubung")
        XCTAssertTrue(loose.waitForExistence(timeout: 12))
        while !loose.isHittable { app.swipeUp() }
        loose.tap()
        XCTAssertTrue(app.buttons["Tidak ada di SIKOLA"].waitForExistence(timeout: 12))
        keep("kalender-hubungkan")
        // On a wide iPad the timetable behind the sheet names the same course, after its hour.
        app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Hidrologi Terapan")).firstMatch.tap()
        XCTAssertTrue(button("belum terhubung").waitForNonExistence(timeout: 12))
    }

    func testADeadlineOpensItsTask() {
        start()
        button("Tenggat, Praktikum Lapangan").tap()
        XCTAssertTrue(app.staticTexts["Logbook pekan 3"].firstMatch.waitForExistence(timeout: 12))
        XCTAssertTrue(app.buttons["Pilihan lainnya"].waitForExistence(timeout: 12))
        keep("kalender-tugas")
    }

    func testWaiting() {
        start("memuat")
        keep("kalender-memuat")
        app.buttons["Daftar"].tap()
        keep("kalender-memuat-daftar")
    }
}
