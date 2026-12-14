import XCTest
@testable import PortalKit

final class ParserTests: XCTestCase {
    func testLoginParser() throws {
        let url = URL(string: "https://studentservice.iust.ac.in/Account/Login")!
        let page = try LoginParser.parse(html: SyntheticHTML.text("login"), pageURL: url)
        XCTAssertEqual(page.registrationFieldName, "ctl00$MainContent$RegistrationNumber")
        XCTAssertEqual(page.passwordFieldName, "ctl00$MainContent$Password")
        XCTAssertEqual(page.captchaFieldName, "ctl00$MainContent$Capcha")
        XCTAssertEqual(page.rememberFieldName, "ctl00$MainContent$RememberMe")
        XCTAssertEqual(page.recaptchaFieldName, "g-recaptcha-response")
        XCTAssertEqual(page.submitName, "ctl00$MainContent$ctl07")
        XCTAssertEqual(page.submitValue, "Log in")
        XCTAssertEqual(page.captchaURL?.absoluteString, "https://studentservice.iust.ac.in/capcha.aspx")
        XCTAssertEqual(page.formActionURL.absoluteString, "https://studentservice.iust.ac.in/Account/login")
        XCTAssertEqual(page.pageState.hiddenFields["__VIEWSTATE"], "FAKE-VIEWSTATE-LOGIN")
    }

    func testProfileAndRegistration() throws {
        let profile = try ProfileParser.parse(html: SyntheticHTML.text("account-details"))
        XCTAssertEqual(profile.name, "Sample Student")
        XCTAssertEqual(profile.parentage, "Sample Parent")
        XCTAssertEqual(profile.registrationNumber, "SAMPLE-REG-0002")
        XCTAssertEqual(profile.programme, "SAMPLE PROGRAMME")
        XCTAssertEqual(profile.semester, "5")
        XCTAssertEqual(ProfileParser.balance(html: SyntheticHTML.text("account-details")), "No Dues Pending")

        let registration = try RegistrationParser.parse(html: SyntheticHTML.text("registration"))
        XCTAssertEqual(registration.session, "AUTUMN-2026")
        XCTAssertEqual(registration.rollNumber, "SAMPLE-ROLL-02")
        XCTAssertEqual(registration.batch, "2024")
        XCTAssertEqual(registration.courses.count, 3)
        XCTAssertEqual(registration.courses.first?.code, "SAMPLE-CSE-310")
        XCTAssertEqual(registration.courses.first?.credits, 3)
        XCTAssertEqual(registration.courses.map(\.credits).reduce(0, +), 7)
    }

    func testAttendanceForm() throws {
        let html = SyntheticHTML.text("attendance-setup")
        XCTAssertEqual(AttendanceParser.sessions(in: html), ["AUTUMN-2026", "SPRING-2026"])
        XCTAssertEqual(AttendanceParser.selectedSession(in: html), "AUTUMN-2026")
        XCTAssertEqual(AttendanceParser.courses(in: html).map(\.id), ["1001", "1002", "1003"])
        XCTAssertEqual(AttendanceParser.requiredPercentage(in: html), 75)

        let descriptor = try XCTUnwrap(AttendanceParser.formDescriptor(in: html))
        XCTAssertEqual(descriptor.sessionField, "ctl00$cphMain$dlSession")
        XCTAssertEqual(descriptor.courseField, "ctl00$cphMain$dlCourses")
        XCTAssertEqual(descriptor.monthFields.count, 6)
        XCTAssertEqual(descriptor.submitValue, "Get Details")
    }

    func testAttendanceRow() throws {
        let course = Course(id: "1001", name: "Operating System")
        let snapshot = try XCTUnwrap(
            AttendanceParser.parseCoursePage(
                html: SyntheticHTML.text("attendance-course"),
                course: course,
                session: "AUTUMN-2026",
                requiredPercentage: 75
            )
        )
        XCTAssertEqual(snapshot.courseName, "Operating System")
        XCTAssertEqual(snapshot.attended, 18)
        XCTAssertEqual(snapshot.held, 21)
        XCTAssertEqual(snapshot.percentage, 85.71, accuracy: 0.001)
        XCTAssertEqual(snapshot.status, "Clear")
        XCTAssertFalse(snapshot.isBelowRequired)
        XCTAssertEqual(snapshot.months.count, 6)
        XCTAssertEqual(snapshot.months.first { $0.month == "OCT" }?.attended, 5)
    }

