package com.salikkhan.portico.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

class ParserTests {
    private fun fixture(name: String): String =
        checkNotNull(javaClass.classLoader?.getResourceAsStream("fixtures/$name")) {
            "Missing fixture $name"
        }.bufferedReader().use { it.readText() }

    private val portal = "https://studentservice.iust.ac.in"

    @Test
    fun loginParserReadsFieldsCaptchaAndBrowserVerification() {
        val page = LoginParser.parse(fixture("login.html"), "$portal/Account/Login")

        assertEquals("ctl00\$MainContent\$RegistrationNumber", page.registrationFieldName)
        assertEquals("ctl00\$MainContent\$Password", page.passwordFieldName)
        assertEquals("ctl00\$MainContent\$Capcha", page.captchaFieldName)
        assertEquals("ctl00\$MainContent\$RememberMe", page.rememberFieldName)
        assertEquals("g-recaptcha-response", page.recaptchaFieldName)
        assertEquals("ctl00\$MainContent\$ctl07", page.submitName)
        assertEquals("$portal/capcha.aspx", page.captchaURL)
        assertEquals("$portal/Account/login", page.formActionURL)
        assertTrue(page.pageState.hiddenFields.containsKey("__VIEWSTATE"))
    }

    @Test
    fun loginFailureDistinguishesCaptchaBrowserVerificationAndCredentials() {
        assertTrue(
            LoginFailure.classify(listOf("Enter the verification code"), false, 200) is PortalError.CaptchaIncorrect,
        )
        assertTrue(
            LoginFailure.classify(listOf("recaptcha failed"), true, 200) is PortalError.BrowserVerificationRequired,
        )
        assertTrue(
            LoginFailure.classify(listOf("Incorrect password"), false, 200) is PortalError.InvalidCredentials,
        )
        assertTrue(
            LoginFailure.classify(emptyList(), true, 200) is PortalError.BrowserVerificationRequired,
        )
    }

    @Test
    fun profileAndBalanceParse() {
        val html = fixture("account-details.html")
        val profile = ProfileParser.parse(html)
        assertEquals("Sample Student", profile.name)
        assertEquals("SAMPLE-REG-0002", profile.registrationNumber)
        assertEquals("SAMPLE PROGRAMME", profile.programme)
        assertEquals("5", profile.semester)
        assertEquals("No Dues Pending", ProfileParser.balance(html))
    }

    @Test
    fun registrationReadsSessionAndCourses() {
        val html = fixture("registration.html")
        assertEquals(listOf("AUTUMN-2026", "SPRING-2026"), RegistrationParser.sessions(html))
        assertEquals("AUTUMN-2026", RegistrationParser.selectedSession(html))

        val snapshot = RegistrationParser.parse(html)
        assertEquals("AUTUMN-2026", snapshot.session)
        assertEquals("SAMPLE-ROLL-02", snapshot.rollNumber)
        assertEquals(3, snapshot.courses.size)
        assertEquals(7.0, snapshot.courses.sumOf { it.credits }, 0.001)
        assertEquals("Operating System", snapshot.courses.first().title)
    }

    @Test
    fun attendanceSetupAndCoursePageParse() {
        val setup = fixture("attendance-setup.html")
        val descriptor = AttendanceParser.formDescriptor(setup)
        assertNotNull(descriptor)
        assertEquals("ctl00\$cphMain\$dlCourses", descriptor!!.courseField)
        assertEquals(6, descriptor.monthFields.size)
        assertEquals(listOf("Operating System", "Computer Networks", "Python Programming Lab"), AttendanceParser.courses(setup).map { it.name })
        assertEquals(75.0, AttendanceParser.requiredPercentage(setup), 0.001)

        val course = AttendanceParser.parseCoursePage(
            fixture("attendance-course.html"),
            Course("1001", "Operating System"),
            "AUTUMN-2026",
            75.0,
        )
        assertNotNull(course)
        assertEquals(18, course!!.attended)
        assertEquals(21, course.held)
        assertEquals(85.71, course.percentage, 0.001)
        assertEquals("AUG", course.months.first().month)
        assertEquals(3, course.months.first().attended)
    }

