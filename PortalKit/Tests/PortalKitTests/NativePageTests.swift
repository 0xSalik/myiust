import XCTest
@testable import PortalKit

/// Tests for the generic native portal page and the daily attendance grid.
/// The fixtures are sanitized copies of real portal responses.
final class NativePageTests: XCTestCase {
    private let monthlyURL = URL(string: "https://studentservice.iust.ac.in/Services/Atnd_ViewMonthlyAttendance")!
    private let dailyURL = URL(string: "https://studentservice.iust.ac.in/Services/Atnd_ViewDailyAttendance")!

    // MARK: - Daily attendance

    func testMonthlyFormExposesMonthLabels() throws {
        let html = SyntheticHTML.text("attendance-monthly")
        let descriptor = try XCTUnwrap(AttendanceParser.formDescriptor(in: html))
        XCTAssertEqual(descriptor.sessionField, "ctl00$cphMain$dlSession")
        XCTAssertEqual(descriptor.courseField, "ctl00$cphMain$dlCourses")
        XCTAssertEqual(descriptor.submitField, "ctl00$cphMain$btnGetDetails")
        XCTAssertEqual(descriptor.submitValue, "Get Details")
        XCTAssertEqual(descriptor.monthOptions.count, 6)
        XCTAssertEqual(descriptor.monthOptions.map(\.label), ["August", "September", "October", "November", "December", "January"])
        XCTAssertEqual(descriptor.monthOptions[0].field, "ctl00$cphMain$dlMonth$ctl00$chkMonth")
        XCTAssertEqual(descriptor.monthOptions[3].monthNumber, 11)
        XCTAssertEqual(descriptor.monthOptions[3].shortLabel, "NOV")
        XCTAssertNotNil(descriptor.monthOption(matching: "November"))
        XCTAssertNil(descriptor.monthOption(matching: "March"))

        XCTAssertEqual(AttendanceParser.sessions(in: html).first, "AUTUMN-2026")
        XCTAssertEqual(AttendanceParser.selectedSession(in: html), "AUTUMN-2026")
        XCTAssertTrue(AttendanceParser.courses(in: html).contains { $0.name == "Operating System" })
    }

    func testDailyGridParsing() throws {
        let daily = try AttendanceParser.parseDailyPage(
            html: SyntheticHTML.text("attendance-daily"),
            course: Course(id: "5629", name: "Operating System"),
            session: "AUTUMN-2026",
            month: "November"
        )
        XCTAssertEqual(daily.courseName, "Operating System")
        XCTAssertEqual(daily.session, "AUTUMN-2026")
        XCTAssertEqual(daily.month, "November")
        XCTAssertEqual(daily.monthNumber, 11)
        XCTAssertEqual(daily.rollNumber, "SAMPLE-ROLL-02")
        XCTAssertEqual(daily.days.map(\.day), [9, 10])
        XCTAssertEqual(daily.days.map(\.value), ["2", "1"])
        XCTAssertEqual(daily.days.first?.count, 2)
        XCTAssertEqual(daily.total, 3)
        // The app works out the weekday from the session's year.
        XCTAssertEqual(daily.days.map(\.weekday), ["Monday", "Tuesday"])
        XCTAssertEqual(daily.days.first?.date.map { AttendanceCalendar.shortDate(for: $0) }, "9 Nov 2026")
    }

    func testDailyGridUsesHiddenFieldsWhenArgumentsAreMissing() throws {
        let daily = try AttendanceParser.parseDailyPage(html: SyntheticHTML.text("attendance-daily"))
        XCTAssertEqual(daily.session, "AUTUMN-2026")
        XCTAssertEqual(daily.courseId, "5629")
        XCTAssertEqual(daily.monthNumber, 11)
        XCTAssertEqual(daily.total, 3)
    }

    func testDailyButtonAppearsAfterGetDetails() throws {
        // Before "Get Details" the portal has no daily button.
        let before = try XCTUnwrap(AttendanceParser.formDescriptor(in: SyntheticHTML.text("attendance-monthly")))
        XCTAssertNil(before.dailyButtonField)

        // After it, the portal adds the button that opens the daily grid.
        let after = try XCTUnwrap(AttendanceParser.formDescriptor(in: SyntheticHTML.text("attendance-monthly-details")))
        XCTAssertEqual(after.dailyButtonField, "ctl00$cphMain$btnDailyAttendance")
        XCTAssertEqual(after.dailyButtonValue, "Daily Attendance")
    }

    func testMonthDetailsPageShowsTheSelectedMonthOnly() throws {
        let html = SyntheticHTML.text("attendance-monthly-details")
        let course = Course(id: "5629", name: "Operating System")
        let snapshot = try XCTUnwrap(
            AttendanceParser.parseCoursePage(
                html: html,
                course: course,
                session: "AUTUMN-2026",
                requiredPercentage: 75
            )
        )
        // With one month checked the portal prints only that month.
        XCTAssertEqual(snapshot.months.map(\.month), ["NOV"])
        XCTAssertEqual(snapshot.months.first?.attended, 3)
        XCTAssertEqual(snapshot.attended, 3)
        XCTAssertEqual(snapshot.held, 3)
    }

    func testAttendanceCalendarUsesTheSessionYear() {
        // AUTUMN-2026 covers August to December 2026 and January 2027.
        XCTAssertEqual(AttendanceCalendar.year(forMonth: 11, session: "AUTUMN-2026"), 2026)
        XCTAssertEqual(AttendanceCalendar.year(forMonth: 1, session: "AUTUMN-2026"), 2027)
        // SPRING-2026 covers February to July 2026.
        XCTAssertEqual(AttendanceCalendar.year(forMonth: 3, session: "SPRING-2026"), 2026)
        XCTAssertEqual(AttendanceCalendar.year(forMonth: 8, session: "SPRING-2026"), 2025)

        let date = AttendanceCalendar.date(day: 9, month: 11, session: "AUTUMN-2026")
        XCTAssertEqual(date.map { AttendanceCalendar.weekdayName(for: $0) }, "Monday")
        XCTAssertEqual(date.map { AttendanceCalendar.shortDate(for: $0) }, "9 Nov 2026")
    }

