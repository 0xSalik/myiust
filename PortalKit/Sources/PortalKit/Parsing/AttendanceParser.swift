import Foundation
import SwiftSoup

public struct AttendanceFormDescriptor: Sendable {
    public var sessionField: String
    public var courseField: String
    public var monthFields: [String]
    public var submitField: String
    public var submitValue: String
    public var hfSessionField: String
    public var hfSectionField: String

    public init(
        sessionField: String,
        courseField: String,
        monthFields: [String],
        submitField: String,
        submitValue: String,
        hfSessionField: String,
        hfSectionField: String
    ) {
        self.sessionField = sessionField
        self.courseField = courseField
        self.monthFields = monthFields
        self.submitField = submitField
        self.submitValue = submitValue
        self.hfSessionField = hfSessionField
        self.hfSectionField = hfSectionField
    }
}

public enum AttendanceParser {
    public static func formDescriptor(in html: String) -> AttendanceFormDescriptor? {
        guard let document = try? DOM.document(html) else { return nil }
        guard let session = DOM.byID(document, "cphMain_dlSession"),
              let courses = DOM.byID(document, "cphMain_dlCourses") else { return nil }
        let monthFields = DOM.select(document, "table#cphMain_dlMonth input[type=checkbox]").map {
            DOM.attr($0, "name")
        }.filter { !$0.isEmpty }
        let submit = DOM.select(document, "input[type=submit]").first {
            DOM.attr($0, "id").lowercased().contains("btngetdetails")
        } ?? DOM.select(document, "input[type=submit]").first
        guard let submit else { return nil }
        return AttendanceFormDescriptor(
            sessionField: DOM.attr(session, "name"),
            courseField: DOM.attr(courses, "name"),
            monthFields: monthFields,
            submitField: DOM.attr(submit, "name"),
            submitValue: DOM.attr(submit, "value").isEmpty ? "Get Details" : DOM.attr(submit, "value"),
            hfSessionField: "ctl00$cphMain$hfSession",
            hfSectionField: "ctl00$cphMain$hfSection"
        )
    }

    public static func sessions(in html: String) -> [String] {
        guard let document = try? DOM.document(html) else { return [] }
        return DOM.select(document, "select#cphMain_dlSession option").compactMap {
            let value = DOM.attr($0, "value")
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

    public static func courses(in html: String) -> [Course] {
        guard let document = try? DOM.document(html) else { return [] }
        return DOM.select(document, "select#cphMain_dlCourses option").compactMap { option in
            let id = DOM.attr(option, "value")
            let name = DOM.normalized(DOM.text(option))
            guard !id.isEmpty, !name.isEmpty, name.lowercased() != "select" else { return nil }
            return Course(id: id, name: name)
        }
    }

    public static func requiredPercentage(in html: String) -> Double {
        guard let document = try? DOM.document(html),
              let input = DOM.byID(document, "cphMain_txtShortagePercentage") else {
            return 75
        }
        return DOM.number(DOM.attr(input, "value")) ?? 75
    }

    public static func hiddenSession(in html: String) -> String? {
        guard let document = try? DOM.document(html) else { return nil }
        let value = DOM.normalized(DOM.attr(DOM.byID(document, "cphMain_hfSession"), "value"))
        return value.isEmpty ? nil : value
    }

    public static func parseCoursePage(
        html: String,
        course: Course,
        session: String,
        requiredPercentage: Double
    ) throws -> AttendanceSnapshot? {
        let document = try DOM.document(html)
        guard let table = DOM.byID(document, "cphMain_grdStudentList") else {
            return nil
        }

        let rows = DOM.directRows(table)
        guard let headerIndex = rows.firstIndex(where: { !DOM.select($0, "th").isEmpty }) else {
            return nil
        }
        let headerRow = rows[headerIndex]
        let headers = DOM.cellTexts(headerRow).map { DOM.normalized($0).uppercased() }
        func index(_ name: String) -> Int? {
            headers.firstIndex { $0 == name }
        }

        guard let heldIndex = index("TOTALCLASSESHELD") else { return nil }
        let dataRow = rows[(headerIndex + 1)...].first { row in
            let cells = DOM.cellTexts(row)
            return cells.count > heldIndex && DOM.integer(cells[heldIndex]) != nil
        }
        guard let dataRow else { return nil }
        let cells = DOM.cellTexts(dataRow)

        func value(_ names: [String]) -> String {
            for name in names {
                if let index = index(name), index < cells.count { return cells[index] }
            }
            return ""
        }

        let monthNames = ["JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"]
        var months: [AttendanceMonth] = []
        for month in monthNames {
            if let index = index(month), index < cells.count {
                months.append(AttendanceMonth(month: month, attended: DOM.integer(cells[index]) ?? 0))
            }
        }

        let attended = DOM.integer(value(["TOTALCLASSESATTENDED", "TOTAL CLASSES ATTENDED"])) ?? 0
        let held = DOM.integer(value(["TOTALCLASSESHELD", "TOTAL CLASSES HELD"])) ?? 0
        let percentage = DOM.number(value(["PERCENTAGE"])) ?? (held > 0 ? Double(attended) / Double(held) * 100 : 0)
        let status = value(["STATUS"])

        return AttendanceSnapshot(
            courseId: course.id,
            courseName: course.name,
            session: session,
            months: months,
            attended: attended,
            held: held,
            percentage: percentage,
            status: status,
            requiredPercentage: requiredPercentage
        )
    }

}
