import XCTest

/// "Selamat datang kembali", after 17 days in which Sulo was not opened.
@MainActor
final class WelcomeTests: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() async throws { continueAfterFailure = false; await turn() }

    private func open(_ word: String, _ more: [String] = []) {
        app.launchArguments = ["-jam", "2026-12-25T10:00", "-kembali", word] + more
        app.launch()
    }

    private func keep(_ name: String, after wait: Double = 0.9) {
        Thread.sleep(forTimeInterval: wait)
        let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        shot.name = name
        shot.lifetime = .keepAlways
        add(shot)
    }

    private func see(_ words: String) { XCTAssertTrue(app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", words)).firstMatch.waitForExistence(timeout: 20), words) }
    /// The page underneath may have a button of the same name.
    private func tapInFront(_ name: String) {
        for _ in 0..<20 {
            if let button = app.buttons.matching(identifier: name).allElementsBoundByIndex.first(where: \.isHittable) { return button.tap() }
            Thread.sleep(forTimeInterval: 0.4)
        }
        XCTFail(name)
    }
    private func gone() { XCTAssertTrue(app.staticTexts["Selamat datang kembali"].waitForNonExistence(timeout: 12)) }

    func testWhatCameLeadsToKabar() {
        open("kabar")
        see("Sulo istirahat sejak 22 Desember")
        see("3 tugas dan 2 nilai baru")
        see("1 tugas terlambat")
        keep("kembali-kabar")
        app.buttons["Lihat kabar"].tap()
        gone()
        see("Tandai dibaca")
        keep("kembali-ke-kabar")
    }

    func testOnlyLateLeadsToTasks() {
        open("terlambat")
        see("1 tugas terlambat")
        keep("kembali-terlambat")
        tapInFront("Lihat tugas")
        gone()
        see("Refleksi mingguan")
        keep("kembali-ke-tugas")
    }

    func testTheOtherEnds() {
        open("tenang")
        see("Tidak ada yang terlewat")
        keep("kembali-tenang")
        tapInFront("Mulai")
        gone()
        open("putus")
        see("Yang baru menyusul saat tersambung")
        keep("kembali-putus")
        open("masuk", ["-keadaan", "sikola-habis"])
        see("Masuk lagi untuk melihat yang baru")
        keep("kembali-masuk")
        app.buttons["Masuk ke SIKOLA"].tap()
        gone()
        keep("kembali-ke-masuk", after: 1.6)
    }

    func testItCanBeClosedWhileReading() {
        open("membaca")
        see("Sulo istirahat")
        keep("kembali-membaca", after: 2)
        app.buttons["Tutup"].firstMatch.tap()
        gone()
        open("")
        XCTAssertTrue(app.wait(for: .runningForeground, timeout: 20))
        Thread.sleep(forTimeInterval: 2)
        XCTAssertFalse(app.staticTexts["Selamat datang kembali"].exists)
    }

    func testAnOldVersionGoesFirst() {
        open("kabar", ["-sulo", "wajib"])
        see("Sulo perlu diperbarui")
        keep("kembali-wajib", after: 4)
        app.buttons["Lihat data terakhir"].tap()
        see("3 tugas dan 2 nilai baru")
    }

    func testLargeLetters() {
        open("kabar", ["-teks", "sangat-besar"])
        see("1 tugas terlambat")
        keep("kembali-besar")
        open("membaca", ["-teks", "kecil"])
        keep("kembali-kecil", after: 3)
    }
}
