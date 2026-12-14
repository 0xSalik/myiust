import Foundation
import Observation
import PortalKit

enum AppPhase: Equatable {
    case starting
    case signedOut
    case signedIn
}

enum AppTab: String, CaseIterable, Identifiable, Hashable {
    case home
    case attendance
    case results
    case services
    case profile

    var id: String { rawValue }

    var title: String {
        switch self {
        case .home: return "Home"
        case .attendance: return "Attendance"
        case .results: return "Results"
        case .services: return "Services"
        case .profile: return "Profile"
        }
    }

    var systemImage: String {
        switch self {
        case .home: return "house.fill"
        case .attendance: return "calendar.badge.clock"
        case .results: return "chart.bar.doc.horizontal"
        case .services: return "square.grid.2x2"
        case .profile: return "person.crop.circle"
        }
    }
}

struct AppMessage: Identifiable, Equatable {
    let id = UUID()
    var title: String
    var message: String
    var isError: Bool
}

/// The state of one generic portal service rendered natively.
struct ServicePageState {
    var page: PortalPage?
    /// The values the user has entered or changed, keyed by control name.
    var values: [String: String] = [:]
    var isLoading = false
    var isSubmitting = false
    var error: String?
    /// Set after a submission so the screen can explain the portal's answer.
    var resultNotice: String?

    /// The values a browser would send for the untouched form.
    static func initialValues(for page: PortalPage) -> [String: String] {
        var values: [String: String] = [:]
        for control in page.controls {
            switch control.kind {
            case .radio:
                if !control.value.isEmpty { values[control.name] = control.value }
            case .checkbox:
                values[control.name] = control.value
            default:
                values[control.name] = control.value
            }
        }
        return values
    }

    /// The values that will actually be sent, with the user's edits applied.
    static func submissionValues(for page: PortalPage, overrides: [String: String]) -> [String: String] {
        var values = page.submissionValues
        for control in page.controls {
            guard let override = overrides[control.name] else { continue }
            switch control.kind {
            case .checkbox, .radio:
                if override.isEmpty {
                    values.removeValue(forKey: control.name)
                } else {
                    values[control.name] = override
                }
            default:
                values[control.name] = override
            }
        }
        return values
    }
}

enum CaptchaModule: Equatable, Sendable {
    case results
    case awards(semester: String)
    case coursesForExam(session: String)

    var title: String {
        switch self {
        case .results:
            return "Results"
        case .awards:
            return "Awards"
        case .coursesForExam:
            return "Courses for Exam"
        }
    }

    var selectionLabel: String? {
        switch self {
        case .results:
            return nil
        case .awards(let semester):
            return "Semester \(semester)"
        case .coursesForExam(let session):
            return session
        }
    }
}

@MainActor
@Observable
final class AppModel {
    #if DEBUG
    private static let demoKey = "portico.demoMode"
    #endif

    var phase: AppPhase = .starting
    var selectedTab: AppTab = .home
    private(set) var isDemo: Bool
    private(set) var client: any PortalClient

    var profile: StudentProfile?
    var dashboard: DashboardSnapshot?
    var attendance: AttendanceOverview?
    var results: ResultsSnapshot?
    var fees: FeeStatement?
    var registration: RegistrationSnapshot?

    /// Generic native pages, keyed by service route.
    var servicePages: [String: ServicePageState] = [:]
    /// Captcha images for native pages that ask for a portal code.
    var serviceCaptchaImages: [String: Data] = [:]
    /// The portal's month filters for the attendance session.
    var attendanceMonths: [AttendanceMonthOption] = []
    /// Day-by-day attendance, keyed by course and month.
    var dailyAttendance: [String: AttendanceDaily] = [:]

    static func dailyKey(_ courseId: String, _ month: String) -> String {
        "\(courseId)|\(month.uppercased())"
    }
    var isLoadingDaily = false
    var dailyError: String?

    var sessionName: String?
    var availableSessions: [String] = []

    var loginChallenge: LoginChallenge?
    var loginChallengeGeneration = 0
    var loginError: String?
    var rememberedRegistration = ""
    var rememberedPassword = ""
    var hasRememberedCredentials = false

