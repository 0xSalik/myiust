import Foundation

public final class LivePortalClient: PortalClient, Sendable {
    public let isDemo = false
    public let loginURL: URL
    private let session: PortalSession
    private let baseURL: URL

    public init(session: PortalSession = PortalSession()) {
        self.session = session
        self.baseURL = PortalSession.portalBaseURL
        self.loginURL = URL(string: "/Account/Login", relativeTo: PortalSession.portalBaseURL)!.absoluteURL
    }

    public func portalSession() -> PortalSession { session }

    // MARK: - Sign in

    public func loginChallenge() async throws -> LoginChallenge {
        let response = try await session.request(
            PortalRequest(
                url: loginURL,
                method: .get,
                isLoginRequest: true
            )
        )

        guard response.finalURL.path.lowercased().contains("login") else {
            throw PortalError.unsupported("You are already signed in")
        }

        let page = try LoginParser.parse(html: response.text, pageURL: response.finalURL)
        guard let captchaURL = page.captchaURL else {
            throw PortalError.parse(page: "login", reason: "captcha image")
        }
        let image = try await fetchImage(captchaURL, referer: page.pageURL)

        return LoginChallenge(
            pageState: page.pageState,
            pageURL: page.pageURL,
            formActionURL: page.formActionURL,
            captchaImageData: image.data,
            captchaImageContentType: image.contentType,
            captchaFieldName: page.captchaFieldName,
            registrationFieldName: page.registrationFieldName,
            passwordFieldName: page.passwordFieldName,
            rememberFieldName: page.rememberFieldName,
            rememberValue: page.rememberValue,
            recaptchaFieldName: page.recaptchaFieldName,
            submitName: page.submitName,
            submitValue: page.submitValue
        )
    }

    public func signIn(
        registrationNumber: String,
        password: String,
        captcha: String,
        challenge: LoginChallenge,
        remember: Bool = false,
        browserToken: String? = nil
    ) async throws {
        let values = Self.loginFieldValues(
            challenge: challenge,
            registrationNumber: registrationNumber,
            password: password,
            captcha: captcha,
            remember: remember,
            browserToken: browserToken
        )
        let fields = PostBack.body(
            pageState: challenge.pageState,
            values: values,
            submit: (challenge.submitName, challenge.submitValue)
        )
        let response = try await session.request(
            PortalRequest.postForm(
                challenge.formActionURL,
                fields: fields,
                headers: [
                    "Origin": "https://\(PortalSession.portalHost)",
                    "Referer": challenge.pageURL.absoluteString
                ],
                isLoginRequest: true
            )
        )

        let stillOnLogin = response.finalURL.path.lowercased().contains("login")
            || response.text.lowercased().contains("maincontent_password")
        if stillOnLogin {
            let messages = LoginParser.validationMessages(in: response.text)
            throw LoginFailure.classify(
                messages: messages,
                hasBrowserVerification: challenge.hasBrowserVerification,
                statusCode: response.statusCode
            )
        }

        if response.statusCode >= 500 {
            throw PortalError.portalUnavailable("The portal is busy. Try again in a moment.")
        }
        if response.statusCode == 403 || response.statusCode == 401 {
            throw PortalError.invalidCredentials
        }
    }

    /// The fields a portal browser would post for sign-in. The invisible
    /// reCAPTCHA field is filled by the portal page's own Google script; an
    /// HTTP client cannot run that script, so the app harvests the token the
    /// script generated in its bundled web view and passes it in here. The
    /// token is used once for this post and never stored or logged.
    static func loginFieldValues(
        challenge: LoginChallenge,
        registrationNumber: String,
        password: String,
        captcha: String,
        remember: Bool,
        browserToken: String?
    ) -> [String: String] {
        var values = [
            challenge.registrationFieldName: registrationNumber,
            challenge.passwordFieldName: password,
            challenge.captchaFieldName: captcha
        ]
        if remember, let rememberFieldName = challenge.rememberFieldName {
            let value = challenge.rememberValue ?? ""
            values[rememberFieldName] = value.isEmpty ? "on" : value
        }
        if let recaptchaFieldName = challenge.recaptchaFieldName {
            let harvested = browserToken?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            values[recaptchaFieldName] = harvested.isEmpty
                ? challenge.pageState.hiddenFields[recaptchaFieldName] ?? ""
                : harvested
        }
        return values
    }

