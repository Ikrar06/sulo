import XCTest

/// Kamu dan pengaturan: every page and sheet, and what a choice there changes elsewhere.
@MainActor
final class YouTests: XCTestCase {
    private let app = XCUIApplication()
    private var pad: Bool { UIDevice.current.userInterfaceIdiom == .pad }

    override func setUp() async throws { continueAfterFailure = false; await turn() }

    private func start(_ place: String = "kamu", _ state: String = "penuh", text: String = "biasa", clock: String = "2026-11-16T13:48") {
        app.launchArguments = ["-jam", clock, "-keadaan", state, "-tempat", place, "-teks", text]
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
    private func see(_ text: String) { XCTAssertTrue(words(text).waitForExistence(timeout: 20), text) }

    /// Scrolls the sheet at that side until the button can be touched.
    private func tap(_ words: String, at across: CGFloat = 0.5) {
        let all = app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@ AND (elementType == 9 OR elementType == 40 OR elementType == 41)", words))
        XCTAssertTrue(all.firstMatch.waitForExistence(timeout: 12), words)
        for _ in 0 ..< 6 {
            if let found = all.allElementsBoundByIndex.first(where: { $0.isHittable }) { return found.tap() }
            scroll(at: across)
        }
        XCTFail("cannot reach \(words)")
    }

    private func scroll(at across: CGFloat = 0.5) {
        app.coordinate(withNormalizedOffset: CGVector(dx: across, dy: 0.75)).press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: across, dy: 0.35)))
        Thread.sleep(forTimeInterval: 0.6)
    }

    /// On an iPad the list scrolls at the left and the page at the right.
    private var list: CGFloat { pad ? 0.2 : 0.5 }
    private var page: CGFloat { pad ? 0.75 : 0.5 }

    func testKamu() {
        start()
        see("Akun")
        keep("kamu")
        scroll(at: list)
        keep("kamu-tengah")
        scroll(at: list)
        scroll(at: list)
        keep("kamu-bawah")
    }

    func testFromTheCorner() {
        start("hari-ini")
        app.buttons["Kamu"].firstMatch.tap()
        see("Tampilan")
        keep("dari-pojok")
        guard !pad else { return }
        tap("Pengingat")
        see("Ingatkan aku")
        app.buttons["Kembali"].firstMatch.tap()
        see("Tampilan")
        app.buttons["Kembali"].firstMatch.tap()
        XCTAssertTrue(app.buttons["Kamu"].firstMatch.waitForExistence(timeout: 8))
    }

    func testPagesOne() { pages(["reminders", "lock", "send", "campus"]) }
    func testPagesTwo() { pages(["more", "help", "about", "privacy"]) }
    func testPagesThree() { pages(["sikola", "neosia", "sipakamase"]) }

    private func pages(_ names: [String]) {
        for name in names {
            start("kamu-\(name)")
            XCTAssertTrue(app.staticTexts.firstMatch.waitForExistence(timeout: 20))
            Thread.sleep(forTimeInterval: 1)
            keep("kamu-\(name)")
            if ["reminders", "help", "privacy"].contains(name) {
                scroll(at: page)
                keep("kamu-\(name)-bawah")
            }
        }
    }

    func testSheetsOfReminders() {
        start("kamu-reminders")
        see("Ingatkan aku")
        tap("Suara notifikasi", at: page)
        see("Bawaan perangkat")
        tap("Bawaan perangkat")
        keep("lembar-bunyi")
        app.buttons["Selesai"].tap()
        see("Bawaan perangkat")
        tap("Jam tenang", at: page)
        keep("lembar-tenang")
        app.buttons["Batal"].tap()
        tap("Jenis kabar", at: page)
        keep("lembar-jenis")
    }

    func testSheetsOfKamu() {
        start()
        app.buttons["Ubah profil"].firstMatch.tap()
        XCTAssertTrue(app.textFields.firstMatch.waitForExistence(timeout: 8))
        keep("lembar-profil")
        app.buttons["Batal"].tap()
        tap("Ukuran teks", at: list)
        see("Sangat besar")
        tap("Sangat besar")
        keep("lembar-teks")
        tap("Selesai")
        keep("kamu-sangat-besar")
    }

    func testTheme() {
        start()
        tap("Gelap", at: list)
        keep("tema-gelap")
        tap("Terang", at: list)
        keep("tema-terang")
    }

    func testSwitches() {
        start("kamu-lock")
        tap("Tampilkan nilai", at: page)
        keep("nilai-nyala")
        start("kamu-reminders")
        see("6 jam")
        let stage = app.buttons["6 jam"].firstMatch
        let before = stage.isSelected
        stage.tap()
        XCTAssertNotEqual(before, stage.isSelected)
    }

    func testLeaving() {
        start("kamu-sikola")
        tap("Putuskan SIKOLA", at: page)
        see("Keluar dan hapus data?")
        keep("lembar-keluar")
        app.buttons["Keluar dan hapus data"].firstMatch.tap()
        Thread.sleep(forTimeInterval: 1.2)
        keep("setelah-keluar")
        // Nothing is left, so the only way on is to connect again.
        see("Hubungkan akunmu")
    }

    func testDroppingNeosia() {
        start("kamu-neosia")
        tap("Putuskan NEOSIA", at: page)
        keep("lembar-putus")
        tap("Putuskan dan hapus")
        see("Hubungkan")
        keep("neosia-putus")
    }

    func testCardButtons() {
        start("kamu-more")
        XCTAssertTrue(app.buttons["Hapus"].firstMatch.waitForExistence(timeout: 20))
        XCTAssertFalse(app.buttons["Tutup"].exists)
        app.buttons["Hapus"].firstMatch.tap()
        see("Filenya tetap ada di SIKOLA")
        keep("lembar-hapus")
        // The one on the page is still there, behind the sheet.
        app.buttons.matching(identifier: "Hapus").allElementsBoundByIndex.first { $0.isHittable }?.tap()
        XCTAssertTrue(words("Belum ada").waitForExistence(timeout: 8))
        keep("materi-kosong")
    }

    func testStates() {
        start("hari-ini", "ditahan")
        XCTAssertTrue(app.buttons["Tutup"].firstMatch.waitForExistence(timeout: 20))
        keep("ditahan")
        app.buttons["Tutup"].firstMatch.tap()
        Thread.sleep(forTimeInterval: 0.6)
        XCTAssertFalse(app.buttons["Tutup"].firstMatch.exists)
        start("kamu-reminders", "ditahan")
        keep("reminders-ditahan")
        start("kamu", "habis")
        keep("kamu-habis")
        start("kamu", "panjang")
        keep("kamu-panjang")
        start(clock: "2026-11-16T21:15")
        keep("kamu-malam")
        start("kamu-reminders", clock: "2026-11-16T21:15")
        keep("reminders-malam")
    }

    func testLargestOne() { sizes("sangat-besar", ["kamu", "kamu-reminders", "hari-ini", "tugas"]) }
    func testLargestTwo() { sizes("sangat-besar", ["kuliah", "kalender", "studi", "kabar"]) }
    func testSmallest() { sizes("kecil", ["kamu", "kamu-reminders", "hari-ini", "tugas"]) }

    private func sizes(_ text: String, _ places: [String]) {
        for place in places {
            start(place, text: text)
            XCTAssertTrue(app.staticTexts.firstMatch.waitForExistence(timeout: 20))
            Thread.sleep(forTimeInterval: 1)
            keep("\(text)-\(place)")
        }
    }
}
