import Foundation
import SwiftSoup

/// Turns portal element ids such as `ctl00$cphMain_txtName` into readable
/// labels. The portal rarely uses `<label for>` on its legacy pages, so the id
/// is the most reliable fallback.
enum PortalLabels {
    private static let prefixes = [
        "txt", "lbl", "ddl", "rdo", "chk", "hdn", "grd", "pnl", "lstd",
        "rbtn", "uvw", "dgv", "dg", "hyp", "img", "btn", "spn", "tb", "uc",
        "ftb", "cal", "dd", "lb", "tx", "ch", "rb", "hd"
    ]

    private static let replacements: [String: String] = [
        "prg code": "Programme",
        "prg": "Programme",
        "reg no": "Registration No",
        "registration no": "Registration No",
        "regd no": "Registration No",
        "roll no": "Roll No",
        "sess": "Session",
        "sem": "Semester",
        "crs": "Course",
        "sub": "Subject",
        "dt": "Date",
        "amt": "Amount",
        "no": "No",
        "yrs": "Years",
        "yr": "Year"
    ]

    static func humanize(_ id: String) -> String {
        var name = id
        if let separator = name.lastIndex(of: "$") {
            name = String(name[name.index(after: separator)...])
        }
        // Trailing control indexes such as `_0` or `RadButton1`.
        if let underscore = name.lastIndex(of: "_"),
           name[name.index(after: underscore)...].allSatisfy(\.isNumber) {
            name = String(name[..<underscore])
        }
        var words: [String] = []
        var current = ""
        for character in name {
            if character.isUppercase, !current.isEmpty {
                words.append(current)
                current = ""
            }
            current.append(character)
        }
        if !current.isEmpty { words.append(current) }

        var cleaned: [String] = []
        for (index, word) in words.enumerated() {
            var candidate = word
            if index == 0, prefixes.contains(candidate.lowercased()) {
                continue
            }
            if candidate.lowercased() == "ctl" || candidate.lowercased() == "cphmain" {
                continue
            }
            cleaned.append(candidate)
        }
        if cleaned.isEmpty {
            cleaned = words
        }

        let joined = cleaned.joined(separator: " ")
        if let exact = replacements[joined.lowercased()] {
            return exact
        }
        return joined
            .split(separator: " ")
            .map { word -> String in
                let lower = word.lowercased()
                if let exact = replacements[lower] { return exact }
                if lower.count <= 2 { return word.uppercased() }
                return word.prefix(1).uppercased() + word.dropFirst()
            }
            .joined(separator: " ")
    }

    static func clean(_ label: String) -> String {
        var value = DOM.normalized(label)
        while value.hasSuffix(":") { value.removeLast() }
        while value.hasPrefix(":") { value.removeFirst() }
        return value
    }
}

/// Parses any authenticated portal page into a native, structured model.
///
/// The portal is a legacy ASP.NET WebForms application. Most student services
/// are a form plus a grid, so the parser keeps the control names and hidden
/// state and lets the app render the result natively.
public enum PortalPageParser {
    public static func parse(html: String, route: String, pageURL: URL? = nil) -> PortalPage {
        let document = try? DOM.document(html)
        let state = (try? PageState.extract(from: html, pageURL: pageURL))
            ?? PageState(pageURL: pageURL)

        let heading = document.flatMap { heading(in: $0) }
        let notices = document.map { notices(in: $0) } ?? []
        let tables = tables(in: html)
        let controlResult = document.map { controls(in: $0) } ?? (controls: [], actions: [])
        let fields = document.map { fields(in: $0, excluding: Set(controlResult.controls.map(\.id))) } ?? []

        return PortalPage(
            route: route,
            heading: heading,
            notices: notices,
            fields: fields,
            tables: tables,
            controls: controlResult.controls,
            actions: controlResult.actions,
            hiddenFields: state.hiddenFields,
            formAction: state.absoluteActionURL()?.absoluteString,
            pageURL: pageURL
        )
    }

    // MARK: - Heading

    private static func heading(in document: Document) -> String? {
        let knownIDs = [
            "cphMain_lblTitle", "cphMain_lblHeading", "cphMain_lblPageTitle",
            "cphMain_h1Title", "cphMain_lblHeader"
        ]
        for id in knownIDs {
            let value = PortalLabels.clean(DOM.text(DOM.byID(document, id)))
            if !value.isEmpty { return value }
        }
        for query in ["h1", "h2", "h3"] {
            for element in DOM.select(document, query) {
                let value = PortalLabels.clean(DOM.text(element))
                guard !value.isEmpty, value.count <= 120 else { continue }
                let lower = value.lowercased()
                if lower.contains("student services") || lower.contains("iust") { continue }
                return value
            }
        }
        let title = PortalLabels.clean(DOM.text(DOM.first(document, "title")))
        if title.isEmpty { return nil }
        for separator in ["-", "|", "–", "—"] {
            if let range = title.range(of: " \(separator) ") {
                let head = PortalLabels.clean(String(title[..<range.lowerBound]))
                if !head.isEmpty { return head }
            }
        }
        return title
    }