    public func restoreSession() async throws -> Bool {
        let jar = await session.currentJar()
        guard !jar.isEmpty else { return false }
        do {
            _ = try await session.request(PortalRequest.get(url("/Services/AccountDetails")))
            return true
        } catch let error as PortalError {
            switch error {
            case .sessionExpired, .notAuthenticated:
                return false
            case .parse:
                return false
            default:
                throw error
            }
        }
    }

    public func signOut() async {
        defer { Task { await session.wipe() } }
        do {
            let response = try await session.request(PortalRequest.get(url("/Services/Dashboard")))
            let state = try PageState.extract(from: response.text, pageURL: response.finalURL)
            guard let target = Self.logoutEventTarget(in: response.text) else { return }
            let fields = PostBack.body(pageState: state, eventTarget: target)
            _ = try await session.request(
                PortalRequest.postForm(response.finalURL, fields: fields)
            )
        } catch {
            // Local sign-out must always work, even when the portal is gone.
        }
    }

    // MARK: - Profile and dashboard

    public func profile() async throws -> StudentProfile {
        let account = try await session.request(PortalRequest.get(url("/Services/AccountDetails")))
        var profile = try ProfileParser.parse(html: account.text)
        if let registration = try? await registrationDetails(session: nil) {
            profile.rollNumber = registration.rollNumber
            profile.batch = registration.batch
            if profile.programme.isEmpty { profile.programme = registration.programme }
        }
        return profile
    }

    public func dashboard() async throws -> DashboardSnapshot {
        let account = try await session.request(PortalRequest.get(url("/Services/AccountDetails")))
        var profile = try ProfileParser.parse(html: account.text)
        let balance = ProfileParser.balance(html: account.text) ?? ""
        if let registration = try? await registrationDetails(session: nil) {
            profile.rollNumber = registration.rollNumber
            profile.batch = registration.batch
        }
        // The portal's own menu supplies the real address of every service.
        let menu = PortalMenuParser.items(in: account.text)
        return DashboardSnapshot(
            profile: profile,
            services: ServiceCatalog.resolved(with: menu, baseURL: url("/Services/")),
            balanceText: balance
        )
    }

    public func registrationDetails(session sessionName: String? = nil) async throws -> RegistrationSnapshot {
        let response = try await session.request(PortalRequest.get(url("/Services/RegistrationDetails")))
        let initialHTML = response.text
        let sessions = RegistrationParser.sessions(in: initialHTML)
        let selected = RegistrationParser.selectedSession(in: initialHTML)
        let target = sessionName ?? selected ?? sessions.first
        guard let target, !target.isEmpty else {
            throw PortalError.parse(page: "registration", reason: "session")
        }

        let state = try PageState.extract(from: initialHTML, pageURL: response.finalURL)
        let sessionField = DOM.select(try DOM.document(initialHTML), "select#cphMain_dlSession").first
            .map { DOM.attr($0, "name") } ?? "ctl00$cphMain$dlSession"
        let fields = PostBack.body(
            pageState: state,
            values: [sessionField: target],
            eventTarget: sessionField
        )
        let posted = try await session.request(
            PortalRequest.postForm(response.finalURL, fields: fields)
        )
        return try RegistrationParser.parse(html: posted.text, fallbackSession: target)
    }

    // MARK: - Attendance

    public func attendanceSessions() async throws -> [String] {
        let response = try await session.request(PortalRequest.get(url("/Services/Atnd_ViewMonthlyAttendance")))
        return AttendanceParser.sessions(in: response.text)
    }

