package com.salikkhan.portico

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.salikkhan.portico.data.AppCache
import com.salikkhan.portico.data.AttendanceOverview
import com.salikkhan.portico.data.AttendanceSnapshot
import com.salikkhan.portico.data.CaptchaChallenge
import com.salikkhan.portico.data.CaptchaPurpose
import com.salikkhan.portico.data.CaptchaSubmission
import com.salikkhan.portico.data.CookieJar
import com.salikkhan.portico.data.DashboardSnapshot
import com.salikkhan.portico.data.FeeReceipt
import com.salikkhan.portico.data.FeeStatement
import com.salikkhan.portico.data.LivePortalClient
import com.salikkhan.portico.data.LoginChallenge
import com.salikkhan.portico.data.PortalError
import com.salikkhan.portico.data.PortalSession
import com.salikkhan.portico.data.ReceiptDetail
import com.salikkhan.portico.data.RegistrationSnapshot
import com.salikkhan.portico.data.ResultsSnapshot
import com.salikkhan.portico.data.SessionVault
import com.salikkhan.portico.data.StoredCookie
import com.salikkhan.portico.data.AttendanceDaily
import com.salikkhan.portico.data.AttendanceMonthOption
import com.salikkhan.portico.data.Course
import com.salikkhan.portico.data.PortalAction
import com.salikkhan.portico.data.ServiceItem
import com.salikkhan.portico.data.GitHubReleaseInfo
import com.salikkhan.portico.data.GitHubUpdateClient
import com.salikkhan.portico.data.StoredCredentials
import com.salikkhan.portico.data.UpdateException
import com.salikkhan.portico.data.UpdatePreferences
import com.salikkhan.portico.data.UpdateUiState
import com.salikkhan.portico.data.WebCookieBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

enum class AppPhase { Starting, SignedOut, SignedIn }

enum class AppTab(val title: String) {
    Home("Home"),
    Attendance("Attendance"),
    Results("Results"),
    Services("Services"),
    Profile("Profile"),
}

sealed interface CaptchaModule {
    val title: String

    data object Results : CaptchaModule {
        override val title: String = "Results"
    }

    data class Awards(val semester: String) : CaptchaModule {
        override val title: String = "Awards"
    }

    data class CoursesForExam(val session: String) : CaptchaModule {
        override val title: String = "Courses for Exam"
    }
}

data class AppMessage(
    val title: String,
    val message: String,
    val isError: Boolean,
)

class AppModel(application: Application) : AndroidViewModel(application) {
    private val vault = SessionVault(application)
    private val cache = AppCache(application)
    private val webCookies = WebCookieBridge(application)

    private var client: LivePortalClient = LivePortalClient(PortalSession(vault = vault))

    /**
     * Fetches the portal's invisible browser-check token from the bundled
     * web view. Set by the login screen, which owns the web view. Returns
     * an empty string when the page has no such field, and null when the
     * check could not finish. The token is never stored.
     */
    var loginBrowserTokenProvider: (suspend () -> String?)? = null

    /** Token harvested while the login challenge loads, and when. */
    private var loginBrowserToken: String? = null
    private var loginBrowserTokenAtMillis: Long = 0L

    /** Google tokens live about two minutes; stay well inside that. */
    private val browserTokenFreshMs = 90_000L
    private var didStart = false
    private var startJob: Job? = null
    private var didLoadRememberedCredentials = false

    var phase by mutableStateOf(AppPhase.Starting)
        internal set
    var selectedTab by mutableStateOf(AppTab.Home)

    var profile by mutableStateOf<com.salikkhan.portico.data.StudentProfile?>(null)
        internal set
    var dashboard by mutableStateOf<DashboardSnapshot?>(null)
        internal set
    var attendance by mutableStateOf<AttendanceOverview?>(null)
        internal set
    var results by mutableStateOf<ResultsSnapshot?>(null)
        internal set
    var fees by mutableStateOf<FeeStatement?>(null)
        internal set
    var registration by mutableStateOf<RegistrationSnapshot?>(null)
        internal set

    /** Generic native pages, keyed by service route. */
    var servicePages by mutableStateOf<Map<String, ServicePageState>>(emptyMap())
        internal set

    /** Captcha images for native forms that ask for a portal code. */
    var serviceCaptchaImages by mutableStateOf<Map<String, ByteArray>>(emptyMap())
        internal set

