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
    /// The month filters with the portal's own labels.
    public var monthOptions: [AttendanceMonthOption]

    public init(
        sessionField: String,
        courseField: String,
        monthFields: [String],
        submitField: String,
        submitValue: String,
        hfSessionField: String,
        hfSectionField: String,
        monthOptions: [AttendanceMonthOption] = []
    ) {
        self.sessionField = sessionField
        self.courseField = courseField
        self.monthFields = monthFields
        self.submitField = submitField
        self.submitValue = submitValue
        self.hfSessionField = hfSessionField
        self.hfSectionField = hfSectionField
        self.monthOptions = monthOptions
    }

    /// The month checkbox that matches a label such as "November".
    public func monthOption(matching label: String) -> AttendanceMonthOption? {
        let target = label.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        return monthOptions.first { option in
            option.label.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() == target
        }
    }
}

public enum AttendanceParser {
    public static func formDescriptor(in html: String) -> AttendanceFormDescriptor? {
        guard let document = try? DOM.document(html) else { return nil }
        guard let session = DOM.byID(document, "cphMain_dlSession"),
              let courses = DOM.byID(document, "cphMain_dlCourses") else { return nil }
        let checkboxes = DOM.select(document, "table#cphMain_dlMonth input[type=checkbox]")
        let monthFields = checkboxes.map { DOM.attr($0, "name") }.filter { !$0.isEmpty }
        let monthOptions = checkboxes.compactMap { checkbox -> AttendanceMonthOption? in
            let field = DOM.attr(checkbox, "name")
            guard !field.isEmpty else { return nil }
            return AttendanceMonthOption(label: monthLabel(for: checkbox, document: document), field: field)
        }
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
            hfSectionField: "ctl00$cphMain$hfSection",
            monthOptions: monthOptions
        )
    }

    /// The month checkbox caption, taken from its `<label for>` element.
    private static func monthLabel(for checkbox: Element, document: Document) -> String {
        let id = DOM.attr(checkbox, "id")
        if !id.isEmpty {
            for label in DOM.select(document, "label") where DOM.attr(label, "for") == id {
                let text = DOM.normalized(DOM.text(label))
                if !text.isEmpty { return text }
            }
        }
        if let previous = try? checkbox.previousElementSibling() {
            let text = DOM.normalized(DOM.text(previous))
            if !text.isEmpty { return text }
        }
        return ""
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

    /// The portal's daily attendance grid for one course and one month.
    ///
    /// The grid has a `SNo` column, a `RollNo` column, one column per date
    /// that had a class, and a `Total` column.
    public static func parseDailyPage(
        html: String,
        course: Course? = nil,
        session: String? = nil,
        month: String? = nil
    ) throws -> AttendanceDaily {
        let document = try DOM.document(html)
        guard let table = DOM.byID(document, "cphMain_grdList") else {
            throw PortalError.parse(page: "daily attendance", reason: "grid")
        }
        let rows = DOM.directRows(table)
        guard let headerIndex = rows.firstIndex(where: { !DOM.select($0, "th").isEmpty }) else {
            throw PortalError.parse(page: "daily attendance", reason: "header")
        }
        let headers = DOM.cellTexts(rows[headerIndex]).map { DOM.normalized($0).uppercased() }
        let dataRow = rows[(headerIndex + 1)...].first { row in
            !DOM.directCells(row).isEmpty
        }
        guard let dataRow else {
            throw PortalError.parse(page: "daily attendance", reason: "row")
        }
        let cells = DOM.cellTexts(dataRow)

        var days: [AttendanceDay] = []
        var total: Int?
        var rollNumber = ""

        for (offset, header) in headers.enumerated() {
            guard offset < cells.count else { continue }
            let cell = DOM.normalized(cells[offset])
            if header == "TOTAL" || header == "TOTALCLASSES" {
                total = DOM.integer(cell)
                continue
            }
            if header == "ROLLNO" || header == "ROLL NO" {
                rollNumber = cell
                continue
            }
            if header == "SNO" || header == "S NO" || header == "SR NO" {
                continue
            }
            guard let day = DOM.integer(header), (1...31).contains(day) else { continue }
            days.append(AttendanceDay(day: day, value: cell))
        }

        let hiddenSession = DOM.normalized(DOM.attr(DOM.byID(document, "cphMain_hfSession"), "value"))
        let hiddenCourse = DOM.normalized(DOM.attr(DOM.byID(document, "cphMain_hfCrsId"), "value"))
        let hiddenMonth = DOM.normalized(DOM.attr(DOM.byID(document, "cphMain_hfForTheMonth"), "value"))
        let resolvedMonth = month ?? hiddenMonth
        let monthNumber = AttendanceMonthOption.monthNumber(for: resolvedMonth)
            ?? (hiddenMonth.isEmpty ? nil : Int(hiddenMonth))

        return AttendanceDaily(
            courseId: course?.id ?? hiddenCourse,
            courseName: course?.name ?? "",
            session: session ?? hiddenSession,
            month: resolvedMonth ?? "",
            monthNumber: monthNumber,
            days: days.sorted { $0.day < $1.day },
            total: total,
            rollNumber: rollNumber
        )
    }

    /// The daily-attendance link the portal renders when a single month is
    /// selected. The link carries encrypted session, course, section and month
    /// parameters, so it must be taken from the portal's own response.
    public static func dailyLink(in html: String, pageURL: URL?) -> URL? {
        guard let document = try? DOM.document(html) else { return nil }
        let marker = "atnd_viewdailyattendance"

        for anchor in DOM.select(document, "a") {
            let href = DOM.attr(anchor, "href")
            guard href.lowercased().contains(marker) else { continue }
            if let url = DOM.absoluteURL(href, relativeTo: pageURL) { return url }
        }
        for element in DOM.select(document, "input, button") {
            let onclick = DOM.attr(element, "onclick")
            let href = DOM.attr(element, "href")
            guard onclick.lowercased().contains(marker) || href.lowercased().contains(marker) else { continue }
            if let url = DOM.absoluteURL(href, relativeTo: pageURL) { return url }
            // A postback link has no usable href. The daily page is a plain
            // route, so there is nothing to follow here.
            return nil
        }
        return nil
    }
}