    var captchaModule: CaptchaModule?
    var captchaChallenge: CaptchaChallenge?
    var captchaTables: CaptchaSubmission?
    var captchaTablesModule: CaptchaModule?
    var captchaError: String?
    var captchaSheetPresented = false
    var isLoadingChallenge = false
    var isSubmittingCaptcha = false

    var message: AppMessage?

    var isLoadingDashboard = false
    var isLoadingAttendance = false
    var isLoadingFees = false
    var isLoadingRegistration = false
    var isLoadingLogin = false
    var isLoadingReceipt = false

    var homeError: String?
    var attendanceError: String?
    var feesError: String?
    var registrationError: String?
    var resultsError: String?
    var receiptError: String?

    /// Fetches the portal's invisible browser-check token from the bundled
    /// web view. Set by the login screen, which owns the web view. Returns
    /// an empty string when the page has no such field, and nil when the
    /// check could not finish. The token is never stored.
    @ObservationIgnored var loginBrowserTokenProvider: (@MainActor () async -> String?)?

    /// Token harvested while the login challenge loads, and when it was
    /// harvested. Kept in memory only, cleared after one sign-in attempt.
    @ObservationIgnored private var loginBrowserToken: String?
    @ObservationIgnored private var loginBrowserTokenAt: Date?

    /// Google tokens live about two minutes. Harvesting at challenge load
    /// plus this freshness window keeps sign-in posts inside that life
    /// without loading the portal page again between the code image being
    /// shown and the post going out.
    private static let browserTokenFreshInterval: TimeInterval = 90

    @ObservationIgnored private let defaults = UserDefaults.standard
    @ObservationIgnored private var cache: SnapshotCache?
    @ObservationIgnored private var didStart = false
    @ObservationIgnored private var didLoadRememberedCredentials = false
    @ObservationIgnored private var shouldReset = false

    init() {
        let arguments = ProcessInfo.processInfo.arguments
        shouldReset = arguments.contains("-reset")
        #if DEBUG
        var demoMode = arguments.contains("-demo")
            || UserDefaults.standard.bool(forKey: Self.demoKey)
        if shouldReset {
            demoMode = false
            defaults.removeObject(forKey: Self.demoKey)
        }
        isDemo = demoMode
        client = demoMode ? MockPortalClient() : LivePortalClient()
        cache = try? SnapshotCache()
        if demoMode {
            seedDemo()
            phase = .signedIn
        }
        #else
        // Demo mode is compiled only into Debug builds, previews, and UI tests.
        isDemo = false
        client = LivePortalClient()
        cache = try? SnapshotCache()
        #endif
    }

    // MARK: - Lifecycle

    func start() async {
        guard !didStart else { return }
        didStart = true
        if shouldReset {
            await SessionVault.shared.deleteAll()
            await WebCookieBridge.clearPortalData()
            cache?.clear()
            rememberedRegistration = ""
            rememberedPassword = ""
            hasRememberedCredentials = false
        }
        guard !isDemo else {
            seedDemo()
            phase = .signedIn
            return
        }
        await restoreSession()
    }

    private func restoreSession() async {
        isLoadingDashboard = true
        defer { isLoadingDashboard = false }

        if let live = client as? LivePortalClient {
            await live.portalSession().loadPersistedCookies()
        }

        do {
            guard try await client.restoreSession() else {
                phase = .signedOut
                return
            }
            phase = .signedIn
            loadCachedData()
            do {
                let snapshot = try await client.dashboard()
                apply(snapshot)
                homeError = nil
            } catch is CancellationError {
                didStart = false
                return
            } catch {
                if consumeSessionExpiry(error) { return }
                homeError = readable(error)
            }
        } catch is CancellationError {
            didStart = false
            return
        } catch {
            if consumeSessionExpiry(error) { return }
            // A network blip, outage, or portal rate limit is not a sign-out.
            // Keep the saved session and cached record, then let Home retry.
            if isTransientRestoreError(error) {
                loadCachedData()
                phase = .signedIn
                loginError = nil
                homeError = readable(error)
            } else {
                phase = .signedOut
                loginError = readable(error)
            }
        }
    }

