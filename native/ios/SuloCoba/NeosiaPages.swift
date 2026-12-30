import Shared
import SwiftUI
import WebKit

/// NEOSIA's own sign-in page, and after it the few pages Sulo reads, one after the other. Nothing is added to the sign-in
/// page: the script that passes on what the others were told comes after it, and goes before it is ever shown again.
struct NeosiaPages: View {
    @State private var visit: NeosiaVisit

    init(neosia: NeosiaWeb, entry: EntryModel) {
        _visit = State(initialValue: NeosiaVisit(neosia: neosia, onDone: entry.neosiaRead, onClose: entry.closeSignIn))
    }

    var body: some View {
        VStack(spacing: 0) {
            AddressBar(address: visit.address, isEncrypted: visit.isEncrypted) { visit.close() }
            NeosiaWebView(visit: visit)
                .overlay {
                    if visit.failed || visit.loading || visit.isReading {
                        PageCover(failed: visit.failed, text: visit.isReading ? EntryTexts.shared.READING_NEOSIA : "") { visit.again() }
                    }
                }
        }
        .background(Palette.page)
        .interactiveDismissDisabled()
    }
}

private struct NeosiaWebView: UIViewRepresentable {
    let visit: NeosiaVisit

    func makeCoordinator() -> NeosiaVisit { visit }
    func makeUIView(context: Context) -> WKWebView { visit.begin() }
    func updateUIView(_ web: WKWebView, context: Context) {}
    static func dismantleUIView(_ web: WKWebView, coordinator: NeosiaVisit) { coordinator.stop() }
}

/// One time through NEOSIA's pages.
@MainActor
@Observable
final class NeosiaVisit: NSObject, WKNavigationDelegate, WKScriptMessageHandler {
    /// Where the page really is.
    private(set) var address = EntryTexts.shared.address(account: .neosia)
    private(set) var isEncrypted: Bool
    private(set) var loading = true
    private(set) var failed = false
    private(set) var isReading = false

    /// How long NEOSIA gets to store its own sign-in before another of its pages is opened.
    private static let settle = Duration.milliseconds(1_500)
    /// After this a page is left: the survey, for one, keeps the grades closed.
    private static let longestPage = Duration.seconds(15)

    @ObservationIgnored private let neosia: NeosiaWeb
    @ObservationIgnored private let onDone: () -> Void
    @ObservationIgnored private let onClose: () -> Void
    @ObservationIgnored private var web: WKWebView?
    @ObservationIgnored private var moves: NSKeyValueObservation?
    @ObservationIgnored private var reading: Task<Void, Never>?
    @ObservationIgnored private var telling: Task<Void, Never>?
    @ObservationIgnored private var isAttached = false
    @ObservationIgnored private var isDone = false
    @ObservationIgnored private var stopNow: NeosiaStop?
    @ObservationIgnored private var stopIsDone = false

    init(neosia: NeosiaWeb, onDone: @escaping () -> Void, onClose: @escaping () -> Void) {
        self.neosia = neosia
        self.onDone = onDone
        self.onClose = onClose
        isEncrypted = neosia.origin.hasPrefix("https:")
    }

    fileprivate func begin() -> WKWebView {
        let configuration = WKWebViewConfiguration()
        // NEOSIA keeps its sign-in in the page's own storage, for as long as the student stays connected.
        configuration.websiteDataStore = .default()
        let web = WKWebView(frame: .zero, configuration: configuration)
        web.navigationDelegate = self
        web.allowsBackForwardNavigationGestures = true
        web.isOpaque = false
        web.backgroundColor = .clear
        // NEOSIA goes from page to page without loading a new one.
        moves = web.observe(\.url) { [weak self] web, _ in
            MainActor.assumeIsolated { self?.at(web.url) }
        }
        self.web = web
        Task {
            try? await neosia.begin()
            load(neosia.login)
        }
        return web
    }

    private func load(_ address: String) {
        if let url = URL(string: address) { web?.load(URLRequest(url: url)) }
    }

    func again() {
        failed = false
        loading = true
        load(neosia.login)
    }

    /// Signed in already: what was read stays, and the rest comes another time.
    func close() {
        if isReading { finish() } else { onClose() }
    }

    private func finish() {
        guard !isDone else { return }
        isDone = true
        reading?.cancel()
        detach()
        onDone()
    }