    public func attendance(session sessionName: String? = nil) async throws -> AttendanceOverview {
        let response = try await session.request(PortalRequest.get(url("/Services/Atnd_ViewMonthlyAttendance")))
        var state = try PageState.extract(from: response.text, pageURL: response.finalURL)
        var html = response.text
        var sessions = AttendanceParser.sessions(in: html)
        var selected = AttendanceParser.selectedSession(in: html)
        let targetSession = sessionName ?? selected ?? sessions.first ?? "AUTUMN-2026"
        let required = AttendanceParser.requiredPercentage(in: html)

        guard var descriptor = AttendanceParser.formDescriptor(in: html) else {
            throw PortalError.parse(page: "attendance", reason: "form")
        }

        if selected != nil, selected != targetSession {
            let fields = PostBack.body(
                pageState: state,
                values: [
                    descriptor.sessionField: targetSession,
                    descriptor.hfSessionField: targetSession
                ],
                eventTarget: descriptor.sessionField
            )
            let switched = try await session.request(
                PortalRequest.postForm(response.finalURL, fields: fields)
            )
            html = switched.text
            state = try PageState.extract(from: html, pageURL: switched.finalURL)
            guard let updated = AttendanceParser.formDescriptor(in: html) else {
                throw PortalError.parse(page: "attendance", reason: "form after session")
            }
            descriptor = updated
            sessions = AttendanceParser.sessions(in: html)
            selected = AttendanceParser.selectedSession(in: html)
        }

        let courses = AttendanceParser.courses(in: html)
        guard !courses.isEmpty else {
            throw PortalError.parse(page: "attendance", reason: "course list")
        }

        var snapshots: [AttendanceSnapshot] = []
        var currentState = state
        var currentURL = response.finalURL
        for course in courses {
            var values = currentState.submissionValues()
            values[descriptor.sessionField] = targetSession
            values[descriptor.courseField] = course.id
            values[descriptor.hfSessionField] = targetSession
            values[descriptor.hfSectionField] = currentState.hiddenFields[descriptor.hfSectionField] ?? ""
            for monthField in descriptor.monthFields { values[monthField] = "on" }
            let fields = PostBack.body(
                pageState: currentState,
                values: values,
                submit: (descriptor.submitField, descriptor.submitValue)
            )
            let page: PortalResponse
            do {
                page = try await session.request(
                    PortalRequest.postForm(currentURL, fields: fields)
                )
            } catch let error as PortalError {
                // The portal limits how quickly pages can be read. Keep the
                // courses already read rather than losing the whole screen.
                if case .rateLimited = error, !snapshots.isEmpty { break }
                throw error
            }
            if let snapshot = try AttendanceParser.parseCoursePage(
                html: page.text,
                course: course,
                session: targetSession,
                requiredPercentage: required
            ) {
                snapshots.append(snapshot)
            } else {
                // A few lab courses have no summary table until the first
                // class is held. Keep the course visible rather than silently
                // dropping it from the overview.
                snapshots.append(
                    AttendanceSnapshot(
                        courseId: course.id,
                        courseName: course.name,
                        session: targetSession,
                        months: [],
                        attended: 0,
                        held: 0,
                        percentage: 0,
                        status: "No classes recorded",
                        requiredPercentage: required
                    )
                )
            }
            currentURL = page.finalURL
            if let updated = try? PageState.extract(from: page.text, pageURL: page.finalURL) {
                currentState = updated
            }
        }

        guard !snapshots.isEmpty else {
            throw PortalError.parse(page: "attendance", reason: "no rows")
        }
        return AttendanceOverview(courses: snapshots, requiredPercentage: required)
    }

    /// The month filters the portal offers for a session.
    public func attendanceMonthOptions(session sessionName: String? = nil) async throws -> [AttendanceMonthOption] {
        let response = try await session.request(PortalRequest.get(url("/Services/Atnd_ViewMonthlyAttendance")))
        var html = response.text
        guard var descriptor = AttendanceParser.formDescriptor(in: html) else {
            throw PortalError.parse(page: "attendance", reason: "form")
        }
        let selected = AttendanceParser.selectedSession(in: html)
        if let sessionName, selected != sessionName {
            let state = try PageState.extract(from: html, pageURL: response.finalURL)
            let fields = PostBack.body(
                pageState: state,
                values: [
                    descriptor.sessionField: sessionName,
                    descriptor.hfSessionField: sessionName
                ],
                eventTarget: descriptor.sessionField
            )
            let switched = try await session.request(
                PortalRequest.postForm(response.finalURL, fields: fields)
            )
            html = switched.text
            guard let updated = AttendanceParser.formDescriptor(in: html) else {
                throw PortalError.parse(page: "attendance", reason: "form after session")
            }
            descriptor = updated
        }
        return descriptor.monthOptions
    }

