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
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.salikkhan.portico.AppModel
import com.salikkhan.portico.AppPhase
import com.salikkhan.portico.data.CaptchaSubmission
import com.salikkhan.portico.data.GitHubReleaseInfo
import com.salikkhan.portico.data.UpdateAsset
import com.salikkhan.portico.data.UpdateUiState
import com.salikkhan.portico.data.PortalTable
import com.salikkhan.portico.ui.components.CaptchaCodeField
import com.salikkhan.portico.ui.components.PortalWebScreen
import com.salikkhan.portico.ui.screens.UpdatesScreen
import com.salikkhan.portico.ui.theme.MyIUSTTheme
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
            InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
                ?: InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null)!!.absolutePath,
            "preview-screens",
        )
    }

    @Test
    fun loginScreenRendersInTheNewDesign() {
        model.phase = AppPhase.SignedOut
        compose.setContent {
            MyIUSTTheme { MyIUSTApp(model, autoStart = false) }
        }
        compose.onNodeWithText("MyIUST").assertExists()
        compose.onAllNodesWithText("Sign in").onFirst().assertExists()
        compose.onNodeWithText("Use the official portal sign-in page").assertExists()
        capture("00-login")
    }

    @Test
    fun signedInScreensRenderInTheNewDesign() {
        compose.setContent {
            MyIUSTTheme { MyIUSTApp(model, autoStart = false) }
        }

        compose.onNodeWithText("Preview Student").assertExists()
        capture("01-home")

        navigateTo("Attendance")
        compose.onNodeWithText("Data Structures").assertExists()
        capture("02-attendance")

        compose.onNodeWithText("Data Structures").performClick()
        compose.onNodeWithText("By month").assertExists()
        compose.onNodeWithText("Projection").assertExists()
        capture("03-attendance-detail")
        compose.onNodeWithContentDescription("Back").performClick()

        navigateTo("Results")
        compose.onNodeWithText("Standing").assertExists()
        compose.onNodeWithText("Semester 5").assertExists()
        capture("04-results")

        navigateTo("Services")
        compose.onNodeWithText("Search services").assertExists()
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
        compose.onNodeWithText("Database Systems").assertExists()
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

        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Clear cached snapshots").assertExists()
        capture("10-settings")
        compose.onNodeWithContentDescription("Back").performClick()

        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Fees and receipts"))
        compose.onNodeWithText("Fees and receipts").performClick()
        compose.onNodeWithText("Balance").assertExists()
        compose.onNodeWithText("PREVIEW-RCPT-001").assertExists()
        capture("11-fees")
    }

    @Test
    fun tappingAMonthOpensItsDailyAttendance() {
        compose.setContent {
            MyIUSTTheme { MyIUSTApp(model, autoStart = false) }
        }
        navigateTo("Attendance")
        compose.onNodeWithText("Data Structures").performClick()
        compose.onNodeWithText("NOV").performClick()

        compose.onNodeWithText("Class dates").assertExists()
        compose.onNodeWithText("Monday, 9 November", substring = true).assertExists()
        compose.onNodeWithText("9 Nov 2026").assertExists()
        compose.onNodeWithText("Month total").assertExists()
        capture("12-attendance-daily")
    }

    @Test
    fun nativeServicePageRendersAndConfirms() {
        compose.setContent {
            MyIUSTTheme { MyIUSTApp(model, autoStart = false) }
        }
        navigateTo("Services")
        search("Transport Apply")
        clickSearchResult("Transport Apply")

        compose.onNodeWithText("Transport Application Form").assertExists()
        compose.onNodeWithText("Choose the route you want.").assertExists()
        compose.onNodeWithText("Transport rules").assertExists()
        capture("13-native-service")

        compose.onNodeWithText("Apply").performClick()
        compose.onNodeWithText("Send this to the portal?").assertExists()
        compose.onNodeWithText("Send to portal").assertExists()
        capture("14-native-confirm")
    }

    @Test
    fun updateDialogOffersNowLaterChoicesAndSuppresses() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.getSharedPreferences("portico.updates", android.content.Context.MODE_PRIVATE)
            .edit().clear().commit()
        model.updateState = UpdateUiState.Available(fakeUpdate())
        model.updateDialogVisible = true
        compose.setContent {
            MyIUSTTheme { MyIUSTApp(model, autoStart = false) }
        }
        compose.onNodeWithText("Update available").assertExists()
        compose.onNodeWithText("Update now").assertExists()
        compose.onNodeWithText("Never show").assertExists()
        capture("15-update-dialog")

        compose.onNodeWithText("Don't show for this version again").performClick()
        compose.onNodeWithText("Update available").assertDoesNotExist()
    }

    @Test
    fun updatesPageShowsChangelogAndDownload() {
        model.updateState = UpdateUiState.Available(fakeUpdate())
        compose.setContent {
            MyIUSTTheme { UpdatesScreen(model = model, onBack = {}) }
        }
        compose.onNodeWithText("What's new").assertExists()
        compose.onNodeWithText("Faster startup", substring = true).assertExists()
        compose.onNodeWithText("Download update").assertExists()
        capture("16-updates")
    }

    private fun fakeUpdate(): GitHubReleaseInfo = GitHubReleaseInfo(
        tagName = "v99.0.0",
        name = "MyIUST 99.0.0",
        body = "# Highlights\n\n- Faster startup\n- Clearer attendance",
        publishedAt = "2026-12-01T00:00:00Z",
        htmlUrl = "https://github.com/0xSalik/myiust/releases/tag/v99.0.0",
        apkAsset = UpdateAsset("MyIUST-99.0.0-android.apk", "https://example.com/app.apk", 12345),
    )

    @Test
    fun destructiveServicesAlwaysOpenTheOfficialPage() {
        compose.setContent {
            MyIUSTTheme { MyIUSTApp(model, autoStart = false) }
        }
        navigateTo("Services")

        search("Cancel Bus")
        clickSearchResult("Cancel Bus")
        compose.onNodeWithText("Open Cancel Bus?", substring = true).assertExists()
        compose.onNodeWithText("no portal-side confirmation dialog", substring = true).assertExists()
        compose.onNodeWithText("Cancel").performClick()

        search("Cancel Hostel")
        clickSearchResult("Cancel Hostel")
        compose.onNodeWithText("Open Cancel Hostel?", substring = true).assertExists()
        compose.onNodeWithText("Open official page").assertExists()
        compose.onNodeWithText("Cancel").performClick()
    }

    @Test
    fun destructivePortalPageShowsReadOnlyWarning() {
        compose.setContent {
            MyIUSTTheme {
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
            "MyIUST will not click, submit, or confirm anything on this page.",
            substring = true,
        ).assertExists()
        compose.onNodeWithText("Done").assertExists()
    }

    @Test
    fun captchaFieldAcceptsAsciiCharactersAndClear() {
        val code = mutableStateOf("")
        compose.setContent {
            MyIUSTTheme {
                CaptchaCodeField(
                    value = code.value,
                    onValueChange = { code.value = it },
                    onDone = {},
                )
            }
        }

        val field = compose.onNodeWithContentDescription("Captcha code")
        // The system keyboard field drops anything that is not printable
        // ASCII, so a non-English IME character or a space cannot enter
        // the code the portal expects.
        field.performTextInput("Aé 7")
        compose.runOnIdle { assertEquals("A7", code.value) }

        field.performTextClearance()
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
        // The search field itself contains the query, so click the last match.
        val matches = compose.onAllNodesWithText(result)
        matches[matches.fetchSemanticsNodes().size - 1].performClick()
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
