package com.salikkhan.portico.data

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// All timestamps are epoch milliseconds. Keeping them as Long makes the
// on-device snapshot cache simple and keeps Gson out of platform date classes.

data class StudentProfile(
    val name: String,
    val parentage: String,
    val registrationNumber: String,
    val rollNumber: String,
    val programme: String,
    val batch: String,
    val semester: String,
    val email: String? = null,
    val phone: String? = null,
    val dateOfBirth: String? = null,
    val address: String? = null,
    val abcID: String? = null,
    val lastUpdated: Long = System.currentTimeMillis(),
) {
    val initials: String
        get() = name.split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .joinToString("")
}

data class DashboardSnapshot(
    val profile: StudentProfile,
    val services: List<ServiceItem> = ServiceCatalog.all,
    val balanceText: String = "",
    val lastUpdated: Long = System.currentTimeMillis(),
)

data class AttendanceMonth(
    val month: String,
    val attended: Int,
) {
    val sortIndex: Int
        get() = when (month.uppercase(Locale.ROOT)) {
            "AUG" -> 0
            "SEP" -> 1
            "OCT" -> 2
            "NOV" -> 3
            "DEC" -> 4
            "JAN" -> 5
            "FEB" -> 6
            "MAR" -> 7
            "APR" -> 8
            "MAY" -> 9
            "JUN" -> 10
            "JUL" -> 11
            else -> 99
        }
}

data class AttendanceSnapshot(
    val courseId: String,
    val courseName: String,
    val session: String,
    val months: List<AttendanceMonth>,
    val attended: Int,
    val held: Int,
    val percentage: Double,
    val status: String,
    val requiredPercentage: Double,
    val lastUpdated: Long = System.currentTimeMillis(),
) {
    val isBelowRequired: Boolean
        get() = held > 0 && percentage < requiredPercentage

    val projection: AttendanceProjection
        get() = AttendanceCalculator.projection(attended, held, requiredPercentage)
}

data class AttendanceOverview(
    val courses: List<AttendanceSnapshot>,
    val requiredPercentage: Double,
    val lastUpdated: Long = System.currentTimeMillis(),
) {
    val totalAttended: Int get() = courses.sumOf { it.attended }
    val totalHeld: Int get() = courses.sumOf { it.held }
    val overallPercentage: Double
        get() = if (totalHeld > 0) totalAttended.toDouble() / totalHeld * 100 else 0.0
    val coursesBelowRequired: Int get() = courses.count { it.isBelowRequired }
    val isEmpty: Boolean get() = courses.isEmpty()
}

data class AttendanceProjection(
    val canMiss: Int,
    val mustAttend: Int,
    val percentageAfterAttending: Double,
)

object AttendanceCalculator {
    /** Required percentage is expressed on a 0...100 scale. */
    fun projection(attended: Int, held: Int, requiredPercentage: Double): AttendanceProjection {
        val required = min(max(requiredPercentage / 100.0, 0.0), 1.0)
        if (held < 0 || attended < 0 || attended > held) {
            return AttendanceProjection(0, 0, 0.0)
        }
        if (held == 0) return AttendanceProjection(0, 0, 0.0)
        val current = attended.toDouble() / held
        if (current >= required) {
            if (required <= 0.0) {
                return AttendanceProjection(10_000, 0, current * 100)
            }
            val canMiss = floor(attended / required - held).toInt()
            return AttendanceProjection(max(0, canMiss), 0, current * 100)
        }
        if (required >= 1.0) {
            val needed = held - attended
            val percentage = if (needed == 0) 100.0 else (attended + needed).toDouble() / (held + needed) * 100
            return AttendanceProjection(0, needed, percentage)
        }
        val needed = ceil((required * held - attended) / (1 - required)).toInt()
        val futureHeld = held + max(0, needed)
        val futureAttended = attended + max(0, needed)
        return AttendanceProjection(
            canMiss = 0,
            mustAttend = max(0, needed),
            percentageAfterAttending = if (futureHeld == 0) 0.0 else futureAttended.toDouble() / futureHeld * 100,
        )
    }
}

data class Course(val id: String, val name: String)

