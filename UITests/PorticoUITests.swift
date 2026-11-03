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

    func testWebFormConfirmationOpensSheet() throws {
        let app = XCUIApplication()
        app.launchArguments = ["-demo"]
        app.launch()

        XCTAssertTrue(app.tabBars.buttons["Services"].waitForExistence(timeout: 8))
        app.tabBars.buttons["Services"].tap()

        let search = app.searchFields["Search services"]
        XCTAssertTrue(search.waitForExistence(timeout: 5))
        search.tap()
        search.typeText("View Lecture Plan")
        XCTAssertTrue(app.staticTexts["View Lecture Plan"].waitForExistence(timeout: 5))
        app.staticTexts["View Lecture Plan"].firstMatch.tap()

        let message = app.staticTexts.containing(
            NSPredicate(format: "label CONTAINS[c] %@", "does not fill or submit the form")
        ).firstMatch
        XCTAssertTrue(message.waitForExistence(timeout: 5))
        XCTAssertTrue(app.buttons["Cancel"].exists)
        app.buttons["Open official portal page"].tap()

        XCTAssertTrue(app.navigationBars["View Lecture Plan"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["Portal forms are disabled in demo mode"].exists)
        app.buttons["Done"].tap()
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

    private func attachScreenshot(_ app: XCUIApplication, name: String) {
        let attachment = XCTAttachment(screenshot: app.screenshot())
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }
}
