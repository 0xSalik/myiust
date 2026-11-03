import Foundation

public enum PostBack {
    /// Sorted for deterministic tests; ASP.NET does not care about order.
    public static func encode(_ fields: [String: String]) -> String {
        fields.keys.sorted().compactMap { key in
            guard let value = fields[key] else { return nil }
            return "\(encodeComponent(key))=\(encodeComponent(value))"
        }.joined(separator: "&")
    }

    private static let allowed: CharacterSet = {
        CharacterSet(charactersIn: "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-._*")
    }()

    public static func encodeComponent(_ value: String) -> String {
        value.addingPercentEncoding(withAllowedCharacters: allowed)?
            .replacingOccurrences(of: "%20", with: "+") ?? value
    }

    /// Builds the exact body a WebForms full postback would send.
    public static func body(
        pageState: PageState,
        values: [String: String] = [:],
        eventTarget: String? = nil,
        eventArgument: String? = nil,
        submit: (name: String, value: String)? = nil
    ) -> [String: String] {
        var fields = pageState.hiddenFields
        fields["__EVENTTARGET"] = eventTarget ?? fields["__EVENTTARGET"] ?? ""
        fields["__EVENTARGUMENT"] = eventArgument ?? fields["__EVENTARGUMENT"] ?? ""
        if let eventTarget {
            fields["__EVENTTARGET"] = eventTarget
        }
        for (key, value) in values { fields[key] = value }
        if let submit { fields[submit.name] = submit.value }
        return fields
    }

    /// Convenience for dependent dropdowns / AutoPostBack controls.
    public static func autoPostBackBody(
        pageState: PageState,
        eventTarget: String,
        values: [String: String] = [:]
    ) -> [String: String] {
        body(pageState: pageState, values: values, eventTarget: eventTarget, eventArgument: "")
    }
}