    // MARK: - Notices

    private static func notices(in document: Document) -> [String] {
        var messages: [String] = []
        let selectors = [
            "#cphMain_lblMessage", "#cphMain_lblError", "#cphMain_lblSuccess",
            "#cphMain_lblStatus", "#cphMain_lblMsg", "#validationSummary",
            ".validation-summary-errors", ".field-validation-error", ".validation-message",
            ".error-message", "[id*=lblMessage]", "[id*=lblError]",
            "[id*=ValidationSummary]", "[role=alert]"
        ]
        for selector in selectors {
            for element in DOM.select(document, selector) {
                let text = PortalLabels.clean(DOM.text(element))
                guard !text.isEmpty, text.count <= 600 else { continue }
                if text.lowercased() == "error" { continue }
                messages.append(text)
            }
        }
        var seen = Set<String>()
        return messages.filter { seen.insert($0.lowercased()).inserted }
    }

    // MARK: - Tables

    private static func tables(in html: String) -> [PortalTable] {
        PortalTableParser.meaningfulTables(in: html).filter { table in
            // Layout tables that only host the page chrome carry no student data.
            let flat = table.headers.joined(separator: " ") + " "
                + table.rows.prefix(4).flatMap { $0 }.joined(separator: " ")
            if flat.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { return false }
            return true
        }
    }

    // MARK: - Fields

    private static func fields(in document: Document, excluding controlIDs: Set<String>) -> [PortalField] {
        var fields: [PortalField] = []
        var seen = Set<String>()

        // Disabled inputs and literal label elements hold the page's values.
        let candidates = DOM.select(document, "span[id], label[id], div[id], p[id], td[id], input[disabled], input[readonly]")
        for element in candidates {
            let id = DOM.attr(element, "id")
            guard !id.isEmpty, !controlIDs.contains(id), !seen.contains(id) else { continue }
            let tag = DOM.tag(element)
            if tag == "input" {
                let value = DOM.attr(element, "value")
                guard !value.isEmpty else { continue }
                seen.insert(id)
                fields.append(
                    PortalField(id: id, label: label(for: element, document: document) ?? PortalLabels.humanize(id), value: value)
                )
                continue
            }
            // Values inside a grid are rendered by the table itself.
            if (try? element.parents())?.array().contains(where: { DOM.tag($0) == "table" }) ?? false {
                continue
            }
            let value = PortalLabels.clean(DOM.text(element))
            guard !value.isEmpty, value.count <= 400 else { continue }
            seen.insert(id)
            fields.append(
                PortalField(id: id, label: label(for: element, document: document) ?? PortalLabels.humanize(id), value: value)
            )
        }
        return fields
    }

    // MARK: - Controls