    @Test
    fun attendanceProjectionUsesRequiredPercentage() {
        val above = AttendanceCalculator.projection(18, 21, 75.0)
        assertTrue(above.canMiss >= 0)
        assertEquals(0, above.mustAttend)

        val below = AttendanceCalculator.projection(10, 20, 75.0)
        assertEquals(20, below.mustAttend)
        assertTrue(below.percentageAfterAttending >= 75.0)
    }

    @Test
    fun resultsParserKeepsCreditsMarksAndComponents() {
        val snapshot = ResultsParser.parse(fixture("results.html"))

        assertEquals(2, snapshot.semesters.size)
        assertEquals(4, snapshot.semesters.sumOf { it.courses.size })
        assertEquals(15.0, snapshot.totalCredits, 0.001)
        assertTrue(snapshot.calculatedCGPA!! in 8.8..8.95)

        val first = snapshot.semesters.first().courses.first()
        assertEquals("SAMPLE-MTH-101", first.courseCode)
        assertEquals("4250", first.courseId)
        assertEquals(4.0, first.credits, 0.001)
        assertEquals(98.0, first.marks, 0.001)
        assertEquals(3, first.components.size)
        assertTrue(snapshot.semesters.flatMap { it.courses }.all { it.credits > 0 && it.marks > 0 })
    }

    @Test
    fun feesAndReceiptParse() {
        val statement = FeesParser.parseStatement(fixture("payment-receipt.html"), "No Dues Pending")
        assertEquals(3, statement.receipts.size)
        assertEquals(42550.0, statement.receipts.sumOf { it.amount }, 0.001)
        assertTrue(statement.isClear)
        assertTrue(statement.receipts.all { it.printFieldName != null })

        val detail = FeesParser.parseReceiptDetail(fixture("receipt-print.html"))
        assertEquals("SAMPLE-RCPT-001", detail.receiptNumber)
        assertEquals("Sample Student", detail.name)
        assertEquals("100", detail.depositedAmount)
        assertEquals("SAMPLE-ACCOUNT-0001", detail.accountNumber)
    }

    @Test
    fun captchaFormKeepsPublicPrefilledValues() {
        val form = CaptchaFormParser.parse(
            fixture("captcha-form.html"),
            "$portal/Services/Awards",
            "Awards · Semester 5",
        )
        assertEquals("ctl00\$cphMain\$Capcha", form.fieldName)
        assertEquals("Sample Student", form.extraValues["ctl00\$cphMain\$txtName"])
        assertEquals("Awards · Semester 5", form.contextLabel)
        assertFalse(form.extraValues.keys.any { it.contains("capcha", ignoreCase = true) })
    }

    @Test
    fun cookieJarParsesAndMatchesPortalCookies() {
        val url = "$portal/Services/Results".toHttpUrlOrNull()!!
        val jar = CookieJar()
        jar.merge(
            listOf(
                "ASP.NET_SessionId=abc123; path=/; HttpOnly; Secure",
                "auth=xyz; path=/; Max-Age=3600; Secure; HttpOnly",
            ),
            url,
        )
        assertEquals(2, jar.cookies.size)
        assertTrue(jar.hasAuthCookie)
        assertEquals("ASP.NET_SessionId=abc123; auth=xyz", jar.cookieHeader(url))
        assertTrue(StoredCookie("auth", "x", ".iust.ac.in").matches(url))
    }

    @Test
    fun postBackEncodingMatchesWebFormsExpectations() {
        val state = PageState(
            hiddenFields = linkedMapOf("__VIEWSTATE" to "a b", "__EVENTVALIDATION" to "x+y"),
            pageURL = "$portal/Services/Results",
        )
        val fields = PostBack.body(state, mapOf("code" to "A B"), eventTarget = "target")
        val encoded = PostBack.encode(fields)
        assertTrue(encoded.contains("__VIEWSTATE=a+b"))
        assertTrue(encoded.contains("code=A+B"))
        assertTrue(encoded.contains("__EVENTTARGET=target"))
    }
}
