import Foundation

/// The boundary between the app and the portal. Every method is read-only
/// unless its name says otherwise. The app never auto-submits a write form.
public protocol PortalClient: Sendable {
    var isDemo: Bool { get }
    var loginURL: URL { get }

    func loginChallenge() async throws -> LoginChallenge
    func signIn(
        registrationNumber: String,
        password: String,
        captcha: String,
        challenge: LoginChallenge
    ) async throws
    func restoreSession() async throws -> Bool
    func signOut() async

    func profile() async throws -> StudentProfile
    func dashboard() async throws -> DashboardSnapshot
    func registrationDetails(session: String?) async throws -> RegistrationSnapshot

    func attendanceSessions() async throws -> [String]
    func attendance(session: String?) async throws -> AttendanceOverview

    func resultsChallenge() async throws -> CaptchaChallenge
    func results(code: String, challenge: CaptchaChallenge) async throws -> ResultsSnapshot
    func awardsChallenge(semester: String) async throws -> CaptchaChallenge
    func awards(code: String, challenge: CaptchaChallenge) async throws -> CaptchaSubmission
    func coursesForExamChallenge(session: String) async throws -> CaptchaChallenge
    func coursesForExam(code: String, challenge: CaptchaChallenge) async throws -> CaptchaSubmission

    func feeStatement() async throws -> FeeStatement
    func receiptDetail(_ receipt: FeeReceipt) async throws -> ReceiptDetail

    func currentCookies() async -> [StoredCookie]
    func adoptCookies(_ cookies: [StoredCookie]) async
}