    // MARK: - Generic native pages

    func testGenericPageParsing() throws {
        let page = PortalPageParser.parse(
            html: SyntheticHTML.text("attendance-monthly"),
            route: "/Services/Atnd_ViewMonthlyAttendance",
            pageURL: monthlyURL
        )
        XCTAssertEqual(page.route, "/Services/Atnd_ViewMonthlyAttendance")
        XCTAssertEqual(page.heading, "View Attendance")

        // The session and course selects are real controls with portal names.
        let session = try XCTUnwrap(page.controls.first { $0.name == "ctl00$cphMain$dlSession" })
        XCTAssertEqual(session.kind, .select)
        XCTAssertEqual(session.label, "Session")
        XCTAssertEqual(session.value, "AUTUMN-2026")
        XCTAssertEqual(session.options.count, 6)

        let course = try XCTUnwrap(page.controls.first { $0.name == "ctl00$cphMain$dlCourses" })
        XCTAssertEqual(course.label, "Course")
        XCTAssertTrue(course.options.contains { $0.label == "Operating System" })

        // The month checkboxes are labelled by the portal.
        let august = try XCTUnwrap(page.controls.first { $0.label == "August" })
        XCTAssertEqual(august.kind, .checkbox)
        XCTAssertEqual(august.name, "ctl00$cphMain$dlMonth$ctl00$chkMonth")

        // The portal's own submit control becomes an action.
        let action = try XCTUnwrap(page.actions.first)
        XCTAssertEqual(action.name, "ctl00$cphMain$btnGetDetails")
        XCTAssertEqual(action.label, "Get Details")
        XCTAssertTrue(action.isPrimary)

        XCTAssertEqual(page.formAction, "https://studentservice.iust.ac.in/Services/Atnd_ViewMonthlyAttendance")
    }

    func testGenericPageSubmissionValues() throws {
        let page = PortalPageParser.parse(
            html: SyntheticHTML.text("attendance-monthly"),
            route: "/Services/Atnd_ViewMonthlyAttendance",
            pageURL: monthlyURL
        )
        var values = page.submissionValues
        XCTAssertEqual(values["ctl00$cphMain$dlSession"], "AUTUMN-2026")
        // Unchecked checkboxes are not sent, exactly like a browser.
        XCTAssertNil(values["ctl00$cphMain$dlMonth$ctl00$chkMonth"])

        values["ctl00$cphMain$dlMonth$ctl00$chkMonth"] = "on"
        values["ctl00$cphMain$dlCourses"] = "5629"
        XCTAssertEqual(values["ctl00$cphMain$dlMonth$ctl00$chkMonth"], "on")
        XCTAssertEqual(values["ctl00$cphMain$dlCourses"], "5629")
    }

    func testGenericPageParsesTheDailyGrid() throws {
        let page = PortalPageParser.parse(
            html: SyntheticHTML.text("attendance-daily"),
            route: "/Services/Atnd_ViewDailyAttendance",
            pageURL: dailyURL
        )
        let grid = try XCTUnwrap(page.tables.first { $0.headers.contains("Total") })
        XCTAssertEqual(grid.headers, ["SNo", "RollNo", "9", "10", "Total"])
        XCTAssertEqual(grid.rows.first, ["1", "SAMPLE-ROLL-02", "2", "1", "3"])

        // The page's own buttons are actions, never silent submissions.
        let back = try XCTUnwrap(page.actions.first)
        XCTAssertEqual(back.name, "ctl00$cphMain$btnBack")
        XCTAssertEqual(back.label, "Back")
    }

    func testLabelHumanizing() {
        XCTAssertEqual(PortalLabels.humanize("ctl00$cphMain$txtName"), "Name")
        XCTAssertEqual(PortalLabels.humanize("ctl00$cphMain$txtRegistrationNo"), "Registration No")
        XCTAssertEqual(PortalLabels.humanize("ctl00$cphMain$ddlSession"), "Session")
        XCTAssertEqual(PortalLabels.humanize("ctl00$cphMain$txtPrgCode"), "Programme")
        XCTAssertEqual(PortalLabels.humanize("ctl00$cphMain$rbtnChoice_0"), "Choice")
    }

    // MARK: - Service catalog

    func testServiceCatalogBehavior() throws {
        let bus = try XCTUnwrap(ServiceCatalog.item(for: "/Services/TransportCancelForm"))
        XCTAssertEqual(bus.behavior, .webPage)
        XCTAssertTrue(bus.isDestructive)

        let hostel = try XCTUnwrap(ServiceCatalog.item(for: "/Services/HostelCancelForm"))
        XCTAssertEqual(hostel.behavior, .webPage)
        XCTAssertTrue(hostel.isDestructive)

        // Every other service is native.
        for item in ServiceCatalog.all where !item.isDestructive {
            XCTAssertNotEqual(
                item.behavior,
                .webPage,
                "\(item.title) should have a native presentation"
            )
        }

        XCTAssertEqual(ServiceCatalog.item(for: "/Services/TransportApplication")?.behavior, .nativeForm)
        XCTAssertEqual(ServiceCatalog.item(for: "/Services/StudentBankAccountDetails")?.behavior, .nativePage)
        XCTAssertEqual(ServiceCatalog.item(for: "/Services/RegistrationDetails")?.behavior, .dedicated)
    }
}
