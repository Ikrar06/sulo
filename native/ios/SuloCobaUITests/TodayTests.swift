import XCTest

/// Hari ini: what leads the page at each hour, and where its buttons go.
@MainActor
final class TodayTests: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() async throws { continueAfterFailure = false; await turn() }

    private func start(_ clock: String, _ state: String = "penuh", place: String = "") {
        app.launchArguments = ["-jam", clock, "-keadaan", state, "-tempat", place]
        app.launch()
    }

    private func keep(_ name: String) {
        let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        shot.name = name
        shot.lifetime = .keepAlways
        add(shot)
    }

    private func words(_ words: String) -> XCUIElement { app.staticTexts.matching(NSPredicate(format: "label CONTAINS %@", words)).firstMatch }
    private func button(_ words: String) -> XCUIElement { app.buttons.matching(NSPredicate(format: "label CONTAINS %@", words)).firstMatch }

    private func scroll(to element: XCUIElement) {
        for _ in 0 ..< 8 where !element.isHittable { app.swipeUp(velocity: .slow) }
    }

    func testARunningClass() {
        start("2026-11-16T13:48")
        XCTAssertTrue(words("Sedang berlangsung").waitForExistence(timeout: 20))
        XCTAssertTrue(app.buttons["Pindai QR"].exists)
        keep("hari-kelas")
        app.swipeUp(velocity: .slow)
        keep("hari-gulir-1")
        app.swipeUp(velocity: .slow)
        keep("hari-gulir-2")
        app.swipeUp()
        app.swipeUp()
        keep("hari-gulir-3")
    }

    func testTheHours() {
        for (name, clock, state, chip) in [
            ("hari-sebentar", "2026-11-16T12:25", "penuh", "35 menit lagi"), ("hari-pagi", "2026-11-16T09:00", "penuh", "Kelas berikutnya"),
            ("hari-sore", "2026-11-16T15:55", "penuh", "Kelas hari ini selesai"), ("hari-malam", "2026-11-16T21:15", "penuh", "Kelas hari ini selesai"),
        ] {
            start(clock, state)
            XCTAssertTrue(words(chip).waitForExistence(timeout: 20), name)
            keep(name)
        }
    }

    func testOtherDays() {
        for (name, clock, state, chip) in [
            ("hari-bebas", "2026-11-16T10:05", "bebas", "Hari tanpa kelas"), ("hari-libur", "2026-08-17T09:10", "libur", "Hari libur"),
            ("hari-tanpa-neosia", "2026-11-16T10:05", "tanpa-neosia", "Tenggat terdekat"), ("hari-krs", "2027-01-04T10:05", "krs", "KRS sudah dibuka"),
            ("hari-kosong", "2026-11-16T10:05", "kosong", "Hari tanpa kelas"),
        ] {
            start(clock, state)
            XCTAssertTrue(words(chip).waitForExistence(timeout: 20), name)
            keep(name)
        }
        start("2026-11-16T13:48", "memuat")
        XCTAssertTrue(words("Belum selesai").waitForExistence(timeout: 20))
        keep("hari-memuat")
    }

    func testTheNightOverEveryPage() {
        for place in ["tugas", "kalender", "kuliah"] {
            start("2026-11-16T21:15", place: place)
            XCTAssertTrue(app.buttons["Kamu"].waitForExistence(timeout: 20))
            keep("malam-\(place)")
        }
        app.buttons.matching(NSPredicate(format: "label CONTAINS 'tidak dipantau'")).firstMatch.tap()
        XCTAssertTrue(words("Tidak dipantau").waitForExistence(timeout: 12))
        keep("malam-lainnya")
    }

    func testGradesStayCovered() {
        start("2026-11-16T13:48")
        let eye = app.buttons["Tampilkan IPK dan MKPK"]
        XCTAssertTrue(eye.waitForExistence(timeout: 20))
        XCTAssertFalse(words("3,54").exists)
        scroll(to: eye)
        eye.tap()
        XCTAssertTrue(words("3,54").waitForExistence(timeout: 12))
        keep("hari-ipk")
        app.buttons["Sembunyikan IPK dan MKPK"].tap()
        XCTAssertTrue(words("3,54").waitForNonExistence(timeout: 12))
    }

    func testADayOpensTheCalendar() {
        start("2026-11-16T13:48")
        let day = button("Rabu 18")
        XCTAssertTrue(day.waitForExistence(timeout: 20))
        scroll(to: day)
        day.tap()
        XCTAssertTrue(words("Rabu, 18 November").waitForExistence(timeout: 12))
        keep("hari-ke-kalender")
    }

    func testTheCardHandsIn() {
        start("2026-11-16T15:55")
        XCTAssertTrue(app.buttons["Kumpulkan"].waitForExistence(timeout: 20))
        app.buttons["Lihat tugas"].tap()
        XCTAssertTrue(app.buttons["Pilihan lainnya"].waitForExistence(timeout: 12))
        keep("hari-ke-tugas")
        start("2026-11-16T15:55")
        app.buttons["Kumpulkan"].tap()
        // The system's own file picker, or its place in it.
        XCTAssertTrue(app.navigationBars.firstMatch.waitForExistence(timeout: 20) || app.buttons["Cancel"].waitForExistence(timeout: 5))
        keep("hari-kumpulkan")
    }

    func testATickLeavesThePage() {
        start("2026-11-16T13:48")
        let tick = app.buttons["Tandai Refleksi mingguan selesai"]
        XCTAssertTrue(tick.waitForExistence(timeout: 20))
        scroll(to: tick)
        tick.tap()
        XCTAssertTrue(tick.waitForNonExistence(timeout: 12))
    }

    /// The phone asks for very large letters: Sulo grows one step, and all the way only when the student chose that.
    func testLargeWords() {
        for (name, extra) in [("teks-hp-besar", [String]()), ("besar", ["-teks", "ikuti"])] {
            app.launchArguments = ["-jam", "2026-11-16T13:48", "-UIPreferredContentSizeCategoryName", "UICTContentSizeCategoryAccessibilityL"] + extra
            app.launch()
            XCTAssertTrue(words("Sedang berlangsung").waitForExistence(timeout: 20))
            keep("\(name)-1")
            for i in 2 ... 5 {
                app.swipeUp(velocity: .slow)
                keep("\(name)-\(i)")
            }
        }
    }
}
