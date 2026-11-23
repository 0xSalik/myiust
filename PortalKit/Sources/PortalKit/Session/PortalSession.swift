import Foundation

public struct PortalRequest: Sendable {
    public enum Method: String, Sendable {
        case get = "GET"
        case post = "POST"
    }

    public var url: URL
    public var method: Method
    public var headers: [String: String]
    public var body: Data?
    public var isLoginRequest: Bool
    public var allowsRetry: Bool

    public init(
        url: URL,
        method: Method = .get,
        headers: [String: String] = [:],
        body: Data? = nil,
        isLoginRequest: Bool = false,
        allowsRetry: Bool? = nil
    ) {
        self.url = url
        self.method = method
        self.headers = headers
        self.body = body
        self.isLoginRequest = isLoginRequest
        self.allowsRetry = allowsRetry ?? (method == .get)
    }

    public static func get(_ url: URL, headers: [String: String] = [:]) -> PortalRequest {
        PortalRequest(url: url, method: .get, headers: headers)
    }

    public static func postForm(
        _ url: URL,
        fields: [String: String],
        headers: [String: String] = [:],
        isLoginRequest: Bool = false
    ) -> PortalRequest {
        var merged = headers
        merged["Content-Type"] = "application/x-www-form-urlencoded; charset=utf-8"
        return PortalRequest(
            url: url,
            method: .post,
            headers: merged,
            body: PostBack.encode(fields).data(using: .utf8),
            isLoginRequest: isLoginRequest,
            allowsRetry: false
        )
    }
}

/// A small serial executor used by PortalSession. An actor alone is reentrant
/// across awaits; this gate guarantees one portal request at a time.
private actor RequestGate {
    private var busy = false
    private var waiters: [CheckedContinuation<Void, Never>] = []

    func acquire() async {
        if !busy {
            busy = true
            return
        }
        await withCheckedContinuation { continuation in
            waiters.append(continuation)
        }
    }

    func release() {
        if waiters.isEmpty {
            busy = false
        } else {
            let next = waiters.removeFirst()
            next.resume()
        }
    }
}

private final class RedirectRecorder: NSObject, URLSessionTaskDelegate, @unchecked Sendable {
    private let lock = NSLock()
    private var recorded: [URL] = []
    private let allowedHost: String
    private let maxHops: Int

    init(allowedHost: String, maxHops: Int = 10) {
        self.allowedHost = allowedHost.lowercased()
        self.maxHops = maxHops
    }

    func hops() -> [URL] {
        lock.lock(); defer { lock.unlock() }
        return recorded
    }

    func urlSession(
        _ session: URLSession,
        task: URLSessionTask,
        willPerformHTTPRedirection response: HTTPURLResponse,
        newRequest request: URLRequest,
        completionHandler: @escaping (URLRequest?) -> Void
    ) {
        guard let url = request.url, let host = url.host?.lowercased() else {
            completionHandler(nil)
            return
        }
        lock.lock()
        recorded.append(url)
        let count = recorded.count
        lock.unlock()

        if count > maxHops || host != allowedHost {
            completionHandler(nil)
        } else {
            completionHandler(request)
        }
    }
}

