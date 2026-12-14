import Foundation
import UIKit
import WebKit
import PortalKit

/// Fetches the portal login page's invisible Google reCAPTCHA v3 token.
///
/// The portal page runs Google's script on load, which fills the hidden
/// `g-recaptcha-response` field. A plain HTTP sign-in cannot run that
/// script and the portal turns the empty field away. This harvester loads
/// the official login page in a full-window web view, seeded with the
/// native session cookies, and reads only the field the page's own script
/// filled. It never fills or submits the portal form, and it never sees
/// the registration number, password, or image code typed in the app.
///
/// The harvester creates a fresh web view for each fetch because the
/// configuration must carry a content rule list before the web view
/// exists: the rule blocks image loads whose URL contains "capcha".
/// The navigation policy delegate cannot do that job. It governs frame
/// navigations, and an `<img>` load is a subresource request that never
/// reaches it. Letting the page fetch the captcha image would ask the
/// server for a new code, replacing the one already shown to the person
/// in the app. A full-size visible web view also matches the portal
/// sign-in page conditions; a 1-point hidden web view scored poorly in
/// simulator testing and its token was turned away. The web view stays
/// on screen only for the second or so the check takes, behind a
/// caption bar, and is removed as soon as the token is captured.
///
/// Returns the token, an empty string when the page has no such field,
/// or nil when the check did not finish in time. The token is returned
/// to the caller for one sign-in post and is not stored or logged.
@MainActor
final class LoginTokenHarvester: NSObject, WKNavigationDelegate {
    private var webView: WKWebView?
    private var captionView: UIView?
    private var continuation: CheckedContinuation<String?, Never>?
    private var pollTask: Task<Void, Never>?
    private var timeoutTask: Task<Void, Never>?
    private let ruleListTask: Task<WKContentRuleList?, Never>

    override init() {
        ruleListTask = Task { @MainActor in
            await withCheckedContinuation { (continuation: CheckedContinuation<WKContentRuleList?, Never>) in
                guard let store = WKContentRuleListStore.default() else {
                    continuation.resume(returning: nil)
                    return
                }
                store.compileContentRuleList(
                    forIdentifier: "myiust-block-portal-captcha",
                    encodedContentRuleList: Self.blockingRulesJSON
                ) { list, _ in
                    continuation.resume(returning: list)
                }
            }
        }
        super.init()
    }

    private static let blockingRulesJSON = """
    [{"trigger":{"url-filter":"capcha","resource-type":["image"]},"action":{"type":"block"}}]
    """

    func fetchToken(cookies: [StoredCookie], loginURL: URL) async -> String? {
        guard continuation == nil else { return nil }
        guard let webView = await ensureWebView() else { return nil }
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

    /// Removes the harvest web view. Call when the login screen goes away.
    func destroy() {
        pollTask?.cancel()
        timeoutTask?.cancel()
        continuation = nil
        tearDownViews()
    }

    private func tearDownViews() {
        webView?.stopLoading()
        webView?.removeFromSuperview()
        webView = nil
        captionView?.removeFromSuperview()
        captionView = nil
    }

    private func ensureWebView() async -> WKWebView? {
        // A fresh web view per fetch: no state is carried between
        // attempts, and the content rule list is in place before the
        // first load. Without the rule the page could fetch a new
        // captcha image and invalidate the typed code, so refuse to
        // load anything until the rule exists.
        let rules = await withTimeout(seconds: 5) { await self.ruleListTask.value }
        guard let rules, let rule = rules, let window = Self.keyWindow() else { return nil }

        let configuration = WKWebViewConfiguration()
        configuration.websiteDataStore = .default()
        configuration.defaultWebpagePreferences.allowsContentJavaScript = true
        configuration.defaultWebpagePreferences.preferredContentMode = .desktop
        configuration.userContentController.add(rule)

        let view = WKWebView(frame: window.bounds, configuration: configuration)
        view.customUserAgent = PortalSession.userAgent
        view.navigationDelegate = self
        view.isUserInteractionEnabled = false
        view.accessibilityElementsHidden = true
        window.addSubview(view)
        webView = view

        let bar = UIView(frame: CGRect(
            x: 0,
            y: window.bounds.height - 96,
            width: window.bounds.width,
            height: 96
        ))
        bar.backgroundColor = .systemBackground.withAlphaComponent(0.92)
        bar.isUserInteractionEnabled = false
        let label = UILabel()
        label.text = "Running the portal browser check…"
        label.font = .preferredFont(forTextStyle: .body)
        label.textColor = .label
        label.textAlignment = .center
        label.translatesAutoresizingMaskIntoConstraints = false
        bar.addSubview(label)
        NSLayoutConstraint.activate([
            label.centerXAnchor.constraint(equalTo: bar.centerXAnchor),
            label.centerYAnchor.constraint(equalTo: bar.centerYAnchor)
        ])
        window.addSubview(bar)
        captionView = bar
        return view
    }

    private func withTimeout<T: Sendable>(
        seconds: Double,
        operation: @escaping @Sendable () async -> T
    ) async -> T? {
        await withTaskGroup(of: T?.self) { group in
            group.addTask { await operation() }
            group.addTask {
                try? await Task.sleep(for: .seconds(seconds))
                return nil
            }
            let first = await group.next() ?? nil
            group.cancelAll()
            return first
        }
    }

    private static func keyWindow() -> UIWindow? {
        UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .first { $0.activationState == .foregroundActive }?
            .keyWindow
    }

    private func finish(with token: String?) {
        pollTask?.cancel()
        pollTask = nil
        timeoutTask?.cancel()
        timeoutTask = nil
        guard let continuation else { return }
        self.continuation = nil
        continuation.resume(returning: token)
        // Leave no live portal page behind; the token is single-use and
        // the next fetch builds a brand-new web view.
        tearDownViews()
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
            // Frame-level backstop. The content rule list above is what
            // stops `<img>` subresource loads; see the type comment.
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