data class RegisteredCourse(
    val code: String,
    val title: String,
    val semester: String,
    val credits: Double,
    val kind: String,
)

data class RegistrationSnapshot(
    val session: String,
    val registrationNumber: String,
    val name: String,
    val parentage: String,
    val programme: String,
    val batch: String,
    val rollNumber: String,
    val courses: List<RegisteredCourse>,
    val lastUpdated: Long = System.currentTimeMillis(),
)

data class GradeComponent(
    val name: String,
    val marks: Double,
)

data class CourseResult(
    val courseId: String,
    val courseCode: String,
    val title: String,
    val credits: Double,
    val grade: String,
    val marks: Double,
    val components: List<GradeComponent> = emptyList(),
) {
    val gradePoint: Double? get() = GradeScale.point(grade)
}

data class SemesterResult(
    val number: Int,
    val programme: String,
    val batch: String,
    val session: String,
    val notification: String,
    val declarationDate: String,
    val sgpa: Double?,
    val percentageText: String,
    val courses: List<CourseResult>,
) {
    val totalCredits: Double get() = courses.sumOf { it.credits }
}

data class ResultsSnapshot(
    val semesters: List<SemesterResult>,
    val lastUpdated: Long = System.currentTimeMillis(),
) {
    val sortedSemesters: List<SemesterResult> get() = semesters.sortedBy { it.number }

    /** Weighted by credits across all courses. The portal publishes SGPA only. */
    val calculatedCGPA: Double?
        get() {
            val graded = semesters.flatMap { it.courses }.filter { it.gradePoint != null && it.credits > 0 }
            val credits = graded.sumOf { it.credits }
            if (credits <= 0) return null
            val points = graded.sumOf { (it.gradePoint ?: 0.0) * it.credits }
            return points / credits
        }

    val totalCredits: Double get() = semesters.flatMap { it.courses }.sumOf { it.credits }
    val latestSemester: SemesterResult? get() = semesters.maxByOrNull { it.number }
}

object GradeScale {
    fun point(grade: String): Double? = when (grade.trim().uppercase(Locale.ROOT)) {
        "O" -> 10.0
        "A+" -> 9.5
        "A" -> 9.0
        "B+" -> 8.5
        "B" -> 8.0
        "C+" -> 7.5
        "C" -> 7.0
        "D" -> 6.0
        "E" -> 5.0
        "F" -> 0.0
        else -> null
    }

    fun label(grade: String): String = when (grade.trim().uppercase(Locale.ROOT)) {
        "O" -> "Outstanding"
        "A+" -> "Excellent"
        "A" -> "Very good"
        "B+" -> "Good"
        "B" -> "Above average"
        "C+" -> "Average"
        "C" -> "Pass"
        "D" -> "Pass"
        "E" -> "Pass"
        "F" -> "Fail"
        else -> grade
    }
}

data class FeeReceipt(
    val receiptNumber: String,
    val type: String,
    val amount: Double,
    val amountText: String,
    val date: String,
    val status: String,
    val printFieldName: String? = null,
)

data class FeeStatement(
    val balanceText: String,
    val isClear: Boolean,
    val receipts: List<FeeReceipt>,
    val lastUpdated: Long = System.currentTimeMillis(),
) {
    val totalPaid: Double get() = receipts
        .filter { it.status.lowercase(Locale.ROOT) == "paid" }
        .sumOf { it.amount }
}

data class ReceiptDetail(
    val receiptNumber: String,
    val registrationNumber: String,
    val name: String,
    val parentage: String,
    val batch: String,
    val programme: String,
    val contact: String,
    val dated: String,
    val depositedAmount: String,
    val depositedDate: String,
    val transactionNumber: String,
    val bankReferenceNumber: String,
    val paymentMode: String,
    val paymentStatus: String,
    val accountNumber: String? = null,
    val lastUpdated: Long = System.currentTimeMillis(),
)

enum class ServiceKind { Attendance, Results, Fees, Profile, WebForm, External, Fallback }

data class ServiceItem(
    val title: String,
    val route: String,
    val group: String,
    val kind: ServiceKind = ServiceKind.WebForm,
    val icon: String = "grid",
    val subtitle: String? = null,
) {
    val id: String get() = if (route.isEmpty()) title else route
}