    func testResults() throws {
        let snapshot = try ResultsParser.parse(html: SyntheticHTML.text("results"))
        XCTAssertEqual(snapshot.semesters.count, 2)
        XCTAssertEqual(snapshot.semesters[0].number, 1)
        XCTAssertEqual(snapshot.semesters[0].session, "AUTUMN-2024")
        XCTAssertEqual(snapshot.semesters[0].sgpa, 8.56)
        XCTAssertEqual(snapshot.semesters[0].courses.count, 2)
        XCTAssertEqual(snapshot.semesters[0].courses[0].courseCode, "SAMPLE-MTH-101")
        XCTAssertEqual(snapshot.semesters[0].courses[0].courseId, "4250")
        XCTAssertEqual(snapshot.semesters[0].courses[0].credits, 4)
        XCTAssertEqual(snapshot.semesters[0].courses[0].grade, "O")
        XCTAssertEqual(snapshot.semesters[0].courses[0].marks, 98)
        XCTAssertEqual(snapshot.semesters[0].courses[0].components.count, 3)
        XCTAssertEqual(snapshot.semesters[1].courses[1].title, "Discrete Mathematics")
        XCTAssertEqual(snapshot.totalCredits, 15)
        XCTAssertEqual(try XCTUnwrap(snapshot.calculatedCGPA), 8.8667, accuracy: 0.001)
    }

    func testFees() throws {
        let statement = try FeesParser.parseStatement(
            html: SyntheticHTML.text("payment-receipt"),
            balanceText: "No Dues Pending"
        )
        XCTAssertTrue(statement.isClear)
        XCTAssertEqual(statement.receipts.count, 3)
        XCTAssertEqual(statement.receipts[0].receiptNumber, "100001")
        XCTAssertEqual(statement.receipts[0].amount, 100)
        XCTAssertEqual(statement.receipts[0].printFieldName, "ctl00$cphMain$grdPayment$ctl02$btnPrintReciept")
        XCTAssertEqual(statement.totalPaid, 1_050)

        let detail = try FeesParser.parseReceiptDetail(html: SyntheticHTML.text("receipt-print"))
        XCTAssertEqual(detail.receiptNumber, "100001")
        XCTAssertEqual(detail.registrationNumber, "SAMPLE-REG-0002")
        XCTAssertEqual(detail.accountNumber, "SAMPLE-ACCOUNT-0001")
        XCTAssertEqual(detail.paymentMode, "ONLINE")
        XCTAssertEqual(detail.bankReferenceNumber, "SAMPLE-TXN-0001")
    }

    func testCaptchaForm() throws {
        let url = URL(string: "https://studentservice.iust.ac.in/Services/Awards")!
        let form = try CaptchaFormParser.parse(html: SyntheticHTML.text("captcha-form"), pageURL: url)
        XCTAssertEqual(form.fieldName, "ctl00$cphMain$Capcha")
        XCTAssertEqual(form.submitName, "ctl00$cphMain$btnCapcha")
        XCTAssertEqual(form.imageURL.absoluteString, "https://studentservice.iust.ac.in/capcha.aspx")
        XCTAssertEqual(form.extraValues["ctl00$cphMain$txtName"], "Sample Student")
    }

