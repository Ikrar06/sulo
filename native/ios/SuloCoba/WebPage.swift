import Shared
import SwiftUI
import WebKit

/// Where SIKOLA's or SIPAKAMASE's own page is now.
@MainActor
@Observable
final class WebPageModel {
    fileprivate(set) var address: String
    fileprivate(set) var isEncrypted: Bool
    fileprivate(set) var loading = true
    fileprivate(set) var failed = false
    @ObservationIgnored fileprivate weak var web: WKWebView?
    @ObservationIgnored let page: Shared.OfficialPage

    init(page: Shared.OfficialPage, name: String) {
        self.page = page
        address = name
        isEncrypted = page.address.hasPrefix("https:")
    }

    func again() {
        failed = false
        loading = true
        load()
    }

    fileprivate func load() {
        guard let url = URL(string: page.address) else { return }
        web?.load(URLRequest(url: url))
    }
}

/// The sign-in page of the site itself. Sulo only watches which address it is on: nothing is added to the page, and what is
/// typed there stays between the student and the site.
struct WebPage: UIViewRepresentable {
    let model: WebPageModel
    let onSignedIn: (String) -> Void

    func makeCoordinator() -> Watcher { Watcher(model: model, onSignedIn: onSignedIn) }

    func makeUIView(context: Context) -> WKWebView {
        let configuration = WKWebViewConfiguration()
        // Nobody is signed in here from the time before, and nothing of it is written on the phone.
        configuration.websiteDataStore = .nonPersistent()
        let web = WKWebView(frame: .zero, configuration: configuration)
        web.navigationDelegate = context.coordinator
        web.allowsBackForwardNavigationGestures = true
        web.isOpaque = false
        web.backgroundColor = .clear
        model.web = web
        model.load()
        return web
    }

    func updateUIView(_ web: WKWebView, context: Context) {}

    static func dismantleUIView(_ web: WKWebView, coordinator: Watcher) {
        web.stopLoading()
        web.navigationDelegate = nil
    }

    @MainActor
    final class Watcher: NSObject, WKNavigationDelegate {
        private let model: WebPageModel
        private let onSignedIn: (String) -> Void
        private var isDone = false

        init(model: WebPageModel, onSignedIn: @escaping (String) -> Void) {
            self.model = model
            self.onSignedIn = onSignedIn
        }

        /// The page after signing in is never loaded: Sulo's own first request must come first (token/Arrival.kt), and the
        /// site must not see two at once.
        func webView(_ web: WKWebView, decidePolicyFor action: WKNavigationAction) async -> WKNavigationActionPolicy {
            guard let url = action.request.url, action.targetFrame?.isMainFrame != false else { return .allow }
            guard !isDone, model.page.isHere(url: url.absoluteString) else { return .cancel }
            if model.page.isSignedIn(url: url.absoluteString) {
                isDone = true
                model.loading = true
                let cookies = await web.configuration.websiteDataStore.httpCookieStore.allCookies().filter { $0.domain.trimmingPrefix(".") == url.host() ?? "" }
                onSignedIn(cookies.map { "\($0.name)=\($0.value)" }.joined(separator: "; "))
                return .cancel
            }
            model.address = url.host() ?? model.address
            model.isEncrypted = url.scheme == "https"
            model.loading = true
            return .allow
        }

        func webView(_ web: WKWebView, didFinish navigation: WKNavigation?) { if !isDone { model.loading = false } }
        func webView(_ web: WKWebView, didFail navigation: WKNavigation?, withError error: any Error) { fail(error) }
        func webView(_ web: WKWebView, didFailProvisionalNavigation navigation: WKNavigation?, withError error: any Error) { fail(error) }

        private func fail(_ error: any Error) {
            // Another page was asked for meanwhile, or this one was refused above.
            let code = (error as NSError).code
            guard !isDone, code != NSURLErrorCancelled, code != 102 else { return }
            model.failed = true
        }
    }
}
