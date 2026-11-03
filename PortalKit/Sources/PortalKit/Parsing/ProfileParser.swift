import Foundation
import SwiftSoup

public enum ProfileParser {
    public static func parse(html: String) throws -> StudentProfile {
        let document = try DOM.document(html)
        func value(_ id: String) -> String {
            DOM.normalized(DOM.attr(DOM.byID(document, id), "value"))
        }

        let name = value("cphMain_txtName")
        let registration = value("cphMain_txtRegistrationNo")
        guard !name.isEmpty, !registration.isEmpty else {
            throw PortalError.parse(page: "profile", reason: "identity fields")
        }

        return StudentProfile(
            name: name,
            parentage: value("cphMain_txtParentage"),
            registrationNumber: registration,
            rollNumber: "",
            programme: value("cphMain_txtPrgCode"),
            batch: "",
            semester: value("cphMain_txtSemester"),
            email: nil,
            phone: nil,
            dateOfBirth: nil,
            address: nil,
            abcID: nil
        )
    }

    public static func balance(html: String) -> String? {
        guard let document = try? DOM.document(html) else { return nil }
        let value = DOM.normalized(DOM.attr(DOM.byID(document, "cphMain_txtBalance"), "value"))
        return value.isEmpty ? nil : value
    }
}

public enum RegistrationParser {
    public static func sessions(in html: String) -> [String] {
        guard let document = try? DOM.document(html) else { return [] }
        let options = DOM.select(document, "select#cphMain_dlSession option")
        return options.compactMap { option in
            let value = DOM.attr(option, "value")
            return value.isEmpty ? nil : value
        }
    }

    public static func selectedSession(in html: String) -> String? {
        guard let document = try? DOM.document(html) else { return nil }
        if let selected = DOM.first(document, "select#cphMain_dlSession option[selected]") {
            let value = DOM.attr(selected, "value")
            if !value.isEmpty { return value }
        }
        return sessions(in: html).first
    }

    public static func parse(html: String, fallbackSession: String? = nil) throws -> RegistrationSnapshot {
        let document = try DOM.document(html)
        let session = selectedSession(in: html) ?? fallbackSession ?? ""
        let registration = DOM.normalized(DOM.attr(DOM.byID(document, "cphMain_lbRegistrationNo"), "value"))
        let name = DOM.normalized(DOM.attr(DOM.byID(document, "cphMain_lbName"), "value"))
        guard !registration.isEmpty, !name.isEmpty else {
            throw PortalError.parse(page: "registration", reason: "identity fields")
        }

        let table = DOM.byID(document, "cphMain_grdCoursesList")
        var courses: [RegisteredCourse] = []
        if let table {
            let rows = DOM.directRows(table)
            let headerRow = rows.first { !DOM.select($0, "th").isEmpty }
            let headers = headerRow.map { DOM.cellTexts($0).map { $0.lowercased() } } ?? []
            func index(_ needle: String) -> Int? {
                headers.firstIndex { $0.contains(needle) }
            }
            let codeIndex = index("course code") ?? 1
            let titleIndex = index("course title") ?? 2
            let semesterIndex = index("semester") ?? 3
            let creditsIndex = index("credits") ?? 4
            let typeIndex = index("type") ?? 5

            for row in rows where row !== headerRow {
                let cells = DOM.cellTexts(row)
                guard cells.count > max(codeIndex, max(titleIndex, creditsIndex)) else { continue }
                let code = cells[codeIndex]
                guard !code.isEmpty, DOM.integer(cells.first ?? "") != nil else { continue }
                courses.append(
                    RegisteredCourse(
                        code: code,
                        title: titleIndex < cells.count ? cells[titleIndex] : "",
                        semester: semesterIndex < cells.count ? cells[semesterIndex] : "",
                        credits: creditsIndex < cells.count ? (DOM.number(cells[creditsIndex]) ?? 0) : 0,
                        kind: typeIndex < cells.count ? cells[typeIndex] : ""
                    )
                )
            }
        }

        return RegistrationSnapshot(
            session: session,
            registrationNumber: registration,
            name: name,
            parentage: DOM.normalized(DOM.attr(DOM.byID(document, "cphMain_lblParentage"), "value")),
            programme: DOM.normalized(DOM.attr(DOM.byID(document, "cphMain_lblProgramme"), "value")),
            batch: DOM.normalized(DOM.attr(DOM.byID(document, "cphMain_lblCrsBatch"), "value")),
            rollNumber: DOM.normalized(DOM.attr(DOM.byID(document, "cphMain_lblRollNo"), "value")),
            courses: courses
        )
    }
}