    private static func controls(in document: Document) -> (controls: [PortalControl], actions: [PortalAction]) {
        var controls: [PortalControl] = []
        var actions: [PortalAction] = []
        var seen = Set<String>()

        for element in DOM.select(document, "input, select, textarea") {
            let name = DOM.attr(element, "name")
            let id = DOM.attr(element, "id")
            let tag = DOM.tag(element)
            let type = DOM.attr(element, "type").lowercased()

            if tag == "input", ["submit", "button", "reset", "image"].contains(type) {
                guard !name.isEmpty else { continue }
                let value = DOM.attr(element, "value")
                let label = PortalLabels.clean(
                    DOM.attr(element, "value").isEmpty
                        ? PortalLabels.humanize(name)
                        : DOM.attr(element, "value")
                )
                actions.append(
                    PortalAction(
                        id: id.isEmpty ? name : id,
                        name: name,
                        value: value,
                        label: label.isEmpty ? "Submit" : label,
                        isPrimary: type == "submit"
                    )
                )
                continue
            }

            guard !name.isEmpty else { continue }
            let key = id.isEmpty ? name : id
            guard seen.insert(key).inserted else { continue }

            let isDisabled = element.hasAttr("disabled")
            let isReadOnly = element.hasAttr("readonly")
            let label = self.label(for: element, document: document) ?? PortalLabels.humanize(name)
            let isRequired = element.hasAttr("required")
                || DOM.attr(element, "aria-required") == "true"
                || DOM.attr(element, "class").lowercased().contains("required")
            let maxLength = Int(DOM.attr(element, "maxlength"))

            if tag == "select" {
                var options: [PortalOption] = []
                var selectedValue = ""
                for option in DOM.select(element, "option") {
                    let value = DOM.attr(option, "value")
                    let text = PortalLabels.clean(DOM.text(option))
                    let isSelected = option.hasAttr("selected")
                    if isSelected { selectedValue = value }
                    options.append(PortalOption(value: value, label: text.isEmpty ? value : text, isSelected: isSelected))
                }
                if options.isEmpty, let first = DOM.select(element, "option").first {
                    let value = DOM.attr(first, "value")
                    options = [PortalOption(value: value, label: value, isSelected: true)]
                    selectedValue = value
                }
                controls.append(
                    PortalControl(
                        id: key,
                        name: name,
                        label: label,
                        kind: .select,
                        value: selectedValue,
                        options: options,
                        isRequired: isRequired,
                        isDisabled: isDisabled,
                        isReadOnly: isReadOnly,
                        maxLength: maxLength,
                        placeholder: DOM.attr(element, "placeholder").isEmpty ? nil : DOM.attr(element, "placeholder"),
                        helpText: helpText(for: element)
                    )
                )
                continue
            }

            if tag == "textarea" {
                controls.append(
                    PortalControl(
                        id: key,
                        name: name,
                        label: label,
                        kind: .textarea,
                        value: DOM.text(element),
                        isRequired: isRequired,
                        isDisabled: isDisabled,
                        isReadOnly: isReadOnly,
                        maxLength: maxLength,
                        placeholder: DOM.attr(element, "placeholder").isEmpty ? nil : DOM.attr(element, "placeholder"),
                        helpText: helpText(for: element)
                    )
                )
                continue
            }

            if type == "checkbox" {
                controls.append(
                    PortalControl(
                        id: key,
                        name: name,
                        label: label,
                        kind: .checkbox,
                        value: element.hasAttr("checked") ? (DOM.attr(element, "value").isEmpty ? "on" : DOM.attr(element, "value")) : "",
                        isRequired: isRequired,
                        isDisabled: isDisabled,
                        isReadOnly: isReadOnly,
                        helpText: helpText(for: element)
                    )
                )
                continue
            }

            if type == "radio" {
                controls.append(
                    PortalControl(
                        id: key,
                        name: name,
                        label: label,
                        kind: .radio,
                        value: element.hasAttr("checked") ? DOM.attr(element, "value") : "",
                        isRequired: isRequired,
                        isDisabled: isDisabled,
                        isReadOnly: isReadOnly,
                        helpText: helpText(for: element)
                    )
                )
                continue
            }

            if type == "file" {
                controls.append(
                    PortalControl(
                        id: key,
                        name: name,
                        label: label,
                        kind: .file,
                        value: "",
                        isRequired: isRequired,
                        isDisabled: isDisabled,
                        isReadOnly: isReadOnly,
                        helpText: helpText(for: element)
                    )
                )
                continue
            }

            let kind: PortalControlKind
            switch type {
            case "number", "range": kind = .number
            case "date": kind = .date
            case "time", "datetime-local": kind = .time
            case "email": kind = .email
            case "tel": kind = .phone
            case "password": kind = .password
            default: kind = .text
            }

            controls.append(
                PortalControl(
                    id: key,
                    name: name,
                    label: label,
                    kind: kind,
                    value: DOM.attr(element, "value"),
                    isRequired: isRequired,
                    isDisabled: isDisabled,
                    isReadOnly: isReadOnly,
                    maxLength: maxLength,
                    placeholder: DOM.attr(element, "placeholder").isEmpty ? nil : DOM.attr(element, "placeholder"),
                    helpText: helpText(for: element)
                )
            )
        }

        return (controls, actions)
    }

    // MARK: - Label lookup

    private static func label(for element: Element, document: Document) -> String? {
        let id = DOM.attr(element, "id")
        if !id.isEmpty {
            for label in DOM.select(document, "label") where DOM.attr(label, "for") == id {
                let text = PortalLabels.clean(DOM.text(label))
                if !text.isEmpty { return text }
            }
        }

        let ancestors = (try? element.parents())?.array() ?? []

        // Legacy table layout: the caption sits in the cell before the control.
        for ancestor in ancestors {
            guard DOM.tag(ancestor) == "td" || DOM.tag(ancestor) == "th" else { continue }
            if let previous = try? ancestor.previousElementSibling() {
                let text = PortalLabels.clean(DOM.text(previous))
                if !text.isEmpty { return text }
            }
            break
        }

        // A caption can also live in the row's first cell.
        if let row = ancestors.first(where: { DOM.tag($0) == "tr" }) {
            let cells = DOM.directCells(row)
            if let first = cells.first, first !== element {
                let text = PortalLabels.clean(DOM.text(first))
                if !text.isEmpty, text.count <= 80 { return text }
            }
        }

        // Bootstrap style: a caption label sits before the control's column.
        for ancestor in ancestors.prefix(3) {
            guard let previous = try? ancestor.previousElementSibling() else { continue }
            let text = PortalLabels.clean(DOM.text(previous))
            if !text.isEmpty, text.count <= 80 { return text }
        }

        // Some pages put the caption in a span right before the control.
        if let previous = try? element.previousElementSibling() {
            let text = PortalLabels.clean(DOM.text(previous))
            if !text.isEmpty, text.count <= 80 { return text }
        }
        return nil
    }

    private static func helpText(for element: Element) -> String? {
        let describedBy = DOM.attr(element, "aria-describedby")
        if !describedBy.isEmpty, let parent = try? element.ownerDocument() {
            if let help = DOM.byID(parent, describedBy) {
                let text = PortalLabels.clean(DOM.text(help))
                if !text.isEmpty { return text }
            }
        }
        let title = DOM.attr(element, "title")
        return title.isEmpty ? nil : title
    }
}
