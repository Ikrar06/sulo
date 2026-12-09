import AVFoundation
import UIKit
import WebKit

/// "Pindai presensi" on iOS (1.2.0), the counterpart of Android's AttendanceActivity: the camera reads the
/// lecturer's QR code, then SIKOLA's own attendance page opens with the session Sulo holds.
///
/// - Only the live camera (with zoom for a code far away): no photo, no gallery, no pasted or shared link. The code is read on the phone by
///   AVFoundation; a link that is not SIKOLA's attendance page (`AttendanceLink`) is refused and the camera
///   keeps looking.
/// - The page is SIKOLA's own, in a plain WKWebView: no user script, no evaluateJavaScript, no message
///   handler. Sulo never chooses a status and never presses anything; when the page records at once, it is
///   SIKOLA recording on the student's scan. Sulo does not read the page: it only watches where it goes
///   (`AttendanceVisit`).
/// - The scanned code goes from the camera straight to the page. It never reaches JavaScript, storage or a log.
/// - The session cookie is put into the page's own non-persistent cookie store natively and taken back
///   afterwards (a cookie SIKOLA replaced during the visit goes to the vault). The SIKOLA queue is held while
///   the screen is open, so no sync or keeper run happens beside the page (`AttendanceHold`).
///
/// With `cmid` the camera is skipped and that activity's attendance page opens ("Masukkan kode": the student
/// types the code on SIKOLA's own form).
final class AttendanceViewController: UIViewController, WKNavigationDelegate, AVCaptureMetadataOutputObjectsDelegate {
    struct Labels {
        let close: String
        let offline: String
        let scanTitle: String
        let hint: String
        let notSikola: String
        let torchOn: String
        let torchOff: String
        let opening: String
    }

    enum Status: String {
        case visited
        case cancelled
        case noCamera = "no_camera"
        case loginRequired = "login_required"
        case busy
    }

    /// The zoom steps the button walks through; a pinch reaches anything between, up to the last.
    private static let zoomSteps: [CGFloat] = [1, 2, 3, 5]

    /// A refusal stays on screen this long, and is not repeated sooner.
    private static let refusalShown: TimeInterval = 2

    private let labels: Labels
    private let cmid: String?
    /** "Presensi langsung": a scanned code goes to SIKOLA from here (only while the config opens write.attendance). */
    private let direct: Bool
    /** A session cookie SIKOLA replaced in the direct answer, for the vault when the visit stayed signed in. */
    private var directCookie: String?
    private let completion: (Status, String?) -> Void
    private let hold = AttendanceHold()

    private let hostLabel = UILabel()
    private let body = UIView()
    private let statusLabel = UILabel()
    private var webView: WKWebView?
    private var capture: AVCaptureSession?
    private var device: AVCaptureDevice?
    private var preview: AVCaptureVideoPreviewLayer?
    private var hintLabel: UILabel?
    private var torchButton: UIButton?
    private var zoomButton: UIButton?
    /// The zoom when a pinch began.
    private var pinchStart: CGFloat = 1
    private let cameraQueue = DispatchQueue(label: "dev.ikrar.sulo.attendance.camera")

    /// Set once a link was accepted or the screen is closing: later frames are ignored.
    private var settled = false
    private var finished = false
    private var pageShown = false
    private var loginSeen = false
    private var landed: String?
    private var lastRefusal = Date.distantPast

    init(labels: Labels, cmid: String?, direct: Bool = false, completion: @escaping (Status, String?) -> Void) {
        self.labels = labels
        self.cmid = cmid
        self.direct = direct && cmid == nil
        self.completion = completion
        super.init(nibName: nil, bundle: nil)
        modalPresentationStyle = .fullScreen
    }

    required init?(coder: NSCoder) { fatalError("not used") }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .systemBackground

