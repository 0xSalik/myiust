#if DEBUG
import Foundation

/// A deterministic client used by demo mode, SwiftUI previews, and tests.
/// It never touches the network and never persists anything.
public final class MockPortalClient: PortalClient, Sendable {
    public let isDemo = true
    public let loginURL = DemoData.loginURL

    public init() {}

    public func loginChallenge() async throws -> LoginChallenge {
        DemoData.loginChallenge()
    }

    public func signIn(
        registrationNumber: String,
        password: String,
        captcha: String,
        challenge: LoginChallenge,
        remember: Bool = false,
        browserToken: String? = nil
    ) async throws {
        guard !registrationNumber.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            throw PortalError.invalidCredentials
        }
        guard !password.isEmpty else {
            throw PortalError.invalidCredentials
        }
        guard !captcha.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            throw PortalError.captchaRequired
        }
    }

    public func restoreSession() async throws -> Bool { false }
    public func signOut() async {}

    public func profile() async throws -> StudentProfile { DemoData.student }
    public func dashboard() async throws -> DashboardSnapshot {
        DashboardSnapshot(
            profile: DemoData.student,
            services: ServiceCatalog.all,
            balanceText: "No Dues Pending"
        )
    }

    public func registrationDetails(session: String?) async throws -> RegistrationSnapshot {
        DemoData.registration
    }

    public func attendanceSessions() async throws -> [String] {
        ["AUTUMN-2026", "SPRING-2026", "AUTUMN-2025", "SPRING-2025", "AUTUMN-2024", "SPRING-2024"]
    }

    public func attendance(session: String?) async throws -> AttendanceOverview {
        DemoData.attendance
    }

    public func attendanceMonthOptions(session: String?) async throws -> [AttendanceMonthOption] {
        DemoData.attendanceMonths
    }

    public func attendanceDaily(
        course: Course,
        session: String,
        month: AttendanceMonthOption
    ) async throws -> AttendanceDaily {
        var daily = DemoData.dailyAttendance
        daily.courseId = course.id
        daily.courseName = course.name
        daily.session = session
        daily.month = month.label
        daily.monthNumber = month.monthNumber
        return daily
    }

    public func portalImage(url: String) async throws -> Data {
        DemoData.placeholderImageData
    }

    public func portalPage(route: String) async throws -> PortalPage {
        DemoData.servicePage(route: route)
    }

    public func submitPortalPage(
        page: PortalPage,
        values: [String: String],
        action: PortalAction?
    ) async throws -> PortalPage {
        var submitted = DemoData.servicePage(route: page.route)
        submitted.notices = ["Demo mode. Nothing was sent to the portal."]
        return submitted
    }

    public func resultsChallenge() async throws -> CaptchaChallenge {
        DemoData.captchaChallenge(purpose: .results)
    }

    public func results(code: String, challenge: CaptchaChallenge) async throws -> ResultsSnapshot {
        guard !code.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            throw PortalError.captchaRequired
        }
        return DemoData.results
    }

    public func awardsChallenge(semester: String) async throws -> CaptchaChallenge {
        DemoData.captchaChallenge(purpose: .awards)
    }

    public func awards(code: String, challenge: CaptchaChallenge) async throws -> CaptchaSubmission {
        guard !code.isEmpty else { throw PortalError.captchaRequired }
        return CaptchaSubmission(tables: DemoData.genericTables)
    }

    public func coursesForExamChallenge(session: String) async throws -> CaptchaChallenge {
        DemoData.captchaChallenge(purpose: .coursesForExam)
    }

    public func coursesForExam(code: String, challenge: CaptchaChallenge) async throws -> CaptchaSubmission {
        guard !code.isEmpty else { throw PortalError.captchaRequired }
        let table = PortalTable(
            id: "demo-courses",
            caption: "Courses for Exam",
            headers: ["Code", "Course", "Credits", "Eligibility"],
            rows: DemoData.registration.courses.map {
                [$0.code, $0.title, String(format: "%.0f", $0.credits), "Eligible"]
            }
        )
        return CaptchaSubmission(tables: [table])
    }

    public func feeStatement() async throws -> FeeStatement { DemoData.fees }
    public func receiptDetail(_ receipt: FeeReceipt) async throws -> ReceiptDetail {
        DemoData.receiptDetail
    }

    public func currentCookies() async -> [StoredCookie] { [] }
    public func adoptCookies(_ cookies: [StoredCookie]) async {}
}

#endif