    /** The portal's month filters for the attendance session. */
    var attendanceMonths by mutableStateOf<List<AttendanceMonthOption>>(emptyList())
        internal set

    /** Day-by-day attendance, keyed by course and month. */
    var dailyAttendance by mutableStateOf<Map<String, AttendanceDaily>>(emptyMap())
        internal set
    var isLoadingDaily by mutableStateOf(false)
        internal set
    var dailyError by mutableStateOf<String?>(null)
        internal set

    var sessionName by mutableStateOf<String?>(null)
        internal set
    var availableSessions by mutableStateOf<List<String>>(emptyList())
        internal set

    var loginChallenge by mutableStateOf<LoginChallenge?>(null)
        private set
    var loginChallengeGeneration by mutableIntStateOf(0)
        private set
    var loginError by mutableStateOf<String?>(null)
        private set
    var rememberedRegistration by mutableStateOf("")
        private set
    var rememberedPassword by mutableStateOf("")
        private set
    var hasRememberedCredentials by mutableStateOf(false)
        private set

    var captchaModule by mutableStateOf<CaptchaModule?>(null)
        private set
    var captchaChallenge by mutableStateOf<CaptchaChallenge?>(null)
        private set
    var captchaTables by mutableStateOf<CaptchaSubmission?>(null)
        internal set
    var captchaTablesModule by mutableStateOf<CaptchaModule?>(null)
        internal set
    var captchaError by mutableStateOf<String?>(null)
        private set
    var captchaSheetPresented by mutableStateOf(false)
        private set
    var isLoadingChallenge by mutableStateOf(false)
        private set
    var isSubmittingCaptcha by mutableStateOf(false)
        private set

    var message by mutableStateOf<AppMessage?>(null)
        private set

    var isLoadingDashboard by mutableStateOf(false)
        private set
    var isLoadingAttendance by mutableStateOf(false)
        private set
    var isLoadingFees by mutableStateOf(false)
        private set
    var isLoadingRegistration by mutableStateOf(false)
        private set
    var isLoadingLogin by mutableStateOf(false)
        private set

    var homeError by mutableStateOf<String?>(null)
        private set
    var attendanceError by mutableStateOf<String?>(null)
        private set
    var feesError by mutableStateOf<String?>(null)
        private set
    var registrationError by mutableStateOf<String?>(null)
        private set
    var resultsError by mutableStateOf<String?>(null)
        private set
    var receiptError by mutableStateOf<String?>(null)
        private set

    var updateState by mutableStateOf<UpdateUiState>(UpdateUiState.Idle)
        internal set
    var updateDialogVisible by mutableStateOf(false)
        internal set

    private val updatePreferences = UpdatePreferences(application)
    private val updateClient = GitHubUpdateClient()
    private var updateCheckJob: Job? = null
    private var updateDownloadJob: Job? = null
    private var updatePromptDismissedThisRun = false

    val portalLoginURL: String get() = client.loginURL
    val liveActionsAllowed: Boolean get() = true
    val isDemo: Boolean get() = false

    // MARK: - Lifecycle

    /**
     * Starts restore work in the ViewModel scope. Composition coming and going
     * (rotation, navigation, returning from the fallback browser) must not
     * cancel a restore that is already deciding whether the session is alive.
     */
    fun beginStart() {
        if (startJob?.isActive == true) return
        startJob = viewModelScope.launch {
            start()
            checkForUpdates(force = false)
        }
    }