        let lock = UIImageView(image: UIImage(systemName: "lock.fill"))
        lock.tintColor = .secondaryLabel
        lock.setContentHuggingPriority(.required, for: .horizontal)
        hostLabel.font = .preferredFont(forTextStyle: .subheadline)
        hostLabel.adjustsFontForContentSizeCategory = true
        hostLabel.textColor = .secondaryLabel
        hostLabel.lineBreakMode = .byTruncatingMiddle
        let close = UIButton(type: .system)
        close.setTitle(labels.close, for: .normal)
        close.titleLabel?.font = .preferredFont(forTextStyle: .body)
        close.titleLabel?.adjustsFontForContentSizeCategory = true
        close.addTarget(self, action: #selector(closeTapped), for: .touchUpInside)
        close.setContentHuggingPriority(.required, for: .horizontal)
        let bar = UIStackView(arrangedSubviews: [lock, hostLabel, close])
        bar.axis = .horizontal
        bar.spacing = 8
        bar.alignment = .center
        bar.isLayoutMarginsRelativeArrangement = true
        bar.directionalLayoutMargins = NSDirectionalEdgeInsets(top: 8, leading: 16, bottom: 8, trailing: 16)
        let line = UIView()
        line.backgroundColor = .separator

        statusLabel.numberOfLines = 0
        statusLabel.textAlignment = .center
        statusLabel.font = .preferredFont(forTextStyle: .body)
        statusLabel.adjustsFontForContentSizeCategory = true
        statusLabel.textColor = .secondaryLabel
        statusLabel.isHidden = true

        for v in [bar, line, body, statusLabel] as [UIView] {
            v.translatesAutoresizingMaskIntoConstraints = false
            view.addSubview(v)
        }
        let g = view.safeAreaLayoutGuide
        NSLayoutConstraint.activate([
            bar.topAnchor.constraint(equalTo: g.topAnchor),
            bar.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            bar.trailingAnchor.constraint(equalTo: view.trailingAnchor),
            bar.heightAnchor.constraint(greaterThanOrEqualToConstant: 52),
            line.topAnchor.constraint(equalTo: bar.bottomAnchor),
            line.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            line.trailingAnchor.constraint(equalTo: view.trailingAnchor),
            line.heightAnchor.constraint(equalToConstant: 1 / UIScreen.main.scale),
            body.topAnchor.constraint(equalTo: line.bottomAnchor),
            body.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            body.trailingAnchor.constraint(equalTo: view.trailingAnchor),
            body.bottomAnchor.constraint(equalTo: view.bottomAnchor),
            statusLabel.centerYAnchor.constraint(equalTo: body.centerYAnchor),
            statusLabel.leadingAnchor.constraint(equalTo: g.leadingAnchor, constant: 24),
            statusLabel.trailingAnchor.constraint(equalTo: g.trailingAnchor, constant: -24),
        ])

        // The session is read on the SIKOLA queue from the moment the screen opens: a rotating code leaves no time to spare.
        hold.begin()

        if let cmid {
            guard let url = AttendanceVisit.viewURL(cmid) else { return finish(.cancelled) }
            openPage(url)
            return
        }
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized:
            startScanner()
        case .notDetermined:
            AVCaptureDevice.requestAccess(for: .video) { granted in
                DispatchQueue.main.async { granted ? self.startScanner() : self.finish(.noCamera) }
            }
        default:
            finish(.noCamera)
        }
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        preview?.frame = body.bounds
    }

    // MARK: Scanner

    private func startScanner() {
        guard !finished else { return }
        hostLabel.text = labels.scanTitle
        guard let camera = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back), let input = try? AVCaptureDeviceInput(device: camera) else { return finish(.noCamera) }
        let session = AVCaptureSession()
        let output = AVCaptureMetadataOutput()
        guard session.canAddInput(input), session.canAddOutput(output) else { return finish(.noCamera) }
        // The most detail the phone gives: a code across the room is still a few pixels per square.
        if session.canSetSessionPreset(.hd1920x1080) { session.sessionPreset = .hd1920x1080 }
        session.addInput(input)
        session.addOutput(output)
        guard output.availableMetadataObjectTypes.contains(.qr) else { return finish(.noCamera) }
        output.metadataObjectTypes = [.qr]
        output.setMetadataObjectsDelegate(self, queue: .main)
        capture = session
        device = camera

        let layer = AVCaptureVideoPreviewLayer(session: session)
        layer.videoGravity = .resizeAspectFill
        layer.frame = body.bounds
        body.layer.addSublayer(layer)
        preview = layer

        // The frame: a plain rounded outline, where the code should sit.
        let frame = UIView()
        frame.layer.borderColor = UIColor.white.cgColor
        frame.layer.borderWidth = 3
        frame.layer.cornerRadius = 24
        frame.isAccessibilityElement = false
        let hint = pill(labels.hint)
        hintLabel = hint
        var look = UIButton.Configuration.filled()
        look.title = labels.torchOn
        look.baseBackgroundColor = UIColor(red: 17 / 255, green: 17 / 255, blue: 20 / 255, alpha: 0.8)
        look.baseForegroundColor = .white
        look.cornerStyle = .capsule
        look.contentInsets = NSDirectionalEdgeInsets(top: 10, leading: 20, bottom: 10, trailing: 20)
        let torch = UIButton(configuration: look)
        torch.addTarget(self, action: #selector(torchTapped), for: .touchUpInside)
        torch.isHidden = !camera.hasTorch
        torchButton = torch

        // A code far away (the back of a lecture hall): the button steps the zoom, a pinch sets anything between.
        var zoomLook = look
        zoomLook.title = Self.zoomTitle(1)
        let zoom = UIButton(configuration: zoomLook)
        zoom.addTarget(self, action: #selector(zoomTapped), for: .touchUpInside)
        zoom.isHidden = maxZoom(camera) < 2
        zoom.accessibilityLabel = "Zoom"
        zoomButton = zoom
        body.addGestureRecognizer(UIPinchGestureRecognizer(target: self, action: #selector(pinched(_:))))

        for v in [frame, hint, torch, zoom] as [UIView] {
            v.translatesAutoresizingMaskIntoConstraints = false
            body.addSubview(v)
        }
        let g = body.safeAreaLayoutGuide
        NSLayoutConstraint.activate([
            frame.centerXAnchor.constraint(equalTo: body.centerXAnchor),
            frame.centerYAnchor.constraint(equalTo: body.centerYAnchor),
            frame.widthAnchor.constraint(equalTo: body.widthAnchor, multiplier: 0.68),
            frame.heightAnchor.constraint(equalTo: frame.widthAnchor),
            torch.centerXAnchor.constraint(equalTo: body.centerXAnchor),
            torch.bottomAnchor.constraint(equalTo: g.bottomAnchor, constant: -32),
            torch.heightAnchor.constraint(greaterThanOrEqualToConstant: 44),
            hint.centerXAnchor.constraint(equalTo: body.centerXAnchor),
            hint.bottomAnchor.constraint(equalTo: torch.topAnchor, constant: -20),
            hint.leadingAnchor.constraint(greaterThanOrEqualTo: g.leadingAnchor, constant: 24),
            hint.trailingAnchor.constraint(lessThanOrEqualTo: g.trailingAnchor, constant: -24),
            zoom.centerXAnchor.constraint(equalTo: body.centerXAnchor),
            zoom.bottomAnchor.constraint(equalTo: hint.topAnchor, constant: -12),
            zoom.heightAnchor.constraint(greaterThanOrEqualToConstant: 44),
        ])
        cameraQueue.async { session.startRunning() }
    }

    /// A dark pill of text over the camera picture (white on near black, readable on any scene).
    private func pill(_ words: String) -> UILabel {
        let label = PaddedLabel()
        label.text = words
        label.textColor = .white
        label.font = .preferredFont(forTextStyle: .subheadline)
        label.adjustsFontForContentSizeCategory = true
        label.textAlignment = .center
        label.numberOfLines = 0
        label.backgroundColor = UIColor(red: 17 / 255, green: 17 / 255, blue: 20 / 255, alpha: 0.8)
        label.layer.cornerRadius = 22
        label.layer.masksToBounds = true
        return label
    }

    @objc private func torchTapped() {
        guard let device, device.hasTorch, (try? device.lockForConfiguration()) != nil else { return }
        device.torchMode = device.torchMode == .on ? .off : .on
        torchButton?.configuration?.title = device.torchMode == .on ? labels.torchOff : labels.torchOn
        device.unlockForConfiguration()
    }

    // MARK: Zoom

    private static func zoomTitle(_ factor: CGFloat) -> String {
        let rounded = (factor * 10).rounded() / 10
        return rounded == rounded.rounded() ? "\(Int(rounded))×" : "\(rounded)×"
    }

    /// As far as the button and a pinch go on this camera.
    private func maxZoom(_ camera: AVCaptureDevice) -> CGFloat {
        min(camera.activeFormat.videoMaxZoomFactor, Self.zoomSteps.last ?? 1)
    }

    private func setZoom(_ factor: CGFloat) {
        guard let device, (try? device.lockForConfiguration()) != nil else { return }
        let to = max(1, min(factor, maxZoom(device)))
        device.videoZoomFactor = to
        device.unlockForConfiguration()
        zoomButton?.configuration?.title = Self.zoomTitle(to)
    }

    /// The next step up, and back to 1× after the last one this camera reaches.
    @objc private func zoomTapped() {
        guard let device else { return }
        let now = device.videoZoomFactor
        let next = Self.zoomSteps.first { $0 > now + 0.05 && $0 <= maxZoom(device) + 0.01 } ?? 1
        setZoom(next)
    }

    @objc private func pinched(_ pinch: UIPinchGestureRecognizer) {
        guard let device, !settled else { return }
        if pinch.state == .began { pinchStart = device.videoZoomFactor }
        if pinch.state == .began || pinch.state == .changed { setZoom(pinchStart * pinch.scale) }
    }

    func metadataOutput(_ output: AVCaptureMetadataOutput, didOutput metadataObjects: [AVMetadataObject], from connection: AVCaptureConnection) {
        guard !settled, let text = (metadataObjects.first as? AVMetadataMachineReadableCodeObject)?.stringValue else { return }
        if let url = AttendanceLink.urlFor(text) { accept(url) } else { refuse() }
    }

    private func refuse() {
        guard !settled, Date().timeIntervalSince(lastRefusal) >= Self.refusalShown else { return }
        lastRefusal = Date()
        hintLabel?.text = labels.notSikola
        DispatchQueue.main.asyncAfter(deadline: .now() + Self.refusalShown) { [weak self] in
            guard let self, !self.settled else { return }
            self.hintLabel?.text = self.labels.hint
        }
    }

    private func accept(_ url: String) {
        guard !settled else { return }
        settled = true
        UINotificationFeedbackGenerator().notificationOccurred(.success)
        stopCamera()
        if direct { openDirect(url) } else { openPage(url) }
    }

    /// One request with the session cookie; only the answer's status and address are read
    /// (`AttendanceVisit.direct`). A redirect to the activity's page closes the screen; anything else
    /// opens SIKOLA's own page as before. The code never leaves this screen.
    private func openDirect(_ url: String) {
        settled = true
        pageShown = true
        hostLabel.text = Sikola.host
        statusLabel.text = labels.opening
        statusLabel.isHidden = false
        hold.whenReady { [weak self] answer in
            guard let self, !self.finished else { return }
            switch answer {
            case .busy: self.finish(.busy)
            case .noSession: self.finish(.loginRequired)
            case let .session(cookie):
                DispatchQueue.global(qos: .userInitiated).async {
                    let reply = try? SiteHttp(cookieName: Sikola.sessionCookie).get(url, cookie: cookie)
                    var fresh: String?
                    if let reply, case let .replaced(value) = reply.cookie { fresh = value }
                    let outcome = reply.map { AttendanceVisit.direct(status: $0.status, location: $0.location) }
                    DispatchQueue.main.async {
                        guard !self.finished else { return }
                        switch outcome {
                        case let .landed(id)?:
                            self.landed = id
                            self.directCookie = fresh
                            self.finish(.visited)
                        case .login?:
                            self.loginSeen = true
                            self.finish(.loginRequired)
                        default:
                            // SIKOLA's page, or no answer at all: the page screen as before.
                            self.load(url, cookie: fresh ?? cookie)
                        }
                    }
                }
            }
        }
    }

    private func stopCamera() {
        // Nothing of the camera is up (the page is showing, or it never started).
        guard capture != nil else { return }
        if let device, device.hasTorch, device.torchMode == .on, (try? device.lockForConfiguration()) != nil {
            device.torchMode = .off
            device.unlockForConfiguration()
        }
        if let session = capture { cameraQueue.async { session.stopRunning() } }
        capture = nil
        device = nil
        preview?.removeFromSuperlayer()
        preview = nil
        for v in body.subviews { v.removeFromSuperview() }
        hintLabel = nil
        torchButton = nil
        zoomButton = nil
        for g in body.gestureRecognizers ?? [] { body.removeGestureRecognizer(g) }
    }

    // MARK: SIKOLA's page

    private func openPage(_ url: String) {
        settled = true
        pageShown = true
        hostLabel.text = Sikola.host
        statusLabel.text = labels.opening
        statusLabel.isHidden = false
        hold.whenReady { [weak self] answer in
            guard let self, !self.finished else { return }
            switch answer {
            case .busy: self.finish(.busy)
            case .noSession: self.finish(.loginRequired)
            case let .session(cookie): self.load(url, cookie: cookie)
            }
        }
    }

    private func load(_ url: String, cookie: String) {
        guard let target = URL(string: url), let sessionCookie = HTTPCookie(properties: [
            .domain: Sikola.host, .path: "/", .name: Sikola.sessionCookie, .value: cookie, .secure: "TRUE", HTTPCookiePropertyKey("HttpOnly"): "TRUE",
        ]) else { return finish(.cancelled) }
        let config = WKWebViewConfiguration()
        // Its own store, gone with the screen: nothing of the visit stays in WebKit.
        config.websiteDataStore = .nonPersistent()
        let web = WKWebView(frame: .zero, configuration: config)
        web.navigationDelegate = self
        web.customUserAgent = nil
        web.translatesAutoresizingMaskIntoConstraints = false
        body.addSubview(web)
        NSLayoutConstraint.activate([
            web.topAnchor.constraint(equalTo: body.topAnchor),
            web.leadingAnchor.constraint(equalTo: body.leadingAnchor),
            web.trailingAnchor.constraint(equalTo: body.trailingAnchor),
            web.bottomAnchor.constraint(equalTo: body.bottomAnchor),
        ])
        webView = web
        // Natively, into the page's own store: the page's scripts cannot read an HttpOnly cookie.
        config.websiteDataStore.httpCookieStore.setCookie(sessionCookie) { [weak self] in
            guard let self, !self.finished else { return }
            web.load(URLRequest(url: target))
        }
    }

    /// Only the attendance pages stay in this screen. The login page means the session ended: closed, not followed.
    func webView(_ webView: WKWebView, decidePolicyFor navigationAction: WKNavigationAction, decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        // A new window is never opened.
        guard let frame = navigationAction.targetFrame else { return decisionHandler(.cancel) }
        guard frame.isMainFrame else { return decisionHandler(.allow) }
        let to = navigationAction.request.url?.absoluteString
        if AttendanceVisit.isLogin(to) {
            loginSeen = true
            decisionHandler(.cancel)
            finish(.loginRequired)
            return
        }
        decisionHandler(AttendanceVisit.mayOpen(to) ? .allow : .cancel)
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        statusLabel.isHidden = true
        if let id = AttendanceVisit.landedOn(webView.url?.absoluteString) { landed = id }
    }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) { failed(error) }
    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) { failed(error) }

    private func failed(_ error: Error) {
        let code = (error as NSError).code
        // A navigation Sulo refused, or one replaced by the next, is not a lost connection.
        if code == NSURLErrorCancelled || code == 102 { return }
        statusLabel.text = labels.offline
        statusLabel.isHidden = false
        webView?.isHidden = true
    }

    // MARK: Closing

    /// Closed by the student: after a page, the app is told where it ended (never what the page said).
    @objc private func closeTapped() { finish(pageShown ? .visited : .cancelled) }

    private func finish(_ status: Status) {
        guard !finished else { return }
        finished = true
        settled = true
        stopCamera()
        let landedOn = status == .visited ? landed : nil
        // A cookie comes back to the vault only from a visit that stayed signed in.
        let keep = status == .visited && !loginSeen
        let done = {
            self.webView?.stopLoading()
            self.webView?.navigationDelegate = nil
            self.webView = nil
            self.dismiss(animated: true) { self.completion(status, landedOn) }
        }
        guard keep, let store = webView?.configuration.websiteDataStore.httpCookieStore else {
            // A direct visit has no page: the cookie SIKOLA set in its answer, if any.
            hold.end(returned: keep ? directCookie : nil)
            return done()
        }
        store.getAllCookies { cookies in
            let now = cookies.last { $0.name == Sikola.sessionCookie && Sikola.host.hasSuffix($0.domain.trimmingCharacters(in: CharacterSet(charactersIn: "."))) }?.value
            self.hold.end(returned: now)
            done()
        }
    }

    deinit { hold.end(returned: nil) }
}

