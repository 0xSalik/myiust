package com.salikkhan.portico.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for the portal pages, built from sanitized copies of real
 * responses. The same cases are covered in the iOS app's PortalKit tests.
 */
class ServicePageParserTests {
    private fun fixture(name: String): String =
        checkNotNull(javaClass.classLoader?.getResourceAsStream("fixtures/$name")) {
            "Missing fixture $name"
        }.bufferedReader().use { it.readText() }

    private val pageURL = "https://studentservice.iust.ac.in/Services/X"

    private fun page(name: String) = PortalPageParser.parse(fixture(name), "/Services/$name", pageURL)

    @Test
    fun hiddenWebFormsStateIsNeverShownAsAField() {
        for (name in listOf(
            "service-transport-apply.html", "service-grievance-compose.html",
            "service-account-details.html", "service-change-password.html",
            "service-particular-correction.html", "attendance-monthly.html",
        )) {
            val parsed = page(name)
            val names = parsed.controls.map { it.name }
            for (state in listOf(
                "__VIEWSTATE", "__EVENTVALIDATION", "__EVENTTARGET", "__EVENTARGUMENT",
                "__LASTFOCUS", "__VIEWSTATEGENERATOR", "__RequestVerificationToken",
            )) {
                assertFalse("$name shows $state", names.contains(state))
            }
            assertFalse("$name shows a hidden field", names.any { it.contains("\$hf") })
            assertFalse("$name labelled a control with the page title",
                parsed.controls.any { it.label.contains("StudentService") })
            assertTrue("$name lost its hidden state", parsed.hiddenFields.isNotEmpty())
        }
    }

    @Test
    fun validatorsPayloadAndCaptionsAreNotValues() {
        for (name in listOf("attendance-monthly.html", "service-transport-apply.html")) {
            val parsed = page(name)
            for (field in parsed.fields) {
                assertNotEquals("*", field.value)
                assertFalse(field.id.lowercase().contains("payload"))
                assertFalse(field.id.lowercase().contains("validator"))
                assertFalse(field.label.lowercase().startsWith("cph main"))
            }
        }
        val password = page("service-change-password.html")
        assertTrue("captions became fields: ${password.fields.map { it.label }}", password.fields.isEmpty())
        assertEquals(
            listOf(PortalControlKind.Password, PortalControlKind.Password, PortalControlKind.Password),
            password.controls.map { it.kind },
        )
        assertEquals(
            listOf("Current password", "New password", "Confirm new password"),
            password.controls.map { it.label },
        )
    }

    @Test
    fun monthFilterTableIsNotADataGrid() {
        val parsed = page("attendance-monthly.html")
        assertTrue(parsed.tables.isEmpty())
        assertEquals(6, parsed.controls.count { it.kind == PortalControlKind.Checkbox })
        assertEquals("Get Details", parsed.actions.firstOrNull()?.label)
    }

    @Test
    fun formKeepsItsRealControls() {
        val parsed = page("service-transport-apply.html")
        assertEquals("Transport Application Form ( New )", parsed.heading)
        val labels = parsed.controls.map { it.label }
        for (expected in listOf("Name", "Registration Number", "Gender", "Category", "Address")) {
            assertTrue("missing $expected in $labels", labels.contains(expected))
        }
        val route = parsed.controls.first { it.kind == PortalControlKind.Select }
        assertTrue(route.options.size > 10)
        assertEquals(listOf("Apply", "Close"), parsed.actions.map { it.label })
    }

    @Test
    fun instructionsAndDocumentsAreShown() {
        val parsed = page("service-student-aid-fund.html")
        assertTrue(parsed.content.size >= 5)
        assertTrue(parsed.content.any { it.contains("Student Aid Fund") })
        assertTrue(parsed.links.any { it.title.contains("Guidlines") && it.isDocument })
        assertEquals(1, parsed.actions.size)
    }