    /// The portal's day-by-day attendance for one course and one month.
    ///
    /// The portal only offers this when a single month filter is selected. The
    /// flow is the browser's: post the monthly form with one month checked and
    /// "Get Details", then post the same form again with the portal's
    /// "Daily Attendance" button, which answers with the daily grid.
    public func attendanceDaily(
        course: Course,
        session sessionName: String,
        month: AttendanceMonthOption
    ) async throws -> AttendanceDaily {
        let page = try await session.request(PortalRequest.get(url("/Services/Atnd_ViewMonthlyAttendance")))
        var html = page.text
        var state = try PageState.extract(from: html, pageURL: page.finalURL)
        guard var descriptor = AttendanceParser.formDescriptor(in: html) else {
            throw PortalError.parse(page: "attendance", reason: "form")
        }

        let selected = AttendanceParser.selectedSession(in: html)
        if selected != sessionName {
            let fields = PostBack.body(
                pageState: state,
                values: [
                    descriptor.sessionField: sessionName,
                    descriptor.hfSessionField: sessionName
                ],
                eventTarget: descriptor.sessionField
            )
            let switched = try await session.request(
                PortalRequest.postForm(page.finalURL, fields: fields)
            )
            html = switched.text
            state = try PageState.extract(from: html, pageURL: switched.finalURL)
            guard let updated = AttendanceParser.formDescriptor(in: html) else {
                throw PortalError.parse(page: "attendance", reason: "form after session")
            }
            descriptor = updated
        }

        let resolvedCourse = AttendanceParser.courses(in: html).first { $0.id == course.id } ?? course
        // The month field name belongs to the page the portal just served.
        let monthField = descriptor.monthOption(matching: month.label)?.field
            ?? descriptor.monthOption(shortLabel: month.shortLabel)?.field
            ?? month.field
        guard !monthField.isEmpty else {
            throw PortalError.parse(page: "attendance", reason: "month")
        }

        // Step one: the portal's "Get Details" with exactly one month checked.
        var values = state.submissionValues()
        values[descriptor.sessionField] = sessionName
        values[descriptor.courseField] = resolvedCourse.id
        values[descriptor.hfSessionField] = sessionName
        values[descriptor.hfSectionField] = state.hiddenFields[descriptor.hfSectionField] ?? ""
        for option in descriptor.monthOptions where option.field != monthField {
            values.removeValue(forKey: option.field)
        }
        values[monthField] = "on"

        let details = try await session.request(
            PortalRequest.postForm(
                page.finalURL,
                fields: PostBack.body(
                    pageState: state,
                    values: values,
                    submit: (descriptor.submitField, descriptor.submitValue)
                )
            )
        )

        // Step two: the same form again, this time with the portal's
        // "Daily Attendance" button. That button only exists once "Get
        // Details" has rendered the results, so the form is read again from
        // the response.
        let detailsDescriptor = AttendanceParser.formDescriptor(in: details.text) ?? descriptor
        guard let dailyButton = detailsDescriptor.dailyButtonField, !dailyButton.isEmpty else {
            throw PortalError.parse(page: "daily attendance", reason: "button")
        }
        let detailsState = (try? PageState.extract(from: details.text, pageURL: details.finalURL))
            ?? state
        var dailyValues = detailsState.submissionValues()
        dailyValues[descriptor.sessionField] = sessionName
        dailyValues[descriptor.courseField] = resolvedCourse.id
        dailyValues[descriptor.hfSessionField] = sessionName
        dailyValues[descriptor.hfSectionField] = detailsState.hiddenFields[descriptor.hfSectionField] ?? ""
        for option in descriptor.monthOptions where option.field != monthField {
            dailyValues.removeValue(forKey: option.field)
        }
        dailyValues[monthField] = "on"

        let daily = try await session.request(
            PortalRequest.postForm(
                details.finalURL,
                fields: PostBack.body(
                    pageState: detailsState,
                    values: dailyValues,
                    submit: (dailyButton, detailsDescriptor.dailyButtonValue)
                )
            )
        )

        // The portal answers with the daily page. If it only redirected there,
        // follow it once.
        if !daily.text.contains("cphMain_grdList"),
           daily.finalURL.path.lowercased().contains("dailyattendance") {
            let followed = try await session.request(PortalRequest.get(daily.finalURL))
            return try AttendanceParser.parseDailyPage(
                html: followed.text,
                course: resolvedCourse,
                session: sessionName,
                month: month.label
            )
        }

        return try AttendanceParser.parseDailyPage(
            html: daily.text,
            course: resolvedCourse,
            session: sessionName,
            month: month.label
        )
    }

