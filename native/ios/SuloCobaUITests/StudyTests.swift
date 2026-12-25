import XCTest

/// Nilai dan studi: covered until asked, the semesters, the simulation, and every way that leads there.
@MainActor
final class StudyTests: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() async throws { continueAfterFailure = false; await turn() }

    private func start(_ state: String = "penuh", place: String = "studi", clock: String = "2026-11-16T13:48") {
        app.launchArguments = ["-jam", clock, "-keadaan", state, "-tempat", place]
        app.launch()
    }

    private func keep(_ name: String) {
        Thread.sleep(forTimeInterval: 0.9)
        let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        shot.name = name
        shot.lifetime = .keepAlways
        add(shot)
    }

    private func words(_ words: String) -> XCUIElement { app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", words)).firstMatch }
    private func button(_ words: String) -> XCUIElement { app.buttons.matching(NSPredicate(format: "label CONTAINS %@", words)).firstMatch }
    private func tap(_ words: String) {
        XCTAssertTrue(button(words).waitForExistence(timeout: 12), words)
        // A simulator that has just started can call a button in plain sight "not hittable" at first.
        var found: XCUIElement?
        let end = Date.now.addingTimeInterval(5)
        repeat {
            found = app.buttons.matching(NSPredicate(format: "label CONTAINS %@", words)).allElementsBoundByIndex.first { $0.isHittable }
            if found == nil { Thread.sleep(forTimeInterval: 0.4) }
        } while found == nil && Date.now < end
        XCTAssertNotNil(found, words)
        found?.tap()
    }

    /// On an iPad each sheet scrolls by itself; `across` says which one is under the finger.
    private func scroll(at across: CGFloat) {
        let from = app.coordinate(withNormalizedOffset: CGVector(dx: across, dy: 0.8))
        from.press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: across, dy: 0.35)))
        Thread.sleep(forTimeInterval: 0.6)
    }

    func testCoveredUntilAsked() {
        start()
        XCTAssertTrue(words("IPK disembunyikan").waitForExistence(timeout: 20))
        XCTAssertFalse(words("nilai A minus").exists)
        keep("studi-tutup")
        tap("Tampilkan nilai")
        XCTAssertTrue(words("IPK 3,54").waitForExistence(timeout: 5))
        XCTAssertTrue(button("Semester 4, 22 SKS, IPS 3,70, IPK 3,54").isSelected)
        keep("studi-buka")
        button("Semester 2").tap()
        XCTAssertTrue(button("Semester 2").isSelected)
        app.swipeUp()
        keep("studi-tengah")
        app.swipeUp()
        app.swipeUp()
        keep("studi-bawah")
        tap("Sembunyikan nilai")
        XCTAssertFalse(words("nilai A minus").exists)
    }

    func testSheets() {
        start()
        tap("Tampilkan nilai")
        // On an iPad the plan is on the sheet beside the grades.
        let pad = UIDevice.current.userInterfaceIdiom == .pad
        for _ in 0 ..< 2 { if pad { scroll(at: 0.85) } else { app.swipeUp() } }
        if pad { keep("studi-rencana") }
        tap("Ditawarkan prodimu")
        XCTAssertTrue(app.buttons["Tutup"].waitForExistence(timeout: 8))
        keep("studi-tawaran")
        app.buttons["Tutup"].tap()
        guard !pad else { return }
        app.swipeUp()
        tap("Bisa diperbaiki")
        XCTAssertTrue(words("Soal mengulang").waitForExistence(timeout: 8))
        keep("studi-perbaiki")
    }

    func testSimulation() {
        start(place: "simulasi")
        tap("Tampilkan nilai")
        XCTAssertTrue(words("Pilih nilai untuk mulai").waitForExistence(timeout: 8))
        keep("simulasi-awal")
        tap("Nilai Mekanika Fluida")
        XCTAssertTrue(app.buttons["Pakai nilai ini"].waitForExistence(timeout: 8))
        XCTAssertFalse(app.buttons["Pakai nilai ini"].isEnabled)
        app.buttons["A"].tap()
        keep("simulasi-huruf")
        app.buttons["Pakai nilai ini"].tap()
        XCTAssertTrue(button("Nilai Mekanika Fluida, A").waitForExistence(timeout: 8))
        XCTAssertTrue(words("Naik 0,01 dari IPK sekarang").waitForExistence(timeout: 4))
        keep("simulasi-hasil")
        tap("Tambah mata kuliah")
        XCTAssertTrue(words("Atau coba mengulang").waitForExistence(timeout: 8))
        keep("simulasi-tambah")
        app.textFields.firstMatch.tap()
        app.textFields.firstMatch.typeText("Geologi\n")
        app.buttons["Tambah"].tap()
        XCTAssertTrue(button("Nilai Geologi, belum dipilih").waitForExistence(timeout: 8))
        if !button("Mulai ulang").isHittable { scroll(at: 0.85) }
        tap("Mulai ulang")
        XCTAssertTrue(button("Nilai Mekanika Fluida, belum dipilih").waitForExistence(timeout: 8))
        XCTAssertFalse(button("Nilai Geologi").exists)
    }

    func testOtherStates() {
        start("sepuluh")
        tap("Tampilkan nilai")
        keep("studi-sepuluh")
        start("kosong")
        XCTAssertTrue(words("Nilaimu belum masuk").waitForExistence(timeout: 20))
        keep("studi-kosong")
        start("memuat")
        XCTAssertTrue(words("Memuat nilai").waitForExistence(timeout: 20))
        keep("studi-memuat")
        start("panjang")
        tap("Tampilkan nilai")
        app.swipeUp()
        keep("studi-panjang")
        start(clock: "2026-11-16T21:15")
        tap("Tampilkan nilai")
        keep("studi-malam")
    }

    func testEveryWayThere() {
        let pad = UIDevice.current.userInterfaceIdiom == .pad
        start(place: "")
        XCTAssertTrue(words("Diperbarui 5 menit lalu").waitForExistence(timeout: 20))
        if !pad { app.swipeUp() }
        tap("Lihat semua, Studimu")
        XCTAssertTrue(words("IPK disembunyikan").waitForExistence(timeout: 8))
        XCTAssertTrue(words("Nilai dan studi").exists)
        keep("studi-dari-hari-ini")
        start(place: "kuliah")
        XCTAssertTrue(button("Nilai dan studi").waitForExistence(timeout: 20))
        if !button("Nilai dan studi").isHittable { app.swipeUp() }
        tap("Nilai dan studi")
        XCTAssertTrue(button("Tampilkan nilai").waitForExistence(timeout: 8))
        tap("Kembali")
        XCTAssertTrue(button("Nilai dan studi").waitForExistence(timeout: 8))
        start(place: "kabar")
        tap("Pembatalan mata kuliah")
        XCTAssertTrue(words("20 November").waitForExistence(timeout: 8))
        keep("kabar-ke-kalender")
        start(place: "kabar")
        XCTAssertTrue(button("Pembatalan mata kuliah").waitForExistence(timeout: 20))
        // An old row, near the end of the list; the iPad's own column shows fewer rows at a time.
        for _ in 0..<5 where !button("Nilai akhir").isHittable { if pad { scroll(at: 0.2) } else { app.swipeUp() } }
        tap("Nilai akhir")
        XCTAssertTrue(button("Tampilkan nilai").waitForExistence(timeout: 8))
        keep("kabar-ke-studi")
    }
}
