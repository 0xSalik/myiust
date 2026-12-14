import Foundation
import SwiftUI
import WebKit
import PortalKit

/// Fetches the portal login page's invisible Google reCAPTCHA v3 token.
///
/// The portal page runs Google's script on load, which fills the hidden
/// `g-recaptcha-response` field. A plain HTTP sign-in cannot run that
/// script and the portal turns the empty field away. This harvester loads
/// the official login page once in a hidden web view, seeded with the
/// native session cookies, and reads only the field the page's own script
/// filled. It never fills or submits the portal form, and it never sees
/// the registration number, password, or image code typed in the app.
///
/// Requests for the portal's captcha image are cancelled on purpose: the
/// page would otherwise ask the server for a new image code, replacing
/// the one already shown to the person typing it in the app.
///
/// Returns the token, an empty string when the page has no such field,
/// or nil when the check did not finish in time. The token is returned
/// to the caller for one sign-in post and is not stored or logged.
@MainActor
final class LoginTokenHarvester: NSObject, WKNavigationDelegate {
    private weak var webView: WKWebView?
    private var continuation: CheckedContinuation<String?, Never>?
    private var pollTask: Task<Void, Never>?
    private var timeoutTask: Task<Void, Never>?

    func attach(_ webView: WKWebView) {
        webView.navigationDelegate = self
        self.webView = webView
    }

    func fetchToken(cookies: [StoredCookie], loginURL: URL) async -> String? {
        guard let webView, continuation == nil else { return nil }
        await WebCookieBridge.sync(cookies, into: webView.configuration.websiteDataStore.httpCookieStore)
        guard continuation == nil else { return nil }
        return await withCheckedContinuation { continuation in
            self.continuation = continuation
            timeoutTask = Task { [weak self] in
                try? await Task.sleep(for: .seconds(12))
                guard !Task.isCancelled else { return }
                self?.finish(with: nil)
            }
            webView.load(URLRequest(url: loginURL))
        }
    }

    private func finish(with token: String?) {
        pollTask?.cancel()
        pollTask = nil
        timeoutTask?.cancel()
        timeoutTask = nil
        guard let continuation else { return }
        self.continuation = nil
        continuation.resume(returning: token)
        // Leave no live portal page behind; the token is single-use.
        webView?.stopLoading()
        webView?.load(URLRequest(url: URL(string: "about:blank")!))
    }

    private func startPolling() {
        pollTask?.cancel()
        pollTask = Task { [weak self] in
            while !Task.isCancelled {
                guard let self, let webView = self.webView else { return }
                let value = try? await webView.evaluateJavaScript(
                    "(function(){var e=document.getElementById('g-recaptcha-response');return e?(e.value||''):null;})()"
                )
                if value is NSNull {
                    finish(with: "")
                    return
                }
                if let token = value as? String, !token.isEmpty {
                    finish(with: token)
                    return
                }
                try? await Task.sleep(for: .milliseconds(500))
            }
        }
    }

    // MARK: - WKNavigationDelegate

    func webView(
        _ webView: WKWebView,
        decidePolicyFor navigationAction: WKNavigationAction,
        decisionHandler: @escaping @MainActor (WKNavigationActionPolicy) -> Void
    ) {
        let path = navigationAction.request.url?.path.lowercased() ?? ""
        if path.contains("capcha") {
            // Do not let the page fetch a new image code; the app already
            // shows the one bound to this session. See the type comment.
            decisionHandler(.cancel)
        } else {
            decisionHandler(.allow)
        }
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        guard continuation != nil else { return }
        startPolling()
    }

    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
        guard continuation != nil else { return }
        finish(with: nil)
    }

    func webView(
        _ webView: WKWebView,
        didFailProvisionalNavigation navigation: WKNavigation!,
        withError error: Error
    ) {
        guard continuation != nil else { return }
        finish(with: nil)
    }
}

/// The hidden web view the harvester drives. Kept 1x1 and hit-test free in
/// the login screen so WebKit loads and runs the page scripts for real.
struct LoginTokenWebView: UIViewRepresentable {
    let harvester: LoginTokenHarvester

    func makeUIView(context: Context) -> WKWebView {
        let configuration = WKWebViewConfiguration()
        configuration.websiteDataStore = .default()
        configuration.defaultWebpagePreferences.allowsContentJavaScript = true
        configuration.defaultWebpagePreferences.preferredContentMode = .desktop

        let webView = WKWebView(frame: .zero, configuration: configuration)
        webView.customUserAgent = PortalSession.userAgent
        harvester.attach(webView)
        return webView
    }

    func updateUIView(_ webView: WKWebView, context: Context) {
        harvester.attach(webView)
    }
}
