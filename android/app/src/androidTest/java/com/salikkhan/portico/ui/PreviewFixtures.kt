package com.salikkhan.portico.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.salikkhan.portico.AppModel
import com.salikkhan.portico.AppPhase
import com.salikkhan.portico.CaptchaModule
import com.salikkhan.portico.dailyKey
import com.salikkhan.portico.data.AttendanceDay
import com.salikkhan.portico.data.AttendanceDaily
import com.salikkhan.portico.data.AttendanceMonth
import com.salikkhan.portico.data.AttendanceMonthOption
import com.salikkhan.portico.data.AttendanceOverview
import com.salikkhan.portico.data.AttendanceSnapshot
import com.salikkhan.portico.data.CaptchaSubmission
import com.salikkhan.portico.data.CourseResult
import com.salikkhan.portico.data.DashboardSnapshot
import com.salikkhan.portico.data.FeeReceipt
import com.salikkhan.portico.data.FeeStatement
import com.salikkhan.portico.data.GradeComponent
import com.salikkhan.portico.data.PortalAction
import com.salikkhan.portico.data.PortalControl
import com.salikkhan.portico.data.PortalControlKind
import com.salikkhan.portico.data.PortalField
import com.salikkhan.portico.data.PortalLink
import com.salikkhan.portico.data.PortalPage
import com.salikkhan.portico.data.PortalTable
import com.salikkhan.portico.data.RegisteredCourse
import com.salikkhan.portico.data.RegistrationSnapshot
import com.salikkhan.portico.data.ResultsSnapshot
import com.salikkhan.portico.data.SemesterResult
import com.salikkhan.portico.data.StudentProfile

/**
 * Fictional, sanitized state for Compose UI tests and preview screenshots.
 * This source set is never packaged into the application APK.
 */