object ServiceCatalog {
    val groups = listOf(
        "Registration",
        "Examination",
        "Facilities",
        "Payment",
        "Feedback",
        "Grievances",
        "Student",
        "Account",
    )

    val all: List<ServiceItem> = listOf(
        ServiceItem("Attendance", "/Services/Atnd_ViewMonthlyAttendance", "Registration", ServiceKind.Attendance, "calendar"),
        ServiceItem("Registered Courses", "/Services/RegistrationDetails", "Registration", icon = "list"),
        ServiceItem("Semester Registration", "/Services/RegistrationForm", "Registration", icon = "seal"),
        ServiceItem("Re-Registration", "/Services/ReRegistration", "Registration", icon = "refresh"),
        ServiceItem("View Lecture Plan", "/Services/ls-view-lecture-plan", "Registration", icon = "book"),
        ServiceItem("Acknowledge Lectures", "/Services/ls-acknowledge-lecture-plan", "Registration", icon = "check"),
        ServiceItem("E-Content", "https://iust.ac.in/Index/E-Contents.aspx", "Registration", ServiceKind.External, "globe"),

        ServiceItem("Results", "/Services/Results", "Examination", ServiceKind.Results, "chart"),
        ServiceItem("Awards", "/Services/Awards", "Examination", icon = "rosette"),
        ServiceItem("Re-Evaluation Form", "/Services/ReEvaluationNew", "Examination", icon = "document"),
        ServiceItem("Courses for Exam", "/Services/CoursesForExam", "Examination", icon = "checklist"),

        ServiceItem("Transport Apply", "/Services/TransportApplication", "Facilities", icon = "bus"),
        ServiceItem("Transport Consent", "/Services/TransportConsentForm", "Facilities", icon = "signature"),
        ServiceItem("Route Change", "/Services/TransportRouteChangeForm", "Facilities", icon = "swap"),
        ServiceItem("Cancel Bus", "/Services/TransportCancelForm", "Facilities", icon = "cancel"),
        ServiceItem("Hostel Apply", "/Services/HostelApplicationForm", "Facilities", icon = "building"),
        ServiceItem("Hostel Consent", "/Services/HostelConsentform", "Facilities", icon = "signature"),
        ServiceItem("Cancel Hostel", "/Services/HostelCancelForm", "Facilities", icon = "cancel"),
        ServiceItem("Library Membership", "/Services/LibraryMembershipApply", "Facilities", icon = "library"),
        ServiceItem("Reprint Membership", "/Services/LibraryMembershipReprint", "Facilities", icon = "printer"),
        ServiceItem("Vehicle Pass", "/Services/VehicleParking", "Facilities", icon = "car"),

        ServiceItem("Pending Dues", "/Services/AccountDetails", "Payment", ServiceKind.Fees, "rupee"),
        ServiceItem("Fee Receipts", "/Services/PaymentReceipt", "Payment", ServiceKind.Fees, "receipt"),
        ServiceItem("Security Deposit", "/Services/StudentBankAccountDetails", "Payment", icon = "bank"),

        ServiceItem("Student Feedback", "/Services/StudentFeedbackForm", "Feedback", icon = "feedback"),
        ServiceItem("Feedback Questionnaire", "/Services/Downloads/FeedbackStudent_2025.pdf", "Feedback", ServiceKind.External, "document"),

        ServiceItem("Compose Grievance", "/Services/GrievanceCompose", "Grievances", icon = "edit"),
        ServiceItem("Grievance Inbox", "/Services/GrievanceRedressal", "Grievances", icon = "inbox"),

        ServiceItem("NSS Membership", "/Services/nss-membership-apply", "Student", icon = "people"),
        ServiceItem("Research", "/Services/RS_ResearchDefault", "Student", icon = "atom"),
        ServiceItem("Student Aid Fund", "/Services/AID_StudentAidFundInstruction", "Student", icon = "heart"),
        ServiceItem("Academic Bank of Credits", "/Services/Abc", "Student", icon = "bank"),
        ServiceItem("Particular Correction", "/Services/NameChange", "Student", icon = "edit"),
        ServiceItem("PAN Details", "/Services/PANDetails", "Student", icon = "id"),
        ServiceItem("Examination", "/Services/Examination", "Student", icon = "school"),

        ServiceItem("Change Password", "/Account/ManagePassword", "Account", icon = "key"),
        ServiceItem("Profile", "portico://profile", "Account", ServiceKind.Profile, "person"),
    )

