import XCTest
@testable import PortalKit

/// Regression tests for the bugs found by reading every live portal page.
/// The fixtures are sanitized copies of real portal responses.
final class ServicePageAuditTests: XCTestCase {
    private let base = URL(string: "https://studentservice.iust.ac.in/Services/X")!

    private func page(_ fixture: String) -> PortalPage {
        PortalPageParser.parse(
            html: SyntheticHTML.text(fixture),
            route: "/Services/\(fixture)",
            pageURL: base
        )
    }

    // MARK: - WebForms machinery must never reach the screen

    func testHiddenStateIsNeverShownAsAField() {
        for fixture in [
            "service-transport-apply", "service-grievance-compose",
            "service-account-details", "service-change-password",
            "service-particular-correction", "attendance-monthly"
        ] {
            let page = self.page(fixture)
            let names = page.controls.map(\.name)
            for state in ["__VIEWSTATE", "__EVENTVALIDATION", "__EVENTTARGET",
                          "__EVENTARGUMENT", "__LASTFOCUS", "__VIEWSTATEGENERATOR",
                          "__RequestVerificationToken"] {
                XCTAssertFalse(names.contains(state), "\(fixture) shows \(state)")
            }
            XCTAssertFalse(names.contains { $0.contains("$hf") }, "\(fixture) shows a hidden field")
            XCTAssertFalse(
                page.controls.contains { $0.label.contains("StudentService") },
                "\(fixture) labelled a control with the page title"
            )
            // The state is still kept for the postback.
            XCTAssertFalse(page.hiddenFields.isEmpty, "\(fixture) lost its hidden state")
        }
    }

    func testValidatorsAndPayloadAreNotValues() {
        for fixture in ["service-transport-apply", "service-particular-correction", "attendance-monthly"] {
            let page = self.page(fixture)
            for field in page.fields {
                XCTAssertNotEqual(field.value, "*", "\(fixture) shows a validator marker")
                XCTAssertFalse(field.id.lowercased().contains("payload"), "\(fixture) shows the payload span")
                XCTAssertFalse(field.id.lowercased().contains("validator"), "\(fixture) shows a validator")
                XCTAssertFalse(field.label.lowercased().hasPrefix("cph main"), "\(fixture) shows a raw id: \(field.label)")
            }
        }
    }

    func testControlCaptionsAreNotValues() {
        // The MVC password page labels every input; those are captions.
        let page = page("service-change-password")
        XCTAssertTrue(page.fields.isEmpty, "captions became fields: \(page.fields.map(\.label))")
        XCTAssertEqual(page.controls.map(\.kind), [.password, .password, .password])
        XCTAssertEqual(page.controls.map(\.label), ["Current password", "New password", "Confirm new password"])
    }

    func testMonthFilterTableIsNotADataTable() {
        let page = page("attendance-monthly")
        XCTAssertTrue(page.tables.isEmpty, "the month checkbox table was rendered as data")
        XCTAssertEqual(page.controls.filter { $0.kind == .checkbox }.count, 6)
    }

    // MARK: - Real content must reach the screen

    func testFormKeepsItsRealControlsAndActions() {
        let page = page("service-transport-apply")
        XCTAssertEqual(page.heading, "Transport Application Form ( New )")
        let labels = page.controls.map(\.label)
        for expected in ["Name", "Registration Number", "Gender", "Category", "Address"] {
            XCTAssertTrue(labels.contains(expected), "missing \(expected) in \(labels)")
        }
        let route = page.controls.first { $0.kind == .select }
        XCTAssertNotNil(route)
        XCTAssertGreaterThan(route?.options.count ?? 0, 10)
        XCTAssertEqual(page.actions.map(\.label), ["Apply", "Close"])
    }

    func testInstructionsAndDocumentsAreShown() {
        let page = page("service-student-aid-fund")
        XCTAssertGreaterThanOrEqual(page.content.count, 5, "the SAF instructions were dropped")
        XCTAssertTrue(page.content.contains { $0.contains("Student Aid Fund") })
        XCTAssertTrue(page.links.contains { $0.title.contains("Guidlines") && $0.isDocument })
        XCTAssertEqual(page.actions.count, 1)
    }

    func testLinkOnlyPageIsUsable() {
        let page = page("service-examination")
        XCTAssertTrue(page.isLinkMenu)
        XCTAssertEqual(page.links.map(\.title), ["Awards", "Courses for Exam", "Re-Evaluation Form", "Results"])
        XCTAssertTrue(page.links.allSatisfy { $0.url.hasPrefix("https://studentservice.iust.ac.in/") })
    }

    // MARK: - Captcha on a native form

    func testGrievanceFormUsesTheHumanCaptchaFlow() {
        let page = page("service-grievance-compose")
        XCTAssertTrue(page.hasCaptcha)
        let captcha = page.controls.first { $0.kind == .captcha }
        XCTAssertEqual(captcha?.name, "ctl00$cphMain$txtcaptcha")
        XCTAssertEqual(captcha?.label, "Enter the code shown in the image")
        XCTAssertEqual(page.captchaImageURL, "https://studentservice.iust.ac.in/Services/capcha.aspx")
        XCTAssertNotNil(page.controls.first { $0.kind == .textarea })
    }