internal fun previewModel(): AppModel {
    val application = ApplicationProvider.getApplicationContext<Application>()
    val now = System.currentTimeMillis()
    val profile = StudentProfile(
        name = "Preview Student",
        parentage = "Preview Parent",
        registrationNumber = "PREVIEW-0001",
        rollNumber = "PREVIEW-ROLL-01",
        programme = "B.Tech Computer Science",
        batch = "2023",
        semester = "5",
        email = "preview@example.invalid",
        lastUpdated = now,
    )
    val attendance = AttendanceOverview(
        courses = listOf(
            AttendanceSnapshot(
                courseId = "PREVIEW-CSE-301",
                courseName = "Data Structures",
                session = "2026-27",
                months = listOf(
                    AttendanceMonth("AUG", 10),
                    AttendanceMonth("SEP", 12),
                    AttendanceMonth("OCT", 9),
                    AttendanceMonth("NOV", 10),
                ),
                attended = 41,
                held = 50,
                percentage = 82.0,
                status = "Eligible",
                requiredPercentage = 75.0,
                lastUpdated = now,
            ),
            AttendanceSnapshot(
                courseId = "PREVIEW-CSE-305",
                courseName = "Operating Systems",
                session = "2026-27",
                months = listOf(
                    AttendanceMonth("AUG", 7),
                    AttendanceMonth("SEP", 8),
                    AttendanceMonth("OCT", 7),
                    AttendanceMonth("NOV", 9),
                ),
                attended = 31,
                held = 50,
                percentage = 62.0,
                status = "Not eligible",
                requiredPercentage = 75.0,
                lastUpdated = now,
            ),
        ),
        requiredPercentage = 75.0,
        lastUpdated = now,
    )
    val results = ResultsSnapshot(
        semesters = listOf(
            SemesterResult(
                number = 4,
                programme = "B.Tech Computer Science",
                batch = "2023",
                session = "2025-26",
                notification = "Preview notification",
                declarationDate = "01 Jun 2026",
                sgpa = 8.40,
                percentageText = "84.0%",
                courses = listOf(
                    CourseResult("PREVIEW-401", "CSE-401", "Theory of Computation", 4.0, "A", 88.0, listOf(GradeComponent("Midterm", 42.0), GradeComponent("Endterm", 46.0))),
                    CourseResult("PREVIEW-402", "CSE-402", "Software Engineering", 4.0, "A+", 92.0, listOf(GradeComponent("Project", 47.0), GradeComponent("Endterm", 45.0))),
                ),
            ),
            SemesterResult(
                number = 5,
                programme = "B.Tech Computer Science",
                batch = "2023",
                session = "2026-27",
                notification = "Preview notification",
                declarationDate = "01 Jun 2027",
                sgpa = 8.80,
                percentageText = "88.0%",
                courses = listOf(
                    CourseResult("PREVIEW-501", "CSE-501", "Design and Analysis of Algorithms", 4.0, "A+", 93.0, listOf(GradeComponent("Midterm", 45.0), GradeComponent("Endterm", 48.0))),
                    CourseResult("PREVIEW-502", "CSE-502", "Database Systems", 4.0, "A", 87.0, listOf(GradeComponent("Lab", 43.0), GradeComponent("Endterm", 44.0))),
                    CourseResult("PREVIEW-503", "CSE-503", "Computer Networks", 3.0, "B+", 81.0, listOf(GradeComponent("Midterm", 40.0), GradeComponent("Endterm", 41.0))),
                ),
            ),
        ),
        lastUpdated = now,
    )
    val fees = FeeStatement(
        balanceText = "₹12,500.00",
        isClear = false,
        receipts = listOf(
            FeeReceipt(
                receiptNumber = "PREVIEW-RCPT-001",
                type = "Semester Fee",
                amount = 45_000.0,
                amountText = "₹45,000.00",
                date = "01 Aug 2026",
                status = "Paid",
            ),
            FeeReceipt(
                receiptNumber = "PREVIEW-RCPT-002",
                type = "Examination Fee",
                amount = 2_500.0,
                amountText = "₹2,500.00",
                date = "15 Sep 2026",
                status = "Paid",
            ),
        ),
        lastUpdated = now,
    )
    val registration = RegistrationSnapshot(
        session = "2026-27",
        registrationNumber = profile.registrationNumber,
        name = profile.name,
        parentage = profile.parentage,
        programme = profile.programme,
        batch = profile.batch,
        rollNumber = profile.rollNumber,
        courses = listOf(
            RegisteredCourse("CSE-501", "Design and Analysis of Algorithms", "5", 4.0, "Core"),
            RegisteredCourse("CSE-502", "Database Systems", "5", 4.0, "Core"),
            RegisteredCourse("CSE-503", "Computer Networks", "5", 3.0, "Core"),
        ),
        lastUpdated = now,
    )
    val awards = CaptchaSubmission(
        tables = listOf(
            PortalTable(
                id = "preview-awards",
                caption = "Awards",
                headers = listOf("Award", "Year", "Status"),
                rows = listOf(listOf("Merit Scholarship", "2026", "Approved")),
            ),
        ),
    )

    val daily = AttendanceDaily(
        courseId = "PREVIEW-CSE-301",
        courseName = "Data Structures",
        session = "2026-27",
        month = "November",
        monthNumber = 11,
        days = listOf(
            AttendanceDay(9, "2", "Monday", "9 Nov 2026"),
            AttendanceDay(10, "1", "Tuesday", "10 Nov 2026"),
        ),
        total = 3,
        rollNumber = "PREVIEW-ROLL-01",
    )
    val transportPage = PortalPage(
        route = "/Services/TransportApplication",
        heading = "Transport Application Form",
        notices = listOf("Choose the route you want."),
        content = listOf("The portal confirms the allotment separately."),
        fields = listOf(PortalField("preview-id", "Registration No", "PREVIEW-0001")),
        controls = listOf(
            PortalControl("preview-name", "ctl00\$cphMain\$txtName", "Name", PortalControlKind.Text, "Preview Student"),
            PortalControl("preview-route", "ctl00\$cphMain\$ddlRoute", "Route", PortalControlKind.Select, "R1", listOf(
                com.salikkhan.portico.data.PortalOption("R1", "Route 1", true),
                com.salikkhan.portico.data.PortalOption("R2", "Route 2"),
            )),
        ),
        actions = listOf(PortalAction("preview-apply", "ctl00\$cphMain\$btnApply", "Apply", "Apply", true)),
        links = listOf(PortalLink("Transport rules", "https://studentservice.iust.ac.in/Services/Downloads/Rules.pdf", true)),
    )

    return AppModel(application).apply {
        phase = AppPhase.SignedIn
        this.profile = profile
        dashboard = DashboardSnapshot(
            profile = profile,
            balanceText = fees.balanceText,
            lastUpdated = now,
        )
        this.attendance = attendance
        this.results = results
        this.fees = fees
        this.registration = registration
        sessionName = "2026-27"
        availableSessions = listOf("2026-27", "2025-26")
        attendanceMonths = listOf(
            AttendanceMonthOption("August", "month-0", 8),
            AttendanceMonthOption("September", "month-1", 9),
            AttendanceMonthOption("October", "month-2", 10),
            AttendanceMonthOption("November", "month-3", 11),
        )
        dailyAttendance = mapOf(dailyKey("PREVIEW-CSE-301", "November") to daily)
        servicePages = mapOf("/Services/TransportApplication" to com.salikkhan.portico.ServicePageState(
            page = transportPage,
            values = mapOf(
                "ctl00\$cphMain\$txtName" to "Preview Student",
                "ctl00\$cphMain\$ddlRoute" to "R1",
            ),
        ))
        captchaTables = awards
        captchaTablesModule = CaptchaModule.Awards("5")
    }
}