    fun grouped(): List<Pair<String, List<ServiceItem>>> = groups.mapNotNull { group ->
        val items = all.filter { it.group == group }
        if (items.isEmpty()) null else group to items
    }
}

enum class CaptchaPurpose(val title: String) {
    Results("Results"),
    Awards("Awards"),
    CoursesForExam("Courses for Exam"),
}

data class LoginChallenge(
    val pageState: PageState,
    val pageURL: String,
    val formActionURL: String,
    val captchaImageData: ByteArray,
    val captchaImageContentType: String,
    val captchaFieldName: String,
    val registrationFieldName: String,
    val passwordFieldName: String,
    val rememberFieldName: String?,
    val recaptchaFieldName: String?,
    val submitName: String,
    val submitValue: String,
) {
    val hasBrowserVerification: Boolean get() = recaptchaFieldName != null
}

data class CaptchaChallenge(
    val id: String = UUID.randomUUID().toString(),
    val purpose: CaptchaPurpose,
    val pageState: PageState,
    val pageURL: String,
    val formActionURL: String,
    val imageData: ByteArray,
    val imageContentType: String,
    val fieldName: String,
    val submitName: String,
    val submitValue: String,
    val extraValues: Map<String, String> = emptyMap(),
    val contextLabel: String? = null,
)

data class PortalTable(
    val id: String = UUID.randomUUID().toString(),
    val caption: String? = null,
    val headers: List<String>,
    val rows: List<List<String>>,
)

data class CaptchaSubmission(
    val tables: List<PortalTable>,
    val message: String? = null,
)

// MARK: - Cookies

data class StoredCookie(
    val name: String,
    val value: String,
    val domain: String,
    val path: String = "/",
    val expiresAt: Long? = null,
    val isSecure: Boolean = true,
    val isHTTPOnly: Boolean = true,
    val sameSite: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val isSessionCookie: Boolean = true,
) {
    val identity: String get() = "$name|${domain.lowercase(Locale.ROOT)}|$path"

    fun isExpired(now: Long = System.currentTimeMillis()): Boolean = expiresAt != null && expiresAt <= now

    fun matches(url: okhttp3.HttpUrl, now: Long = System.currentTimeMillis()): Boolean {
        if (isExpired(now)) return false
        val host = url.host.lowercase(Locale.ROOT)
        val cookieDomain = domain.lowercase(Locale.ROOT).trim('.')
        val domainMatches = host == cookieDomain || host.endsWith(".$cookieDomain")
        if (!domainMatches) return false
        if (isSecure && !url.isHttps) return false
        val requestPath = url.encodedPath.ifEmpty { "/" }
        if (path == "/") return true
        return requestPath == path || requestPath.startsWith(if (path.endsWith("/")) path else "$path/")
    }
}

