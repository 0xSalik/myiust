import XCTest

@MainActor
final class PorticoUITests: XCTestCase {
    override func setUpWithError() throws {
        continueAfterFailure = false
    }

    func testDemoCaptchaAndResults() throws {
        let app = XCUIApplication()
        app.launchArguments = ["-demo"]
        app.launch()

        XCTAssertTrue(app.tabBars.buttons["Results"].waitForExistence(timeout: 8))
        attachScreenshot(app, name: "home")
        app.tabBars.buttons["Results"].tap()

        let getResults = app.buttons["Get results"]
        XCTAssertTrue(getResults.waitForExistence(timeout: 5))
        getResults.tap()

        let codeField = app.textFields["captcha.code"]
        XCTAssertTrue(codeField.waitForExistence(timeout: 5))
        codeField.tap()
        codeField.typeText("DEMO")
        app.buttons["Done"].tap()

        let continueButton = app.buttons["Continue"]
        XCTAssertTrue(continueButton.waitForExistence(timeout: 3))
        continueButton.tap()

        XCTAssertTrue(app.staticTexts["Calculated CGPA"].waitForExistence(timeout: 8))
        XCTAssertTrue(app.staticTexts["Semester 4"].exists)
        attachScreenshot(app, name: "results")
    }

    func testAttendanceDetailAndProfile() throws {
        let app = XCUIApplication()
        app.launchArguments = ["-demo"]
        app.launch()

        XCTAssertTrue(app.tabBars.buttons["Attendance"].waitForExistence(timeout: 8))
        app.tabBars.buttons["Attendance"].tap()

        XCTAssertTrue(app.staticTexts["Overall"].waitForExistence(timeout: 5))
        let course = app.staticTexts["Operating System"].firstMatch
        for _ in 0..<5 {
            if course.exists { break }
            app.swipeUp()
        }
        XCTAssertTrue(course.waitForExistence(timeout: 5))
        course.tap()

        XCTAssertTrue(app.navigationBars["Operating System"].waitForExistence(timeout: 5))
        for _ in 0..<4 {
            if app.staticTexts["Projection"].exists { break }
            app.swipeUp()
        }
        XCTAssertTrue(app.staticTexts["Projection"].waitForExistence(timeout: 5))
        attachScreenshot(app, name: "attendance-detail")

        app.navigationBars.buttons.element(boundBy: 0).tap()
        app.tabBars.buttons["Profile"].tap()
        XCTAssertTrue(app.staticTexts["Demo mode · fictional data"].waitForExistence(timeout: 5))
        attachScreenshot(app, name: "profile")
    }

