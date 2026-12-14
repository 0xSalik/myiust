import Foundation
import SwiftSoup

public struct LoginPage: Sendable {
    public var pageState: PageState
    public var pageURL: URL
    public var formActionURL: URL
    public var captchaURL: URL?
    public var captchaFieldName: String
    public var registrationFieldName: String
    public var passwordFieldName: String
    public var rememberFieldName: String?
    public var rememberValue: String?
    public var recaptchaFieldName: String?
    public var submitName: String
    public var submitValue: String
    public var validationMessages: [String]

    public init(
        pageState: PageState,
        pageURL: URL,
        formActionURL: URL,
        captchaURL: URL?,
        captchaFieldName: String,
        registrationFieldName: String,
        passwordFieldName: String,
        rememberFieldName: String?,
        rememberValue: String? = nil,
        recaptchaFieldName: String? = nil,
        submitName: String,
        submitValue: String,
        validationMessages: [String] = []
    ) {
        self.pageState = pageState
        self.pageURL = pageURL
        self.formActionURL = formActionURL
        self.captchaURL = captchaURL
        self.captchaFieldName = captchaFieldName
        self.registrationFieldName = registrationFieldName
        self.passwordFieldName = passwordFieldName
        self.rememberFieldName = rememberFieldName
        self.rememberValue = rememberValue
        self.recaptchaFieldName = recaptchaFieldName
        self.submitName = submitName
        self.submitValue = submitValue
        self.validationMessages = validationMessages
    }
}

public enum LoginParser {
    public static func parse(html: String, pageURL: URL) throws -> LoginPage {
        let document = try DOM.document(html)
        let state = try PageState.extract(from: html, pageURL: pageURL)
        let actionURL = state.absoluteActionURL() ?? pageURL

        let inputs = DOM.select(document, "form input")
        func named(_ needles: [String]) -> Element? {
            inputs.first { input in
                let name = DOM.attr(input, "name")
                return needles.contains { name.range(of: $0, options: .caseInsensitive) != nil }
            }
        }

        guard let registration = named(["RegistrationNumber"]),
              let password = named(["Password"]),
              let captcha = named(["Capcha", "Captcha"]) else {
            throw PortalError.parse(page: "login", reason: "form fields")
        }

        let submit = DOM.select(document, "form input[type=submit]").first { input in
            DOM.attr(input, "value").lowercased().contains("log in")
        } ?? DOM.select(document, "form input[type=submit]").first

        guard let submit else {
            throw PortalError.parse(page: "login", reason: "submit button")
        }

        let captchaImage = DOM.select(document, "img").first { image in
            DOM.attr(image, "src").lowercased().contains("capcha")
                || DOM.attr(image, "id").lowercased().contains("image1")
        }
        let captchaURL = captchaImage.flatMap {
            DOM.absoluteURL(DOM.attr($0, "src"), relativeTo: pageURL)
        }
        let recaptcha = inputs.first { input in
            DOM.attr(input, "name").lowercased() == "g-recaptcha-response"
        }

        let remember = named(["RememberMe"])
        return LoginPage(
            pageState: state,
            pageURL: pageURL,
            formActionURL: actionURL,
            captchaURL: captchaURL,
            captchaFieldName: DOM.attr(captcha, "name"),
            registrationFieldName: DOM.attr(registration, "name"),
            passwordFieldName: DOM.attr(password, "name"),
            rememberFieldName: remember.map { DOM.attr($0, "name") },
            rememberValue: remember.map { DOM.attr($0, "value") },
            recaptchaFieldName: recaptcha.map { DOM.attr($0, "name") },
            submitName: DOM.attr(submit, "name"),
            submitValue: DOM.attr(submit, "value").isEmpty ? "Log in" : DOM.attr(submit, "value"),
            validationMessages: validationMessages(in: document)
        )
    }

    public static func validationMessages(in html: String) -> [String] {
        guard let document = try? DOM.document(html) else { return [] }
        return validationMessages(in: document)
    }

    static func validationMessages(in document: Document) -> [String] {
        let selectors = [
            ".field-validation-error",
            ".field-validation-valid",
            ".validation-summary-errors li",
            ".validation-summary-errors",
            ".alert-danger",
            ".text-danger"
        ]
        var seen = Set<String>()
        var result: [String] = []
        for selector in selectors {
            for element in DOM.select(document, selector) {
                let message = DOM.normalized(DOM.text(element))
                guard !message.isEmpty, seen.insert(message).inserted else { continue }
                result.append(message)
            }
        }
        return result
    }

    public static func hasPasswordField(_ html: String) -> Bool {
        let lower = html.lowercased()
        return lower.contains("maincontent_password") && lower.contains("maincontent_capcha")
    }
}