/// A label with room around its text (the pills over the camera picture).
private final class PaddedLabel: UILabel {
    private let inset = UIEdgeInsets(top: 10, left: 20, bottom: 10, right: 20)
    override func drawText(in rect: CGRect) { super.drawText(in: rect.inset(by: inset)) }
    override var intrinsicContentSize: CGSize {
        let s = super.intrinsicContentSize
        return CGSize(width: s.width + inset.left + inset.right, height: max(44, s.height + inset.top + inset.bottom))
    }
}

/// Holds the SIKOLA queue for one attendance visit (Android: the thread that holds SikolaLock): the session is
/// read from the vault when the queue is free, nothing else of Sulo's talks to SIKOLA while the page is open,
/// and at the end a cookie SIKOLA replaced goes to the vault through the same candidate path the client uses.
final class AttendanceHold {
    enum Answer {
        case session(String)
        case noSession
        /** The queue did not come free in time (a sync in flight). */
        case busy
    }

    /// A sync in flight ends within seconds; a rotating code does not wait longer than this anyway.
    private static let lockWait: TimeInterval = 10
    /// The queue is never kept longer than this, whatever the screen does.
    private static let maxVisit: TimeInterval = 5 * 60

    private let vault: SessionVault
    private let state = NSLock()
    private let ready = DispatchSemaphore(value: 0)
    private let release = DispatchSemaphore(value: 0)
    private var began = false
    private var ended = false
    private var held = false
    private var sent: String?
    private var returned: String?