    func testPageStateAndPostBack() throws {
        let state = try PageState.extract(
            from: SyntheticHTML.text("attendance-setup"),
            pageURL: URL(string: "https://studentservice.iust.ac.in/Services/Atnd_ViewMonthlyAttendance")!
        )
        XCTAssertEqual(state.hiddenFields["__VIEWSTATE"], "FAKE-VIEWSTATE-ATTENDANCE")
        XCTAssertEqual(state.formValues["ctl00$cphMain$dlSession"], "AUTUMN-2026")
        XCTAssertEqual(state.formAction, "./Atnd_ViewMonthlyAttendance")

        let fields = PostBack.body(
            pageState: state,
            values: ["ctl00$cphMain$dlCourses": "1001"],
            submit: ("ctl00$cphMain$btnGetDetails", "Get Details")
        )
        XCTAssertEqual(fields["__EVENTTARGET"], "")
        XCTAssertEqual(fields["ctl00$cphMain$dlCourses"], "1001")
        XCTAssertEqual(fields["ctl00$cphMain$btnGetDetails"], "Get Details")

        XCTAssertEqual(PostBack.encode(["b": "two words", "a": "1"]), "a=1&b=two+words")
        XCTAssertEqual(PostBack.encodeComponent("a+b&c"), "a%2Bb%26c")
    }

    func testAjaxDelta() throws {
        let delta = try AjaxDelta.parse(SyntheticHTML.text("ajax-delta.txt"))
        XCTAssertEqual(delta.segments.count, 5)
        XCTAssertTrue(delta.version4)
        XCTAssertEqual(delta.updatePanels.first?.id, "demoPanel")
        XCTAssertEqual(delta.panelHTML, "<p>Hi</p>")
        XCTAssertEqual(delta.hiddenFields["__VIEWSTATE"], "FAKE1")
        XCTAssertEqual(delta.hiddenFields["__EVENTVALIDATION"], "FAKE2")
    }

    func testCookieJar() throws {
        let url = URL(string: "https://studentservice.iust.ac.in/Account/Login")!
        let headers = [
            "ASP.NET_SessionId=abc123; path=/; secure; HttpOnly; SameSite=Lax",
            "__AntiXsrfToken=xyz; path=/; secure; HttpOnly; SameSite=Strict",
            "expired=old; path=/; expires=Wed, 21 Oct 2015 07:28:00 GMT"
        ]
        var jar = CookieJar()
        jar.merge(setCookieHeaders: headers, for: url)
        XCTAssertEqual(jar.cookies.count, 2)
        XCTAssertEqual(jar.cookieHeader(for: url), "ASP.NET_SessionId=abc123; __AntiXsrfToken=xyz")
        XCTAssertTrue(jar.cookies.allSatisfy(\.isSessionCookie))
        XCTAssertNil(jar.cookie(named: "ASP.NET_SessionId")?.expiresAt)

        let split = PortalSession.splitSetCookieHeader(
            "a=1; expires=Wed, 21 Oct 2015 07:28:00 GMT, b=2; path=/"
        )
        XCTAssertEqual(split.count, 2)
    }

    func testAttendanceProjection() {
        let above = AttendanceCalculator.projection(attended: 18, held: 21, requiredPercentage: 75)
        XCTAssertEqual(above.canMiss, 3)
        XCTAssertEqual(above.mustAttend, 0)

        let below = AttendanceCalculator.projection(attended: 15, held: 21, requiredPercentage: 75)
        XCTAssertEqual(below.canMiss, 0)
        XCTAssertEqual(below.mustAttend, 3)
        XCTAssertGreaterThanOrEqual(below.percentageAfterAttending, 75)
    }

    func testResponseClassifier() {
        let loginURL = URL(string: "https://studentservice.iust.ac.in/Account/Login?ReturnUrl=%2FServices%2FDashboard")!
        let response = PortalResponse(
            data: Data(),
            statusCode: 200,
            finalURL: loginURL,
            headers: [:],
            text: SyntheticHTML.text("login"),
            setCookieHeaders: []
        )
        XCTAssertThrowsError(try ResponseClassifier.classify(response)) { error in
            XCTAssertEqual(error as? PortalError, .sessionExpired)
        }
    }