    @Test
    fun linkOnlyPageIsUsable() {
        val parsed = page("service-examination.html")
        assertTrue(parsed.isLinkMenu)
        assertEquals(
            listOf("Awards", "Courses for Exam", "Re-Evaluation Form", "Results"),
            parsed.links.map { it.title },
        )
        assertTrue(parsed.links.all { it.url.startsWith("https://studentservice.iust.ac.in/") })
    }

    @Test
    fun grievanceFormUsesTheHumanCaptchaFlow() {
        val parsed = page("service-grievance-compose.html")
        assertTrue(parsed.hasCaptcha)
        val captcha = parsed.controls.first { it.kind == PortalControlKind.Captcha }
        assertEquals("ctl00\$cphMain\$txtcaptcha", captcha.name)
        assertEquals("Enter the code shown in the image", captcha.label)
        assertEquals("https://studentservice.iust.ac.in/Services/capcha.aspx", parsed.captchaImageURL)
        assertNotNull(parsed.controls.firstOrNull { it.kind == PortalControlKind.Textarea })
    }

    @Test
    fun gridControlsAreLabelledByColumnAndRow() {
        val parsed = page("service-particular-correction.html")
        val labels = parsed.controls.map { it.label }
        assertTrue("New Particular · Name missing in $labels", labels.contains("New Particular · Name"))
        assertTrue("Change Attribute · Name missing in $labels", labels.contains("Change Attribute · Name"))
        assertTrue(labels.contains("New Particular · Date of Birth"))
        assertFalse(labels.any { it.contains("SAMPLE STUDENT") })
    }

    @Test
    fun checkboxUnlocksItsRowField() {
        val parsed = page("service-particular-correction.html")
        val field = parsed.controls.first { it.label == "New Particular · Name" }
        assertTrue(field.isDisabled)
        val checkbox = parsed.controls.first { it.label == "Change Attribute · Name" }
        assertEquals(checkbox.name, field.enabledByCheckbox)

        assertNull(parsed.submissionValues()[field.name])

        val ticked = parsed.copy(
            controls = parsed.controls.map {
                if (it.name == checkbox.name) it.copy(value = "on") else it
            },
        )
        assertNotNull(ticked.submissionValues()[field.name])
    }

    @Test
    fun portalBlockIsRecognised() {
        val until = ResponseClassifier.blockedUntil(
            "/Blocked.aspx?until=2026-11-23T14:36:37.3105124Z"
        )
        assertNotNull(until)
    }

    @Test
    fun rateLimitMessageIsCalmAndSaysNothingWasSent() {
        val error = PortalError.RateLimited(System.currentTimeMillis() + 180_000L)
        assertTrue(error.message!!.contains("limiting requests"))
        assertTrue(error.message!!.contains("Nothing was submitted"))
        assertEquals("rate-limited", error.diagnosticCode)
    }

    @Test
    fun sameServiceAcceptsTheAspxVariant() {
        val plain = "https://studentservice.iust.ac.in/Services/Awards"
        val aspx = "https://studentservice.iust.ac.in/Services/Awards.aspx"
        val home = "https://studentservice.iust.ac.in/Services/Dashboard"
        assertTrue(LivePortalClient.sameService(plain, aspx))
        assertFalse(LivePortalClient.sameService(plain, home))
    }

    @Test
    fun destructiveServicesStayOnTheOfficialPage() {
        for (route in listOf("/Services/TransportCancelForm", "/Services/HostelCancelForm")) {
            val item = ServiceCatalog.itemFor(route)
            assertNotNull(item)
            assertEquals(ServiceBehavior.WebPage, item!!.behavior)
            assertTrue(item.isDestructive)
        }
    }

    @Test
    fun feedbackQuestionnaireIsAnAbsolutePortalDocument() {
        val item = ServiceCatalog.itemFor("https://studentservice.iust.ac.in/Services/Downloads/FeedbackStudent_2025.pdf")
        assertNotNull(item)
        assertEquals(ServiceBehavior.External, item!!.behavior)
        assertTrue(item.resolvedRoute.startsWith("https://"))
    }

    private fun assertNotEquals(expected: Any?, actual: Any?) {
        if (expected == actual) throw AssertionError("Expected different values: $expected")
    }
}