    fileprivate func stop() {
        isDone = true
        reading?.cancel()
        moves = nil
        detach()
        web?.stopLoading()
        web?.navigationDelegate = nil
        web = nil
        // What NEOSIA answered its page is not kept beside what Sulo keeps of it.
        Task { await WKWebsiteDataStore.default().removeData(ofTypes: [WKWebsiteDataTypeDiskCache, WKWebsiteDataTypeMemoryCache], modifiedSince: .distantPast) }
        neosia.left()
    }

    private func signedIn() {
        guard !isReading, !isDone else { return }
        isReading = true
        reading = Task {
            try? await Task.sleep(for: Self.settle)
            guard !Task.isCancelled else { return }
            try? await neosia.signedIn()
            guard !Task.isCancelled else { return }
            attach()
            var opened: [NeosiaStop] = []
            while !Task.isCancelled, let next = try? await neosia.next(opened: opened), !Task.isCancelled {
                opened.append(next)
                stopNow = next
                stopIsDone = false
                load(next.address)
                let end = ContinuousClock.now + Self.longestPage
                while !stopIsDone, !Task.isCancelled, ContinuousClock.now < end { try? await Task.sleep(for: .milliseconds(100)) }
            }
            guard !Task.isCancelled else { return }
            try? await neosia.show()
            finish()
        }
    }

    /// NEOSIA asks again who this is. From here on nothing of Sulo is in the page.
    private func wantsSignIn() {
        reading?.cancel()
        detach()
        guard isReading else { return }
        isReading = false
        Task { try? await neosia.wantsSignIn() }
    }

    private func attach() {
        guard !isAttached, let content = web?.configuration.userContentController else { return }
        content.add(self, contentWorld: .page, name: NeosiaWeb.companion.PORT)
        content.addUserScript(WKUserScript(source: neosia.script, injectionTime: .atDocumentStart, forMainFrameOnly: true, in: .page))
        isAttached = true
    }

    private func detach() {
        guard isAttached, let content = web?.configuration.userContentController else { return }
        content.removeAllUserScripts()
        content.removeScriptMessageHandler(forName: NeosiaWeb.companion.PORT, contentWorld: .page)
        isAttached = false
    }

    private func at(_ url: URL?) {
        guard let url, !isDone, neosia.isHere(url: url.absoluteString) else { return }
        if neosia.isLogin(url: url.absoluteString) {
            if isAttached || isReading { wantsSignIn() }
        } else {
            signedIn()
        }
    }

    func userContentController(_ content: WKUserContentController, didReceive message: WKScriptMessage) {
        let from = message.frameInfo.securityOrigin
        let isPlainPort = from.port == 0 || (from.protocol == "https" && from.port == 443) || (from.protocol == "http" && from.port == 80)
        let origin = "\(from.protocol)://\(from.host)" + (isPlainPort ? "" : ":\(from.port)")
        guard let words = message.body as? String, let stop = stopNow,
              neosia.accepts(from: origin, isMainFrame: message.frameInfo.isMainFrame, pageUrl: web?.url?.absoluteString, message: words) else { return }
        // One after the other, as they came.
        telling = Task { [telling] in
            await telling?.value
            if (try? await neosia.told(stop: stop, message: words))?.boolValue == true, stop === stopNow { stopIsDone = true }
        }
    }

    func webView(_ web: WKWebView, decidePolicyFor action: WKNavigationAction) async -> WKNavigationActionPolicy {
        guard let url = action.request.url, action.targetFrame?.isMainFrame != false else { return .allow }
        // Before the sign-in page is loaded, not after.
        if neosia.isLogin(url: url.absoluteString) { at(url) }
        return neosia.isHere(url: url.absoluteString) ? .allow : .cancel
    }

    func webView(_ web: WKWebView, didStartProvisionalNavigation navigation: WKNavigation?) {
        loading = true
        address = web.url?.host() ?? address
        isEncrypted = web.url.map { $0.scheme == "https" } ?? isEncrypted
    }

    func webView(_ web: WKWebView, didFinish navigation: WKNavigation?) { loading = false }
    func webView(_ web: WKWebView, didFail navigation: WKNavigation?, withError error: any Error) { fail(error) }
    func webView(_ web: WKWebView, didFailProvisionalNavigation navigation: WKNavigation?, withError error: any Error) { fail(error) }

    private func fail(_ error: any Error) {
        // Another page was asked for meanwhile, or this one was refused above.
        let code = (error as NSError).code
        if !isReading, code != NSURLErrorCancelled, code != 102 { failed = true }
    }
}