    // MARK: - Generic native pages

    /// Fetches a portal image, such as a form's captcha, with the session.
    public func portalImage(url: String) async throws -> Data {
        guard let target = URL(string: url) else {
            throw PortalError.parse(page: "captcha", reason: "url")
        }
        let image = try await fetchImage(target, referer: PortalSession.portalBaseURL)
        return image.data
    }

    /// Fetches any portal service and returns it as a native page.
    public func portalPage(route: String) async throws -> PortalPage {
        let requested = url(route)
        let response = try await session.request(PortalRequest.get(requested))
        if response.finalURL.path.lowercased().contains("errorpage") {
            throw PortalError.portalUnavailable(
                "The portal returned an error page for this service. It may be unavailable right now."
            )
        }
        // Some services are not enabled for every student and the portal sends
        // them back to its home page. Showing that page under the service's own
        // name would be misleading.
        if !Self.sameService(requested, response.finalURL) {
            throw PortalError.unsupported(
                "The portal moved this service to another page, so it is not available for your account right now"
            )
        }
        return PortalPageParser.parse(html: response.text, route: route, pageURL: response.finalURL)
    }

    /// The portal serves the same page with and without `.aspx`.
    static func sameService(_ requested: URL, _ final: URL) -> Bool {
        func normalise(_ url: URL) -> String {
            var path = url.path.lowercased()
            if path.hasSuffix(".aspx") { path.removeLast(5) }
            while path.hasSuffix("/") { path.removeLast() }
            return path
        }
        return normalise(requested) == normalise(final)
    }

    /// Submits a native page's form exactly as a browser would, and returns
    /// the portal's response as a new native page.
    public func submitPortalPage(
        page: PortalPage,
        values: [String: String],
        action: PortalAction?
    ) async throws -> PortalPage {
        let target = page.formAction.flatMap { URL(string: $0) }
            ?? page.pageURL
            ?? url(page.route)
        let state = PageState(hiddenFields: page.hiddenFields, pageURL: page.pageURL)
        let fields = PostBack.body(
            pageState: state,
            values: values,
            submit: action.map { ($0.name, $0.value) }
        )
        let response = try await session.request(PortalRequest.postForm(target, fields: fields))
        if response.finalURL.path.lowercased().contains("errorpage") {
            throw PortalError.portalUnavailable(
                "The portal returned an error page instead of a result. Nothing was confirmed."
            )
        }
        return PortalPageParser.parse(html: response.text, route: page.route, pageURL: response.finalURL)
    }

    // MARK: - Captcha modules

    public func resultsChallenge() async throws -> CaptchaChallenge {
        let response = try await session.request(PortalRequest.get(url("/Services/Results")))
        let form = try CaptchaFormParser.parse(
            html: response.text,
            pageURL: response.finalURL,
            contextLabel: "Results"
        )
        return try await makeChallenge(form: form, purpose: .results)
    }

