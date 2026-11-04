package com.salikkhan.portico.ui

import android.graphics.Bitmap
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.salikkhan.portico.AppModel
import com.salikkhan.portico.data.CaptchaSubmission
import com.salikkhan.portico.data.PortalTable
import com.salikkhan.portico.ui.components.CaptchaCodeField
import com.salikkhan.portico.ui.components.PortalWebScreen
import com.salikkhan.portico.ui.theme.PorticoTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PorticoUiTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var model: AppModel
    private lateinit var screenshotDirectory: File

    @Before
    fun setUp() {
        model = previewModel()
        screenshotDirectory = File(
            InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),
            "preview-screens",
        )
    }

    @Test
    fun signedInScreensRenderAndNavigate() {
        compose.setContent {
            PorticoTheme {
                PorticoApp(model, autoStart = false)
            }
        }

        compose.onNodeWithText("Preview Student").assertExists()
        capture("01-home")

        navigateTo("Attendance")
        compose.onNodeWithText("Data Structures").assertExists()
        capture("02-attendance")

        compose.onNodeWithText("Data Structures").performClick()
        compose.onNodeWithText("ELIGIBILITY CALCULATOR").assertExists()
        capture("03-attendance-detail")
        compose.onNodeWithContentDescription("Back").performClick()

        navigateTo("Results")
        compose.onAllNodesWithText("Calculated CGPA").onFirst().assertExists()
        compose.onNodeWithText("Semester 5").assertExists()
        capture("04-results")

        navigateTo("Services")
        compose.onNodeWithText("Search portal services").assertExists()
        capture("05-services")

        search("Awards")
        clickSearchResult("Awards")
        compose.onNodeWithText("Merit Scholarship").assertExists()
        capture("06-awards")
        compose.onNodeWithContentDescription("Back").performClick()

        search("Courses for Exam")
        model.captchaTables = CaptchaSubmission(
            tables = listOf(
                PortalTable(
                    id = "preview-courses",
                    caption = "Courses for Exam",
                    headers = listOf("Course", "Code", "Credits"),
                    rows = listOf(listOf("Database Systems", "CSE-502", "4.0")),
                ),
            ),
        )
        model.captchaTablesModule = com.salikkhan.portico.CaptchaModule.CoursesForExam("2026-27")
        clickSearchResult("Courses for Exam")
        compose.onNodeWithText("Read-only table from the portal").assertExists()
        capture("07-courses-for-exam")
        compose.onNodeWithContentDescription("Back").performClick()

        navigateTo("Profile")
        compose.onNodeWithText("Preview Student").assertExists()
        capture("08-profile")

        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Registered courses"))
        compose.onNodeWithText("Registered courses").performClick()
        compose.onNodeWithText("Database Systems").assertExists()
        capture("09-registration")
        compose.onNodeWithContentDescription("Back").performClick()

        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Settings & privacy"))
        compose.onNodeWithText("Settings & privacy").performClick()
        compose.onNodeWithText("What Portico keeps").assertExists()
        capture("10-settings")
        compose.onNodeWithContentDescription("Back").performClick()

        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Fees & receipts"))
        compose.onNodeWithText("Fees & receipts").performClick()
        compose.onNodeWithText("Portal balance").assertExists()
        compose.onNodeWithText("Receipt PREVIEW-RCPT-001").assertExists()
        capture("11-fees")
    }

    @Test
    fun serviceConfirmationsRequireExplicitConfirmation() {
        compose.setContent {
            PorticoTheme {
                PorticoApp(model, autoStart = false)
            }
        }
        navigateTo("Services")

        search("Cancel Bus")
        clickSearchResult("Cancel Bus")
        compose.onNodeWithText("Open a destructive form?").assertExists()
        compose.onNodeWithText("Portico will never click or submit it", substring = true).assertExists()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Open a destructive form?").assertDoesNotExist()

        search("Re-Registration")
        clickSearchResult("Re-Registration")
        compose.onNodeWithText("Open a destructive form?").assertExists()
        compose.onNodeWithText("Open anyway").assertExists()
        compose.onNodeWithText("Cancel").performClick()

        search("Transport Apply")
        clickSearchResult("Transport Apply")
        compose.onNodeWithText("Open the official portal page?").assertExists()
        compose.onNodeWithText("It will not fill in, click, or submit the form.", substring = true).assertExists()
        compose.onNodeWithText("Cancel").performClick()
    }

    @Test
    fun destructivePortalPageShowsReadOnlyWarning() {
        compose.setContent {
            PorticoTheme {
                PortalWebScreen(
                    title = "Cancel Bus",
                    initialUrl = "about:blank",
                    model = model,
                    cookies = emptyList(),
                    freshSession = false,
                    destructive = true,
                    onClose = {},
                )
            }
        }

        compose.onNodeWithText("Official page · read-only").assertExists()
        compose.onNodeWithText(
            "Portico will not click, submit, or confirm anything on this page.",
            substring = true,
        ).assertExists()
        compose.onNodeWithText("Done").assertExists()
    }

    @Test
    fun captchaKeypadAcceptsAsciiCharactersAndBackspace() {
        val code = mutableStateOf("")
        compose.setContent {
            PorticoTheme {
                CaptchaCodeField(
                    value = code.value,
                    onValueChange = { code.value = it },
                    onDone = {},
                )
            }
        }

        compose.onNodeWithText("A").performClick()
        compose.onNodeWithText("7").performClick()
        compose.runOnIdle { assertEquals("A7", code.value) }

        compose.onNodeWithContentDescription("Backspace").performClick()
        compose.runOnIdle { assertEquals("A", code.value) }

        compose.onNodeWithText("Clear").performClick()
        compose.runOnIdle { assertEquals("", code.value) }
    }

    private fun navigateTo(tab: String) {
        compose.onNodeWithContentDescription(tab, useUnmergedTree = true).performClick()
        compose.waitForIdle()
    }

    private fun search(query: String) {
        val field = compose.onNode(hasSetTextAction())
        field.performTextClearance()
        if (query.isNotEmpty()) field.performTextInput(query)
        compose.waitForIdle()
    }

    private fun clickSearchResult(result: String) {
        compose.onAllNodesWithText(result).onLast().performClick()
        compose.waitForIdle()
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        screenshotDirectory.mkdirs()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(screenshotDirectory, "$name.png").outputStream().use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        }
    }
}
