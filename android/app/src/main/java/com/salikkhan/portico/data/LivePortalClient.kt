package com.salikkhan.portico.data

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.net.URI

class LivePortalClient(
    val session: PortalSession = PortalSession(),
) {
    private val baseURL: HttpUrl = PortalSession.PORTAL_BASE_URL.toHttpUrl()

    val loginURL: String = url("/Account/Login").toString()

    private data class CaptchaImage(val data: ByteArray, val contentType: String)

    private fun url(path: String): HttpUrl = baseURL.resolve(path)
        ?: throw PortalError.Unsupported("Invalid portal route")

    private fun httpUrl(value: String): HttpUrl = value.toHttpUrlOrNull()
        ?: throw PortalError.Unsupported("Invalid portal page")

    // MARK: - Sign in

    suspend fun loginChallenge(): LoginChallenge {
        val response = session.request(
            PortalRequest(
                url = url("/Account/Login"),
                isLoginRequest = true,
            ),
        )
        if (!response.finalURL.lowercase().contains("login")) {
            throw PortalError.Unsupported("You are already signed in")
        }
        val page = LoginParser.parse(response.text, response.finalURL)
        val captchaURL = page.captchaURL
            ?: throw PortalError.Parse("login", "captcha image")
        val image = fetchImage(httpUrl(captchaURL), page.pageURL)

        return LoginChallenge(
            pageState = page.pageState,
            pageURL = page.pageURL,
            formActionURL = page.formActionURL,
            captchaImageData = image.data,
            captchaImageContentType = image.contentType,
            captchaFieldName = page.captchaFieldName,
            registrationFieldName = page.registrationFieldName,
            passwordFieldName = page.passwordFieldName,
            rememberFieldName = page.rememberFieldName,
            rememberValue = page.rememberValue,
            recaptchaFieldName = page.recaptchaFieldName,
            submitName = page.submitName,
            submitValue = page.submitValue,
        )
    }

    suspend fun signIn(
        registrationNumber: String,
        password: String,
        captcha: String,
        challenge: LoginChallenge,
        remember: Boolean = false,
        browserToken: String? = null,
    ) {
        val values = loginValues(
            registrationNumber = registrationNumber,
            password = password,
            captcha = captcha,
            challenge = challenge,
            remember = remember,
            browserToken = browserToken,
        )
        val fields = PostBack.body(
            pageState = challenge.pageState,
            values = values,
            submit = challenge.submitName to challenge.submitValue,
        )
        val response = session.request(
            PortalRequest.postForm(
                url = httpUrl(challenge.formActionURL),
                fields = fields,
                headers = mapOf(
                    "Origin" to "https://${PortalSession.PORTAL_HOST}",
                    "Referer" to challenge.pageURL,
                ),
                isLoginRequest = true,
            ),
        )

        val stillOnLogin = response.finalURL.lowercase().contains("login") ||
            response.text.lowercase().contains("maincontent_password")
        if (stillOnLogin) {
            throw LoginFailure.classify(
                messages = LoginParser.validationMessages(response.text),
                hasBrowserVerification = challenge.hasBrowserVerification,
                statusCode = response.statusCode,
            )
        }
        if (response.statusCode >= 500) {
            throw PortalError.PortalUnavailable("The portal is busy. Try again in a moment.")
        }
        if (response.statusCode == 401 || response.statusCode == 403) {
            throw PortalError.InvalidCredentials
        }
    }

    suspend fun restoreSession(): Boolean {
        if (session.currentJar().isEmpty) return false
        return try {
            session.request(PortalRequest.get(url("/Services/AccountDetails")))
            true
        } catch (error: PortalError) {
            when (error) {
                is PortalError.SessionExpired, is PortalError.NotAuthenticated, is PortalError.Parse -> false
                else -> throw error
            }
        }
    }

    suspend fun signOut() {
        try {
            val response = session.request(PortalRequest.get(url("/Services/Dashboard")))
            val state = PageState.extract(response.text, response.finalURL)
            val target = logoutEventTarget(response.text) ?: return
            val fields = PostBack.body(pageState = state, eventTarget = target)
            session.request(
                PortalRequest.postForm(
                    url = httpUrl(response.finalURL),
                    fields = fields,
                ),
            )
        } catch (_: Exception) {
            // Local sign-out must work even if the portal is unavailable.
        } finally {
            session.wipe()
        }
    }

    // MARK: - Profile and dashboard

    suspend fun dashboard(): DashboardSnapshot {
        val account = session.request(PortalRequest.get(url("/Services/AccountDetails")))
        var profile = ProfileParser.parse(account.text)
        val balance = ProfileParser.balance(account.text).orEmpty()
        val registration = try {
            registrationDetails(null)
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (_: Throwable) {
            null
        }
        if (registration != null) {
            profile = profile.copy(
                rollNumber = registration.rollNumber,
                batch = registration.batch,
                programme = profile.programme.ifEmpty { registration.programme },
            )
        }
        // The portal's own menu supplies the real address of every service.
        val menu = PortalMenuParser.items(account.text)
        return DashboardSnapshot(
            profile = profile,
            services = ServiceCatalog.resolved(menu, url("/Services/").toString()),
            balanceText = balance,
        )
    }

    suspend fun registrationDetails(sessionName: String? = null): RegistrationSnapshot {
        val response = session.request(PortalRequest.get(url("/Services/RegistrationDetails")))
        val initialHtml = response.text
        val sessions = RegistrationParser.sessions(initialHtml)
        val selected = RegistrationParser.selectedSession(initialHtml)
        val target = sessionName ?: selected ?: sessions.firstOrNull()
            ?: throw PortalError.Parse("registration", "session")
        if (target.isEmpty()) throw PortalError.Parse("registration", "session")

        val state = PageState.extract(initialHtml, response.finalURL)
        val document = DOM.document(initialHtml)
        val sessionField = DOM.select(document, "select#cphMain_dlSession").firstOrNull()
            ?.let { DOM.attr(it, "name") }
            ?.ifEmpty { "ctl00\$cphMain\$dlSession" }
            ?: "ctl00\$cphMain\$dlSession"
        val fields = PostBack.body(
            pageState = state,
            values = mapOf(sessionField to target),
            eventTarget = sessionField,
        )
        val posted = session.request(
            PortalRequest.postForm(httpUrl(response.finalURL), fields),
        )
        return RegistrationParser.parse(posted.text, target)
    }

    // MARK: - Attendance

    suspend fun attendanceSessions(): List<String> {
        val response = session.request(PortalRequest.get(url("/Services/Atnd_ViewMonthlyAttendance")))
        return AttendanceParser.sessions(response.text)
    }

    suspend fun attendance(sessionName: String? = null): AttendanceOverview {
        val response = session.request(PortalRequest.get(url("/Services/Atnd_ViewMonthlyAttendance")))
        var state = PageState.extract(response.text, response.finalURL)
        var html = response.text
        var sessions = AttendanceParser.sessions(html)
        var selected = AttendanceParser.selectedSession(html)
        val targetSession = sessionName ?: selected ?: sessions.firstOrNull() ?: "AUTUMN-2026"
        val required = AttendanceParser.requiredPercentage(html)
        var descriptor = AttendanceParser.formDescriptor(html)
            ?: throw PortalError.Parse("attendance", "form")
        var currentURL = response.finalURL

        if (selected != null && selected != targetSession) {
            val fields = PostBack.body(
                pageState = state,
                values = mapOf(
                    descriptor.sessionField to targetSession,
                    descriptor.hfSessionField to targetSession,
                ),
                eventTarget = descriptor.sessionField,
            )
            val switched = session.request(
                PortalRequest.postForm(httpUrl(response.finalURL), fields),
            )
            html = switched.text
            currentURL = switched.finalURL
            state = PageState.extract(html, switched.finalURL)
            descriptor = AttendanceParser.formDescriptor(html)
                ?: throw PortalError.Parse("attendance", "form after session")
            sessions = AttendanceParser.sessions(html)
            selected = AttendanceParser.selectedSession(html)
        }

        val courses = AttendanceParser.courses(html)
        if (courses.isEmpty()) throw PortalError.Parse("attendance", "course list")

        val snapshots = mutableListOf<AttendanceSnapshot>()
        var currentState = state
        for (course in courses) {
            val values = currentState.submissionValues()
            values[descriptor.sessionField] = targetSession
            values[descriptor.courseField] = course.id
            values[descriptor.hfSessionField] = targetSession
            values[descriptor.hfSectionField] = currentState.hiddenFields[descriptor.hfSectionField] ?: ""
            for (monthField in descriptor.monthFields) values[monthField] = "on"
            val fields = PostBack.body(
                pageState = currentState,
                values = values,
                submit = descriptor.submitField to descriptor.submitValue,
            )
            val page = try {
                session.request(PortalRequest.postForm(httpUrl(currentURL), fields))
            } catch (error: PortalError) {
                // The portal limits how quickly pages can be read. Keep the
                // courses already read rather than losing the whole screen.
                if (error is PortalError.RateLimited && snapshots.isNotEmpty()) break
                throw error
            }
            snapshots.add(
                AttendanceParser.parseCoursePage(
                    html = page.text,
                    course = course,
                    session = targetSession,
                    requiredPercentage = required,
                ) ?: AttendanceSnapshot(
                    courseId = course.id,
                    courseName = course.name,
                    session = targetSession,
                    months = emptyList(),
                    attended = 0,
                    held = 0,
                    percentage = 0.0,
                    status = "No classes recorded",
                    requiredPercentage = required,
                ),
            )
            currentURL = page.finalURL
            runCatching { PageState.extract(page.text, page.finalURL) }.getOrNull()?.let {
                currentState = it
            }
        }

        if (snapshots.isEmpty()) throw PortalError.Parse("attendance", "no rows")
        return AttendanceOverview(snapshots, required)
    }

    // MARK: - Daily attendance

    /** The month filters the portal offers for a session. */
    suspend fun attendanceMonthOptions(sessionName: String? = null): List<AttendanceMonthOption> {
        val response = session.request(PortalRequest.get(url("/Services/Atnd_ViewMonthlyAttendance")))
        var html = response.text
        var descriptor = AttendanceParser.formDescriptor(html)
            ?: throw PortalError.Parse("attendance", "form")
        val selected = AttendanceParser.selectedSession(html)
        if (sessionName != null && selected != sessionName) {
            val state = PageState.extract(html, response.finalURL)
            val fields = PostBack.body(
                pageState = state,
                values = mapOf(
                    descriptor.sessionField to sessionName,
                    descriptor.hfSessionField to sessionName,
                ),
                eventTarget = descriptor.sessionField,
            )
            val switched = session.request(PortalRequest.postForm(httpUrl(response.finalURL), fields))
            html = switched.text
            descriptor = AttendanceParser.formDescriptor(html)
                ?: throw PortalError.Parse("attendance", "form after session")
        }
        return descriptor.monthOptions
    }

    /**
     * The portal's day-by-day attendance for one course and one month.
     *
     * The portal only offers this when a single month filter is selected. The
     * flow is the browser's: post the monthly form with one month checked and
     * "Get Details", then post it again with the portal's "Daily Attendance"
     * button, which answers with the daily grid.
     */
    suspend fun attendanceDaily(
        course: Course,
        sessionName: String,
        month: AttendanceMonthOption,
    ): AttendanceDaily {
        val page = session.request(PortalRequest.get(url("/Services/Atnd_ViewMonthlyAttendance")))
        var html = page.text
        var state = PageState.extract(html, page.finalURL)
        var descriptor = AttendanceParser.formDescriptor(html)
            ?: throw PortalError.Parse("attendance", "form")

        val selected = AttendanceParser.selectedSession(html)
        if (selected != sessionName) {
            val fields = PostBack.body(
                pageState = state,
                values = mapOf(
                    descriptor.sessionField to sessionName,
                    descriptor.hfSessionField to sessionName,
                ),
                eventTarget = descriptor.sessionField,
            )
            val switched = session.request(PortalRequest.postForm(httpUrl(page.finalURL), fields))
            html = switched.text
            state = PageState.extract(html, switched.finalURL)
            descriptor = AttendanceParser.formDescriptor(html)
                ?: throw PortalError.Parse("attendance", "form after session")
        }

        val resolvedCourse = AttendanceParser.courses(html).firstOrNull { it.id == course.id } ?: course
        val monthField = descriptor.monthOption(month.label)?.field
            ?: descriptor.monthOptionForShort(month.shortLabel)?.field
            ?: month.field
        if (monthField.isEmpty()) throw PortalError.Parse("attendance", "month")

        // Step one: "Get Details" with exactly one month checked.
        val values = state.submissionValues()
        values[descriptor.sessionField] = sessionName
        values[descriptor.courseField] = resolvedCourse.id
        values[descriptor.hfSessionField] = sessionName
        values[descriptor.hfSectionField] = state.hiddenFields[descriptor.hfSectionField] ?: ""
        for (option in descriptor.monthOptions) {
            if (option.field != monthField) values.remove(option.field)
        }
        values[monthField] = "on"
        val details = session.request(
            PortalRequest.postForm(
                httpUrl(page.finalURL),
                PostBack.body(state, values, submit = descriptor.submitField to descriptor.submitValue),
            ),
        )

        // Step two: the same form with the portal's "Daily Attendance" button,
        // which only exists once "Get Details" has rendered the results.
        val detailsDescriptor = AttendanceParser.formDescriptor(details.text) ?: descriptor
        val dailyButton = detailsDescriptor.dailyButtonField
        if (dailyButton.isNullOrEmpty()) throw PortalError.Parse("daily attendance", "button")
        val detailsState = runCatching { PageState.extract(details.text, details.finalURL) }.getOrNull() ?: state
        val dailyValues = detailsState.submissionValues()
        dailyValues[descriptor.sessionField] = sessionName
        dailyValues[descriptor.courseField] = resolvedCourse.id
        dailyValues[descriptor.hfSessionField] = sessionName
        dailyValues[descriptor.hfSectionField] = detailsState.hiddenFields[descriptor.hfSectionField] ?: ""
        for (option in descriptor.monthOptions) {
            if (option.field != monthField) dailyValues.remove(option.field)
        }
        dailyValues[monthField] = "on"
        val daily = session.request(
            PortalRequest.postForm(
                httpUrl(details.finalURL),
                PostBack.body(detailsState, dailyValues, submit = dailyButton to detailsDescriptor.dailyButtonValue),
            ),
        )

        // The portal answers with the daily page; follow it once if it only redirected.
        if (!daily.text.contains("cphMain_grdList") &&
            daily.finalURL.lowercase().contains("dailyattendance")
        ) {
            val followed = session.request(PortalRequest.get(httpUrl(daily.finalURL)))
            return AttendanceParser.parseDailyPage(followed.text, resolvedCourse, sessionName, month.label)
        }
        return AttendanceParser.parseDailyPage(daily.text, resolvedCourse, sessionName, month.label)
    }

    // MARK: - Generic native pages

    /** Fetches a portal image, such as a form's captcha, with the session. */
    suspend fun portalImage(urlString: String): ByteArray {
        val target = urlString.toHttpUrlOrNull() ?: throw PortalError.Parse("captcha", "url")
        return fetchImage(target, PortalSession.PORTAL_BASE_URL).data
    }

    /** Fetches any portal service and returns it as a native page. */
    suspend fun portalPage(route: String): PortalPage {
        val requested = url(route)
        val response = session.request(PortalRequest.get(requested))
        if (response.finalURL.lowercase().contains("errorpage")) {
            throw PortalError.PortalUnavailable(
                "The portal returned an error page for this service. It may be unavailable right now.",
            )
        }
        // Some services are not enabled for every student and the portal sends
        // them back to its home page.
        if (!sameService(requested.toString(), response.finalURL)) {
            throw PortalError.Unsupported(
                "The portal moved this service to another page, so it is not available for your account right now",
            )
        }
        return PortalPageParser.parse(response.text, route, response.finalURL)
    }

    /** Submits a native page's form exactly as a browser would. */
    suspend fun submitPortalPage(
        page: PortalPage,
        values: Map<String, String>,
        action: PortalAction?,
    ): PortalPage {
        val target = page.formAction?.toHttpUrlOrNull()
            ?: page.pageURL?.toHttpUrlOrNull()
            ?: url(page.route)
        val state = PageState(hiddenFields = page.hiddenFields.toMutableMap(), pageURL = page.pageURL)
        val fields = PostBack.body(state, values, submit = action?.let { it.name to it.value })
        val response = session.request(PortalRequest.postForm(target, fields))
        if (response.finalURL.lowercase().contains("errorpage")) {
            throw PortalError.PortalUnavailable(
                "The portal returned an error page instead of a result. Nothing was confirmed.",
            )
        }
        return PortalPageParser.parse(response.text, page.route, response.finalURL)
    }

    companion object {
        /**
         * The fields a portal browser would post for sign-in. The invisible
         * reCAPTCHA field is filled by the portal page's own Google script;
         * an HTTP client cannot run that script, so the app harvests the
         * token the script generated in its bundled web view and passes it
         * in here. The token is used once for this post and never stored
         * or logged (tests assert on field presence, never on a token).
         */
        fun loginValues(
            registrationNumber: String,
            password: String,
            captcha: String,
            challenge: LoginChallenge,
            remember: Boolean,
            browserToken: String?,
        ): LinkedHashMap<String, String> {
            val values = linkedMapOf(
                challenge.registrationFieldName to registrationNumber,
                challenge.passwordFieldName to password,
                challenge.captchaFieldName to captcha,
            )
            if (remember && challenge.rememberFieldName != null) {
                values[challenge.rememberFieldName] = challenge.rememberValue?.ifEmpty { "on" } ?: "on"
            }
            challenge.recaptchaFieldName?.let { field ->
                val harvested = browserToken?.trim().orEmpty()
                values[field] = harvested.ifEmpty {
                    challenge.pageState.hiddenFields[field] ?: ""
                }
            }
            return values
        }

        /** The portal serves the same page with and without `.aspx`. */
        fun sameService(requested: String, final: String): Boolean {
            fun normalise(value: String): String {
                var path = value.toHttpUrlOrNull()?.encodedPath?.lowercase() ?: value.lowercase()
                if (path.endsWith(".aspx")) path = path.dropLast(5)
                while (path.endsWith("/")) path = path.dropLast(1)
                return path
            }
            return normalise(requested) == normalise(final)
        }
    }

    // MARK: - Captcha modules

    suspend fun resultsChallenge(): CaptchaChallenge {
        val response = session.request(PortalRequest.get(url("/Services/Results")))
        val form = CaptchaFormParser.parse(response.text, response.finalURL, "Results")
        return makeChallenge(form, CaptchaPurpose.Results)
    }

    suspend fun results(code: String, challenge: CaptchaChallenge): ResultsSnapshot {
        val response = submitCaptcha(code, challenge)
        return try {
            ResultsParser.parse(response.text)
        } catch (error: Exception) {
            if (CaptchaFormParser.hasCaptcha(response.text)) throw PortalError.CaptchaIncorrect
            throw error
        }
    }

    suspend fun awardsChallenge(semester: String): CaptchaChallenge {
        val response = session.request(PortalRequest.get(url("/Services/Awards")))
        val document = DOM.document(response.text)
        val select = DOM.byId(document, "cphMain_ddlsemester")
        val selectName = DOM.attr(select, "name")
        if (selectName.isEmpty()) throw PortalError.Parse("awards", "semester")
        val state = PageState.extract(response.text, response.finalURL)
        val submit = DOM.select(document, "input[type=submit]").firstOrNull {
            DOM.attr(it, "id").lowercase().contains("btnget")
        } ?: throw PortalError.Parse("awards", "button")
        val fields = PostBack.body(
            pageState = state,
            values = mapOf(
                selectName to semester,
                "ctl00\$cphMain\$txtName" to DOM.attr(DOM.byId(document, "cphMain_txtName"), "value"),
                "ctl00\$cphMain\$txtParentage" to DOM.attr(DOM.byId(document, "cphMain_txtParentage"), "value"),
                "ctl00\$cphMain\$txtPrgCode" to DOM.attr(DOM.byId(document, "cphMain_txtPrgCode"), "value"),
            ),
            submit = DOM.attr(submit, "name") to DOM.attr(submit, "value"),
        )
        val posted = session.request(
            PortalRequest.postForm(httpUrl(response.finalURL), fields),
        )
        val form = CaptchaFormParser.parse(
            posted.text,
            posted.finalURL,
            "Awards · Semester $semester",
        )
        return makeChallenge(form, CaptchaPurpose.Awards)
    }

    suspend fun awards(code: String, challenge: CaptchaChallenge): CaptchaSubmission {
        val response = submitCaptcha(code, challenge)
        val tables = PortalTableParser.meaningfulTables(response.text)
        if (tables.isEmpty()) {
            if (CaptchaFormParser.hasCaptcha(response.text)) throw PortalError.CaptchaIncorrect
            throw PortalError.Parse("awards", "no tables")
        }
        return CaptchaSubmission(tables)
    }

    suspend fun coursesForExamChallenge(sessionName: String): CaptchaChallenge {
        val response = session.request(PortalRequest.get(url("/Services/CoursesForExam")))
        val document = DOM.document(response.text)
        val select = DOM.byId(document, "cphMain_ddlSession")
        val selectName = DOM.attr(select, "name")
        if (selectName.isEmpty()) throw PortalError.Parse("courses-for-exam", "session")
        val state = PageState.extract(response.text, response.finalURL)
        val fields = PostBack.body(
            pageState = state,
            values = mapOf(selectName to sessionName),
            eventTarget = selectName,
        )
        val posted = session.request(
            PortalRequest.postForm(httpUrl(response.finalURL), fields),
        )
        val form = CaptchaFormParser.parse(
            posted.text,
            posted.finalURL,
            "Courses for Exam · $sessionName",
        )
        return makeChallenge(form, CaptchaPurpose.CoursesForExam)
    }

    suspend fun coursesForExam(code: String, challenge: CaptchaChallenge): CaptchaSubmission {
        val response = submitCaptcha(code, challenge)
        val tables = PortalTableParser.meaningfulTables(response.text)
        if (tables.isEmpty()) {
            if (CaptchaFormParser.hasCaptcha(response.text)) throw PortalError.CaptchaIncorrect
            throw PortalError.Parse("courses-for-exam", "no tables")
        }
        return CaptchaSubmission(tables)
    }

    // MARK: - Fees

    suspend fun feeStatement(): FeeStatement {
        val account = session.request(PortalRequest.get(url("/Services/AccountDetails")))
        val balance = ProfileParser.balance(account.text)
        val receipts = session.request(PortalRequest.get(url("/Services/PaymentReceipt")))
        return FeesParser.parseStatement(receipts.text, balance)
    }

    suspend fun receiptDetail(receipt: FeeReceipt): ReceiptDetail {
        val page = session.request(PortalRequest.get(url("/Services/PaymentReceipt")))
        val state = PageState.extract(page.text, page.finalURL)
        val printField = receipt.printFieldName
            ?: throw PortalError.Unsupported("This receipt cannot be printed")
        val fields = PostBack.body(
            pageState = state,
            submit = printField to "Print",
        )
        val printed = session.request(
            PortalRequest.postForm(httpUrl(page.finalURL), fields),
        )
        return FeesParser.parseReceiptDetail(printed.text)
    }

    // MARK: - Cookies

    fun currentCookies(): List<StoredCookie> = session.currentJar().allCookies()

    suspend fun adoptCookies(cookies: List<StoredCookie>) {
        session.adopt(CookieJar(cookies.toMutableList(), 30 * 60))
    }

    // MARK: - Helpers

    private suspend fun fetchImage(url: HttpUrl, referer: String? = null): CaptchaImage {
        val headers = referer?.let { mapOf("Referer" to it) } ?: emptyMap()
        val response = session.request(PortalRequest.get(url, headers))
        if (response.data.isEmpty()) throw PortalError.Parse("captcha", "empty image")
        val contentType = response.contentType?.lowercase().orEmpty()
        if (!contentType.contains("image")) {
            if (ResponseClassifier.looksLikeLogin(response.text)) throw PortalError.SessionExpired
            throw PortalError.Parse("captcha", "not an image")
        }
        return CaptchaImage(response.data, response.contentType ?: "image/jpeg")
    }

    private suspend fun makeChallenge(form: CaptchaForm, purpose: CaptchaPurpose): CaptchaChallenge {
        val image = fetchImage(httpUrl(form.imageURL), form.pageURL)
        return CaptchaChallenge(
            purpose = purpose,
            pageState = form.pageState,
            pageURL = form.pageURL,
            formActionURL = form.formActionURL,
            imageData = image.data,
            imageContentType = image.contentType,
            fieldName = form.fieldName,
            submitName = form.submitName,
            submitValue = form.submitValue,
            extraValues = form.extraValues,
            contextLabel = form.contextLabel,
        )
    }

    private suspend fun submitCaptcha(code: String, challenge: CaptchaChallenge): PortalResponse {
        val values = challenge.extraValues.toMutableMap()
        values[challenge.fieldName] = code
        val fields = PostBack.body(
            pageState = challenge.pageState,
            values = values,
            submit = challenge.submitName to challenge.submitValue,
        )
        return session.request(
            PortalRequest.postForm(httpUrl(challenge.formActionURL), fields),
        )
    }

    private fun findLogoffHref(html: String): String? {
        val document = runCatching { DOM.document(html) }.getOrNull() ?: return null
        for (anchor in DOM.select(document, "a")) {
            if (!DOM.text(anchor).lowercase().contains("log off")) continue
            val href = DOM.attr(anchor, "href")
            val marker = href.indexOf("__doPostBack(")
            if (marker < 0) continue
            val suffix = href.substring(marker + "__doPostBack(".length)
            val pieces = suffix.split("'")
            if (pieces.size >= 2) return pieces[1]
        }
        return null
    }

    private fun logoutEventTarget(html: String): String? = findLogoffHref(html)
}