    func testLoginFailureClassification() {
        XCTAssertEqual(
            LoginFailure.classify(
                messages: ["Please Fill Verification Code."],
                hasBrowserVerification: true,
                statusCode: 200
            ),
            .captchaIncorrect
        )
        XCTAssertEqual(
            LoginFailure.classify(
                messages: ["reCAPTCHA verification failed."],
                hasBrowserVerification: true,
                statusCode: 200
            ),
            .browserVerificationRequired
        )
        XCTAssertEqual(
            LoginFailure.classify(
                messages: [],
                hasBrowserVerification: true,
                statusCode: 200
            ),
            .browserVerificationRequired
        )
        // The portal's own invalid-credentials wording on a live page.
        XCTAssertEqual(
            LoginFailure.classify(
                messages: ["Invalid login attempt"],
                hasBrowserVerification: true,
                statusCode: 200
            ),
            .invalidCredentials
        )
        XCTAssertEqual(
            LoginFailure.classify(
                messages: ["Incorrect registration number or password."],
                hasBrowserVerification: true,
                statusCode: 200
            ),
            .invalidCredentials
        )
        XCTAssertEqual(
            LoginFailure.classify(
                messages: ["This account is locked."],
                hasBrowserVerification: false,
                statusCode: 200
            ),
            .accountLocked
        )
        XCTAssertEqual(
            LoginFailure.classify(
                messages: [],
                hasBrowserVerification: false,
                statusCode: 200
            ),
            .portalUnavailable("The portal did not accept the sign-in. Try the portal sign-in page.")
        )
    }

    func testLoginFieldValuesUseHarvestedBrowserToken() throws {
        let url = URL(string: "https://studentservice.iust.ac.in/Account/Login")!
        let challenge = LoginChallenge(
            pageState: PageState(
                hiddenFields: ["g-recaptcha-response": ""],
                pageURL: url
            ),
            pageURL: url,
            formActionURL: url,
            captchaImageData: Data(),
            captchaImageContentType: "image/jpeg",
            captchaFieldName: "ctl00$MainContent$Capcha",
            registrationFieldName: "ctl00$MainContent$RegistrationNumber",
            passwordFieldName: "ctl00$MainContent$Password",
            rememberFieldName: "ctl00$MainContent$RememberMe",
            rememberValue: "",
            recaptchaFieldName: "g-recaptcha-response",
            submitName: "ctl00$MainContent$ctl07",
            submitValue: "Log in"
        )

        // A token generated by the portal page's own script wins over the
        // empty hidden field an HTTP client would otherwise post.
        let withToken = LivePortalClient.loginFieldValues(
            challenge: challenge,
            registrationNumber: "SAMPLE-REG-0002",
            password: "sample-password",
            captcha: "ABC123",
            remember: true,
            browserToken: "harvested-token"
        )
        XCTAssertEqual(withToken["g-recaptcha-response"], "harvested-token")
        XCTAssertEqual(withToken["ctl00$MainContent$Capcha"], "ABC123")
        XCTAssertEqual(withToken["ctl00$MainContent$RememberMe"], "on")

        // Without a harvested token the posted value stays the page's own
        // hidden value, never a fabricated one.
        let withoutToken = LivePortalClient.loginFieldValues(
            challenge: challenge,
            registrationNumber: "SAMPLE-REG-0002",
            password: "sample-password",
            captcha: "ABC123",
            remember: false,
            browserToken: nil
        )
        XCTAssertEqual(withoutToken["g-recaptcha-response"], "")
        XCTAssertNil(withoutToken["ctl00$MainContent$RememberMe"])
    }

    func testDemoClient() async throws {
        let client = MockPortalClient()
        let overview = try await client.attendance(session: nil)
        XCTAssertEqual(overview.courses.count, 10)
        XCTAssertLessThan(overview.overallPercentage, 100)
        XCTAssertGreaterThan(overview.overallPercentage, 70)

        let results = try await client.results(code: "DEMO", challenge: DemoData.captchaChallenge(purpose: .results))
        XCTAssertEqual(results.semesters.count, 4)
        XCTAssertNotNil(results.calculatedCGPA)
    }
}