    // MARK: - Grids

    func testGridControlsAreLabelledByColumnAndRow() {
        let page = page("service-particular-correction")
        let labels = page.controls.map(\.label)
        XCTAssertTrue(labels.contains("New Particular · Name"), "\(labels)")
        XCTAssertTrue(labels.contains("Change Attribute · Name"), "\(labels)")
        XCTAssertTrue(labels.contains("New Particular · Date of Birth"), "\(labels)")
        // No control is labelled with the student's own value.
        XCTAssertFalse(labels.contains { $0.contains("SAMPLE STUDENT") })
    }

    func testCheckboxUnlocksItsRowField() {
        let page = page("service-particular-correction")
        let field = page.controls.first { $0.label == "New Particular · Name" }
        XCTAssertEqual(field?.isDisabled, true)
        let checkbox = page.controls.first { $0.label == "Change Attribute · Name" }
        XCTAssertEqual(field?.enabledByCheckbox, checkbox?.name)

        // Unticked: the browser would not send the locked field.
        XCTAssertNil(page.submissionValues[field!.name])

        // Ticked: the field is sent, exactly as the portal's own page does.
        var ticked = page
        if let index = ticked.controls.firstIndex(where: { $0.name == checkbox?.name }) {
            ticked.controls[index].value = "on"
        }
        XCTAssertNotNil(ticked.submissionValues[field!.name])
    }

    func testReceiptGridKeepsItsRowsAndNamesItsButtons() {
        // A grid whose rows carry a Print button is data, not a control layout.
        let html = """
        <html><body><div class="container body-content">
        <table id="cphMain_grdPayment">
          <tr><th>S.No</th><th>Receipt No.</th><th>Type Of Fee</th><th>Amount</th><th></th></tr>
          <tr><td>1</td><td><input type="hidden" name="h1" value="9">SAMPLE-RCPT-001</td><td>FEE</td><td>100</td>
              <td><input type="submit" name="ctl00$cphMain$grdPayment$ctl02$btnPrintReciept" value="Print"></td></tr>
          <tr><td>2</td><td><input type="hidden" name="h2" value="8">SAMPLE-RCPT-002</td><td>TRP</td><td>200</td>
              <td><input type="submit" name="ctl00$cphMain$grdPayment$ctl03$btnPrintReciept" value="Print"></td></tr>
        </table></div></body></html>
        """
        let page = PortalPageParser.parse(html: html, route: "/Services/PaymentReceipt", pageURL: base)
        XCTAssertEqual(page.tables.count, 1)
        XCTAssertEqual(page.tables.first?.rows.count, 2)
        XCTAssertEqual(page.actions.map(\.label), ["Print · SAMPLE-RCPT-001", "Print · SAMPLE-RCPT-002"])
    }

    // MARK: - Rate limiting

    func testPortalBlockIsRecognised() {
        let response = PortalResponse(
            data: Data(), statusCode: 302,
            finalURL: URL(string: "https://studentservice.iust.ac.in/Services/Dashboard")!,
            headers: ["Location": "/Blocked.aspx?until=2026-11-23T14:36:37.3105124Z"],
            text: "", setCookieHeaders: []
        )
        XCTAssertThrowsError(try ResponseClassifier.classify(response)) { error in
            guard case PortalError.rateLimited(let until) = error else {
                return XCTFail("expected rateLimited, got \(error)")
            }
            XCTAssertNotNil(until, "the block's end time was not read")
        }
    }

    func testRateLimitMessageIsCalmAndSaysNothingWasSent() {
        let error = PortalError.rateLimited(until: Date().addingTimeInterval(180))
        let message = error.errorDescription ?? ""
        XCTAssertTrue(message.contains("limiting requests"))
        XCTAssertTrue(message.contains("Nothing was submitted"))
        XCTAssertEqual(error.diagnosticCode, "rate-limited")
    }

    // MARK: - Service routing

    func testSameServiceAcceptsTheAspxVariant() {
        let plain = URL(string: "https://studentservice.iust.ac.in/Services/Awards")!
        let aspx = URL(string: "https://studentservice.iust.ac.in/Services/Awards.aspx")!
        let home = URL(string: "https://studentservice.iust.ac.in/Services/Dashboard")!
        XCTAssertTrue(LivePortalClient.sameService(plain, aspx))
        XCTAssertFalse(LivePortalClient.sameService(plain, home), "a redirect to Home must not pass as the service")
    }

    func testPortalDocumentsUseAnAbsoluteURL() {
        let item = ServiceCatalog.item(for: "https://studentservice.iust.ac.in/Services/Downloads/FeedbackStudent_2025.pdf")
        XCTAssertNotNil(item, "the questionnaire must be an absolute link the app can open")
        XCTAssertEqual(item?.behavior, .external)
        XCTAssertNotNil(URL(string: item!.resolvedRoute)?.scheme)
    }

    func testDestructiveServicesStayOnTheOfficialPage() {
        for route in ["/Services/TransportCancelForm", "/Services/HostelCancelForm"] {
            let item = ServiceCatalog.item(for: route)
            XCTAssertEqual(item?.behavior, .webPage, "\(route) must open the portal, not a native form")
            XCTAssertEqual(item?.isDestructive, true)
        }
    }
}
