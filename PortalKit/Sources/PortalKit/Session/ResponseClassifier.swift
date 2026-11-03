import Foundation

public struct PortalResponse: Sendable {
    public let data: Data
    public let statusCode: Int
    public let finalURL: URL
    public let headers: [String: String]
    public let text: String
    public let setCookieHeaders: [String]
    public let redirects: [URL]

    public init(
        data: Data,
        statusCode: Int,
        finalURL: URL,
        headers: [String: String],
        text: String,
        setCookieHeaders: [String],
        redirects: [URL] = []
    ) {
        self.data = data
        self.statusCode = statusCode
        self.finalURL = finalURL
        self.headers = headers
        self.text = text
        self.setCookieHeaders = setCookieHeaders
        self.redirects = redirects
    }

    public var contentType: String? {
        headers.first { $0.key.lowercased() == "content-type" }?.value
    }

    public func header(_ name: String) -> String? {
        headers.first { $0.key.lowercased() == name.lowercased() }?.value
    }
}

public enum ResponseClassifier {
    public static let loginPathMarkers = [
        "/account/login",
        "/services/login"
    ]

    /// Throws for every state a parser must never see: an expired session,
    /// a login page served with 200, an AJAX redirect to login, or a 5xx.
    public static func classify(
        _ response: PortalResponse,
        isLoginRequest: Bool = false,
        portalHost: String = "studentservice.iust.ac.in"
    ) throws {
        if isLoginRequest { return }

        if (300...399).contains(response.statusCode) {
            let location = response.header("Location")?.lowercased() ?? ""
            if loginPathMarkers.contains(where: location.contains) || location.contains("returnurl") {
                throw PortalError.sessionExpired
            }
            throw PortalError.http(response.statusCode)
        }

        let finalPath = response.finalURL.path.lowercased()
        if loginPathMarkers.contains(where: finalPath.contains) {
            throw PortalError.sessionExpired
        }

        if response.statusCode == 401 || response.statusCode == 403 {
            if looksLikeLogin(response.text) { throw PortalError.sessionExpired }
            throw PortalError.http(response.statusCode)
        }

        if response.statusCode >= 500 {
            throw PortalError.portalUnavailable("The portal is busy. Try again in a moment.")
        }

        if looksLikeAjaxLoginRedirect(response.text) {
            throw PortalError.sessionExpired
        }

        if looksLikeLogin(response.text) {
            throw PortalError.sessionExpired
        }
    }

    public static func looksLikeLogin(_ body: String) -> Bool {
        let lower = body.lowercased()
        let markers = [
            "maincontent_password",
            "maincontent_registrationnumber",
            "log in - studentservice",
            "name=\"ctl00$maincontent$capcha\"",
            "name=\"ctl00$maincontent$password\""
        ]
        return markers.contains { lower.contains($0) }
    }

    public static func looksLikeAjaxLoginRedirect(_ body: String) -> Bool {
        guard body.hasPrefix("0|") || body.contains("|pageRedirect|") else { return false }
        let lower = body.lowercased()
        return lower.contains("/account/login") || lower.contains("/services/login") || lower.contains("returnurl")
    }
}
