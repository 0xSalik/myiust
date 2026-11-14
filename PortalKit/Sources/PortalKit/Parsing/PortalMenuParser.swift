import Foundation
import SwiftSoup

/// One entry of the portal's own navigation menu.
public struct PortalMenuItem: Sendable, Equatable, Hashable, Identifiable {
    public var id: String { href }
    public var group: String
    public var title: String
    /// The menu's own link, relative to the portal's service pages.
    public var href: String
    public var isExternal: Bool

    public init(group: String, title: String, href: String, isExternal: Bool = false) {
        self.group = group
        self.title = title
        self.href = href
        self.isExternal = isExternal
    }
}

/// Reads the portal's navigation menu.
///
/// Every authenticated page carries the same menu, so the app can learn the
/// portal's real service links (including the query strings the portal uses)
/// instead of guessing routes.
public enum PortalMenuParser {
    public static func items(in html: String) -> [PortalMenuItem] {
        guard let document = try? DOM.document(html) else { return [] }
        var result: [PortalMenuItem] = []
        var seen = Set<String>()

        for menu in DOM.select(document, "ul.dropdown-menu") {
            for link in DOM.select(menu, "a.dropdown-item") {
                // A nested submenu belongs to its own menu.
                guard closestMenu(of: link) === menu else { continue }
                let title = DOM.normalized(DOM.text(link))
                let href = DOM.attr(link, "href")
                guard !title.isEmpty, !href.isEmpty else { continue }
                // A toggle such as "Lecture Plan" is not a service.
                guard href != "#" else { continue }
                let lower = title.lowercased()
                // Signing out is not a student service.
                if lower.contains("log off") || lower.contains("logout") || lower.contains("log out") {
                    continue
                }
                guard seen.insert(href).inserted else { continue }
                result.append(
                    PortalMenuItem(
                        group: groupName(for: link),
                        title: title,
                        href: href,
                        isExternal: href.lowercased().hasPrefix("http")
                    )
                )
            }
        }
        return result
    }

    /// The menu that directly contains a link.
    private static func closestMenu(of link: Element) -> Element? {
        for ancestor in (try? link.parents())?.array() ?? [] {
            if DOM.tag(ancestor) == "ul" && DOM.attr(ancestor, "class").contains("dropdown-menu") {
                return ancestor
            }
        }
        return nil
    }

    /// The group a link belongs to, including the sub-group for nested menus.
    private static func groupName(for link: Element) -> String {
        var sub = ""
        var outer = ""
        for ancestor in (try? link.parents())?.array() ?? [] {
            guard DOM.tag(ancestor) == "li" else { continue }
            let toggle = sanitized(directToggle(of: ancestor))
            guard !toggle.isEmpty else { continue }
            let classes = DOM.attr(ancestor, "class").lowercased()
            if classes.contains("dropdown-submenu") {
                if sub.isEmpty { sub = toggle }
            } else if outer.isEmpty {
                outer = toggle
            }
        }
        if !outer.isEmpty, !sub.isEmpty, outer != sub {
            return "\(outer) · \(sub)"
        }
        if !sub.isEmpty { return sub }
        return outer
    }

    /// The caption of a menu's own toggle, ignoring nested menus.
    private static func directToggle(of parent: Element) -> String {
        for child in parent.children().array() {
            guard DOM.tag(child) == "a" else { continue }
            if DOM.attr(child, "class").lowercased().contains("dropdown-toggle") {
                return DOM.normalized(DOM.text(child))
            }
        }
        return ""
    }

    /// The portal labels its last menu with the student's registration number.
    /// That is personal data, so the app never shows it as a group name.
    private static func sanitized(_ text: String) -> String {
        guard !text.isEmpty else { return text }
        if text.contains(where: { $0.isNumber }), !text.contains(" ") {
            return "Account"
        }
        return text
    }
}