    init(vault: SessionVault = .shared) {
        self.vault = vault
    }

    func begin() {
        state.lock()
        let first = !began
        began = true
        state.unlock()
        guard first else { return }
        SikolaLock.queue.async {
            self.state.lock()
            let over = self.ended
            if !over { self.held = true }
            self.state.unlock()
            // The screen closed before the queue came free: nothing to hold.
            if over { return }
            let cookie = self.vault.session?.moodleSession
            self.state.lock()
            self.sent = cookie
            self.state.unlock()
            self.ready.signal()
            _ = self.release.wait(timeout: .now() + Self.maxVisit)
            self.state.lock()
            let back = self.returned
            self.held = false
            self.state.unlock()
            if let cookie, let back, !back.isEmpty, back != cookie {
                self.vault.saveCandidate(back)
                _ = self.vault.promoteCandidate()
                Diag.shared.note("attendance_cookie_kept")
            }
        }
    }

    /// Answers on the main thread once the session was read, or `busy` when the queue stayed taken.
    func whenReady(_ answer: @escaping (Answer) -> Void) {
        DispatchQueue.global(qos: .userInitiated).async {
            let got = self.ready.wait(timeout: .now() + Self.lockWait) == .success
            self.state.lock()
            let cookie = self.sent
            let holding = self.held
            self.state.unlock()
            DispatchQueue.main.async {
                if !got || !holding { return answer(.busy) }
                answer(cookie.map(Answer.session) ?? .noSession)
            }
        }
    }

    /// The visit is over: `returned` is the session cookie the page's store holds now, or nil to leave the vault alone.
    func end(returned cookie: String?) {
        state.lock()
        let first = !ended
        ended = true
        if first { returned = cookie }
        state.unlock()
        if first { release.signal() }
    }
}