public actor PortalSession {
    public static let portalHost = "studentservice.iust.ac.in"
    public static let portalBaseURL = URL(string: "https://studentservice.iust.ac.in/")!

    /// The IIS front end rejects unknown user agents before the application
    /// sees the request. This desktop-class identifier is used by both the
    /// native HTTP session and the fallback web view.
    public static let userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/156.0.0.0 Safari/537.36"

    private var jar: CookieJar
    private let vault: SessionVault
    private let gate = RequestGate()
    private var lastRequestAt: Date = .distantPast
    private var inFlightGETs: [String: Task<PortalResponse, Error>] = [:]
    /// The portal blocks clients that ask too quickly, so requests are paced
    /// like a person moving through pages rather than fired in a burst.
    private let minimumSpacing: TimeInterval = 1.2
    /// A hard ceiling on top of the spacing: never more than this many portal
    /// requests in a rolling minute, whatever the app is asked to do.
    private let requestsPerMinute = 24
    private var recentRequests: [Date] = []
    private var blockedUntil: Date?

    private let urlSession: URLSession

    public init(
        jar: CookieJar = CookieJar(),
        vault: SessionVault = .shared,
        syntheticLifetime: TimeInterval = 30 * 60
    ) {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.httpShouldSetCookies = false
        configuration.httpCookieAcceptPolicy = .never
        configuration.httpCookieStorage = nil
        configuration.urlCache = nil
        configuration.requestCachePolicy = .reloadIgnoringLocalCacheData
        configuration.timeoutIntervalForRequest = 30
        configuration.timeoutIntervalForResource = 60
        configuration.waitsForConnectivity = false
        configuration.httpAdditionalHeaders = [
            "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language": "en-IN,en;q=0.9",
            "User-Agent": Self.userAgent
        ]
        self.urlSession = URLSession(configuration: configuration)
        self.jar = jar
        self.vault = vault
        self.jar.syntheticLifetime = syntheticLifetime
    }

    public func currentJar() -> CookieJar { jar }

    /// When the portal's request block lifts, if one is standing.
    public func requestBlockEnd() -> Date? {
        guard let blockedUntil, blockedUntil > Date() else { return nil }
        return blockedUntil
    }

    /// Restores cookies from the Keychain exactly once at launch. This is kept
    /// explicit so a test or demo session can never accidentally pick up a
    /// previous user's portal cookies.
    public func loadPersistedCookies() async {
        guard let persisted = await vault.loadCookies() else { return }
        jar = persisted
    }

    public func adopt(jar newJar: CookieJar) async {
        jar.importCookies(newJar.allCookies())
        await vault.saveCookies(jar)
    }

    public func replace(jar newJar: CookieJar) async {
        jar = newJar
        await vault.saveCookies(jar)
    }

    public func wipe() async {
        jar.removeAll()
        await vault.deleteAll()
    }

    public func request(_ request: PortalRequest) async throws -> PortalResponse {
        let key = "\(request.method.rawValue) \(request.url.absoluteString)"
        if request.method == .get, let existing = inFlightGETs[key] {
            return try await existing.value
        }

        let task = Task { try await self.perform(request) }
        if request.method == .get {
            inFlightGETs[key] = task
        }
        defer {
            if request.method == .get { inFlightGETs[key] = nil }
        }
        return try await task.value
    }

    private func perform(_ request: PortalRequest) async throws -> PortalResponse {
        // While the portal's block stands, asking again only extends it.
        if let blockedUntil, blockedUntil > Date() {
            throw PortalError.rateLimited(until: blockedUntil)
        }
        await gate.acquire()
        defer { Task { await gate.release() } }

        var attempt = 0
        let maxAttempts = request.allowsRetry ? 3 : 1

        while true {
            attempt += 1
            do {
                let response = try await performOnce(request)
                try ResponseClassifier.classify(response, isLoginRequest: request.isLoginRequest)
                return response
            } catch let error as PortalError {
                if case .rateLimited(let until) = error {
                    blockedUntil = until ?? Date().addingTimeInterval(180)
                    throw error
                }
                if case .portalUnavailable = error, request.allowsRetry, attempt < maxAttempts {
                    try await backoff(attempt: attempt)
                    continue
                }
                if case .network = error, request.allowsRetry, attempt < maxAttempts {
                    try await backoff(attempt: attempt)
                    continue
                }
                throw error
            } catch {
                if request.allowsRetry, attempt < maxAttempts {
                    try await backoff(attempt: attempt)
                    continue
                }
                throw PortalError.network(error.localizedDescription)
            }
        }
    }

    private func performOnce(_ request: PortalRequest) async throws -> PortalResponse {
        let spacing = minimumSpacing - Date().timeIntervalSince(lastRequestAt)
        if spacing > 0 {
            try? await Task.sleep(for: .seconds(spacing))
        }
        await waitForRequestBudget()
        lastRequestAt = Date()
        recentRequests.append(lastRequestAt)

        var urlRequest = URLRequest(url: request.url)
        urlRequest.httpMethod = request.method.rawValue
        urlRequest.httpBody = request.body
        urlRequest.timeoutInterval = 30
        for (key, value) in request.headers {
            urlRequest.setValue(value, forHTTPHeaderField: key)
        }
        if let cookieHeader = jar.cookieHeader(for: request.url) {
            urlRequest.setValue(cookieHeader, forHTTPHeaderField: "Cookie")
        }

        let redirectRecorder = RedirectRecorder(allowedHost: Self.portalHost)
        let (data, response) = try await urlSession.data(for: urlRequest, delegate: redirectRecorder)
        guard let http = response as? HTTPURLResponse else {
            throw PortalError.network("Invalid response")
        }

        let setCookieHeaders = Self.extractSetCookieHeaders(from: http)
        jar.merge(setCookieHeaders: setCookieHeaders, for: http.url ?? request.url)
        jar.removeExpired()
        await vault.saveCookies(jar)

        let headers = Self.headerDictionary(http)
        let text = Self.decode(data: data, contentType: http.value(forHTTPHeaderField: "Content-Type"))
        let finalURL = http.url ?? request.url

        return PortalResponse(
            data: data,
            statusCode: http.statusCode,
            finalURL: finalURL,
            headers: headers,
            text: text,
            setCookieHeaders: setCookieHeaders,
            redirects: redirectRecorder.hops()
        )
    }

    /// Keeps the app inside a rolling per-minute budget so a screen that reads
    /// many pages can never look like a flood to the portal.
    private func waitForRequestBudget() async {
        while true {
            let cutoff = Date().addingTimeInterval(-60)
            recentRequests.removeAll { $0 < cutoff }
            guard recentRequests.count >= requestsPerMinute, let oldest = recentRequests.first else { return }
            let wait = 60 - Date().timeIntervalSince(oldest) + 0.25
            if wait <= 0 { continue }
            try? await Task.sleep(for: .seconds(min(wait, 65)))
        }
    }

    private func backoff(attempt: Int) async throws {
        let base = pow(2.0, Double(attempt - 1)) * 0.8
        let jitter = Double.random(in: 0...0.4)
        let seconds = min(base + jitter, 8)
        try await Task.sleep(for: .seconds(seconds))
    }

    // MARK: - Header and encoding helpers

    private static func headerDictionary(_ response: HTTPURLResponse) -> [String: String] {
        var result: [String: String] = [:]
        for (key, value) in response.allHeaderFields {
            guard let key = key as? String else { continue }
            result[key] = String(describing: value)
        }
        return result
    }

    private static func extractSetCookieHeaders(from response: HTTPURLResponse) -> [String] {
        let values = response.allHeaderFields.compactMap { key, value -> [String]? in
            guard let key = key as? String, key.lowercased() == "set-cookie" else { return nil }
            if let array = value as? [String] { return array }
            if let string = value as? String { return splitSetCookieHeader(string) }
            return nil
        }.flatMap { $0 }
        return values
    }

    /// HTTPURLResponse often coalesces multiple Set-Cookie headers. A comma
    /// inside Expires must not split a cookie, so only split before `name=`.
    static func splitSetCookieHeader(_ header: String) -> [String] {
        if header.contains("\n") {
            return header.split(separator: "\n").map(String.init)
        }
        let pattern = #",\s*(?=[A-Za-z0-9_!#$%&'*+.^`|~\-]+=)"#
        guard let regex = try? NSRegularExpression(pattern: pattern) else { return [header] }
        let range = NSRange(header.startIndex..<header.endIndex, in: header)
        let matches = regex.matches(in: header, range: range)
        guard !matches.isEmpty else { return [header] }

        var parts: [String] = []
        var start = header.startIndex
        for match in matches {
            guard let matchRange = Range(match.range, in: header) else { continue }
            parts.append(String(header[start..<matchRange.lowerBound]))
            start = matchRange.upperBound
        }
        parts.append(String(header[start...]))
        return parts.map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
    }

    private static func decode(data: Data, contentType: String?) -> String {
        if let contentType, let charsetRange = contentType.range(of: "charset=", options: .caseInsensitive) {
            let charset = contentType[charsetRange.upperBound...]
                .split(separator: ";").first?
                .trimmingCharacters(in: .whitespacesAndNewlines)
                .trimmingCharacters(in: CharacterSet(charactersIn: "\"'")) ?? "utf-8"
            let cfEncoding = CFStringConvertIANACharSetNameToEncoding(charset as CFString)
            if cfEncoding != kCFStringEncodingInvalidId {
                let encoding = CFStringConvertEncodingToNSStringEncoding(cfEncoding)
                if let text = String(data: data, encoding: String.Encoding(rawValue: encoding)) {
                    return text
                }
            }
        }
        if let utf8 = String(data: data, encoding: .utf8) { return utf8 }
        if let latin = String(data: data, encoding: .windowsCP1252) { return latin }
        if let iso = String(data: data, encoding: .isoLatin1) { return iso }
        return ""
    }
}