    public func results(code: String, challenge: CaptchaChallenge) async throws -> ResultsSnapshot {
        let response = try await submitCaptcha(code: code, challenge: challenge)
        do {
            return try ResultsParser.parse(html: response.text)
        } catch {
            if CaptchaFormParser.hasCaptcha(response.text) {
                throw PortalError.captchaIncorrect
            }
            throw error
        }
    }

    public func awardsChallenge(semester: String) async throws -> CaptchaChallenge {
        let response = try await session.request(PortalRequest.get(url("/Services/Awards")))
        let document = try DOM.document(response.text)
        let select = DOM.byID(document, "cphMain_ddlsemester")
        let selectName = DOM.attr(select, "name")
        guard !selectName.isEmpty else {
            throw PortalError.parse(page: "awards", reason: "semester")
        }
        let state = try PageState.extract(from: response.text, pageURL: response.finalURL)
        let submit = DOM.select(document, "input[type=submit]").first {
            DOM.attr($0, "id").lowercased().contains("btnget")
        }
        guard let submit else {
            throw PortalError.parse(page: "awards", reason: "button")
        }
        let fields = PostBack.body(
            pageState: state,
            values: [
                selectName: semester,
                "ctl00$cphMain$txtName": DOM.attr(DOM.byID(document, "cphMain_txtName"), "value"),
                "ctl00$cphMain$txtParentage": DOM.attr(DOM.byID(document, "cphMain_txtParentage"), "value"),
                "ctl00$cphMain$txtPrgCode": DOM.attr(DOM.byID(document, "cphMain_txtPrgCode"), "value")
            ],
            submit: (DOM.attr(submit, "name"), DOM.attr(submit, "value"))
        )
        let posted = try await session.request(
            PortalRequest.postForm(response.finalURL, fields: fields)
        )
        let form = try CaptchaFormParser.parse(
            html: posted.text,
            pageURL: posted.finalURL,
            contextLabel: "Awards · Semester \(semester)"
        )
        return try await makeChallenge(form: form, purpose: .awards)
    }

    public func awards(code: String, challenge: CaptchaChallenge) async throws -> CaptchaSubmission {
        let response = try await submitCaptcha(code: code, challenge: challenge)
        let tables = PortalTableParser.meaningfulTables(in: response.text)
        if tables.isEmpty {
            if CaptchaFormParser.hasCaptcha(response.text) { throw PortalError.captchaIncorrect }
            throw PortalError.parse(page: "awards", reason: "no tables")
        }
        return CaptchaSubmission(tables: tables)
    }

    public func coursesForExamChallenge(session sessionName: String) async throws -> CaptchaChallenge {
        let response = try await session.request(PortalRequest.get(url("/Services/CoursesForExam")))
        let document = try DOM.document(response.text)
        let select = DOM.byID(document, "cphMain_ddlSession")
        let selectName = DOM.attr(select, "name")
        guard !selectName.isEmpty else {
            throw PortalError.parse(page: "courses-for-exam", reason: "session")
        }
        let state = try PageState.extract(from: response.text, pageURL: response.finalURL)
        let fields = PostBack.body(
            pageState: state,
            values: [selectName: sessionName],
            eventTarget: selectName
        )
        let posted = try await session.request(
            PortalRequest.postForm(response.finalURL, fields: fields)
        )
        let form = try CaptchaFormParser.parse(
            html: posted.text,
            pageURL: posted.finalURL,
            contextLabel: "Courses for Exam · \(sessionName)"
        )
        return try await makeChallenge(form: form, purpose: .coursesForExam)
    }

    public func coursesForExam(code: String, challenge: CaptchaChallenge) async throws -> CaptchaSubmission {
        let response = try await submitCaptcha(code: code, challenge: challenge)
        let tables = PortalTableParser.meaningfulTables(in: response.text)
        if tables.isEmpty {
            if CaptchaFormParser.hasCaptcha(response.text) { throw PortalError.captchaIncorrect }
            throw PortalError.parse(page: "courses-for-exam", reason: "no tables")
        }
        return CaptchaSubmission(tables: tables)
    }

