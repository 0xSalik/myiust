import Foundation
import SwiftUI
import WebKit
import PortalKit

/// A web view used only as a deliberate fallback: portal sign-in, or an
/// official portal page that Portico does not model natively. The app never
/// injects JavaScript that fills or submits a form.
struct PortalWebView: UIViewRepresentable {
    let url: URL
    var cookies: [StoredCookie] = []
    var onNavigation: ((URL) -> Void)?
    var onCookies: (([StoredCookie]) -> Void)?
    var onLoadingChanged: ((Bool) -> Void)?

    func makeCoordinator() -> Coordinator {
        Coordinator(self)
    }

    func makeUIView(context: Context) -> WKWebView {
        let configuration = WKWebViewConfiguration()
        configuration.websiteDataStore = .default()
        configuration.defaultWebpagePreferences.allowsContentJavaScript = true
        configuration.defaultWebpagePreferences.preferredContentMode = .desktop

        let webView = WKWebView(frame: .zero, configuration: configuration)
        webView.customUserAgent = PortalSession.userAgent
        webView.navigationDelegate = context.coordinator
        webView.allowsBackForwardNavigationGestures = true
        context.coordinator.start(webView: webView, url: url, cookies: cookies)
        return webView
    }

    func updateUIView(_ webView: WKWebView, context: Context) {
        context.coordinator.parent = self
    }

    @MainActor
    final class Coordinator: NSObject, WKNavigationDelegate {
        var parent: PortalWebView
        weak var webView: WKWebView?
        private var hasStarted = false

        init(_ parent: PortalWebView) {
            self.parent = parent
        }

        func start(webView: WKWebView, url: URL, cookies: [StoredCookie]) {
            guard !hasStarted else { return }
            hasStarted = true
            self.webView = webView

            let store = webView.configuration.websiteDataStore.httpCookieStore
            Task { @MainActor in
                await WebCookieBridge.sync(cookies, into: store)
                webView.load(URLRequest(url: url))
            }
        }

        func webView(_ webView: WKWebView, didStartProvisionalNavigation navigation: WKNavigation!) {
            parent.onLoadingChanged?(true)
        }

        func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
            parent.onLoadingChanged?(false)
            Task { @MainActor [weak self] in
                guard let self, let webView = self.webView, let currentURL = webView.url else { return }
                let rawCookies = await WebCookieBridge.allCookies(from: webView.configuration.websiteDataStore.httpCookieStore)
                parent.onNavigation?(currentURL)
                parent.onCookies?(WebCookieBridge.storedPortalCookies(from: rawCookies))
            }
        }

        func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
            parent.onLoadingChanged?(false)
        }

        func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
            parent.onLoadingChanged?(false)
        }
    }
}

/// Cookie synchronization for the fallback browser. Cookies are never printed,
/// logged, or written anywhere except the WKWebView store and the app Keychain.
@MainActor
enum WebCookieBridge {
    static let portalHost = "studentservice.iust.ac.in"

    static func allCookies(from store: WKHTTPCookieStore) async -> [HTTPCookie] {
        await withCheckedContinuation { continuation in
            store.getAllCookies { cookies in
                continuation.resume(returning: cookies)
            }
        }
    }

    static func sync(_ cookies: [StoredCookie], into store: WKHTTPCookieStore) async {
        let existing = await allCookies(from: store)
        for cookie in existing where isPortal(cookie) {
            await delete(cookie, from: store)
        }
        for cookie in cookies where !cookie.isExpired() {
            guard let httpCookie = cookie.httpCookie else { continue }
            await set(httpCookie, in: store)
        }
    }

    /// Removes the portal's browser state after sign-out or a test reset. The
    /// fallback browser uses the persistent default data store, so deleting
    /// only the app Keychain would leave a signed-in web session behind.
    static func clearPortalData() async {
        await withCheckedContinuation { continuation in
            let store = WKWebsiteDataStore.default()
            store.removeData(
                ofTypes: WKWebsiteDataStore.allWebsiteDataTypes(),
                modifiedSince: .distantPast
            ) {
                continuation.resume()
            }
        }
    }

    static func storedPortalCookies(from cookies: [HTTPCookie]) -> [StoredCookie] {
        cookies.filter(isPortal).map { cookie in
            let properties = cookie.properties ?? [:]
            let httpOnlyValue = String(describing: properties[HTTPCookiePropertyKey("HttpOnly")] ?? "")
            let sameSiteValue = String(describing: properties[HTTPCookiePropertyKey("SameSite")] ?? "")
            let sameSite = sameSiteValue.isEmpty || sameSiteValue == "nil" ? nil : sameSiteValue
            return StoredCookie(
                name: cookie.name,
                value: cookie.value,
                domain: cookie.domain,
                path: cookie.path,
                expiresAt: cookie.expiresDate,
                isSecure: cookie.isSecure,
                isHTTPOnly: httpOnlyValue.lowercased().contains("true"),
                sameSite: sameSite,
                createdAt: .now,
                isSessionCookie: cookie.isSessionOnly
            )
        }
    }

    private static func isPortal(_ cookie: HTTPCookie) -> Bool {
        let domain = cookie.domain.lowercased().trimmingCharacters(in: CharacterSet(charactersIn: "."))
        return domain == portalHost || domain.hasSuffix("." + portalHost)
    }

    private static func set(_ cookie: HTTPCookie, in store: WKHTTPCookieStore) async {
        await withCheckedContinuation { continuation in
            store.setCookie(cookie) {
                continuation.resume()
            }
        }
    }

    private static func delete(_ cookie: HTTPCookie, from store: WKHTTPCookieStore) async {
        await withCheckedContinuation { continuation in
            store.delete(cookie) {
                continuation.resume()
            }
        }
    }
}
