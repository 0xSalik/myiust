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
        let headers = courseColumns(in: table)
        var results: [CourseResult] = []

        for (index, row) in courseRows.enumerated() {
            let cells = DOM.cellTexts(row)
            guard cells.count >= 6 else { continue }
            let columns = headers.adapting(toCellCount: cells.count)

            func value(_ column: Int?, fallback: Int) -> String {
                let index = column ?? fallback
                return cells.indices.contains(index) ? cells[index] : ""
            }

            let firstCell = DOM.directCells(row).first
            let idSpan = firstCell.flatMap { DOM.first($0, "span[id*=lblCrsid]") }
            let code = value(columns.code, fallback: 1)
            let title = value(columns.title, fallback: 2)
            let credits = DOM.number(value(columns.credits, fallback: 3)) ?? 0
            let grade = value(columns.grade, fallback: 4)
            let marks = DOM.number(value(columns.marks, fallback: 5)) ?? 0

            // Current pages put Course Id in its own column; older markup
            // embedded it in the S.No cell. Support both without shifting
            // credits when the hidden column is absent.
            let idFromColumn = value(columns.courseId, fallback: -1)
            let courseId = DOM.text(idSpan).isEmpty ? idFromColumn : DOM.text(idSpan)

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

    private struct CourseColumns {
        var headerCount: Int
        var courseId: Int?
        var code: Int?
        var title: Int?
        var credits: Int?
        var grade: Int?
        var marks: Int?

        static func defaults(forCellCount count: Int) -> CourseColumns {
            if count >= 7 {
                return CourseColumns(
                    headerCount: count,
                    courseId: 1,
                    code: 2,
                    title: 3,
                    credits: 4,
                    grade: 5,
                    marks: 6
                )
            }
            return CourseColumns(
                headerCount: count,
                courseId: nil,
                code: 1,
                title: 2,
                credits: 3,
                grade: 4,
                marks: 5
            )
        }

        /// Some older pages omit the Course Id cell even though the header
        /// still lists it. Shift the remaining columns so credits keep their
        /// real value instead of silently becoming zero.
        func adapting(toCellCount count: Int) -> CourseColumns {
            guard headerCount == count + 1, let courseIdIndex = courseId else { return self }
            var shifted = self
            shifted.headerCount = count
            shifted.courseId = nil
            func adjust(_ index: Int?) -> Int? {
                guard let index else { return nil }
                return index > courseIdIndex ? index - 1 : index
            }
            shifted.code = adjust(code)
            shifted.title = adjust(title)
            shifted.credits = adjust(credits)
            shifted.grade = adjust(grade)
            shifted.marks = adjust(marks)
            return shifted
        }
    }

    private static func courseColumns(in table: Element) -> CourseColumns {
        let rows = DOM.directRows(table)
        let headerRow = rows.first { !DOM.select($0, "th").isEmpty }
        let headers = headerRow.map { DOM.cellTexts($0).map(normalizedHeader) } ?? []
        let sampleCellCount = DOM.select(table, "tr.accordion-toggle")
            .first
            .map { DOM.cellTexts($0).count } ?? 0
        guard !headers.isEmpty else {
            return CourseColumns.defaults(forCellCount: sampleCellCount)
        }

        func index(_ needle: String) -> Int? {
            headers.firstIndex { $0.contains(needle) }
        }

        return CourseColumns(
            headerCount: headers.count,
            courseId: index("course id"),
            code: index("course code"),
            title: index("course name") ?? index("course title"),
            credits: index("credit"),
            grade: index("grade"),
            marks: index("marks obtained")
        )
    }

    private static func normalizedHeader(_ value: String) -> String {
        DOM.normalized(value)
            .lowercased()
            .replacingOccurrences(of: ".", with: "")
    }

    private static func headerNames(in table: Element) -> [String] {
        let row = DOM.first(table, "thead tr") ?? DOM.directRows(table).first { !DOM.select($0, "th").isEmpty }
        guard let row else { return [] }
        return DOM.cellTexts(row).map { $0.lowercased() }
    }
}
