import XCTest

/// Kabar: what happened, its filters, and where each row leads.
@MainActor
final class NewsTests: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() async throws { continueAfterFailure = false; await turn() }

    private func start(_ state: String = "penuh", place: String = "kabar", clock: String = "2026-11-16T13:48") {
        app.launchArguments = ["-jam", clock, "-keadaan", state, "-tempat", place]
        app.launch()
    }

    private func keep(_ name: String) {
        Thread.sleep(forTimeInterval: 0.6)
        let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        shot.name = name
        shot.lifetime = .keepAlways
        add(shot)
    }

    private func words(_ words: String) -> XCUIElement { app.staticTexts.matching(NSPredicate(format: "label CONTAINS %@", words)).firstMatch }
    private func button(_ words: String) -> XCUIElement { app.buttons.matching(NSPredicate(format: "label CONTAINS %@", words)).firstMatch }
    private func tap(_ words: String) {
        XCTAssertTrue(button(words).waitForExistence(timeout: 12), words)
        button(words).tap()
    }

    /// On an iPad the course behind the sheet has buttons with the same names; only the sheet's can be tapped.
    private func tapOnSheet(_ name: String) {
        let found = app.buttons.matching(identifier: name).allElementsBoundByIndex.first { $0.isHittable }
        XCTAssertNotNil(found, name)
        found?.tap()
    }

    func testTheListAndMarkingAll() {
        start()
        XCTAssertTrue(words("3 baru, diperbarui 5 menit lalu").waitForExistence(timeout: 20))
        keep("kabar-daftar")
        tap("Tandai dibaca")
        XCTAssertTrue(words("Diperbarui 5 menit lalu").waitForExistence(timeout: 5))
        XCTAssertFalse(button("Tandai dibaca").exists)
        keep("kabar-dibaca")
    }

    func testSwipeToReadAndBack() {
        start()
        XCTAssertTrue(words("3 baru").waitForExistence(timeout: 20))
        button("Nilai kuis pekan 4").swipeLeft(velocity: .slow)
        tap("Dibaca")
        XCTAssertTrue(words("2 baru").waitForExistence(timeout: 5))
        keep("kabar-geser")
        app.buttons["Urungkan"].tap()
        XCTAssertTrue(words("3 baru").waitForExistence(timeout: 5))
    }

    /// The row leaves Hari ini, the next one takes its place, and "Urungkan" brings it back.
    func testSwipeOnToday() {
        start(place: "")
        let row = button("Nilai kuis pekan 4")
        XCTAssertTrue(app.staticTexts.firstMatch.waitForExistence(timeout: 20))
        // On an iPad the sheet at the right scrolls by itself. The news stands last on the page.
        let across = UIDevice.current.userInterfaceIdiom == .pad ? 0.75 : 0.5
        for _ in 0 ..< 6 {
            app.coordinate(withNormalizedOffset: CGVector(dx: across, dy: 0.75)).press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: across, dy: 0.25)))
        }
        keep("kabar-hari-ini")
        // By its place: on the iPad XCTest takes a row of a list inside a scrolling page for off the screen.
        let place = app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: row.frame.midX, dy: row.frame.midY))
        place.press(forDuration: 0.05, thenDragTo: place.withOffset(CGVector(dx: -130, dy: 0)), withVelocity: .slow, thenHoldForDuration: 0.1)
        keep("kabar-hari-ini-geser")
        let read = button("Dibaca")
        XCTAssertTrue(read.waitForExistence(timeout: 5))
        app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: read.frame.midX, dy: read.frame.midY)).tap()
        XCTAssertTrue(row.waitForNonExistence(timeout: 5))
        keep("kabar-hari-ini-dibaca")
        app.buttons["Urungkan"].tap()
        XCTAssertTrue(row.waitForExistence(timeout: 5))
    }

    func testFilters() {
        start()
        XCTAssertTrue(words("3 baru").waitForExistence(timeout: 20))
        // "Jenis" where the panel is too thin for the whole name.
        tap(button("Semua jenis").exists ? "Semua jenis" : "Jenis")
        XCTAssertTrue(words("Saring kabar").waitForExistence(timeout: 8))
        keep("kabar-saring")
        tapOnSheet("Nilai")
        tapOnSheet("Statistika")
        tapOnSheet("Tampilkan")
        XCTAssertTrue(words("Belum ada kabar nilai dari Statistika.").waitForExistence(timeout: 8))
        keep("kabar-tidak-cocok")
        tap("Hapus saringan")
        XCTAssertTrue(words("Pekan lalu").waitForExistence(timeout: 8) || button("Modul 6").exists)
    }

    func testNotices() {
        start()
        tap("Notifikasi kabar")
        XCTAssertTrue(words("Yang dimatikan tetap bisa dibaca di Kabar.").waitForExistence(timeout: 8))
        app.switches.firstMatch.tap()
        keep("kabar-notifikasi")
        app.buttons["Selesai"].tap()
    }

    func testWhatRowsOpen() {
        start()
        tap("Kelas Jumat pindah ruang")
        XCTAssertTrue(words("Dr. Contoh Empat").waitForExistence(timeout: 8))
        keep("kabar-pengumuman")
        start()
        tap("Nilai kuis pekan 4")
        XCTAssertTrue(words("Nilai disembunyikan").waitForExistence(timeout: 8))
        keep("kabar-ke-nilai")
        start()
        tap("Dosen memberi komentar")
        XCTAssertTrue(words("Sudah dinilai").waitForExistence(timeout: 8))
        keep("kabar-ke-tugas")
    }

    func testOtherStates() {
        start("memuat")
        XCTAssertTrue(button("uliah").waitForExistence(timeout: 20))
        keep("kabar-memuat")
        start("kosong")
        XCTAssertTrue(words("Belum ada kabar").waitForExistence(timeout: 20))
        keep("kabar-kosong")
        start("panjang")
        XCTAssertTrue(button("uliah").waitForExistence(timeout: 20))
        keep("kabar-panjang")
        start(clock: "2026-11-16T21:15")
        XCTAssertTrue(button("uliah").waitForExistence(timeout: 20))
        keep("kabar-malam")
    }

    func testFromTodayAndBack() {
        start(place: "")
        XCTAssertTrue(words("Diperbarui 5 menit lalu").waitForExistence(timeout: 20))
        keep("kabar-hari-ini")
        tap("Kabar terbaru, ada yang baru")
        XCTAssertTrue(words("3 baru").waitForExistence(timeout: 8))
        if button("Tutup kabar").exists { button("Tutup kabar").tap() } else { app.buttons["Hari ini"].firstMatch.tap() }
        XCTAssertTrue(words("Sedang berlangsung").waitForExistence(timeout: 8))
        start(place: "tugas")
        XCTAssertTrue(words("Diperbarui 5 menit lalu").waitForExistence(timeout: 20))
        keep("kabar-tugas")
    }
}