    private func isTransientRestoreError(_ error: Error) -> Bool {
        guard let portalError = error as? PortalError else { return false }
        switch portalError {
        case .network, .portalUnavailable, .rateLimited:
            return true
        case .http(let code):
            return code == 429 || (500...599).contains(code)
        default:
            return false
        }
    }

    func prepareLogin() async {
        guard phase == .signedOut || phase == .starting else { return }
        await loadRememberedCredentialsIfNeeded()
        if loginChallenge == nil {
            await refreshLoginChallenge()
        }
    }

    private func loadRememberedCredentialsIfNeeded() async {
        guard !didLoadRememberedCredentials else { return }
        didLoadRememberedCredentials = true
        guard let credentials = await SessionVault.shared.loadCredentials() else { return }
        rememberedRegistration = credentials.registrationNumber
        rememberedPassword = credentials.password
        hasRememberedCredentials = true
    }

    // MARK: - Sign in

    func refreshLoginChallenge() async {
        #if DEBUG
        guard !isDemo else {
            loginChallenge = DemoData.loginChallenge()
            return
        }
        #endif
        isLoadingChallenge = true
        defer { isLoadingChallenge = false }
        loginBrowserToken = nil
        loginBrowserTokenAt = nil
        // Run the portal's invisible browser check BEFORE fetching the
        // challenge. Loading the login page (and any image it references)
        // can make the server replace the expected image code, so the
        // image fetched for display afterwards must be the last one.
        // The harvested token then rides along with the sign-in post.
        if !client.isDemo, let provider = loginBrowserTokenProvider,
           let token = await provider() {
            loginBrowserToken = token
            loginBrowserTokenAt = .now
        }
        do {
            loginChallenge = try await client.loginChallenge()
            loginChallengeGeneration += 1
        } catch {
            if !consumeSessionExpiry(error) {
                loginError = "Could not load the portal sign-in page. \(readable(error))"
            }
            loginChallenge = nil
        }
    }

