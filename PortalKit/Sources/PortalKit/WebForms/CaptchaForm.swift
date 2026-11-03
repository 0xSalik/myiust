import Foundation
import SwiftSoup

public struct CaptchaForm: Sendable {
    public var pageState: PageState
    public var pageURL: URL
    public var formActionURL: URL
    public var imageURL: URL
    public var fieldName: String
    public var submitName: String
    public var submitValue: String
    public var extraValues: [String: String]
    public var contextLabel: String?

    public init(
        pageState: PageState,
        pageURL: URL,
        formActionURL: URL,
        imageURL: URL,
        fieldName: String,
        submitName: String,
        submitValue: String,
        extraValues: [String: String] = [:],
        contextLabel: String? = nil
    ) {
        self.pageState = pageState
        self.pageURL = pageURL
        self.formActionURL = formActionURL
        self.imageURL = imageURL
        self.fieldName = fieldName
        self.submitName = submitName
        self.submitValue = submitValue
        self.extraValues = extraValues
        self.contextLabel = contextLabel
    }
}

public enum CaptchaFormParser {
    public static func parse(html: String, pageURL: URL, contextLabel: String? = nil) throws -> CaptchaForm {
        let document = try DOM.document(html)
        let state = try PageState.extract(from: html, pageURL: pageURL)
        let actionURL = state.absoluteActionURL() ?? pageURL

        let captchaInput = DOM.select(document, "form input").first { input in
            let name = DOM.attr(input, "name").lowercased()
            let id = DOM.attr(input, "id").lowercased()
            return name.contains("capcha") || name.contains("captcha")
                || id.contains("capcha") || id.contains("captcha")
        }
        guard let captchaInput else {
            throw PortalError.captchaRequired
        }

        let image = DOM.select(document, "img").first { image in
            DOM.attr(image, "src").lowercased().contains("capcha")
                || DOM.attr(image, "src").lowercased().contains("captcha")
                || DOM.attr(image, "id").lowercased().contains("image1")
        }
        guard let image, let imageURL = DOM.absoluteURL(DOM.attr(image, "src"), relativeTo: pageURL) else {
            throw PortalError.captchaRequired
        }

        let submits = DOM.select(document, "form input[type=submit]")
        let submit = submits.first { input in
            let name = DOM.attr(input, "name").lowercased()
            return name.contains("btngetdetails") || name.contains("btncapcha") || name.contains("btnsubmit")
        } ?? submits.first

        guard let submit else {
            throw PortalError.parse(page: "captcha", reason: "submit button")
        }

        var extras = state.submissionValues()
        for key in extras.keys where key.lowercased().contains("capcha") || key.lowercased().contains("captcha") {
            extras.removeValue(forKey: key)
        }
        // Submit controls are added explicitly.
        extras.removeValue(forKey: DOM.attr(submit, "name"))

        return CaptchaForm(
            pageState: state,
            pageURL: pageURL,
            formActionURL: actionURL,
            imageURL: imageURL,
            fieldName: DOM.attr(captchaInput, "name"),
            submitName: DOM.attr(submit, "name"),
            submitValue: DOM.attr(submit, "value").isEmpty ? "Get Details" : DOM.attr(submit, "value"),
            extraValues: extras,
            contextLabel: contextLabel
        )
    }

    public static func hasCaptcha(_ html: String) -> Bool {
        let lower = html.lowercased()
        return lower.contains("capcha") || lower.contains("captcha")
    }
}