    func testServicesShowNativeDestinations() throws {
        let app = XCUIApplication()
        app.launchArguments = ["-demo"]
        app.launch()

        XCTAssertTrue(app.tabBars.buttons["Services"].waitForExistence(timeout: 8))
        app.tabBars.buttons["Services"].tap()
        attachScreenshot(app, name: "services-list")

        let search = app.searchFields["Search services"]
        XCTAssertTrue(search.waitForExistence(timeout: 5))
        search.tap()
        search.typeText("Awards")

        XCTAssertTrue(app.staticTexts["Awards"].waitForExistence(timeout: 5))
        attachScreenshot(app, name: "services-search")
        app.staticTexts["Awards"].firstMatch.tap()

        XCTAssertTrue(app.navigationBars["Awards"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["Choose a semester"].exists)
        attachScreenshot(app, name: "awards")
    }

    func testCancelBusShowsExtraWarningWithoutSubmitting() throws {
        let app = XCUIApplication()
        app.launchArguments = ["-demo"]
        app.launch()

        XCTAssertTrue(app.tabBars.buttons["Services"].waitForExistence(timeout: 8))
        app.tabBars.buttons["Services"].tap()

        let search = app.searchFields["Search services"]
        XCTAssertTrue(search.waitForExistence(timeout: 5))
        search.tap()
        search.typeText("Cancel Bus")
        XCTAssertTrue(app.staticTexts["Cancel Bus"].waitForExistence(timeout: 5))
        app.staticTexts["Cancel Bus"].firstMatch.tap()

        let warning = app.staticTexts.containing(
            NSPredicate(format: "label CONTAINS[c] %@", "no portal-side confirmation dialog")
        ).firstMatch
        XCTAssertTrue(warning.waitForExistence(timeout: 5))
        XCTAssertTrue(app.buttons["Open official portal page"].exists)
        XCTAssertTrue(app.buttons["Cancel"].exists)
        attachScreenshot(app, name: "cancel-bus-warning")
        app.buttons["Cancel"].tap()
        XCTAssertFalse(app.buttons["Open official portal page"].exists)
    }

    func testNativeServiceFormOpensAndConfirmsBeforeSending() throws {
        let app = XCUIApplication()
        app.launchArguments = ["-demo"]
        app.launch()

        XCTAssertTrue(app.tabBars.buttons["Services"].waitForExistence(timeout: 8))
        app.tabBars.buttons["Services"].tap()

        let search = app.searchFields["Search services"]
        XCTAssertTrue(search.waitForExistence(timeout: 5))
        search.tap()
        search.typeText("Transport Apply")

        XCTAssertTrue(app.staticTexts["Transport Apply"].waitForExistence(timeout: 5))
        app.staticTexts["Transport Apply"].firstMatch.tap()

        XCTAssertTrue(app.navigationBars["Transport Apply"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["Form"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["Route"].exists)
        for _ in 0..<6 {
            if app.buttons["Submit"].exists { break }
            app.swipeUp()
        }
        XCTAssertTrue(app.buttons["Submit"].waitForExistence(timeout: 5))
        attachScreenshot(app, name: "native-service-form")

        // A submission always asks first.
        app.buttons["Submit"].tap()
        let confirm = app.staticTexts.containing(
            NSPredicate(format: "label CONTAINS[c] %@", "Send this to the portal?")
        ).firstMatch
        XCTAssertTrue(confirm.waitForExistence(timeout: 5))
        XCTAssertTrue(app.buttons["Send to portal"].exists)
        XCTAssertTrue(app.buttons["Cancel"].exists)
        attachScreenshot(app, name: "native-service-confirm")
        app.buttons["Cancel"].tap()
        XCTAssertFalse(app.buttons["Send to portal"].exists)
    }

    func testCancelHostelKeepsTheOfficialPageAndWarning() throws {
        let app = XCUIApplication()
        app.launchArguments = ["-demo"]
        app.launch()

        XCTAssertTrue(app.tabBars.buttons["Services"].waitForExistence(timeout: 8))
        app.tabBars.buttons["Services"].tap()

        let search = app.searchFields["Search services"]
        XCTAssertTrue(search.waitForExistence(timeout: 5))
        search.tap()
        search.typeText("Cancel Hostel")
        XCTAssertTrue(app.staticTexts["Cancel Hostel"].waitForExistence(timeout: 5))
        app.staticTexts["Cancel Hostel"].firstMatch.tap()

        let warning = app.staticTexts.containing(
            NSPredicate(format: "label CONTAINS[c] %@", "can change or cancel a service")
        ).firstMatch
        XCTAssertTrue(warning.waitForExistence(timeout: 5))
        XCTAssertTrue(app.buttons["Open official portal page"].exists)
        app.buttons["Cancel"].tap()
    }

    func testTappingAMonthOpensItsDailyAttendance() throws {
        let app = XCUIApplication()
        app.launchArguments = ["-demo"]
        app.launch()

        XCTAssertTrue(app.tabBars.buttons["Attendance"].waitForExistence(timeout: 8))
        app.tabBars.buttons["Attendance"].tap()

        XCTAssertTrue(app.staticTexts["Overall"].waitForExistence(timeout: 5))
        let course = app.staticTexts["Operating System"].firstMatch
        for _ in 0..<5 {
            if course.exists { break }
            app.swipeUp()
        }
        XCTAssertTrue(course.waitForExistence(timeout: 5))
        course.tap()

        XCTAssertTrue(app.navigationBars["Operating System"].waitForExistence(timeout: 5))
        for _ in 0..<5 {
            if app.staticTexts["NOV"].exists { break }
            app.swipeUp()
        }
        // Every month opens its own daily view.
        let november = app.staticTexts["NOV"].firstMatch
        XCTAssertTrue(november.waitForExistence(timeout: 5))
        attachScreenshot(app, name: "attendance-months")
        november.tap()

        XCTAssertTrue(app.navigationBars["Operating System"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts.containing(
            NSPredicate(format: "label CONTAINS[c] %@", "Monday")
        ).firstMatch.waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts.containing(
            NSPredicate(format: "label CONTAINS[c] %@", "9 Nov 2026")
        ).firstMatch.waitForExistence(timeout: 5))
        attachScreenshot(app, name: "attendance-daily")
    }

    func testPortalWebFallbackOpens() throws {
        let app = XCUIApplication()
        app.launchArguments = ["-portico.demoMode", "NO", "-reset"]
        app.launch()

        let fallback = app.buttons["Use the portal sign-in page"]
        for _ in 0..<5 {
            if fallback.exists { break }
            app.swipeUp()
        }
        XCTAssertTrue(fallback.waitForExistence(timeout: 15))
        fallback.tap()

        XCTAssertTrue(app.navigationBars["Portal sign in"].waitForExistence(timeout: 8))
        XCTAssertTrue(app.webViews.firstMatch.waitForExistence(timeout: 20))
        attachScreenshot(app, name: "web-fallback")
        app.navigationBars["Portal sign in"].buttons["Cancel"].tap()
        XCTAssertTrue(app.buttons["Use the portal sign-in page"].waitForExistence(timeout: 8))
    }

    func testNativePageShowsInstructionsAndDocuments() throws {
        let app = XCUIApplication()
        app.launchArguments = ["-demo"]
        app.launch()

        XCTAssertTrue(app.tabBars.buttons["Services"].waitForExistence(timeout: 8))
        app.tabBars.buttons["Services"].tap()
        let search = app.searchFields["Search services"]
        XCTAssertTrue(search.waitForExistence(timeout: 5))
        search.tap()
        search.typeText("Student Aid Fund")
        XCTAssertTrue(app.staticTexts["Student Aid Fund"].waitForExistence(timeout: 5))
        app.staticTexts["Student Aid Fund"].firstMatch.tap()

        XCTAssertTrue(app.navigationBars["Student Aid Fund"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["Information"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts.containing(
            NSPredicate(format: "label CONTAINS[c] %@", "guidelines before filling")
        ).firstMatch.waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["Student Aid Fund Guidelines"].exists)
        attachScreenshot(app, name: "native-instructions")
    }

    func testNativeFormWithCaptchaShowsThePortalImage() throws {
        let app = XCUIApplication()
        app.launchArguments = ["-demo"]
        app.launch()

        XCTAssertTrue(app.tabBars.buttons["Services"].waitForExistence(timeout: 8))
        app.tabBars.buttons["Services"].tap()
        let search = app.searchFields["Search services"]
        XCTAssertTrue(search.waitForExistence(timeout: 5))
        search.tap()
        search.typeText("Compose Grievance")
        XCTAssertTrue(app.staticTexts["Compose Grievance"].waitForExistence(timeout: 5))
        app.staticTexts["Compose Grievance"].firstMatch.tap()

        XCTAssertTrue(app.navigationBars["Compose Grievance"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["Portal code"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.images["Portal code image"].waitForExistence(timeout: 8))
        XCTAssertTrue(app.staticTexts["Enter the code shown in the image"].exists)
        attachScreenshot(app, name: "native-captcha")
    }

    private func attachScreenshot(_ app: XCUIApplication, name: String) {
        let attachment = XCTAttachment(screenshot: app.screenshot())
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }
}
