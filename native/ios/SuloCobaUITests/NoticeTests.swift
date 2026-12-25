import XCTest

/// Trouble, messages from Sulo and new versions, each opened directly.
@MainActor
final class NoticeTests: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() async throws { continueAfterFailure = false; await turn() }

    private func open(_ word: String, at hour: String = "12:25", _ more: [String] = []) {
        app.launchArguments = ["-jam", "2026-11-16T\(hour)", "-sulo", word] + more
        app.launch()
    }

    private func keep(_ name: String) {
        Thread.sleep(forTimeInterval: 0.9)
        let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        shot.name = name
        shot.lifetime = .keepAlways
        add(shot)
    }

    private func see(_ words: String) { XCTAssertTrue(app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", words)).firstMatch.waitForExistence(timeout: 20), words) }
    private func tap(_ words: String) {
        let button = app.buttons.matching(NSPredicate(format: "label CONTAINS %@", words)).firstMatch
        XCTAssertTrue(button.waitForExistence(timeout: 20), words)
        button.tap()
    }

    func testAMessageIsReadAndClosed() {
        open("gangguan")
        see("SIKOLA sedang bermasalah")
        keep("gangguan")
        tap("SIKOLA sedang bermasalah")
        see("Pesan dari Sulo")
        keep("pesan")
        tap("Tutup pesan ini")
        XCTAssertTrue(app.staticTexts["Banyak yang tidak bisa masuk"].waitForNonExistence(timeout: 12))
        XCTAssertFalse(app.buttons.matching(NSPredicate(format: "label CONTAINS 'Banyak yang tidak bisa masuk'")).firstMatch.exists)
    }

    func testTroubleStandsOnTheSky() {
        open("sulit-siaran")
        tap("Baca penjelasan dari Sulo")
        see("Pesan dari Sulo")
        open("perlu-sikola")
        see("Buka SIKOLA")
        keep("perlu-sikola")
        open("tanpa-koneksi", at: "13:48")
        see("Presensi")
        see("Tidak ada koneksi")
        keep("kelas-tanpa-koneksi")
    }

    func testAnOldVersionMustGo() {
        open("wajib")
        see("Sulo perlu diperbarui")
        keep("wajib")
        tap("Kirim tautan ke laptop")
        let share = app.descendants(matching: .any).matching(NSPredicate(format: "identifier CONTAINS 'ActivityListView' OR label CONTAINS 'sulo.ikrar.dev'")).firstMatch
        XCTAssertTrue(share.waitForExistence(timeout: 25), "the system's sheet over the gate")
        keep("wajib-kirim")
        open("wajib")
        tap("Lihat data terakhir")
        see("Ini data terakhirmu")
        keep("wajib-data")
        tap("Ini data terakhirmu")
        see("Kirim tautan ke laptop")
    }

    func testANewVersionCanWait() {
        open("versi-batas")
        tap("Perbarui")
        see("Perbarui sebelum")
        keep("batas")
        open("versi")
        see("sudah tersedia")
        keep("versi")
        tap("Lihat")
        tap("Nanti saja")
        XCTAssertTrue(app.staticTexts["Boleh diperbarui nanti"].waitForNonExistence(timeout: 12))
    }

    func testWhatIsNewComesOnce() {
        open("diperbarui")
        see("Mulai pakai")
        keep("baru")
        tap("Mulai pakai")
        XCTAssertTrue(app.buttons["Mulai pakai"].waitForNonExistence(timeout: 12))
    }

    func testAnotherSky() {
        for (place, name) in [("hari-ini", "tema-hari"), ("tugas", "tema-tugas"), ("kuliah", "tema-kuliah")] {
            open("", at: "12:25", ["-tema", "contoh", "-tempat", place])
            XCTAssertTrue(app.wait(for: .runningForeground, timeout: 20))
            keep(name)
        }
    }
}