data class CookieJar(
    var cookies: MutableList<StoredCookie> = mutableListOf(),
    var syntheticLifetimeSeconds: Long = 30 * 60,
) {
    val isEmpty: Boolean get() = cookies.isEmpty()

    fun cookie(named: String): StoredCookie? = cookies.firstOrNull { it.name == named }

    val hasAuthCookie: Boolean
        get() {
            val infrastructure = setOf(
                "ASP.NET_SessionId",
                "__AntiXsrfToken",
                "__RequestVerificationToken",
                ".AspNetCore.Antiforgery",
                ".AspNetCore.Session",
            )
            return cookies.any { it.name !in infrastructure && !it.isExpired() }
        }

    fun cookieHeader(url: okhttp3.HttpUrl, now: Long = System.currentTimeMillis()): String? {
        val matching = cookies
            .filter { it.matches(url, now) }
            .sortedWith(compareByDescending<StoredCookie> { it.path.length }.thenBy { it.createdAt })
        if (matching.isEmpty()) return null
        return matching.joinToString("; ") { "${it.name}=${it.value}" }
    }

    fun merge(setCookieHeaders: List<String>, forUrl: okhttp3.HttpUrl, now: Long = System.currentTimeMillis()) {
        for (header in setCookieHeaders) {
            val cookie = parseSetCookie(header, forUrl, now, syntheticLifetimeSeconds) ?: continue
            cookies.removeAll { it.identity == cookie.identity }
            if (!cookie.isExpired(now)) cookies.add(cookie)
        }
    }

    fun importCookies(incoming: List<StoredCookie>, now: Long = System.currentTimeMillis()) {
        for (cookie in incoming) {
            if (cookie.isExpired(now)) continue
            cookies.removeAll { it.identity == cookie.identity }
            cookies.add(cookie)
        }
    }

    fun removeExpired(now: Long = System.currentTimeMillis()) {
        cookies.removeAll { it.isExpired(now) }
    }

    fun allCookies(): List<StoredCookie> = cookies.toList()

    companion object {
        fun parseSetCookie(
            header: String,
            requestUrl: okhttp3.HttpUrl,
            now: Long = System.currentTimeMillis(),
            syntheticLifetimeSeconds: Long = 30 * 60,
        ): StoredCookie? {
            val parts = header.split(";").map { it.trim() }
            val first = parts.firstOrNull() ?: return null
            val equals = first.indexOf('=')
            if (equals <= 0) return null
            val name = first.substring(0, equals).trim()
            val value = first.substring(equals + 1).trim()
            if (name.isEmpty()) return null

            var domain = requestUrl.host
            var path = "/"
            var expires: Long? = null
            var maxAge: Long? = null
            var secure = false
            var httpOnly = false
            var sameSite: String? = null

            for (attribute in parts.drop(1)) {
                val pair = attribute.split("=", limit = 2)
                val key = pair.firstOrNull()?.trim()?.lowercase(Locale.ROOT).orEmpty()
                val raw = pair.getOrNull(1)?.trim().orEmpty()
                when (key) {
                    "domain" -> if (raw.isNotEmpty()) domain = if (raw.startsWith(".")) raw else ".$raw"
                    "path" -> if (raw.startsWith("/")) path = raw
                    "expires" -> expires = parseCookieDate(raw)
                    "max-age" -> raw.toLongOrNull()?.let { maxAge = it }
                    "secure" -> secure = true
                    "httponly" -> httpOnly = true
                    "samesite" -> sameSite = raw
                }
            }

            if (maxAge != null) expires = now + maxAge!! * 1000
            val isSession = expires == null
            if (isSession) expires = now + syntheticLifetimeSeconds * 1000

            return StoredCookie(
                name = name,
                value = value,
                domain = domain,
                path = path,
                expiresAt = expires,
                isSecure = secure || requestUrl.isHttps,
                isHTTPOnly = httpOnly,
                sameSite = sameSite,
                createdAt = now,
                isSessionCookie = isSession,
            )
        }

        fun parseCookieDate(value: String): Long? {
            val patterns = listOf(
                "EEE, dd MMM yyyy HH:mm:ss zzz",
                "EEEE, dd-MMM-yy HH:mm:ss zzz",
                "EEE MMM d HH:mm:ss yyyy",
            )
            for (pattern in patterns) {
                try {
                    val formatter = SimpleDateFormat(pattern, Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("GMT")
                        isLenient = false
                    }
                    val parsed = formatter.parse(value) ?: continue
                    return parsed.time
                } catch (_: Exception) {
                    // Try the next RFC-compatible form.
                }
            }
            return null
        }
    }
}

data class StoredCredentials(
    val registrationNumber: String,
    val password: String,
)

fun Long.formatTimestamp(): String {
    val formatter = SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault())
    return formatter.format(java.util.Date(this))
}

fun Double.formatOneDecimal(): String = String.format(Locale.US, "%.1f", this)

fun Double.formatCurrency(): String = String.format(Locale.US, "%,.2f", this)
fun Double.formatWhole(): String = String.format(Locale.US, "%.0f", this)
fun Double.formatTwoDecimals(): String = String.format(Locale.US, "%.2f", this)
fun Int.roundToIntSafe(): Int = this