    func signIn(
        registrationNumber: String,
        password: String,
        captcha: String,
        remember: Bool
    ) async -> Bool {
        guard let challenge = loginChallenge else {
            loginError = "Get a fresh portal code and try again."
            return false
        }
        guard !registrationNumber.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            loginError = "Enter your registration number."
            return false
        }
        guard !password.isEmpty else {
            loginError = "Enter your password."
            return false
        }
        guard !captcha.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            loginError = "Enter the characters shown in the portal image."
            return false
        }

        isLoadingLogin = true
        loginError = nil
        defer { isLoadingLogin = false }

        // The portal page generates its invisible Google token with its own
        // script, harvested while the challenge loaded. A plain HTTP post
        // sends that field empty and the portal turns the sign-in away
        // without blaming the image code. Reuse the harvested token while
        // it is fresh so nothing loads the portal page between the code
        // image being shown and this post. If it has gone stale, harvest
        // a fresh one now; the harvest web view blocks captcha image
        // loads, so the entered code stays the expected one. If the
        // check cannot finish, stop before posting: the code has not
        // been consumed and can be retried as it stands.
        var browserToken: String?
        if challenge.hasBrowserVerification, !client.isDemo {
            let fresh = loginBrowserTokenAt.map {
                Date().timeIntervalSince($0) < Self.browserTokenFreshInterval
            } ?? false
            if fresh {
                browserToken = loginBrowserToken?.isEmpty == false ? loginBrowserToken : nil
            } else if let provider = loginBrowserTokenProvider {
                guard let token = await provider() else {
                    loginError = PortalError.browserVerificationRequired.errorDescription
                    return false
                }
                browserToken = token.isEmpty ? nil : token
                loginBrowserToken = token
                loginBrowserTokenAt = .now
            } else {
                loginError = PortalError.browserVerificationRequired.errorDescription
                return false
            }
            // Single-use: never reuse a token across attempts.
            loginBrowserToken = nil
            loginBrowserTokenAt = nil
        }

        do {
            try await client.signIn(
                registrationNumber: registrationNumber.trimmingCharacters(in: .whitespacesAndNewlines),
                password: password,
                captcha: captcha.trimmingCharacters(in: .whitespacesAndNewlines),
                challenge: challenge,
                remember: remember,
                browserToken: browserToken
            )
            await finishSignIn(
                remember: remember,
                registrationNumber: registrationNumber.trimmingCharacters(in: .whitespacesAndNewlines),
                password: password
            )
            return true
        } catch {
            if consumeSessionExpiry(error) { return false }
            loginError = readable(error)
            // Captchas are single-use. Never reuse a failed challenge.
            await refreshLoginChallenge()
            return false
        }
    }

    func signInWithWebCookies(_ cookies: [StoredCookie]) async -> Bool {
        guard !cookies.isEmpty else {
            loginError = "The portal did not return a session. Try again."
            return false
        }
        isLoadingLogin = true
        loginError = nil
        defer { isLoadingLogin = false }

        await client.adoptCookies(cookies)
        do {
            guard try await client.restoreSession() else {
                loginError = "The browser session could not be used by MyIUST. Try again, or use the portal page for this module."
                return false
            }
            await finishSignIn(remember: false, registrationNumber: "", password: "")
            return true
        } catch {
            if !consumeSessionExpiry(error) {
                loginError = readable(error)
            }
            return false
        }
    }

    private func finishSignIn(remember: Bool, registrationNumber: String, password: String) async {
        phase = .signedIn
        selectedTab = .home
        loginChallenge = nil
        loginError = nil
        captchaError = nil

        // A fresh authentication starts a fresh cache so one student's cached
        // snapshot can never appear for another account on a shared device.
        cache?.clear()

        if remember, !registrationNumber.isEmpty {
            await SessionVault.shared.saveCredentials(
                StoredCredentials(registrationNumber: registrationNumber, password: password)
            )
            rememberedRegistration = registrationNumber
            rememberedPassword = password
            hasRememberedCredentials = true
        } else if !registrationNumber.isEmpty {
            await SessionVault.shared.deleteCredentials()
            rememberedPassword = ""
            hasRememberedCredentials = false
        }

        do {
            let snapshot = try await client.dashboard()
            apply(snapshot)
            homeError = nil
        } catch {
            if consumeSessionExpiry(error) { return }
            homeError = readable(error)
        }
    }

    var portalLoginURL: URL { client.loginURL }

    func signOut() async {
        phase = .starting
        await client.signOut()
        await SessionVault.shared.deleteCredentials()
        await WebCookieBridge.clearPortalData()
        cache?.clear()
        clearSessionData()
        hasRememberedCredentials = false
        rememberedRegistration = ""
        rememberedPassword = ""
        loginChallenge = nil
        loginError = nil
        #if DEBUG
        defaults.set(false, forKey: Self.demoKey)
        #endif
        isDemo = false
        client = LivePortalClient()
        selectedTab = .home
        didStart = true
        phase = .signedOut
    }

    // MARK: - Demo

    #if DEBUG
    func enterDemo() {
        isDemo = true
        defaults.set(true, forKey: Self.demoKey)
        client = MockPortalClient()
        clearSessionData()
        seedDemo()
        phase = .signedIn
        selectedTab = .home
        message = AppMessage(
            title: "Demo mode",
            message: "You are exploring MyIUST with fictional data. No portal session, credentials, or real student record is being used.",
            isError: false
        )
    }

    func leaveDemo() async {
        isDemo = false
        defaults.set(false, forKey: Self.demoKey)
        client = LivePortalClient()
        clearSessionData()
        phase = .starting
        selectedTab = .home
        await restoreSession()
    }
    #else
    func enterDemo() {}
    func leaveDemo() async {}
    #endif

    private func seedDemo() {
        #if DEBUG
        profile = DemoData.student
        dashboard = DashboardSnapshot(
            profile: DemoData.student,
            services: ServiceCatalog.all,
            balanceText: DemoData.fees.balanceText
        )
        attendance = DemoData.attendance
        registration = DemoData.registration
        fees = DemoData.fees
        availableSessions = [
            "AUTUMN-2026", "SPRING-2026", "AUTUMN-2025",
            "SPRING-2025", "AUTUMN-2024", "SPRING-2024"
        ]
        sessionName = "AUTUMN-2026"
        attendanceMonths = DemoData.attendanceMonths
        loginChallenge = DemoData.loginChallenge()
        loginError = nil
        homeError = nil
        #endif
    }

    // MARK: - Dashboard

    func loadHome() async {
        if isDemo {
            if dashboard == nil { seedDemo() }
            return
        }
        await loadDashboard(force: false)
    }

    func refreshHome() async {
        if isDemo {
            seedDemo()
            return
        }
        await loadDashboard(force: true)
    }

    func loadDashboard(force: Bool) async {
        guard phase == .signedIn else { return }
        if isDemo {
            if dashboard == nil { seedDemo() }
            return
        }
        if !force, dashboard != nil, profile != nil { return }
        if !force, isLoadingDashboard { return }
        isLoadingDashboard = true
        defer { isLoadingDashboard = false }
        do {
            let snapshot = try await client.dashboard()
            apply(snapshot)
            homeError = nil
        } catch {
            if consumeSessionExpiry(error) { return }
            homeError = readable(error)
        }
    }

    private func apply(_ snapshot: DashboardSnapshot) {
        dashboard = snapshot
        profile = snapshot.profile
        cache?.save(snapshot.profile, key: CacheKey.profile)
    }

    // MARK: - Attendance

    func loadAttendanceIfNeeded() async {
        guard phase == .signedIn else { return }
        if isDemo {
            if attendance == nil { seedDemo() }
            return
        }
        if attendance == nil {
            await loadAttendance()
        } else if availableSessions.isEmpty {
            await loadAvailableSessions()
        }
    }

    func loadAvailableSessions() async {
        guard phase == .signedIn, !isDemo else { return }
        guard availableSessions.isEmpty else { return }
        do {
            let sessions = try await client.attendanceSessions()
            availableSessions = sessions
            if sessionName == nil { sessionName = sessions.first }
        } catch {
            // A session list is a convenience; failure here must not hide attendance.
        }
    }

    func loadAttendance(session: String? = nil, force: Bool = false) async {
        guard phase == .signedIn else { return }
        if isDemo {
            if attendance == nil { seedDemo() }
            return
        }
        guard !isLoadingAttendance else { return }
        if !force, session == nil, attendance != nil {
            await loadAvailableSessions()
            return
        }
        isLoadingAttendance = true
        attendanceError = nil
        defer { isLoadingAttendance = false }

        do {
            if availableSessions.isEmpty {
                availableSessions = (try? await client.attendanceSessions()) ?? []
            }
            let target = session ?? sessionName ?? availableSessions.first
            let snapshot = try await client.attendance(session: target)
            attendance = snapshot
            sessionName = target ?? snapshot.courses.first?.session
            if availableSessions.isEmpty, let sessionName {
                availableSessions = [sessionName]
            }
            cache?.save(snapshot, key: CacheKey.attendance)
        } catch {
            if consumeSessionExpiry(error) { return }
            attendanceError = readable(error)
        }
    }

    // MARK: - Daily attendance

    func loadAttendanceMonthsIfNeeded() async {
        guard phase == .signedIn, !isDemo else { return }
        guard attendanceMonths.isEmpty else { return }
        attendanceMonths = (try? await client.attendanceMonthOptions(session: sessionName)) ?? []
    }

    func loadDailyAttendance(
        course: Course,
        session: String,
        month: AttendanceMonthOption,
        force: Bool = false
    ) async {
        guard phase == .signedIn else { return }
        #if DEBUG
        if isDemo {
            var daily = DemoData.dailyAttendance
            daily.courseId = course.id
            daily.courseName = course.name
            daily.session = session
            daily.month = month.label
            daily.monthNumber = month.monthNumber
            dailyAttendance[Self.dailyKey(course.id, month.label)] = daily
            return
        }
        #endif
        guard !isLoadingDaily else { return }
        let key = Self.dailyKey(course.id, month.label)
        if !force, dailyAttendance[key] != nil { return }
        isLoadingDaily = true
        dailyError = nil
        defer { isLoadingDaily = false }
        do {
            let daily = try await client.attendanceDaily(
                course: course,
                session: session,
                month: month
            )
            dailyAttendance[key] = daily
        } catch {
            if consumeSessionExpiry(error) { return }
            dailyError = readable(error)
        }
    }

    func clearDailyAttendance() {
        dailyAttendance = [:]
        dailyError = nil
    }

    // MARK: - Generic native service pages

    func serviceState(for route: String) -> ServicePageState {
        servicePages[route] ?? ServicePageState()
    }

    func loadServicePage(_ item: ServiceItem, force: Bool = false) async {
        guard phase == .signedIn else { return }
        let existing = servicePages[item.route]
        if !force, existing?.page != nil, existing?.error == nil { return }
        if existing?.isLoading == true { return }

        var state = existing ?? ServicePageState()
        state.isLoading = true
        state.error = nil
        servicePages[item.route] = state

        do {
            let page = try await client.portalPage(route: item.resolvedRoute)
            var updated = ServicePageState()
            updated.page = page
            updated.values = ServicePageState.initialValues(for: page)
            servicePages[item.route] = updated
            serviceCaptchaImages[item.route] = nil
            if page.hasCaptcha { await loadServiceCaptcha(item) }
        } catch {
            if consumeSessionExpiry(error) { return }
            var failed = state
            failed.isLoading = false
            failed.error = readable(error)
            servicePages[item.route] = failed
        }
    }

    /// Loads the portal's captcha image for a native form.
    func loadServiceCaptcha(_ item: ServiceItem) async {
        guard let page = servicePages[item.route]?.page,
              let urlString = page.captchaImageURL else { return }
        do {
            let data = try await client.portalImage(url: urlString)
            serviceCaptchaImages[item.route] = data
        } catch {
            if consumeSessionExpiry(error) { return }
            var state = serviceState(for: item.route)
            state.error = readable(error)
            servicePages[item.route] = state
        }
    }

    func setServiceValue(_ value: String, name: String, route: String) {
        var state = serviceState(for: route)
        state.values[name] = value
        servicePages[route] = state
    }

    /// Submits the native page's form. The caller must confirm first.
    func submitServicePage(_ item: ServiceItem, action: PortalAction) async {
        // Destructive services never reach the native surface, and the app
        // never posts to a cancel route, whatever the page asks for.
        guard !item.isDestructive,
              !item.resolvedRoute.lowercased().contains("cancel") else { return }
        guard let state = servicePages[item.route], let page = state.page else { return }
        var working = state
        working.isSubmitting = true
        working.error = nil
        servicePages[item.route] = working

        do {
            let values = ServicePageState.submissionValues(for: page, overrides: state.values)
            let result = try await client.submitPortalPage(
                page: page,
                values: values,
                action: action
            )
            var updated = ServicePageState()
            updated.page = result
            updated.values = ServicePageState.initialValues(for: result)
            updated.resultNotice = result.notices.first ?? "The portal accepted the request."
            servicePages[item.route] = updated
        } catch {
            if consumeSessionExpiry(error) { return }
            var failed = working
            failed.isSubmitting = false
            failed.error = readable(error)
            servicePages[item.route] = failed
        }
    }

    // MARK: - Results and captcha modules

    func beginResults() async {
        await beginCaptcha(.results)
    }

    func beginAwards(semester: String) async {
        await beginCaptcha(.awards(semester: semester))
    }

    func beginCoursesForExam(session: String) async {
        await beginCaptcha(.coursesForExam(session: session))
    }

    func beginCaptcha(_ module: CaptchaModule) async {
        guard phase == .signedIn else { return }
        captchaModule = module
        captchaTables = nil
        captchaTablesModule = nil
        captchaError = nil
        captchaChallenge = nil
        resultsError = nil
        isLoadingChallenge = true
        defer { isLoadingChallenge = false }

        do {
            let challenge = try await challenge(for: module)
            captchaChallenge = challenge
            captchaSheetPresented = true
        } catch {
            if consumeSessionExpiry(error) { return }
            let detail = readable(error)
            switch module {
            case .results:
                resultsError = detail
            default:
                message = AppMessage(title: "\(module.title) unavailable", message: detail, isError: true)
            }
        }
    }

    func submitCaptcha(code: String) async {
        guard let module = captchaModule, let challenge = captchaChallenge else { return }
        guard !code.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            captchaError = "Enter the characters shown in the image."
            return
        }
        isSubmittingCaptcha = true
        captchaError = nil
        defer { isSubmittingCaptcha = false }

        do {
            switch module {
            case .results:
                let snapshot = try await client.results(code: code, challenge: challenge)
                results = snapshot
                cache?.save(snapshot, key: CacheKey.results)
                resultsError = nil
            case .awards:
                captchaTables = try await client.awards(code: code, challenge: challenge)
                captchaTablesModule = module
            case .coursesForExam:
                captchaTables = try await client.coursesForExam(code: code, challenge: challenge)
                captchaTablesModule = module
            }
            captchaChallenge = nil
            captchaError = nil
            captchaSheetPresented = false
            captchaModule = nil
        } catch {
            if consumeSessionExpiry(error) {
                captchaSheetPresented = false
                return
            }
            if case PortalError.captchaIncorrect = error {
                captchaError = "That code was not correct. A fresh code was loaded; try the new one."
                await refreshCaptcha()
            } else {
                captchaError = readable(error)
            }
        }
    }

    func refreshCaptcha() async {
        guard let module = captchaModule else { return }
        isLoadingChallenge = true
        defer { isLoadingChallenge = false }
        do {
            captchaChallenge = try await challenge(for: module)
        } catch {
            if consumeSessionExpiry(error) {
                captchaSheetPresented = false
                return
            }
            captchaError = "Could not load a fresh code. \(readable(error))"
        }
    }

    func cancelCaptcha() {
        captchaSheetPresented = false
        captchaChallenge = nil
        captchaError = nil
        captchaModule = nil
    }

    func clearCaptchaTables() {
        captchaTables = nil
        captchaTablesModule = nil
    }

    private func challenge(for module: CaptchaModule) async throws -> CaptchaChallenge {
        #if DEBUG
        if isDemo {
            return DemoData.captchaChallenge(purpose: captchaPurpose(for: module))
        }
        #endif
        switch module {
        case .results:
            return try await client.resultsChallenge()
        case .awards(let semester):
            return try await client.awardsChallenge(semester: semester)
        case .coursesForExam(let session):
            return try await client.coursesForExamChallenge(session: session)
        }
    }

    private func captchaPurpose(for module: CaptchaModule) -> CaptchaPurpose {
        switch module {
        case .results: return .results
        case .awards: return .awards
        case .coursesForExam: return .coursesForExam
        }
    }

    // MARK: - Fees and registration

    func loadFeesIfNeeded() async {
        guard phase == .signedIn else { return }
        if isDemo {
            if fees == nil { seedDemo() }
            return
        }
        if fees != nil { return }
        await loadFees(force: false)
    }

    func loadFees(force: Bool) async {
        guard phase == .signedIn else { return }
        if isDemo {
            if fees == nil { seedDemo() }
            return
        }
        if !force, fees != nil { return }
        guard !isLoadingFees else { return }
        isLoadingFees = true
        feesError = nil
        defer { isLoadingFees = false }
        do {
            let statement = try await client.feeStatement()
            fees = statement
            cache?.save(statement, key: CacheKey.fees)
        } catch {
            if consumeSessionExpiry(error) { return }
            feesError = readable(error)
        }
    }

    func receiptDetail(_ receipt: FeeReceipt) async -> ReceiptDetail? {
        guard phase == .signedIn else { return nil }
        isLoadingReceipt = true
        receiptError = nil
        defer { isLoadingReceipt = false }
        do {
            return try await client.receiptDetail(receipt)
        } catch {
            if consumeSessionExpiry(error) { return nil }
            receiptError = readable(error)
            return nil
        }
    }

    func loadRegistrationIfNeeded() async {
        guard phase == .signedIn else { return }
        if isDemo {
            if registration == nil { seedDemo() }
            return
        }
        if registration != nil { return }
        await loadRegistration(force: false)
    }

    func loadRegistration(force: Bool) async {
        guard phase == .signedIn else { return }
        if isDemo {
            if registration == nil { seedDemo() }
            return
        }
        if !force, registration != nil { return }
        guard !isLoadingRegistration else { return }
        isLoadingRegistration = true
        registrationError = nil
        defer { isLoadingRegistration = false }
        do {
            let snapshot = try await client.registrationDetails(session: nil)
            registration = snapshot
            cache?.save(snapshot, key: CacheKey.registration)
            if availableSessions.isEmpty {
                availableSessions = [snapshot.session]
            }
        } catch {
            if consumeSessionExpiry(error) { return }
            registrationError = readable(error)
        }
    }

    // MARK: - Web bridge

    func portalCookies() async -> [StoredCookie] {
        await client.currentCookies()
    }

    func adoptWebCookies(_ cookies: [StoredCookie]) async {
        guard !cookies.isEmpty else { return }
        await client.adoptCookies(cookies)
        if phase == .signedOut {
            _ = await signInWithWebCookies(cookies)
        }
    }

    // MARK: - Cache

    private func loadCachedData() {
        guard let cache else { return }
        if profile == nil, let cached: StudentProfile = cache.load(StudentProfile.self, key: CacheKey.profile) {
            profile = cached
        }
        if attendance == nil, let cached: AttendanceOverview = cache.load(AttendanceOverview.self, key: CacheKey.attendance) {
            attendance = cached
        }
        if results == nil, let cached: ResultsSnapshot = cache.load(ResultsSnapshot.self, key: CacheKey.results) {
            results = cached
        }
        if fees == nil, let cached: FeeStatement = cache.load(FeeStatement.self, key: CacheKey.fees) {
            fees = cached
        }
        if registration == nil, let cached: RegistrationSnapshot = cache.load(RegistrationSnapshot.self, key: CacheKey.registration) {
            registration = cached
        }
    }

    func clearCache() {
        cache?.clear()
        message = AppMessage(
            title: "Cache cleared",
            message: "Cached attendance, results, fees, and profile snapshots were removed from this device. Your portal session is unchanged.",
            isError: false
        )
    }

    // MARK: - Helpers

    var firstName: String {
        guard let name = profile?.name.trimmingCharacters(in: .whitespacesAndNewlines), !name.isEmpty else {
            return "there"
        }
        return String(name.split(separator: " ").first ?? Substring(name))
    }

    var appVersion: String {
        let version = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0"
        let build = Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "1"
        return "\(version) (\(build))"
    }

    var requiredAttendance: Double {
        attendance?.requiredPercentage ?? 75
    }

    var overallAttendanceText: String {
        guard let attendance else { return "Not loaded" }
        return String(format: "%.0f%%", attendance.overallPercentage)
    }

    var cgpaText: String {
        guard let cgpa = results?.calculatedCGPA else { return "Not loaded" }
        return String(format: "%.2f", cgpa)
    }

    var duesText: String {
        guard let balance = dashboard?.balanceText, !balance.isEmpty else {
            return "Not loaded"
        }
        return balance
    }

    func dismissMessage() {
        message = nil
    }

    private func readable(_ error: Error) -> String {
        if let portalError = error as? PortalError {
            return portalError.errorDescription ?? "The portal request failed."
        }
        return "The portal request failed. Try again."
    }

    @discardableResult
    private func consumeSessionExpiry(_ error: Error) -> Bool {
        guard let portalError = error as? PortalError, !isDemo else { return false }
        switch portalError {
        case .sessionExpired, .notAuthenticated:
            if phase == .signedIn {
                phase = .signedOut
                clearSessionData()
                message = AppMessage(
                    title: "Session ended",
                    message: "Your portal session expired. Sign in again when you are ready. Nothing was submitted.",
                    isError: false
                )
            }
            return true
        default:
            return false
        }
    }

    private func clearSessionData() {
        profile = nil
        dashboard = nil
        attendance = nil
        results = nil
        fees = nil
        registration = nil
        sessionName = nil
        availableSessions = []
        servicePages = [:]
        serviceCaptchaImages = [:]
        attendanceMonths = []
        dailyAttendance = [:]
        dailyError = nil
        homeError = nil
        attendanceError = nil
        feesError = nil
        registrationError = nil
        resultsError = nil
        receiptError = nil
        captchaModule = nil
        captchaChallenge = nil
        captchaTables = nil
        captchaTablesModule = nil
        captchaError = nil
        captchaSheetPresented = false
    }

    private enum CacheKey {
        static let profile = "profile"
        static let attendance = "attendance"
        static let results = "results"
        static let fees = "fees"
        static let registration = "registration"
    }
}
