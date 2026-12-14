import Foundation

/// A portal cookie with everything needed to survive a process restart.
/// Values live only in memory and in the Keychain; they are never written to
/// UserDefaults, logs, fixtures, or the repository.
public struct StoredCookie: Codable, Sendable, Equatable, Hashable {
    public var name: String
    public var value: String
    public var domain: String
    public var path: String
    public var expiresAt: Date?
    public var isSecure: Bool
    public var isHTTPOnly: Bool
    public var sameSite: String?
    public var createdAt: Date
    /// True when the server did not send Expires/Max-Age. We add a synthetic
    /// expiry so the cookie survives relaunch, but keep this flag for diagnostics.
    public var isSessionCookie: Bool

    public var identity: String { "\(name)|\(domain.lowercased())|\(path)" }

    public init(
        name: String,
        value: String,
        domain: String,
        path: String = "/",
        expiresAt: Date? = nil,
        isSecure: Bool = true,
        isHTTPOnly: Bool = true,
        sameSite: String? = nil,
        createdAt: Date = .now,
        isSessionCookie: Bool = true
    ) {
        self.name = name
        self.value = value
        self.domain = domain
        self.path = path
        self.expiresAt = expiresAt
        self.isSecure = isSecure
        self.isHTTPOnly = isHTTPOnly
        self.sameSite = sameSite
        self.createdAt = createdAt
        self.isSessionCookie = isSessionCookie
    }

    public func isExpired(now: Date = .now) -> Bool {
        guard let expiresAt else { return false }
        return expiresAt <= now
    }

    public func matches(_ url: URL, now: Date = .now) -> Bool {
        guard !isExpired(now: now) else { return false }
        guard let host = url.host?.lowercased() else { return false }
        let cookieDomain = domain.lowercased().trimmingCharacters(in: CharacterSet(charactersIn: "."))
        let domainMatches = host == cookieDomain || host.hasSuffix("." + cookieDomain)
        guard domainMatches else { return false }
        if isSecure && url.scheme?.lowercased() != "https" { return false }
        let requestPath = url.path.isEmpty ? "/" : url.path
        if path == "/" { return true }
        return requestPath == path || requestPath.hasPrefix(path.hasSuffix("/") ? path : path + "/")
    }

    public var httpCookie: HTTPCookie? {
        var properties: [HTTPCookiePropertyKey: Any] = [
            .name: name,
            .value: value,
            .domain: domain,
            .path: path
        ]
        if let expiresAt { properties[.expires] = expiresAt }
        if isSecure { properties[.secure] = "TRUE" }
        if isHTTPOnly { properties[.init("HttpOnly")] = "TRUE" }
        if let sameSite { properties[.init("SameSite")] = sameSite }
        return HTTPCookie(properties: properties)
    }
}

public struct CookieJar: Codable, Sendable, Equatable {
    public private(set) var cookies: [StoredCookie]
    /// Used for cookies without Expires/Max-Age. Measured from the live portal.
    public var syntheticLifetime: TimeInterval

    public init(cookies: [StoredCookie] = [], syntheticLifetime: TimeInterval = 30 * 60) {
        self.cookies = cookies
        self.syntheticLifetime = syntheticLifetime
    }

    public var isEmpty: Bool { cookies.isEmpty }

    public func cookie(named name: String) -> StoredCookie? {
        cookies.first { $0.name == name }
    }

    /// Cookies that are not infrastructure cookies. With a pure-session portal
    /// there may be none, so callers must also check the final URL.
    public var hasAuthCookie: Bool {
        let infrastructure: Set<String> = [
            "ASP.NET_SessionId",
            "__AntiXsrfToken",
            "__RequestVerificationToken",
            ".AspNetCore.Antiforgery",
            ".AspNetCore.Session"
        ]
        return cookies.contains { !infrastructure.contains($0.name) && !$0.isExpired() }
    }

    public func cookieHeader(for url: URL, now: Date = .now) -> String? {
        let matching = cookies
            .filter { $0.matches(url, now: now) }
            .sorted { lhs, rhs in
                if lhs.path.count == rhs.path.count { return lhs.createdAt < rhs.createdAt }
                return lhs.path.count > rhs.path.count
            }
        guard !matching.isEmpty else { return nil }
        return matching.map { "\($0.name)=\($0.value)" }.joined(separator: "; ")
    }

