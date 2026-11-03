import Foundation
import SwiftSoup

public enum ResultsParser {
    public static func parse(html: String) throws -> ResultsSnapshot {
        let document = try DOM.document(html)
        var semesters: [SemesterResult] = []

        for table in DOM.select(document, "table") {
            let headers = headerNames(in: table)
            guard headers.contains("sgpa"), headers.contains("semester") else { continue }
            let rows = DOM.directRows(table)
            guard !rows.isEmpty else { continue }

            for (index, row) in rows.enumerated() {
                let isSummary = DOM.attr(row, "class").lowercased().contains("accordion-header")
                    || (DOM.cellTexts(row).count >= 9 && DOM.integer(DOM.cellTexts(row).first ?? "") != nil)
                guard isSummary else { continue }
                let cells = DOM.cellTexts(row)
                guard cells.count >= 7 else { continue }

                func cell(_ name: String, fallback: Int) -> String {
                    guard let column = headers.firstIndex(of: name), column < cells.count else {
                        return fallback < cells.count ? cells[fallback] : ""
                    }
                    return cells[column]
                }

                let number = Int(cell("semester", fallback: 2)) ?? (semesters.count + 1)
                let detailRow = rows.indices.contains(index + 1) ? rows[index + 1] : nil
                let courseTable = detailRow.flatMap { DOM.first($0, "table") }
                let courses = courseTable.map(parseCourses) ?? []

                semesters.append(
                    SemesterResult(
                        number: number,
                        programme: cell("programme", fallback: 1),
                        batch: cell("batch", fallback: 3),
                        session: cell("session", fallback: 4),
                        notification: cell("notification no.", fallback: 5),
                        declarationDate: cell("declaration date", fallback: 6),
                        sgpa: DOM.number(cell("sgpa", fallback: 7)),
                        percentageText: cell("percentage", fallback: 8),
                        courses: courses
                    )
                )
            }
        }

        guard !semesters.isEmpty else {
            throw PortalError.parse(page: "results", reason: "no semesters")
        }

        // Some legacy pages repeat the same semester summary in multiple
        // layout tables. Keep the one with the most parsed courses.
        var byNumber: [Int: SemesterResult] = [:]
        for semester in semesters {
            if let existing = byNumber[semester.number], existing.courses.count >= semester.courses.count {
                continue
            }
            byNumber[semester.number] = semester
        }
        return ResultsSnapshot(semesters: Array(byNumber.values))
    }

    public static func parseCourses(from table: Element) -> [CourseResult] {
        let courseRows = DOM.select(table, "tr.accordion-toggle")
        let componentTables = DOM.select(table, "div.accordian-body table")
        var results: [CourseResult] = []

        for (index, row) in courseRows.enumerated() {
            let cells = DOM.cellTexts(row)
            guard cells.count >= 6 else { continue }

            let firstCell = DOM.directCells(row).first
            let idSpan = firstCell.flatMap { DOM.first($0, "span[id*=lblCrsid]") }
            let courseId = DOM.text(idSpan)

            let code = cells[1]
            let title = cells[2]
            let credits = DOM.number(cells[3]) ?? 0
            let grade = cells[4]
            let marks = DOM.number(cells[5]) ?? 0

            var components: [GradeComponent] = []
            if componentTables.indices.contains(index) {
                let componentTable = componentTables[index]
                for row in DOM.directRows(componentTable) {
                    let cells = DOM.cellTexts(row)
                    guard cells.count >= 2, let marks = DOM.number(cells[1]) else { continue }
                    let name = cells[0]
                    guard !name.isEmpty, name.lowercased() != "componentname" else { continue }
                    components.append(GradeComponent(name: name, marks: marks))
                }
            }

            results.append(
                CourseResult(
                    courseId: courseId.isEmpty ? code : courseId,
                    courseCode: code,
                    title: title,
                    credits: credits,
                    grade: grade,
                    marks: marks,
                    components: components
                )
            )
        }
        return results
    }

    private static func headerNames(in table: Element) -> [String] {
        let row = DOM.first(table, "thead tr") ?? DOM.directRows(table).first { !DOM.select($0, "th").isEmpty }
        guard let row else { return [] }
        return DOM.cellTexts(row).map { $0.lowercased() }
    }
}