    suspend fun start() {
        if (didStart) return
        didStart = true
        phase = AppPhase.Starting

        // Do not reuse an unencrypted WebView cookie store across launches.
        webCookies.clearTransientCookies()

        val credentials = withContext(Dispatchers.IO) { vault.loadCredentials() }
        credentials?.let {
            rememberedRegistration = it.registrationNumber
            rememberedPassword = it.password
            hasRememberedCredentials = true
        }
        didLoadRememberedCredentials = true

        client.session.loadPersistedCookies()
        if (client.session.currentJar().isEmpty) {
            phase = AppPhase.SignedOut
            return
        }

        isLoadingDashboard = true
        try {
            val restored = try {
                client.restoreSession()
            } catch (error: CancellationException) {
                didStart = false
                throw error
            } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
                if (consumeSessionExpiry(error)) return
                // A network blip, a portal outage, or the portal's request
                // block is not a sign-out. Keep the saved session and show the
                // cached record with a retry instead of dropping to login.
                enterSignedInDegraded(error)
                return
            }
            if (!restored) {
                phase = AppPhase.SignedOut
                return
            }
            phase = AppPhase.SignedIn
            loadCachedData()
            try {
                val snapshot = client.dashboard()
                apply(snapshot)
                homeError = null
            } catch (error: CancellationException) {
                didStart = false
                throw error
            } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
                if (consumeSessionExpiry(error)) return
                homeError = readable(error)
            }
        } finally {
            isLoadingDashboard = false
        }
    }

    private fun enterSignedInDegraded(error: Throwable) {
        loadCachedData()
        phase = AppPhase.SignedIn
        loginError = null
        homeError = readable(error)
    }

    suspend fun prepareLogin() {
        if (phase != AppPhase.SignedOut && phase != AppPhase.Starting) return
        if (!didLoadRememberedCredentials) {
            val credentials = withContext(Dispatchers.IO) { vault.loadCredentials() }
            if (credentials != null) {
                rememberedRegistration = credentials.registrationNumber
                rememberedPassword = credentials.password
                hasRememberedCredentials = true
            }
            didLoadRememberedCredentials = true
        }
        if (loginChallenge == null) refreshLoginChallenge()
    }

    // MARK: - Sign in

    suspend fun refreshLoginChallenge() {
        isLoadingChallenge = true
        try {
            loginBrowserToken = null
            loginBrowserTokenAtMillis = 0L
            // Run the portal's invisible browser check BEFORE fetching the
            // challenge. Loading the login page (and any image it
            // references) can make the server replace the expected image
            // code, so the image fetched for display afterwards must be
            // the last one. The harvested token rides along with the
            // sign-in post.
            loginBrowserTokenProvider?.invoke()?.let { token ->
                loginBrowserToken = token
                loginBrowserTokenAtMillis = System.currentTimeMillis()
            }
            loginChallenge = client.loginChallenge()
            loginChallengeGeneration++
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            if (!consumeSessionExpiry(error)) {
                loginError = "Could not load the portal sign-in page. ${readable(error)}"
            }
            loginChallenge = null
        } finally {
            isLoadingChallenge = false
        }
    }

    suspend fun signIn(
        registrationNumber: String,
        password: String,
        captcha: String,
        remember: Boolean,
    ): Boolean {
        val challenge = loginChallenge
        if (challenge == null) {
            loginError = "Get a fresh portal code and try again."
            return false
        }
        val registration = registrationNumber.trim()
        if (registration.isEmpty()) {
            loginError = "Enter your registration number."
            return false
        }
        if (password.isEmpty()) {
            loginError = "Enter your password."
            return false
        }
        val code = captcha.trim()
        if (code.isEmpty()) {
            loginError = "Enter the characters shown in the portal image."
            return false
        }

        isLoadingLogin = true
        loginError = null
        try {
            // The portal page generates its invisible Google token with its
            // own script, harvested while the challenge loaded. A plain
            // HTTP post sends that field empty and the portal turns the
            // sign-in away without blaming the image code. Reuse the
            // harvested token while it is fresh so nothing loads the
            // portal page between the code image being shown and this
            // post. If it has gone stale, harvest a fresh one now; the
            // harvest web view blocks captcha image loads, so the entered
            // code stays the expected one. If the check cannot finish,
            // stop before posting: the code has not been consumed and can
            // be retried as it stands. With no provider wired (tests,
            // previews) the post proceeds exactly as before.
            var browserToken: String? = null
            if (challenge.hasBrowserVerification) {
                val provider = loginBrowserTokenProvider
                if (provider != null) {
                    val fresh = loginBrowserTokenAtMillis > 0L &&
                        System.currentTimeMillis() - loginBrowserTokenAtMillis < browserTokenFreshMs
                    if (fresh) {
                        browserToken = loginBrowserToken?.ifEmpty { null }
                    } else {
                        val token = provider()
                        if (token == null) {
                            loginError = PortalError.BrowserVerificationRequired.message
                            return false
                        }
                        browserToken = token.ifEmpty { null }
                        loginBrowserToken = token
                        loginBrowserTokenAtMillis = System.currentTimeMillis()
                    }
                    // Single-use: never reuse a token across attempts.
                    loginBrowserToken = null
                    loginBrowserTokenAtMillis = 0L
                }
            }
            client.signIn(registration, password, code, challenge, remember, browserToken)
            finishSignIn(remember, registration, password)
            return true
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            if (consumeSessionExpiry(error)) return false
            loginError = readable(error)
            // Captchas are single-use. Never reuse a failed challenge.
            refreshLoginChallenge()
            return false
        } finally {
            isLoadingLogin = false
        }
    }

    suspend fun signInWithWebCookies(cookies: List<StoredCookie>): Boolean {
        if (cookies.isEmpty()) {
            loginError = "The portal did not return a session. Try again."
            return false
        }
        isLoadingLogin = true
        loginError = null
        try {
            client.adoptCookies(cookies)
            if (!client.restoreSession()) {
                loginError = "The browser session could not be used by MyIUST. Try again, or use the portal page for this module."
                return false
            }
            finishSignIn(false, "", "")
            return true
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            if (!consumeSessionExpiry(error)) loginError = readable(error)
            return false
        } finally {
            isLoadingLogin = false
        }
    }

    private suspend fun finishSignIn(remember: Boolean, registrationNumber: String, password: String) {
        phase = AppPhase.SignedIn
        selectedTab = AppTab.Home
        loginChallenge = null
        loginError = null
        captchaError = null
        cache.clear()

        if (remember && registrationNumber.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                vault.saveCredentials(StoredCredentials(registrationNumber, password))
            }
            rememberedRegistration = registrationNumber
            rememberedPassword = password
            hasRememberedCredentials = true
        } else if (registrationNumber.isNotEmpty()) {
            withContext(Dispatchers.IO) { vault.deleteCredentials() }
            rememberedPassword = ""
            hasRememberedCredentials = false
        }

        try {
            apply(client.dashboard())
            homeError = null
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            if (consumeSessionExpiry(error)) return
            homeError = readable(error)
        }
    }

    suspend fun signOut() {
        phase = AppPhase.Starting
        client.signOut()
        webCookies.clear()
        withContext(Dispatchers.IO) {
            vault.deleteAll()
            cache.clear()
        }
        clearSessionData()
        hasRememberedCredentials = false
        rememberedRegistration = ""
        rememberedPassword = ""
        loginChallenge = null
        loginError = null
        client = LivePortalClient(PortalSession(vault = vault))
        selectedTab = AppTab.Home
        didStart = true
        phase = AppPhase.SignedOut
    }

    // MARK: - Dashboard

    suspend fun loadHome() {
        if (phase != AppPhase.SignedIn) return
        if (dashboard != null && profile != null) return
        loadDashboard(force = false)
    }

    suspend fun refreshHome() {
        if (phase != AppPhase.SignedIn) return
        loadDashboard(force = true)
    }

    private suspend fun loadDashboard(force: Boolean) {
        if (isLoadingDashboard) return
        if (!force && dashboard != null && profile != null) return
        isLoadingDashboard = true
        try {
            apply(client.dashboard())
            homeError = null
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            if (!consumeSessionExpiry(error)) homeError = readable(error)
        } finally {
            isLoadingDashboard = false
        }
    }

    private fun apply(snapshot: DashboardSnapshot) {
        dashboard = snapshot
        profile = snapshot.profile
        cache.save(CACHE_PROFILE, snapshot.profile)
    }

    // MARK: - Attendance

    // MARK: - Daily attendance

    suspend fun loadAttendanceMonthsIfNeeded() {
        if (phase != AppPhase.SignedIn || attendanceMonths.isNotEmpty()) return
        attendanceMonths = try {
            client.attendanceMonthOptions(sessionName)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /** Reading a month again must not ask the portal again. */
    suspend fun loadDailyAttendance(
        course: Course,
        session: String,
        month: AttendanceMonthOption,
        force: Boolean = false,
    ) {
        if (phase != AppPhase.SignedIn || isLoadingDaily) return
        val key = dailyKey(course.id, month.label)
        if (!force && dailyAttendance.containsKey(key)) return
        isLoadingDaily = true
        dailyError = null
        try {
            val daily = client.attendanceDaily(course, session, month)
            dailyAttendance = dailyAttendance + (key to daily)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            if (consumeSessionExpiry(error)) return
            dailyError = readable(error)
        } finally {
            isLoadingDaily = false
        }
    }

    // MARK: - Generic native service pages

    fun serviceState(route: String): ServicePageState = servicePages[route] ?: ServicePageState()

    suspend fun loadServicePage(item: ServiceItem, force: Boolean = false) {
        if (phase != AppPhase.SignedIn) return
        val existing = servicePages[item.route]
        if (!force && existing?.page != null && existing.error == null) return
        if (existing?.isLoading == true) return
        servicePages = servicePages + (item.route to (existing ?: ServicePageState()).copy(isLoading = true, error = null))
        try {
            val page = client.portalPage(item.resolvedRoute)
            servicePages = servicePages + (item.route to ServicePageState(page = page, values = initialValues(page)))
            serviceCaptchaImages = serviceCaptchaImages - item.route
            if (page.hasCaptcha) loadServiceCaptcha(item)
        } catch (error: CancellationException) {
            val current = serviceState(item.route)
            servicePages = servicePages + (item.route to current.copy(isLoading = false))
            throw error
        } catch (error: Throwable) {
            if (consumeSessionExpiry(error)) return
            servicePages = servicePages + (item.route to (existing ?: ServicePageState()).copy(isLoading = false, error = readable(error)))
        }
    }

    /** Loads the portal's captcha image for a native form. */
    suspend fun loadServiceCaptcha(item: ServiceItem) {
        val page = servicePages[item.route]?.page ?: return
        val url = page.captchaImageURL ?: return
        try {
            val data = client.portalImage(url)
            serviceCaptchaImages = serviceCaptchaImages + (item.route to data)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            if (consumeSessionExpiry(error)) return
            val state = serviceState(item.route)
            servicePages = servicePages + (item.route to state.copy(error = readable(error)))
        }
    }

    fun setServiceValue(route: String, name: String, value: String) {
        val state = serviceState(route)
        servicePages = servicePages + (route to state.copy(values = state.values + (name to value)))
    }

    /** Submits a native page's form. The caller must confirm first. */
    suspend fun submitServicePage(item: ServiceItem, action: PortalAction) {
        // Destructive services never reach the native surface, and the app never
        // posts to a cancel route, whatever the page asks for.
        if (item.isDestructive || item.resolvedRoute.lowercase().contains("cancel")) return
        val state = servicePages[item.route] ?: return
        val page = state.page ?: return
        servicePages = servicePages + (item.route to state.copy(isSubmitting = true, error = null))
        try {
            val values = submissionValues(page, state.values)
            val result = client.submitPortalPage(page, values, action)
            servicePages = servicePages + (item.route to ServicePageState(
                page = result,
                values = initialValues(result),
                resultNotice = result.notices.firstOrNull() ?: "The portal accepted the request.",
            ))
        } catch (error: CancellationException) {
            servicePages = servicePages + (item.route to state.copy(isSubmitting = false))
            throw error
        } catch (error: Throwable) {
            if (consumeSessionExpiry(error)) return
            servicePages = servicePages + (item.route to state.copy(isSubmitting = false, error = readable(error)))
        }
    }

    suspend fun loadAttendanceIfNeeded() {
        if (phase != AppPhase.SignedIn) return
        if (attendance == null) {
            loadAttendance()
        } else if (availableSessions.isEmpty()) {
            loadAvailableSessions()
        }
    }

    suspend fun loadAvailableSessions() {
        if (phase != AppPhase.SignedIn || availableSessions.isNotEmpty()) return
        try {
            val sessions = client.attendanceSessions()
            availableSessions = sessions
            if (sessionName == null) sessionName = sessions.firstOrNull()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            // A session list is a convenience; failure must not hide attendance.
        }
    }

    suspend fun loadAttendance(session: String? = null, force: Boolean = false) {
        if (phase != AppPhase.SignedIn || isLoadingAttendance) return
        if (!force && session == null && attendance != null) {
            loadAvailableSessions()
            return
        }
        isLoadingAttendance = true
        attendanceError = null
        try {
            if (availableSessions.isEmpty()) {
                availableSessions = try {
                    client.attendanceSessions()
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Throwable) {
                    emptyList()
                }
            }
            val target = session ?: sessionName ?: availableSessions.firstOrNull()
            val snapshot = client.attendance(target)
            attendance = snapshot
            sessionName = target ?: snapshot.courses.firstOrNull()?.session
            if (availableSessions.isEmpty()) {
                sessionName?.let { availableSessions = listOf(it) }
            }
            cache.save(CACHE_ATTENDANCE, snapshot)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            if (!consumeSessionExpiry(error)) attendanceError = readable(error)
        } finally {
            isLoadingAttendance = false
        }
    }

    // MARK: - Results and captcha modules

    suspend fun beginResults() = beginCaptcha(CaptchaModule.Results)

    suspend fun beginAwards(semester: String) = beginCaptcha(CaptchaModule.Awards(semester))

    suspend fun beginCoursesForExam(session: String) = beginCaptcha(CaptchaModule.CoursesForExam(session))

    private suspend fun beginCaptcha(module: CaptchaModule) {
        if (phase != AppPhase.SignedIn) return
        captchaModule = module
        captchaTables = null
        captchaTablesModule = null
        captchaError = null
        captchaChallenge = null
        resultsError = null
        captchaSheetPresented = true
        isLoadingChallenge = true
        try {
            captchaChallenge = challengeFor(module)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            captchaSheetPresented = false
            if (consumeSessionExpiry(error)) return
            val detail = readable(error)
            if (module is CaptchaModule.Results) {
                resultsError = detail
            } else {
                message = AppMessage("${module.title} unavailable", detail, isError = true)
            }
        } finally {
            isLoadingChallenge = false
        }
    }

    suspend fun submitCaptcha(code: String) {
        val module = captchaModule ?: return
        val challenge = captchaChallenge ?: return
        if (code.trim().isEmpty()) {
            captchaError = "Enter the characters shown in the image."
            return
        }
        isSubmittingCaptcha = true
        captchaError = null
        try {
            when (module) {
                is CaptchaModule.Results -> {
                    val snapshot = client.results(code.trim(), challenge)
                    results = snapshot
                    cache.save(CACHE_RESULTS, snapshot)
                    resultsError = null
                }
                is CaptchaModule.Awards -> {
                    captchaTables = client.awards(code.trim(), challenge)
                    captchaTablesModule = module
                }
                is CaptchaModule.CoursesForExam -> {
                    captchaTables = client.coursesForExam(code.trim(), challenge)
                    captchaTablesModule = module
                }
            }
            captchaChallenge = null
            captchaError = null
            captchaSheetPresented = false
            captchaModule = null
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            if (consumeSessionExpiry(error)) {
                captchaSheetPresented = false
                return
            }
            if (error is PortalError.CaptchaIncorrect) {
                captchaError = "That code was not correct. A fresh code was loaded; try the new one."
                refreshCaptcha()
            } else {
                captchaError = readable(error)
            }
        } finally {
            isSubmittingCaptcha = false
        }
    }

    suspend fun refreshCaptcha() {
        val module = captchaModule ?: return
        isLoadingChallenge = true
        try {
            captchaChallenge = challengeFor(module)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            if (consumeSessionExpiry(error)) {
                captchaSheetPresented = false
                return
            }
            captchaError = "Could not load a fresh code. ${readable(error)}"
        } finally {
            isLoadingChallenge = false
        }
    }

    fun cancelCaptcha() {
        captchaSheetPresented = false
        captchaChallenge = null
        captchaError = null
        captchaModule = null
    }

    fun clearCaptchaTables() {
        captchaTables = null
        captchaTablesModule = null
    }

    private suspend fun challengeFor(module: CaptchaModule): CaptchaChallenge = when (module) {
        is CaptchaModule.Results -> client.resultsChallenge()
        is CaptchaModule.Awards -> client.awardsChallenge(module.semester)
        is CaptchaModule.CoursesForExam -> client.coursesForExamChallenge(module.session)
    }

    // MARK: - Fees and registration

    suspend fun loadFeesIfNeeded() {
        if (phase != AppPhase.SignedIn || fees != null) return
        loadFees(force = false)
    }

    suspend fun loadFees(force: Boolean) {
        if (phase != AppPhase.SignedIn || isLoadingFees) return
        if (!force && fees != null) return
        isLoadingFees = true
        feesError = null
        try {
            val statement = client.feeStatement()
            fees = statement
            cache.save(CACHE_FEES, statement)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            if (!consumeSessionExpiry(error)) feesError = readable(error)
        } finally {
            isLoadingFees = false
        }
    }

    suspend fun receiptDetail(receipt: FeeReceipt): ReceiptDetail? {
        if (phase != AppPhase.SignedIn) return null
        receiptError = null
        return try {
            client.receiptDetail(receipt)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            if (!consumeSessionExpiry(error)) receiptError = readable(error)
            null
        }
    }

    suspend fun loadRegistrationIfNeeded() {
        if (phase != AppPhase.SignedIn || registration != null) return
        loadRegistration(force = false)
    }

    suspend fun loadRegistration(force: Boolean) {
        if (phase != AppPhase.SignedIn || isLoadingRegistration) return
        if (!force && registration != null) return
        isLoadingRegistration = true
        registrationError = null
        try {
            val snapshot = client.registrationDetails(sessionName)
            registration = snapshot
            cache.save(CACHE_REGISTRATION, snapshot)
            if (availableSessions.isEmpty()) availableSessions = listOf(snapshot.session)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            if (!consumeSessionExpiry(error)) registrationError = readable(error)
        } finally {
            isLoadingRegistration = false
        }
    }

    // MARK: - App updates

    fun requestUpdateCheck(force: Boolean = false) {
        if (updateCheckJob?.isActive == true) return
        updateCheckJob = viewModelScope.launch { checkForUpdates(force) }
    }

    suspend fun checkForUpdates(force: Boolean = false) {
        if (!force) {
            val last = updatePreferences.lastCheckAt
            if (last > 0 && System.currentTimeMillis() - last < UPDATE_CHECK_INTERVAL_MS) return
        }
        updateState = UpdateUiState.Checking
        try {
            val info = updateClient.fetchLatest()
            updatePreferences.lastCheckAt = System.currentTimeMillis()
            if (GitHubUpdateClient.isNewer(info.tagName, BuildConfig.VERSION_NAME)) {
                updateState = UpdateUiState.Available(info)
                updateDialogVisible = UpdatePreferences.shouldPrompt(
                    tag = info.tagName,
                    dismissedTag = updatePreferences.dismissedTag,
                    neverShow = updatePreferences.neverShow,
                    dismissedThisRun = updatePromptDismissedThisRun,
                )
            } else {
                updateState = UpdateUiState.UpToDate(info.tagName)
                updateDialogVisible = false
            }
        } catch (error: CancellationException) {
            if (updateState is UpdateUiState.Checking) updateState = UpdateUiState.Idle
            throw error
        } catch (error: Throwable) {
            updateDialogVisible = false
            updateState = if (force) {
                UpdateUiState.Error(readableUpdateError(error))
            } else {
                UpdateUiState.Idle
            }
        }
    }

    fun requestUpdateDownload(info: GitHubReleaseInfo) {
        if (updateDownloadJob?.isActive == true) return
        updateDownloadJob = viewModelScope.launch { downloadUpdate(info) }
    }

    suspend fun downloadUpdate(info: GitHubReleaseInfo) {
        updateState = UpdateUiState.Downloading(info, null)
        var lastPercent = -1
        try {
            val file = withContext(Dispatchers.IO) {
                updateClient.downloadApk(getApplication(), info) { fraction ->
                    val percent = fraction?.let { (it * 100).toInt() } ?: -1
                    if (percent != lastPercent) {
                        lastPercent = percent
                        updateState = UpdateUiState.Downloading(info, fraction)
                    }
                }
            }
            updateState = UpdateUiState.ReadyToInstall(info, file)
        } catch (error: CancellationException) {
            updateState = UpdateUiState.Available(info)
            throw error
        } catch (error: Throwable) {
            updateState = UpdateUiState.Error(readableUpdateError(error), info)
        }
    }

    fun cancelUpdateDownload() {
        updateDownloadJob?.cancel()
    }

    fun hideUpdateDialog() {
        updatePromptDismissedThisRun = true
        updateDialogVisible = false
    }

    fun dismissUpdateForVersion() {
        currentUpdateInfo()?.let { updatePreferences.dismissedTag = it.tagName }
        hideUpdateDialog()
    }

    fun neverShowUpdates() {
        updatePreferences.neverShow = true
        hideUpdateDialog()
    }

    private fun currentUpdateInfo(): GitHubReleaseInfo? = when (val state = updateState) {
        is UpdateUiState.Available -> state.info
        is UpdateUiState.Downloading -> state.info
        is UpdateUiState.ReadyToInstall -> state.info
        is UpdateUiState.Error -> state.info
        else -> null
    }

    private fun readableUpdateError(error: Throwable): String = when (error) {
        is UpdateException -> error.message ?: "Update check failed. Try again later."
        is PortalError -> error.message ?: "Update check failed. Try again later."
        else -> "Could not reach GitHub. Check your connection and try again."
    }

    // MARK: - Web bridge

    suspend fun portalCookies(): List<StoredCookie> = client.currentCookies()

    suspend fun adoptWebCookies(cookies: List<StoredCookie>) {
        if (cookies.isEmpty()) return
        client.adoptCookies(cookies)
        if (phase == AppPhase.SignedOut) {
            signInWithWebCookies(cookies)
        }
    }

    fun currentWebCookies(): List<StoredCookie> = webCookies.exportFromWebView()

    fun installWebCookies(cookies: List<StoredCookie>) = webCookies.install(cookies)

    // MARK: - Cache

    private fun loadCachedData() {
        if (profile == null) {
            profile = cache.load(CACHE_PROFILE, com.salikkhan.portico.data.StudentProfile::class.java)
        }
        if (attendance == null) {
            attendance = cache.load(CACHE_ATTENDANCE, AttendanceOverview::class.java)
            attendance?.courses?.firstOrNull()?.let { if (sessionName == null) sessionName = it.session }
        }
        if (results == null) {
            results = cache.load(CACHE_RESULTS, ResultsSnapshot::class.java)
        }
        if (fees == null) {
            fees = cache.load(CACHE_FEES, FeeStatement::class.java)
        }
        if (registration == null) {
            registration = cache.load(CACHE_REGISTRATION, RegistrationSnapshot::class.java)
        }
    }

    fun clearCache() {
        cache.clear()
        message = AppMessage(
            "Cache cleared",
            "Cached attendance, results, fees, and profile snapshots were removed from this device. Your portal session is unchanged.",
            isError = false,
        )
    }

    // MARK: - Helpers

    val firstName: String
        get() {
            val name = profile?.name?.trim().orEmpty()
            return name.split(" ").firstOrNull { it.isNotEmpty() } ?: "there"
        }

    val appVersion: String
        get() = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

    val requiredAttendance: Double get() = attendance?.requiredPercentage ?: 75.0

    val overallAttendanceText: String
        get() = attendance?.let { String.format(Locale.US, "%.0f%%", it.overallPercentage) } ?: "Not loaded"

    val cgpaText: String
        get() = results?.calculatedCGPA?.let { String.format(Locale.US, "%.2f", it) } ?: "Not loaded"

    val duesText: String
        get() = dashboard?.balanceText?.takeIf { it.isNotEmpty() } ?: "Not loaded"

    fun dismissMessage() {
        message = null
    }

    private fun readable(error: Throwable): String =
        (error as? PortalError)?.message ?: "The portal request failed. Try again."

    private fun consumeSessionExpiry(error: Throwable): Boolean {
        val portalError = error as? PortalError ?: return false
        if (portalError !is PortalError.SessionExpired && portalError !is PortalError.NotAuthenticated) {
            return false
        }
        if (phase == AppPhase.SignedIn) {
            phase = AppPhase.SignedOut
            clearSessionData()
            message = AppMessage(
                "Session ended",
                "Your portal session expired. Sign in again when you are ready. Nothing was submitted.",
                isError = false,
            )
        }
        return true
    }

    private fun clearSessionData() {
        profile = null
        dashboard = null
        attendance = null
        results = null
        fees = null
        registration = null
        sessionName = null
        availableSessions = emptyList()
        servicePages = emptyMap()
        serviceCaptchaImages = emptyMap()
        attendanceMonths = emptyList()
        dailyAttendance = emptyMap()
        dailyError = null
        homeError = null
        attendanceError = null
        feesError = null
        registrationError = null
        resultsError = null
        receiptError = null
        captchaModule = null
        captchaChallenge = null
        captchaTables = null
        captchaTablesModule = null
        captchaError = null
        captchaSheetPresented = false
        loginChallenge = null
        selectedTab = AppTab.Home
    }

    private companion object {
        const val UPDATE_CHECK_INTERVAL_MS = 12L * 60 * 60 * 1000
        const val CACHE_PROFILE = "profile"
        const val CACHE_ATTENDANCE = "attendance"
        const val CACHE_RESULTS = "results"
        const val CACHE_FEES = "fees"
        const val CACHE_REGISTRATION = "registration"
    }
}