    // MARK: - Fees

    public func feeStatement() async throws -> FeeStatement {
        let account = try await session.request(PortalRequest.get(url("/Services/AccountDetails")))
        let balance = ProfileParser.balance(html: account.text)
        let receipts = try await session.request(PortalRequest.get(url("/Services/PaymentReceipt")))
        return try FeesParser.parseStatement(html: receipts.text, balanceText: balance)
    }

    public func receiptDetail(_ receipt: FeeReceipt) async throws -> ReceiptDetail {
        let page = try await session.request(PortalRequest.get(url("/Services/PaymentReceipt")))
        let state = try PageState.extract(from: page.text, pageURL: page.finalURL)
        guard let printField = receipt.printFieldName else {
            throw PortalError.unsupported("This receipt cannot be printed")
        }
        let fields = PostBack.body(
            pageState: state,
            submit: (printField, "Print")
        )
        let printed = try await session.request(
            PortalRequest.postForm(page.finalURL, fields: fields)
        )
        return try FeesParser.parseReceiptDetail(html: printed.text)
    }

    // MARK: - Cookies

    public func currentCookies() async -> [StoredCookie] {
        await session.currentJar().allCookies()
    }

    public func adoptCookies(_ cookies: [StoredCookie]) async {
        let jar = CookieJar(cookies: cookies, syntheticLifetime: 30 * 60)
        await session.adopt(jar: jar)
    }

    // MARK: - Helpers

    private struct CaptchaImage {
        var data: Data
        var contentType: String
    }

    private func fetchImage(_ url: URL, referer: URL? = nil) async throws -> CaptchaImage {
        let headers = referer.map { ["Referer": $0.absoluteString] } ?? [:]
        let response = try await session.request(PortalRequest.get(url, headers: headers))
        guard !response.data.isEmpty else {
            throw PortalError.parse(page: "captcha", reason: "empty image")
        }
        let contentType = response.contentType?.lowercased() ?? ""
        guard contentType.contains("image") else {
            if ResponseClassifier.looksLikeLogin(response.text) {
                throw PortalError.sessionExpired
            }
            throw PortalError.parse(page: "captcha", reason: "not an image")
        }
        return CaptchaImage(data: response.data, contentType: response.contentType ?? "image/jpeg")
    }

    private func makeChallenge(form: CaptchaForm, purpose: CaptchaPurpose) async throws -> CaptchaChallenge {
        let image = try await fetchImage(form.imageURL, referer: form.pageURL)
        return CaptchaChallenge(
            purpose: purpose,
            pageState: form.pageState,
            pageURL: form.pageURL,
            formActionURL: form.formActionURL,
            imageData: image.data,
            imageContentType: image.contentType,
            fieldName: form.fieldName,
            submitName: form.submitName,
            submitValue: form.submitValue,
            extraValues: form.extraValues,
            contextLabel: form.contextLabel
        )
    }

    private func submitCaptcha(code: String, challenge: CaptchaChallenge) async throws -> PortalResponse {
        var values = challenge.extraValues
        values[challenge.fieldName] = code
        let fields = PostBack.body(
            pageState: challenge.pageState,
            values: values,
            submit: (challenge.submitName, challenge.submitValue)
        )
        return try await session.request(
            PortalRequest.postForm(challenge.formActionURL, fields: fields)
        )
    }

    private func url(_ path: String) -> URL {
        URL(string: path, relativeTo: baseURL)?.absoluteURL ?? baseURL
    }

    private static func logoutEventTarget(in html: String) -> String? {
        guard let document = try? DOM.document(html) else { return nil }
        for anchor in DOM.select(document, "a") {
            guard DOM.text(anchor).lowercased().contains("log off") else { continue }
            let href = DOM.attr(anchor, "href")
            guard let range = href.range(of: "__doPostBack(") else { continue }
            let suffix = href[range.upperBound...]
            let pieces = suffix.split(separator: "'", omittingEmptySubsequences: false)
            if pieces.count >= 2 {
                return String(pieces[1])
            }
        }
        return nil
    }
}
