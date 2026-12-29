import Shared
import SwiftUI
import WebKit

/// One visit to SIKOLA's page for a typed code.
@MainActor
@Observable
final class CodePageModel {
    /// Nil while Sulo makes sure of the session.
    fileprivate private(set) var url: URL?
    fileprivate var loading = true
    fileprivate var failed = false
    @ObservationIgnored fileprivate let page: Shared.OfficialPage
    @ObservationIgnored fileprivate var cookies: [String: String] = [:]
    @ObservationIgnored fileprivate weak var web: WKWebView?
    @ObservationIgnored private(set) var visit: CodeVisit!

    init(page: Shared.OfficialPage) {
        self.page = page
        // The core calls back on the main thread.
        visit = CodeVisit { [weak self] url, cookies in
            MainActor.assumeIsolated {
                self?.cookies = cookies
                self?.url = URL(string: url)
            }
        }
    }

    fileprivate func again() {
        failed = false
        loading = true
        if let url { web?.load(URLRequest(url: url)) }
    }

    /// With the cookies the page left behind.
    func close() async {
        guard !visit.isClosed else { return }
        cookies = [:]
        let now = await web?.configuration.websiteDataStore.httpCookieStore.allCookies().filter { $0.domain.trimmingPrefix(".") == url?.host() ?? "" } ?? []
        visit.close(cookies: now.map { "\($0.name)=\($0.value)" }.joined(separator: "; "))
    }

    /// SIKOLA asked to sign in: what the page holds is worth nothing.
    fileprivate func refused() {
        cookies = [:]
        visit.close(cookies: nil)
    }
}

/// "Masukkan kode": SIKOLA's own attendance page. The student types and sends the code there; Sulo adds no script, reads
/// nothing on it, and only watches which address it is on.
struct CodePage: View {
    let model: CodePageModel
    let onClose: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            AddressBar(address: EntryTexts.shared.address(account: .sikola), isEncrypted: model.page.address.hasPrefix("https:"), onClose: onClose)
            ZStack {
                if let url = model.url { CodeWeb(model: model, url: url) }
                if model.failed || model.loading { PageCover(failed: model.failed, onAgain: model.again) }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .background(Palette.page)
        .accessibilityAddTraits(.isModal)
    }
}

private struct CodeWeb: UIViewRepresentable {
    let model: CodePageModel
    let url: URL

    func makeCoordinator() -> Watcher { Watcher(model: model) }

    func makeUIView(context: Context) -> WKWebView {
        let configuration = WKWebViewConfiguration()
        // The session is only lent to it: nothing of it is written on the phone.
        configuration.websiteDataStore = .nonPersistent()
        let web = WKWebView(frame: .zero, configuration: configuration)
        web.navigationDelegate = context.coordinator
        web.allowsBackForwardNavigationGestures = true
        web.isOpaque = false
        web.backgroundColor = .clear
        model.web = web
        Task { [model, url] in
            for (name, value) in model.cookies {
                var parts: [HTTPCookiePropertyKey: Any] = [.name: name, .value: value, .domain: url.host() ?? "", .path: "/", HTTPCookiePropertyKey("HttpOnly"): "TRUE"]
                if url.scheme == "https" { parts[.secure] = "TRUE" }
                if let cookie = HTTPCookie(properties: parts) { await configuration.websiteDataStore.httpCookieStore.setCookie(cookie) }
            }
            // The page may be gone by now, and with it the reason for the cookies.
            if !model.visit.isClosed { web.load(URLRequest(url: url)) }
        }
        return web
    }

    func updateUIView(_ web: WKWebView, context: Context) {}

    static func dismantleUIView(_ web: WKWebView, coordinator: Watcher) {
        web.stopLoading()
        web.navigationDelegate = nil
    }

    @MainActor
    final class Watcher: NSObject, WKNavigationDelegate {
        private let model: CodePageModel

        init(model: CodePageModel) { self.model = model }

        /// Also asked for a form that is sent, and for wherever SIKOLA leads on to.
        func webView(_ web: WKWebView, decidePolicyFor action: WKNavigationAction) async -> WKNavigationActionPolicy {
            guard let url = action.request.url?.absoluteString, action.targetFrame?.isMainFrame != false else { return .allow }
            if model.page.isLogin(url: url) {
                model.refused()
                return .cancel
            }
            guard model.page.isAttendance(url: url) else {
                // A link elsewhere does nothing. Being led elsewhere leaves no page to show.
                if action.navigationType == .other || action.navigationType == .formSubmitted { model.failed = true }
                return .cancel
            }
            model.loading = true
            return .allow
        }

        func webView(_ web: WKWebView, didFinish navigation: WKNavigation?) { model.loading = false }
        func webView(_ web: WKWebView, didFail navigation: WKNavigation?, withError error: any Error) { fail(error) }
        func webView(_ web: WKWebView, didFailProvisionalNavigation navigation: WKNavigation?, withError error: any Error) { fail(error) }

        private func fail(_ error: any Error) {
            // Another page was asked for meanwhile, or this one was refused above.
            let code = (error as NSError).code
            guard code != NSURLErrorCancelled, code != 102 else { return }
            model.failed = true
        }
    }
}
