import XCTest
@testable import PortalKit

/// The portal's own navigation menu tells the app the real address of every
/// service, including the query strings the portal uses.
final class PortalMenuTests: XCTestCase {
    private let html = SyntheticHTML.text("attendance-daily")
    private let baseURL = URL(string: "https://studentservice.iust.ac.in/Services/")!

    func testMenuItemsAreFound() {
        let items = PortalMenuParser.items(in: html)
        XCTAssertFalse(items.isEmpty)

        func item(_ title: String) -> PortalMenuItem? {
            items.first { $0.title.caseInsensitiveCompare(title) == .orderedSame }
        }

        // The portal's menu links may be relative or absolute. The app always
        // resolves them against the portal's service pages.
        func resolved(_ title: String) -> String? {
            guard let entry = item(title) else { return nil }
            return DOM.absoluteURL(entry.href, relativeTo: baseURL)?.absoluteString
        }

        XCTAssertEqual(resolved("Attendance"), "https://studentservice.iust.ac.in/Services/Atnd_ViewMonthlyAttendance")
        XCTAssertEqual(resolved("Registered Courses"), "https://studentservice.iust.ac.in/Services/RegistrationDetails.aspx")
        XCTAssertEqual(resolved("Cancel Bus"), "https://studentservice.iust.ac.in/Services/TransportCancelForm")
        XCTAssertEqual(resolved("Cancel Hostel"), "https://studentservice.iust.ac.in/Services/HostelCancelForm")
        XCTAssertEqual(resolved("Pending Dues"), "https://studentservice.iust.ac.in/Services/AccountDetails")
        XCTAssertEqual(resolved("Change Password"), "https://studentservice.iust.ac.in/Account/ManagePassword")

        // The external link is marked, and signing out is not a service.
        XCTAssertEqual(item("E-Content")?.isExternal, true)
        XCTAssertNil(item("Log off"))
    }

    func testMenuGroupsIncludeSubmenus() {
        let items = PortalMenuParser.items(in: html)
        let bus = items.first { $0.title == "Cancel Bus" }
        XCTAssertEqual(bus?.group, "Facilities · Transport")
        let dues = items.first { $0.title == "Pending Dues" }
        XCTAssertEqual(dues?.group, "Payment")
        let lecture = items.first { $0.title == "View Lecture Plan" }
        XCTAssertEqual(lecture?.group, "Registration · Lecture Plan")
    }

    func testMenuNeverExposesPersonalIdentifiers() {
        let items = PortalMenuParser.items(in: html)
        let changePassword = items.first { $0.title == "Change Password" }
        XCTAssertEqual(changePassword?.group, "Account")
        XCTAssertFalse(items.contains { $0.group.contains("IUST") })
    }

    func testCatalogUsesLiveRoutes() {
        let menu = PortalMenuParser.items(in: html)
        let services = ServiceCatalog.resolved(with: menu, baseURL: baseURL)

        let registration = services.first { $0.title == "Semester Registration" }
        XCTAssertEqual(
            registration?.liveRoute,
            "https://studentservice.iust.ac.in/Services/RegistrationForm?NotId=39&Session=AUTUMN-2021"
        )
        XCTAssertTrue(registration?.liveRoute?.contains("RegistrationForm") == true)

        let cancelBus = services.first { $0.title == "Cancel Bus" }
        XCTAssertEqual(cancelBus?.behavior, .webPage)
        XCTAssertTrue(cancelBus?.isDestructive ?? false)
        XCTAssertEqual(
            cancelBus?.liveRoute,
            "https://studentservice.iust.ac.in/Services/TransportCancelForm"
        )

        // "Apply New" exists twice. The catalog's own wording picks the right one.
        let transport = services.first { $0.title == "Transport Apply" }
        XCTAssertEqual(
            transport?.liveRoute,
            "https://studentservice.iust.ac.in/Services/TransportApplication"
        )
        let hostel = services.first { $0.title == "Hostel Apply" }
        XCTAssertEqual(
            hostel?.liveRoute,
            "https://studentservice.iust.ac.in/Services/HostelApplicationForm"
        )

        // The catalog covers the whole menu, so no extra service appears.
        XCTAssertEqual(services.count, ServiceCatalog.all.count)

        // A service that the menu does not list keeps its own address.
        let coursesForExam = services.first { $0.title == "Courses for Exam" }
        XCTAssertNil(coursesForExam?.liveRoute)
        XCTAssertEqual(coursesForExam?.resolvedRoute, "/Services/CoursesForExam")
    }
}
