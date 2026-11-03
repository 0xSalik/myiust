import Foundation
import SwiftSoup

/// The hidden fields that make an ASP.NET WebForms page a stateful unit.
public struct PageState: Sendable, Equatable {
    public var hiddenFields: [String: String]
    /// Values that a browser would submit for ordinary controls. Used by the
    /// generic captcha forms so prefilled Name/Parentage fields are preserved.
    public var formValues: [String: String]
    public var formAction: String?
    public var formMethod: String
    public var pageURL: URL?

    public init(
        hiddenFields: [String: String] = [:],
        formValues: [String: String] = [:],
        formAction: String? = nil,
        formMethod: String = "post",
        pageURL: URL? = nil
    ) {
        self.hiddenFields = hiddenFields
        self.formValues = formValues
        self.formAction = formAction
        self.formMethod = formMethod
        self.pageURL = pageURL
    }

    public static func extract(from html: String, pageURL: URL? = nil) throws -> PageState {
        do {
            let document = try SwiftSoup.parse(html)
            guard let form = try document.select("form").first() else {
                return PageState(pageURL: pageURL)
            }
            var hidden: [String: String] = [:]
            var values: [String: String] = [:]

            for input in try form.select("input").array() {
                let name = try input.attr("name")
                guard !name.isEmpty else { continue }
                let type = (try input.attr("type")).lowercased()
                let value = try input.attr("value")
                switch type {
                case "hidden":
                    hidden[name] = value
                case "submit", "button", "reset", "file", "image":
                    continue
                case "checkbox":
                    if try input.hasAttr("checked") { values[name] = value.isEmpty ? "on" : value }
                case "radio":
                    if try input.hasAttr("checked") { values[name] = value }
                default:
                    values[name] = value
                }
            }

            for select in try form.select("select").array() {
                let name = try select.attr("name")
                guard !name.isEmpty else { continue }
                if let selected = try select.select("option[selected]").first() {
                    values[name] = try selected.attr("value")
                } else if let first = try select.select("option").first() {
                    values[name] = try first.attr("value")
                }
            }

            for textarea in try form.select("textarea").array() {
                let name = try textarea.attr("name")
                guard !name.isEmpty else { continue }
                values[name] = try textarea.text()
            }

            let action = try form.attr("action")
            let method = (try form.attr("method")).lowercased()
            return PageState(
                hiddenFields: hidden,
                formValues: values,
                formAction: action.isEmpty ? nil : action,
                formMethod: method.isEmpty ? "post" : method,
                pageURL: pageURL
            )
        } catch {
            throw PortalError.parse(page: "page-state", reason: "hidden fields")
        }
    }

    public func absoluteActionURL() -> URL? {
        guard let formAction else { return pageURL }
        return URL(string: formAction, relativeTo: pageURL)?.absoluteURL
    }

    public func merging(hiddenFields newFields: [String: String]) -> PageState {
        var copy = self
        for (key, value) in newFields { copy.hiddenFields[key] = value }
        return copy
    }

    /// Hidden state plus normal controls, with caller overrides applied last.
    public func submissionValues(overrides: [String: String] = [:]) -> [String: String] {
        var result = hiddenFields
        for (key, value) in formValues { result[key] = value }
        for (key, value) in overrides { result[key] = value }
        return result
    }
}
