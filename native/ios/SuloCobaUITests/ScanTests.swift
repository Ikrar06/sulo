import XCTest

/// Pindai presensi. A simulator has no camera, so the trial's own made-up code stands in for one.
@MainActor
final class ScanTests: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() async throws { continueAfterFailure = false; await turn() }

    private func start(_ play: String, place: String = "kuliah") {
        app.launchArguments = ["-jam", "2026-11-16T13:07", "-keadaan", "kelas", "-tempat", place, "-pindai", play]
        app.launch()
    }

    private func keep(_ name: String) {
        let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        shot.name = name
        shot.lifetime = .keepAlways
        add(shot)
    }

    private func words(_ words: String) -> XCUIElement { app.staticTexts.matching(NSPredicate(format: "label CONTAINS %@", words)).firstMatch }

    private func press(_ label: String) {
        let button = app.buttons[label].firstMatch
        XCTAssertTrue(button.waitForExistence(timeout: 20), label)
        button.tap()
    }

    /// The sheet's button: the page behind it has one of the same name, higher up.
    private func typeCode() {
        app.buttons.matching(identifier: "Masukkan kode").allElementsBoundByIndex.max { $0.frame.minY < $1.frame.minY }?.tap()
    }

    private func see(_ text: String, _ name: String) {
        XCTAssertTrue(words(text).waitForExistence(timeout: 12), text)
        // A sheet takes a moment to arrive.
        Thread.sleep(forTimeInterval: 0.9)
        keep(name)
    }

    func testTheFirstTimeExplainsAndWithoutACameraTheCodeCanBeTyped() {
        start("")
        press("Pindai QR")
        see("Pindai presensi lewat Sulo", "pindai-pertama")
        press("Lanjut")
        see("Kameranya tidak bisa dibuka", "pindai-tanpa-kamera")
        typeCode()
        see("Kode untuk kelas apa?", "pindai-kelas")
        XCTAssertTrue(app.staticTexts["Sekarang"].exists)
        app.buttons.matching(NSPredicate(format: "label CONTAINS 'Mekanika Fluida'")).allElementsBoundByIndex.last?.tap()
        XCTAssertTrue(app.alerts.firstMatch.waitForExistence(timeout: 6))
    }

    func testLookingAndClosing() {
        start("cari")
        press("Pindai QR")
        see("Arahkan kamera", "pindai-cari")
        press("Perbesaran 5 kali")
        XCTAssertTrue(app.buttons["Perbesaran 5 kali"].isSelected)
        keep("pindai-zoom")
        press("Tutup")
        XCTAssertTrue(app.buttons["Pindai QR"].firstMatch.waitForExistence(timeout: 6))
        XCTAssertFalse(words("Arahkan kamera").exists)
    }

    func testAnotherCodeIsRefused() {
        start("bukan")
        press("Pindai QR")
        XCTAssertTrue(words("Ini bukan kode presensi SIKOLA").waitForExistence(timeout: 8))
        keep("pindai-bukan")
        XCTAssertTrue(words("Arahkan kamera").waitForExistence(timeout: 6))
    }

    func testWaitingForSikola() {
        start("lama")
        press("Pindai QR")
        see("Mengecek di SIKOLA", "pindai-tunggu")
        Thread.sleep(forTimeInterval: 2)
        keep("pindai-tunggu-2")
        press("Tutup")
        XCTAssertTrue(app.buttons["Pindai QR"].firstMatch.waitForExistence(timeout: 6))
    }

    func testRecordedReachesToday() {
        start("tercatat", place: "")
        press("Pindai QR")
        XCTAssertTrue(app.staticTexts["Presensi berhasil"].waitForExistence(timeout: 12))
        keep("pindai-tercatat")
        Thread.sleep(forTimeInterval: 3)
        keep("pindai-tercatat-2")
        press("Selesai")
        see("Presensi tercatat", "pindai-hari-ini")
    }

    /// The lecturer took it under a meeting of an earlier week: found because it changed, and told with its date.
    func testAMeetingOfAnotherWeek() {
        start("pekan")
        press("Pindai QR")
        XCTAssertTrue(words("Hadir di pertemuan 2 November").waitForExistence(timeout: 14))
        Thread.sleep(forTimeInterval: 3)
        keep("pindai-pekan")
    }

    /// For a recording: SULO_LAMBAT times as slow.
    func testFilmTheMoment() throws {
        guard let slow = ProcessInfo.processInfo.environment["SULO_LAMBAT"].flatMap(Double.init) else { throw XCTSkip("only when filming") }
        app.launchArguments = ["-jam", ProcessInfo.processInfo.environment["SULO_JAM"] ?? "2026-11-16T13:07", "-keadaan", "kelas", "-tempat", "kuliah", "-pindai", "tercatat", "-lambat", "\(Int(slow))"]
        app.launch()
        press("Pindai QR")
        XCTAssertTrue(app.buttons["Selesai"].waitForExistence(timeout: 60))
        Thread.sleep(forTimeInterval: 2 * slow)
    }

    func testAbsentDoesNotCheer() {
        start("alpa")
        press("Pindai QR")
        see("Tercatat tidak hadir", "pindai-alpa")
    }

    func testNotSeenLeadsToTheClasses() {
        start("belum")
        press("Pindai QR")
        see("Kehadiranmu belum terlihat", "pindai-belum")
        press("Pindai lagi")
        XCTAssertTrue(words("Arahkan kamera").waitForExistence(timeout: 6))
        XCTAssertTrue(words("Kehadiranmu belum terlihat").waitForExistence(timeout: 12))
        typeCode()
        XCTAssertTrue(words("Kode untuk kelas apa?").waitForExistence(timeout: 6))
    }

    func testASessionThatIsOver() {
        start("keluar")
        press("Pindai QR")
        see("Masuk lagi ke SIKOLA", "pindai-keluar")
        app.swipeDown(velocity: .fast)
        XCTAssertTrue(app.buttons["Pindai QR"].firstMatch.waitForExistence(timeout: 6))
    }
}
