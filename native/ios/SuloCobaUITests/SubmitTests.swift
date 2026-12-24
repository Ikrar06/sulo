import XCTest

/// Handing in, with a made-up file and a made-up SIKOLA: from the button to "Terkumpul", and what may stand in the way.
@MainActor
final class SubmitTests: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() async throws {
        continueAfterFailure = false
        await turn()
    }

    private func start(_ play: String, press: Bool = true) {
        app.launchArguments = ["-kiriman", play]
        app.launch()
        let task = app.staticTexts["Laporan praktikum aliran pipa"].firstMatch
        XCTAssertTrue(task.waitForExistence(timeout: 20))
        task.tap()
        guard press else { return }
        let button = app.buttons["Pilih file dan kumpulkan"]
        XCTAssertTrue(button.waitForExistence(timeout: 12))
        button.tap()
    }

    private func keep(_ name: String) {
        let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        shot.name = name
        shot.lifetime = .keepAlways
        add(shot)
    }

    func testAFileArrives() {
        start("lancar")
        XCTAssertTrue(app.staticTexts["Kumpulkan file ini?"].waitForExistence(timeout: 12))
        let send = app.buttons["Kirim ke SIKOLA"]
        XCTAssertTrue(send.waitForExistence(timeout: 12))
        keep("kumpul-konfirmasi")
        send.tap()
        XCTAssertTrue(app.staticTexts["Terkumpul"].waitForExistence(timeout: 12))
        // The first touch only brings everything there; after it the buttons work.
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.3)).tap()
        Thread.sleep(forTimeInterval: 1.5)
        keep("kumpul-terkumpul")
        app.buttons["Kembali ke Tugas"].tap()
        XCTAssertTrue(app.staticTexts["Tugas"].firstMatch.waitForExistence(timeout: 12))
        XCTAssertFalse(app.staticTexts["Terkumpul"].exists)
    }

    func testSeveralKindsGoTogether() {
        start("lima")
        XCTAssertTrue(app.staticTexts["Kumpulkan 5 file ini?"].waitForExistence(timeout: 12))
        let send = app.buttons["Kirim ke SIKOLA"]
        XCTAssertTrue(send.waitForExistence(timeout: 12))
        keep("kumpul-lima-konfirmasi")
        app.buttons["Hapus laporan-aliran-pipa.pdf dari daftar"].tap()
        XCTAssertTrue(app.staticTexts["Kumpulkan 4 file ini?"].waitForExistence(timeout: 12))
        XCTAssertTrue(app.staticTexts["Masih bisa 1 lagi"].firstMatch.waitForExistence(timeout: 12))
        keep("kumpul-empat-konfirmasi")
        XCTAssertTrue(send.waitForExistence(timeout: 12))
        send.tap()
        XCTAssertTrue(app.staticTexts["Terkumpul"].waitForExistence(timeout: 20))
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.3)).tap()
        Thread.sleep(forTimeInterval: 1.5)
        keep("kumpul-lima-terkumpul")
    }

    func testACutOffFileAsksToLookFirst() {
        start("putus")
        let send = app.buttons["Kirim ke SIKOLA"]
        XCTAssertTrue(send.waitForExistence(timeout: 12))
        send.tap()
        XCTAssertTrue(app.staticTexts["Belum pasti terkirim"].waitForExistence(timeout: 12))
        keep("kumpul-putus")
        app.buttons["Kirim lagi"].tap()
        // Nothing arrived the first time, so it is asked about again and never sent by itself.
        XCTAssertTrue(send.waitForExistence(timeout: 12))
        send.tap()
        XCTAssertTrue(app.staticTexts["Terkumpul"].waitForExistence(timeout: 12))
    }

    func testAFileTooLargeIsNeverSent() {
        start("besar")
        XCTAssertTrue(app.staticTexts["File ini terlalu besar"].waitForExistence(timeout: 12))
        XCTAssertFalse(app.buttons["Kirim ke SIKOLA"].exists)
        keep("kumpul-terlalu-besar")
        app.buttons["Batal"].tap()
        XCTAssertTrue(app.buttons["Pilih file dan kumpulkan"].waitForExistence(timeout: 12))
    }

    /// Only for making a recording: "-lambat 6" stretches every moment, and nothing is touched on the way.
    func testFilmTheArrival() throws {
        guard let slow = ProcessInfo.processInfo.environment["SULO_LAMBAT"] else { throw XCTSkip("Hanya untuk merekam") }
        app.launchArguments = ["-kiriman", ProcessInfo.processInfo.environment["SULO_KIRIMAN"] ?? "lima", "-lambat", slow]
        if let way = ProcessInfo.processInfo.environment["SULO_CARA"] { app.launchArguments += ["-\(way)", "YES"] }
        app.launch()
        let task = app.staticTexts["Laporan praktikum aliran pipa"].firstMatch
        XCTAssertTrue(task.waitForExistence(timeout: 20))
        task.tap()
        app.buttons["Pilih file dan kumpulkan"].tap()
        let send = app.buttons["Kirim ke SIKOLA"]
        XCTAssertTrue(send.waitForExistence(timeout: 12))
        send.tap()
        let long = ProcessInfo.processInfo.environment["SULO_LAMA"].flatMap(Double.init) ?? 7 + 6 * (Double(slow) ?? 1)
        Thread.sleep(forTimeInterval: long)
    }

    func testAnUnfinishedSendIsToldOnOpening() {
        start("mati", press: false)
        XCTAssertTrue(app.staticTexts["Belum pasti terkirim"].waitForExistence(timeout: 12))
        keep("kumpul-terputus-lama")
    }
}
