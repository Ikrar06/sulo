import XCTest

/// The way in: from the opening to the student's own page, what can go wrong on it, and the lock.
@MainActor
final class EntryTests: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() async throws { continueAfterFailure = false; await turn() }

    private func start(_ place: String?, _ state: String = "baru", text: String = "biasa", more: [String] = []) {
        app.launchArguments = ["-jam", "2026-11-16T09:41", "-keadaan", state, "-teks", text] + (place.map { ["-tempat", $0] } ?? []) + more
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

    private func press(_ label: String) {
        let button = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", label)).firstMatch
        XCTAssertTrue(button.waitForExistence(timeout: 20), label)
        button.tap()
    }

    /// The introduction does not scroll: a button below the screen could not be reached at all.
    private func onScreen(_ label: String) {
        let button = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", label)).firstMatch
        XCTAssertTrue(button.waitForExistence(timeout: 20), label)
        XCTAssertTrue(app.frame.contains(button.frame), "\(label) \(button.frame)")
    }

    func testTheWholeWayIn() {
        start(nil)
        see("Semua tenggat, satu tempat")
        Thread.sleep(forTimeInterval: 1.2)
        keep("kenal-1")
        onScreen("Lanjut")
        press("Lanjut")
        see("Diingatkan sebelum terlambat")
        Thread.sleep(forTimeInterval: 1.2)
        keep("kenal-2")
        press("Lanjut")
        see("Datamu tetap di")
        Thread.sleep(forTimeInterval: 1.2)
        keep("kenal-3")
        press("Mulai")
        see("Hubungkan akunmu")
        keep("akun")
        press("Masuk")
        see("Halaman SIKOLA yang asli")
        keep("halaman-resmi")
        press("Anggap sudah masuk")
        see("Terhubung")
        keep("akun-terhubung")
        press("Lanjut")
        see("Pantau yang mana?")
        keep("matkul")
        press("Lanjut dengan")
        see("Mau dipanggil apa?")
        keep("panggilan")
        press("Lewati")
        see("Tulisannya sudah pas?")
        keep("huruf")
        press("Lanjut")
        see("Mau diingatkan?")
        keep("pengingat")
        press("Nanti saja")
        see("Semua siap")
        Thread.sleep(forTimeInterval: 1)
        keep("siap")
        press("Buka Sulo")
        XCTAssertTrue(app.buttons["Kamu"].firstMatch.waitForExistence(timeout: 12))
        keep("hari-ini")
    }

    /// Nothing is checked beyond the way itself: for recording it, at the pace of someone who reads along.
    func testFilm() throws {
        try XCTSkipUnless(ProcessInfo.processInfo.environment["SULO_FILM"] == "1", "only when it is recorded")
        XCUIDevice.shared.press(.home)
        Thread.sleep(forTimeInterval: 2)
        start(nil)
        for (text, wait, button) in [
            ("Semua tenggat, satu tempat", 2.2, "Lanjut"), ("Diingatkan sebelum terlambat", 2.6, "Lanjut"), ("Datamu tetap di", 2.4, "Mulai"),
            ("Hubungkan akunmu", 1.6, "Masuk"), ("Halaman SIKOLA yang asli", 1.2, "Anggap sudah masuk"), ("Terhubung", 1.8, "Lanjut"),
            ("Pantau yang mana?", 1.6, "Lanjut dengan"),
            ("Mau dipanggil apa?", 1.4, "Lewati"), ("Tulisannya sudah pas?", 1.6, "Lanjut"), ("Mau diingatkan?", 1.6, "Nanti saja"), ("Semua siap", 3, "Buka Sulo"),
        ] {
            see(text)
            Thread.sleep(forTimeInterval: wait)
            press(button)
        }
        Thread.sleep(forTimeInterval: 3)
    }

    func testWhyItIsSafe() {
        start("masuk-accounts")
        press("Kenapa aman?")
        see("Tidak ada server Sulo")
        keep("aman")
        press("Baca kebijakan privasi")
        keep("kebijakan")
    }

    func testNothingCameIn() {
        start("masuk-preparing", "baru-gagal")
        see("Datanya belum berhasil diambil")
        keep("gagal")
        press("Lanjut tanpa data")
        XCTAssertFalse(app.buttons["Coba lagi"].waitForExistence(timeout: 2))
    }

    func testNeosiaIsAskedFor() {
        start("kamu-neosia", "tanpa-neosia")
        press("Hubungkan")
        see("Sulo hanya membaca")
        keep("persetujuan")
        press("Masuk di NEOSIA")
        press("Anggap sudah masuk")
        see("Mau kunci Sulo juga?")
        keep("tawaran-kunci")
        press("Nanti saja")
    }

    /// Whoever signs in again is someone else: nothing of the one before goes until that is said.
    func testAnotherStudentSignsIn() {
        start("kamu", "sikola-habis")
        press("Masuk lagi")
        press("Anggap masuk dengan akun lain")
        see("Ini akun yang berbeda")
        keep("akun-lain")
        press("Pakai akun ini")
        see("Pantau yang mana?")
        keep("akun-lain-mulai")
    }

    func testUnderTheLockNothingIsRead() {
        start(nil, "penuh", more: ["-kunci", "nyala"])
        see("Sulo terkunci")
        XCTAssertFalse(app.buttons["Kamu"].isHittable)
        keep("terkunci")
    }

    func testLargestLetters() {
        let title = "Hubungkan akunmu"
        start("masuk-accounts")
        see(title)
        let usual = app.staticTexts[title].frame.height
        for place in ["deadlines", "accounts", "courses", "reminders", "ready"] {
            start("masuk-" + place, text: "sangat-besar")
            Thread.sleep(forTimeInterval: 2)
            // Without this the pictures could be of the usual letters, and nobody would notice.
            if place == "accounts" { XCTAssertGreaterThan(app.staticTexts[title].frame.height, usual * 1.1) }
            keep("besar-" + place)
            if place == "deadlines" { onScreen("Lanjut") }
        }
    }
}
