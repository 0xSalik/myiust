import Foundation
import SwiftSoup

/// Turns portal element ids such as `ctl00$cphMain_txtName` into readable
/// labels. The portal rarely uses `<label for>` on its legacy pages, so the id
/// is the most reliable fallback.
enum PortalLabels {
    private static let prefixes = [
        "txt", "lbl", "ddl", "rdo", "chk", "hdn", "grd", "pnl", "lstd",
        "rbtn", "uvw", "dgv", "dg", "hyp", "img", "btn", "spn", "tb", "uc",
        "ftb", "cal", "dd", "lb", "tx", "ch", "rb", "hd", "hf"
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
        // WebForms nests names with underscores: keep the control's own part.
        let parts = name.split(separator: "_").map(String.init).filter { !$0.isEmpty }
        if let last = parts.last(where: { !$0.allSatisfy(\.isNumber) }) {
            name = last
        }
        // Drop a Hungarian prefix such as txt, lbl or hf.
        for prefix in prefixes {
            guard name.lowercased().hasPrefix(prefix) else { continue }
            let rest = name.dropFirst(prefix.count)
            if let first = rest.first, first.isUppercase {
                name = String(rest)
                break
            }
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
            let candidate = word
            if index == 0, prefixes.contains(candidate.lowercased()) {
                continue
            }
            if candidate.lowercased() == "ctl" || candidate.lowercased() == "cphmain" {
                continue
            }
            cleaned.append(candidate)
        }
        if cleaned.isEmpty { cleaned = words }

        let joined = cleaned.joined(separator: " ")
        if let exact = replacements[joined.lowercased()] { return exact }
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
/// The portal is a legacy ASP.NET WebForms application. Its pages carry a large
/// amount of machinery that is not student data: hidden viewstate fields,
/// validator markers, update-panel containers, and an opaque `#payload` span.
/// The parser keeps only what a student would read or fill in.
public enum PortalPageParser {
    public static func parse(html: String, route: String, pageURL: URL? = nil) -> PortalPage {
        guard let document = try? DOM.document(html) else {
            return PortalPage(route: route, pageURL: pageURL)
        }
        let state = (try? PageState.extract(from: html, pageURL: pageURL))
            ?? PageState(pageURL: pageURL)
        let scope = contentScope(in: document)

        let notices = notices(in: scope)
        let (controls, actions) = controls(in: scope, pageURL: pageURL)
        let controlIDs = Set(controls.map(\.id))

        return PortalPage(
            route: route,
            heading: heading(in: scope) ?? heading(in: document) ?? titleHeading(in: document),
            notices: notices,
            content: contentBlocks(in: scope),
            fields: fields(in: scope, excluding: controlIDs, alreadyShown: Set(notices.map { $0.lowercased() })),
            tables: tables(in: scope),
            controls: controls,
            actions: actions,
            links: links(in: scope, pageURL: pageURL),
            captchaImageURL: captchaImageURL(in: scope, pageURL: pageURL),
            hiddenFields: state.hiddenFields,
            formAction: state.absoluteActionURL()?.absoluteString,
            pageURL: pageURL
        )
    }

    // MARK: - Scope

    /// The portal puts every page's content in `div.body-content`; the shared
    /// navigation and footer live outside it. Scoping there keeps the menu out
    /// of the native screen.
    private static func contentScope(in document: Document) -> Element {
        if let content = DOM.first(document, "div.body-content") { return content }
        if let content = DOM.first(document, "div.container") { return content }
        if let form = DOM.first(document, "form") { return form }
        return document.body() ?? document
    }

    /// Elements that are portal machinery rather than student data.
    private static func isMachinery(_ element: Element) -> Bool {
        let id = DOM.attr(element, "id").lowercased()
        let classes = DOM.attr(element, "class").lowercased()

        // ASP.NET validators carry data-val and only show a marker or an error.
        if !DOM.attr(element, "data-val").isEmpty { return true }
        if !DOM.attr(element, "data-valsummary").isEmpty { return true }
        if classes.contains("validation") || classes.contains("validator") { return true }

        let noise = [
            "payload", "updateprogress", "validationsummary", "validator",
            "upPnl".lowercased(), "pnl", "rfv", "rev", "cv_", "imgupdate",
            "invisible-text", "navbar", "dropdown"
        ]
        for token in noise where id.contains(token) || classes.contains(token) {
            return true
        }
        return false
    }

    /// The portal hides machinery with inline styles.
    private static func isHidden(_ element: Element) -> Bool {
        let style = DOM.attr(element, "style").lowercased().replacingOccurrences(of: " ", with: "")
        if style.contains("display:none") || style.contains("visibility:hidden") { return true }
        if element.hasAttr("hidden") { return true }
        let classes = DOM.attr(element, "class").lowercased()
        return classes.contains("invisible-text") || classes.contains("hidden")
    }

    /// A value holder, not a layout container.
    private static func isLeafValue(_ element: Element) -> Bool {
        let nested = DOM.select(element, "input, select, textarea, table, div, ul, ol, form")
        return nested.isEmpty
    }

    // MARK: - Heading

    private static func heading(in root: Element) -> String? {
        let knownIDs = [
            "cphMain_lblTitle", "cphMain_lblHeading", "cphMain_lblPageTitle",
            "cphMain_h1Title", "cphMain_lblHeader"
        ]
        for id in knownIDs {
            let value = PortalLabels.clean(DOM.text(DOM.first(root, "#\(id)")))
            if !value.isEmpty { return value }
        }
        for query in ["h1", "h2", "h3", "h4", "h5"] {
            for element in DOM.select(root, query) {
                if isMachinery(element) || isHidden(element) { continue }
                if element.parents().array().contains(where: { DOM.tag($0) == "a" }) { continue }
                let value = PortalLabels.clean(DOM.text(element))
                guard !value.isEmpty, value.count <= 120 else { continue }
                let lower = value.lowercased()
                if lower.contains("student services") || lower.contains("copyright") { continue }
                return value
            }
        }
        return nil
    }

    /// The portal's window title, minus the site suffix.
    private static func titleHeading(in document: Document) -> String? {
        let title = PortalLabels.clean(DOM.text(DOM.first(document, "title")))
        guard !title.isEmpty else { return nil }
        for separator in [" - ", " | ", " – ", " — "] {
            if let range = title.range(of: separator) {
                let head = PortalLabels.clean(String(title[..<range.lowerBound]))
                if !head.isEmpty { return head }
            }
        }
        return title.count <= 90 ? title : nil
    }

    // MARK: - Notices

    private static func notices(in root: Element) -> [String] {
        var messages: [String] = []
        let selectors = [
            "#cphMain_lblMessage", "#cphMain_lblError", "#cphMain_lblSuccess",
            "#cphMain_lblStatus", "#cphMain_lblMsg", "#validationSummary",
            ".validation-summary-errors", ".field-validation-error",
            "[id*=lblMessage]", "[id*=lblError]", "[role=alert]"
        ]
        for selector in selectors {
            for element in DOM.select(root, selector) {
                if isHidden(element) { continue }
                let text = PortalLabels.clean(DOM.text(element))
                guard !text.isEmpty, text.count <= 600 else { continue }
                if text.lowercased() == "error" || text == "*" { continue }
                messages.append(text)
            }
        }
        var seen = Set<String>()
        return messages.filter { seen.insert($0.lowercased()).inserted }
    }

    // MARK: - Prose

    /// Instructions and guidance the portal writes as paragraphs or list items.
    private static func contentBlocks(in root: Element) -> [String] {
        var blocks: [String] = []
        var seen = Set<String>()
        for element in DOM.select(root, "p, li") {
            if isMachinery(element) || isHidden(element) { continue }
            // Navigation entries are not page content.
            if element.parents().array().contains(where: {
                let classes = DOM.attr($0, "class").lowercased()
                return classes.contains("navbar") || classes.contains("dropdown") || DOM.tag($0) == "nav"
            }) { continue }
            if !DOM.select(element, "input, select, textarea, table").isEmpty { continue }
            let text = PortalLabels.clean(DOM.text(element))
            guard text.count >= 25, text.count <= 900 else { continue }
            let lower = text.lowercased()
            if lower.contains("copyright") { continue }
            guard seen.insert(lower).inserted else { continue }
            blocks.append(text)
            if blocks.count >= 14 { break }
        }
        return blocks
    }

    // MARK: - Links

    private static func links(in root: Element, pageURL: URL?) -> [PortalLink] {
        var result: [PortalLink] = []
        var seen = Set<String>()
        for anchor in DOM.select(root, "a[href]") {
            if isHidden(anchor) { continue }
            let href = DOM.attr(anchor, "href")
            guard !href.isEmpty, href != "#" else { continue }
            let lower = href.lowercased()
            if lower.hasPrefix("javascript:") || lower.hasPrefix("mailto:") || lower.hasPrefix("tel:") {
                continue
            }
            let title = PortalLabels.clean(DOM.text(anchor))
            guard !title.isEmpty, title.count <= 90 else { continue }
            if title.lowercased().contains("log off") || title.lowercased().contains("logout") { continue }
            guard let url = DOM.absoluteURL(href, relativeTo: pageURL) else { continue }
            guard seen.insert(url.absoluteString).inserted else { continue }
            let path = url.path.lowercased()
            let isDocument = path.hasSuffix(".pdf") || path.hasSuffix(".doc")
                || path.hasSuffix(".docx") || path.hasSuffix(".xls") || path.hasSuffix(".xlsx")
            result.append(PortalLink(title: title, url: url.absoluteString, isDocument: isDocument))
            if result.count >= 20 { break }
        }
        return result
    }

    // MARK: - Tables

    private static func tables(in root: Element) -> [PortalTable] {
        DOM.select(root, "table").enumerated().compactMap { index, element in
            if isMachinery(element) || isHidden(element) { return nil }
            let hasControls = !DOM.select(element, "input, select, textarea").isEmpty
            let hasHeaders = !DOM.select(element, "th").isEmpty
            // A table that only lays out controls (the month filters) is not data.
            if hasControls && !hasHeaders { return nil }
            guard let table = PortalTableParser.table(from: element, id: "table-\(index)") else { return nil }
            let flat = (table.headers + table.rows.prefix(3).flatMap { $0 })
                .joined(separator: " ")
                .lowercased()
            if flat.contains("student services") || flat.contains("copyright") { return nil }
            guard table.rows.contains(where: { row in row.contains { !$0.isEmpty } }) else { return nil }
            return table
        }
    }

    // MARK: - Fields

    private static func fields(
        in root: Element,
        excluding controlIDs: Set<String>,
        alreadyShown: Set<String> = []
    ) -> [PortalField] {
        var fields: [PortalField] = []
        var seen = Set<String>()

        let candidates = DOM.select(root, "span[id], label[id], p[id], td[id], input[disabled], input[readonly]")
        for element in candidates {
            let id = DOM.attr(element, "id")
            guard !id.isEmpty, !controlIDs.contains(id), !seen.contains(id) else { continue }
            if isMachinery(element) || isHidden(element) { continue }
            // A <label for> captions a control the app already renders.
            if !DOM.attr(element, "for").isEmpty { continue }
            if id.lowercased().hasSuffix("label") { continue }
            // A caption that wraps a validator is not a value.
            if DOM.select(element, "[data-val], [data-valsummary]").isEmpty == false { continue }

            let tag = DOM.tag(element)
            if tag == "input" {
                let type = DOM.attr(element, "type").lowercased()
                if type == "hidden" { continue }
                let value = PortalLabels.clean(DOM.attr(element, "value"))
                guard !value.isEmpty, value.count <= 300 else { continue }
                guard !alreadyShown.contains(value.lowercased()) else { continue }
                seen.insert(id)
                fields.append(
                    PortalField(id: id, label: label(for: element, in: root) ?? PortalLabels.humanize(id), value: value)
                )
                continue
            }

            // Values inside a grid are rendered by the table itself.
            if element.parents().array().contains(where: { DOM.tag($0) == "table" }) { continue }
            guard isLeafValue(element) else { continue }
            let value = PortalLabels.clean(DOM.text(element))
            guard !value.isEmpty, value.count <= 300, value != "*" else { continue }
            guard !alreadyShown.contains(value.lowercased()) else { continue }
            seen.insert(id)
            fields.append(
                PortalField(id: id, label: label(for: element, in: root) ?? PortalLabels.humanize(id), value: value)
            )
        }
        return fields
    }

    // MARK: - Controls

    /// The column header above a control that lives inside a data grid.
    private static func columnHeader(for element: Element) -> String? {
        guard let cell = element.parents().first(where: { DOM.tag($0) == "td" || DOM.tag($0) == "th" }),
              let row = cell.parent(),
              let table = row.parents().first(where: { DOM.tag($0) == "table" }) else { return nil }
        let cells = DOM.directCells(row)
        guard let column = cells.firstIndex(where: { $0 === cell }) else { return nil }
        let headerRow = DOM.directRows(table).first { !DOM.select($0, "th").isEmpty }
        guard let headerRow else { return nil }
        let headers = DOM.cellTexts(headerRow)
        guard column < headers.count else { return nil }
        let text = PortalLabels.clean(headers[column])
        return text.isEmpty ? nil : text
    }

    /// A grid row's own name, so identical columns and buttons stay
    /// distinguishable (one Print per receipt, one New Particular per field).
    private static func rowContext(for element: Element) -> String? {
        guard let row = element.parents().first(where: { DOM.tag($0) == "tr" }) else { return nil }
        var fallback: String?
        for cell in DOM.directCells(row) {
            // A cell may carry a hidden id alongside its caption.
            guard DOM.select(cell, "input:not([type=hidden]):not([type=checkbox]):not([type=radio]), select, textarea").isEmpty else { continue }
            let text = PortalLabels.clean(DOM.text(cell))
            guard !text.isEmpty, text.count <= 40 else { continue }
            // Skip a row-number column.
            if text.count <= 3, Int(text) != nil { continue }
            if fallback == nil { fallback = text }
            if text.count >= 4 { return text }
        }
        return fallback
    }

    private static func captchaImageURL(in root: Element, pageURL: URL?) -> String? {
        for image in DOM.select(root, "img") {
            let src = DOM.attr(image, "src").lowercased()
            let id = DOM.attr(image, "id").lowercased()
            guard src.contains("capcha") || src.contains("captcha")
                    || id.contains("capcha") || id.contains("captcha") else { continue }
            if let url = DOM.absoluteURL(DOM.attr(image, "src"), relativeTo: pageURL) {
                return url.absoluteString
            }
        }
        return nil
    }

    private static func controls(
        in root: Element,
        pageURL: URL? = nil
    ) -> (controls: [PortalControl], actions: [PortalAction]) {
        var controls: [PortalControl] = []
        var actions: [PortalAction] = []
        var seen = Set<String>()

        // The portal wires "tick this box to edit that field" in its own
        // onclick handlers. Read that wiring so the native form behaves alike.
        var enabledBy: [String: String] = [:]
        var nameByID: [String: String] = [:]
        for element in DOM.select(root, "input") {
            let id = DOM.attr(element, "id")
            if !id.isEmpty { nameByID[id] = DOM.attr(element, "name") }
        }
        for element in DOM.select(root, "[onclick]") {
            let handler = DOM.attr(element, "onclick")
            guard handler.contains("enableTextBox") else { continue }
            let args = handler
                .components(separatedBy: "(").last?
                .components(separatedBy: ")").first ?? ""
            let parts = args.split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces) }
            guard parts.count >= 2,
                  let checkboxName = nameByID[parts[0]],
                  !checkboxName.isEmpty else { continue }
            enabledBy[parts[1]] = checkboxName
        }

        for element in DOM.select(root, "input, select, textarea") {
            let name = DOM.attr(element, "name")
            let id = DOM.attr(element, "id")
            let tag = DOM.tag(element)
            let type = DOM.attr(element, "type").lowercased()

            // Hidden fields are WebForms state, never something to show or edit.
            if type == "hidden" { continue }

            if tag == "input", ["submit", "button", "reset", "image"].contains(type) {
                guard !name.isEmpty else { continue }
                let value = DOM.attr(element, "value")
                var label = PortalLabels.clean(value.isEmpty ? PortalLabels.humanize(name) : value)
                if label.isEmpty { label = "Submit" }
                if let context = rowContext(for: element) {
                    label = "\(label) · \(context)"
                }
                actions.append(
                    PortalAction(
                        id: id.isEmpty ? name : id,
                        name: name,
                        value: value,
                        label: label,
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
            let isCaptcha = name.lowercased().contains("capcha") || name.lowercased().contains("captcha")
                || id.lowercased().contains("capcha") || id.lowercased().contains("captcha")
            let label: String
            if isCaptcha {
                label = "Enter the code shown in the image"
            } else if let column = columnHeader(for: element) {
                if let row = rowContext(for: element) {
                    label = "\(column) · \(row)"
                } else {
                    label = column
                }
            } else {
                label = self.label(for: element, in: root) ?? PortalLabels.humanize(name)
            }
            let isRequired = element.hasAttr("required")
                || DOM.attr(element, "aria-required") == "true"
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
                if selectedValue.isEmpty, let first = options.first { selectedValue = first.value }
                controls.append(
                    PortalControl(
                        id: key, name: name, label: label, kind: .select,
                        value: selectedValue, options: options,
                        isRequired: isRequired, isDisabled: isDisabled, isReadOnly: isReadOnly,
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
                        id: key, name: name, label: label, kind: .textarea,
                        value: DOM.text(element),
                        isRequired: isRequired, isDisabled: isDisabled, isReadOnly: isReadOnly,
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
                        id: key, name: name, label: label, kind: .checkbox,
                        value: element.hasAttr("checked") ? (DOM.attr(element, "value").isEmpty ? "on" : DOM.attr(element, "value")) : "",
                        isRequired: isRequired, isDisabled: isDisabled, isReadOnly: isReadOnly,
                        helpText: helpText(for: element)
                    )
                )
                continue
            }

            if type == "radio" {
                controls.append(
                    PortalControl(
                        id: key, name: name, label: label, kind: .radio,
                        value: element.hasAttr("checked") ? DOM.attr(element, "value") : "",
                        isRequired: isRequired, isDisabled: isDisabled, isReadOnly: isReadOnly,
                        helpText: helpText(for: element)
                    )
                )
                continue
            }

            if type == "file" {
                controls.append(
                    PortalControl(
                        id: key, name: name, label: label, kind: .file, value: "",
                        isRequired: isRequired, isDisabled: isDisabled, isReadOnly: isReadOnly,
                        helpText: helpText(for: element)
                    )
                )
                continue
            }

            if isCaptcha {
                controls.append(
                    PortalControl(
                        id: key, name: name, label: label, kind: .captcha, value: "",
                        isRequired: true, isDisabled: isDisabled, isReadOnly: isReadOnly,
                        maxLength: maxLength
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
                    id: key, name: name, label: label, kind: kind,
                    value: DOM.attr(element, "value"),
                    isRequired: isRequired, isDisabled: isDisabled, isReadOnly: isReadOnly,
                    maxLength: maxLength,
                    placeholder: DOM.attr(element, "placeholder").isEmpty ? nil : DOM.attr(element, "placeholder"),
                    helpText: helpText(for: element),
                    enabledByCheckbox: enabledBy[id]
                )
            )
        }

        return (controls, actions)
    }

    // MARK: - Label lookup

    private static func label(for element: Element, in root: Element) -> String? {
        let id = DOM.attr(element, "id")
        if !id.isEmpty {
            for label in DOM.select(root, "label") where DOM.attr(label, "for") == id {
                let text = PortalLabels.clean(DOM.text(label))
                if !text.isEmpty { return text }
            }
        }

        let ancestors = element.parents().array()

        // Legacy table layout: the caption sits in the cell before the control.
        for ancestor in ancestors {
            guard DOM.tag(ancestor) == "td" || DOM.tag(ancestor) == "th" else { continue }
            if let previous = try? ancestor.previousElementSibling() {
                let text = PortalLabels.clean(DOM.text(previous))
                if !text.isEmpty, text.count <= 80 { return text }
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

        if let previous = try? element.previousElementSibling() {
            let text = PortalLabels.clean(DOM.text(previous))
            if !text.isEmpty, text.count <= 80 { return text }
        }
        return nil
    }

    private static func helpText(for element: Element) -> String? {
        let describedBy = DOM.attr(element, "aria-describedby")
        if !describedBy.isEmpty, let parent = element.ownerDocument() {
            if let help = DOM.byID(parent, describedBy) {
                let text = PortalLabels.clean(DOM.text(help))
                if !text.isEmpty { return text }
            }
        }
        let title = DOM.attr(element, "title")
        return title.isEmpty ? nil : title
    }
}
