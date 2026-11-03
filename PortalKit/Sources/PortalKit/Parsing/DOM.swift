import Foundation
import SwiftSoup

/// Small, forgiving wrappers around SwiftSoup. Portal pages are legacy HTML,
/// so a missing optional element must never crash a screen.
enum DOM {
    static func document(_ html: String) throws -> Document {
        do {
            return try SwiftSoup.parse(html)
        } catch {
            throw PortalError.parse(page: "html", reason: "document")
        }
    }

    static func select(_ root: Element, _ query: String) -> [Element] {
        (try? root.select(query).array()) ?? []
    }

    static func first(_ root: Element, _ query: String) -> Element? {
        (try? root.select(query).first())
    }

    static func byID(_ root: Document, _ id: String) -> Element? {
        try? root.getElementById(id)
    }

    static func text(_ element: Element?) -> String {
        guard let element else { return "" }
        return ((try? element.text()) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
    }

    static func ownText(_ element: Element?) -> String {
        guard let element else { return "" }
        return ((try? element.ownText()) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
    }

    static func attr(_ element: Element?, _ name: String) -> String {
        guard let element else { return "" }
        return ((try? element.attr(name)) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
    }

    static func tag(_ element: Element) -> String {
        element.tagName().lowercased()
    }

    static func directRows(_ table: Element) -> [Element] {
        var rows: [Element] = []
        let children = (try? table.children().array()) ?? []
        for child in children {
            if tag(child) == "tr" {
                rows.append(child)
            } else if tag(child) == "tbody" || tag(child) == "thead" || tag(child) == "tfoot" {
                let nested = (try? child.children().array()) ?? []
                rows.append(contentsOf: nested.filter { tag($0) == "tr" })
            }
        }
        if rows.isEmpty {
            rows = select(table, "tr")
        }
        return rows
    }

    static func directCells(_ row: Element) -> [Element] {
        let children = (try? row.children().array()) ?? []
        let cells = children.filter { tag($0) == "td" || tag($0) == "th" }
        return cells.isEmpty ? select(row, "td, th") : cells
    }

    static func cellTexts(_ row: Element) -> [String] {
        directCells(row).map { text($0) }
    }

    static func normalized(_ value: String) -> String {
        value
            .replacingOccurrences(of: "\u{00a0}", with: " ")
            .replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }

    static func number(_ value: String) -> Double? {
        let cleaned = normalized(value)
            .replacingOccurrences(of: "%", with: "")
            .replacingOccurrences(of: ",", with: "")
        if cleaned.isEmpty || cleaned.lowercased() == "n/a" || cleaned == "-" { return nil }
        return Double(cleaned)
    }

    static func integer(_ value: String) -> Int? {
        number(value).map { Int($0.rounded()) }
    }

    static func absoluteURL(_ value: String, relativeTo base: URL?) -> URL? {
        let trimmed = normalized(value)
        guard !trimmed.isEmpty else { return nil }
        if let direct = URL(string: trimmed), direct.scheme != nil { return direct }
        return URL(string: trimmed, relativeTo: base)?.absoluteURL
    }
}

public enum PortalTableParser {
    public static func table(from element: Element, id: String = UUID().uuidString) -> PortalTable? {
        let headerRow = DOM.first(element, "thead tr") ?? DOM.directRows(element).first { row in
            !DOM.select(row, "th").isEmpty
        }
        let headers = headerRow.map { DOM.cellTexts($0) } ?? []
        var rows: [[String]] = []
        for row in DOM.directRows(element) {
            guard row != headerRow else { continue }
            let cells = DOM.cellTexts(row)
            guard !cells.isEmpty else { continue }
            rows.append(cells)
        }
        guard !headers.isEmpty || !rows.isEmpty else { return nil }
        let caption = DOM.text(DOM.first(element, "caption"))
        return PortalTable(
            id: id,
            caption: caption.isEmpty ? nil : caption,
            headers: headers,
            rows: rows
        )
    }

    public static func tables(in html: String) -> [PortalTable] {
        guard let document = try? DOM.document(html) else { return [] }
        return DOM.select(document, "table").enumerated().compactMap { index, element in
            table(from: element, id: "table-\(index)")
        }
    }

    public static func meaningfulTables(in html: String) -> [PortalTable] {
        tables(in: html).filter { table in
            let flat = table.headers.joined(separator: " ") + " " + table.rows.prefix(3).flatMap { $0 }.joined(separator: " ")
            let lower = flat.lowercased()
            // Skip layout tables that just wrap the page navigation.
            if lower.contains("student services") || lower.contains("copyright") { return false }
            return table.rows.contains { !$0.isEmpty }
        }
    }
}