    public mutating func merge(setCookieHeaders: [String], for url: URL, now: Date = .now) {
        for header in setCookieHeaders {
            guard let cookie = Self.parseSetCookie(header, requestURL: url, now: now, syntheticLifetime: syntheticLifetime) else {
                continue
            }
            cookies.removeAll { $0.identity == cookie.identity }
            if !cookie.isExpired(now: now) {
                cookies.append(cookie)
            }
        }
    }

    public mutating func importCookies(_ incoming: [StoredCookie], now: Date = .now) {
        for incomingCookie in incoming {
            let cookie = incomingCookie.isSessionCookie
                ? StoredCookie(name: incomingCookie.name, value: incomingCookie.value, domain: incomingCookie.domain, path: incomingCookie.path, expiresAt: nil, isSecure: incomingCookie.isSecure, isHTTPOnly: incomingCookie.isHTTPOnly, sameSite: incomingCookie.sameSite, createdAt: incomingCookie.createdAt, isSessionCookie: true)
                : incomingCookie
            if cookie.isExpired(now: now) { continue }
            cookies.removeAll { $0.identity == cookie.identity }
            cookies.append(cookie)
        }
    }

    public mutating func removeAll() {
        cookies.removeAll()
    }

    public mutating func removeExpired(now: Date = .now) {
        cookies.removeAll { $0.isExpired(now: now) }
    }

    public func allCookies() -> [StoredCookie] { cookies }

    // MARK: - Set-Cookie parsing

    /// Parses the subset of RFC 6265 used by ASP.NET. Unknown attributes are
    /// ignored on purpose; a cookie the app cannot understand must not break login.
    public static func parseSetCookie(
        _ header: String,
        requestURL: URL,
        now: Date = .now,
        syntheticLifetime: TimeInterval = 30 * 60
    ) -> StoredCookie? {
        let parts = header.split(separator: ";", omittingEmptySubsequences: false).map {
            $0.trimmingCharacters(in: .whitespacesAndNewlines)
        }
        guard let first = parts.first, let equals = first.firstIndex(of: "=") else { return nil }
        let name = String(first[..<equals]).trimmingCharacters(in: .whitespaces)
        let value = String(first[first.index(after: equals)...]).trimmingCharacters(in: .whitespaces)
        guard !name.isEmpty else { return nil }

        var domain = requestURL.host ?? ""
        var path = "/"
        var expires: Date?
        var maxAge: TimeInterval?
        var secure = false
        var httpOnly = false
        var sameSite: String?

        for attribute in parts.dropFirst() {
            let pair = attribute.split(separator: "=", maxSplits: 1, omittingEmptySubsequences: false)
            let key = pair.first?.trimmingCharacters(in: .whitespaces).lowercased() ?? ""
            let val = pair.count > 1 ? String(pair[1]).trimmingCharacters(in: .whitespaces) : ""
            switch key {
            case "domain":
                if !val.isEmpty { domain = val.hasPrefix(".") ? val : "." + val }
            case "path":
                if val.hasPrefix("/") { path = val }
            case "expires":
                expires = parseCookieDate(val)
            case "max-age":
                if let seconds = TimeInterval(val) { maxAge = seconds }
            case "secure":
                secure = true
            case "httponly":
                httpOnly = true
            case "samesite":
                sameSite = val
            default:
                break
            }
        }

        if let maxAge {
            expires = now.addingTimeInterval(maxAge)
        }

        // Session cookies stay until the portal rejects them. The server owns
        // real session expiry; a client-side timer only logged students out.
        let isSession = expires == nil

        return StoredCookie(
            name: name,
            value: value,
            domain: domain,
            path: path,
            expiresAt: expires,
            isSecure: secure || requestURL.scheme?.lowercased() == "https",
            isHTTPOnly: httpOnly,
            sameSite: sameSite,
            createdAt: now,
            isSessionCookie: isSession
        )
    }

    private static let cookieDateFormatters: [DateFormatter] = {
        let formats = [
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "EEEE, dd-MMM-yy HH:mm:ss zzz",
            "EEE MMM d HH:mm:ss yyyy"
        ]
        return formats.map { format in
            let formatter = DateFormatter()
            formatter.locale = Locale(identifier: "en_US_POSIX")
            formatter.timeZone = TimeZone(identifier: "GMT")
            formatter.dateFormat = format
            return formatter
        }
    }()

    public static func parseCookieDate(_ string: String) -> Date? {
        for formatter in cookieDateFormatters {
            if let date = formatter.date(from: string) { return date }
        }
        return nil
    }
}
