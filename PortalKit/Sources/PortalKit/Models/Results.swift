import Foundation

public struct GradeComponent: Codable, Sendable, Equatable, Hashable, Identifiable {
    public var id: String { name + String(marks) }
    public var name: String
    public var marks: Double

    public init(name: String, marks: Double) {
        self.name = name
        self.marks = marks
    }
}

public struct CourseResult: Codable, Sendable, Equatable, Hashable, Identifiable {
    public var id: String { courseCode }
    public var courseId: String
    public var courseCode: String
    public var title: String
    public var credits: Double
    public var grade: String
    public var marks: Double
    public var components: [GradeComponent]

    public init(
        courseId: String,
        courseCode: String,
        title: String,
        credits: Double,
        grade: String,
        marks: Double,
        components: [GradeComponent] = []
    ) {
        self.courseId = courseId
        self.courseCode = courseCode
        self.title = title
        self.credits = credits
        self.grade = grade
        self.marks = marks
        self.components = components
    }

    public var gradePoint: Double? {
        GradeScale.point(for: grade)
    }
}

public struct SemesterResult: Codable, Sendable, Equatable, Identifiable {
    public var id: Int { number }
    public var number: Int
    public var programme: String
    public var batch: String
    public var session: String
    public var notification: String
    public var declarationDate: String
    public var sgpa: Double?
    public var percentageText: String
    public var courses: [CourseResult]

    public init(
        number: Int,
        programme: String,
        batch: String,
        session: String,
        notification: String,
        declarationDate: String,
        sgpa: Double?,
        percentageText: String,
        courses: [CourseResult]
    ) {
        self.number = number
        self.programme = programme
        self.batch = batch
        self.session = session
        self.notification = notification
        self.declarationDate = declarationDate
        self.sgpa = sgpa
        self.percentageText = percentageText
        self.courses = courses
    }

    public var totalCredits: Double {
        courses.reduce(0) { $0 + $1.credits }
    }
}

public struct ResultsSnapshot: Codable, Sendable, Equatable {
    public var semesters: [SemesterResult]
    public var lastUpdated: Date

    public init(semesters: [SemesterResult], lastUpdated: Date = .now) {
        self.semesters = semesters.sorted { $0.number < $1.number }
        self.lastUpdated = lastUpdated
    }

    /// Weighted by credits across all courses. The portal only publishes SGPA,
    /// so this is explicitly labelled as calculated in the UI.
    public var calculatedCGPA: Double? {
        let graded = semesters.flatMap(\.courses).filter { $0.gradePoint != nil && $0.credits > 0 }
        let credits = graded.reduce(0) { $0 + $1.credits }
        guard credits > 0 else { return nil }
        let points = graded.reduce(0) { $0 + ($1.gradePoint ?? 0) * $1.credits }
        return points / credits
    }

    public var totalCredits: Double {
        semesters.flatMap(\.courses).reduce(0) { $0 + $1.credits }
    }

    public var latestSemester: SemesterResult? {
        semesters.max { $0.number < $1.number }
    }
}

public enum GradeScale {
    /// IUST uses the standard 10-point letter grade scale.
    /// Values are kept in one place so a future change is trivial.
    public static func point(for grade: String) -> Double? {
        switch grade.trimmingCharacters(in: .whitespacesAndNewlines).uppercased() {
        case "O": return 10
        case "A+": return 9.5
        case "A": return 9
        case "B+": return 8.5
        case "B": return 8
        case "C+": return 7.5
        case "C": return 7
        case "D": return 6
        case "E": return 5
        case "F": return 0
        default: return nil
        }
    }

    public static func label(for grade: String) -> String {
        switch grade.trimmingCharacters(in: .whitespacesAndNewlines).uppercased() {
        case "O": return "Outstanding"
        case "A+": return "Excellent"
        case "A": return "Very good"
        case "B+": return "Good"
        case "B": return "Above average"
        case "C+": return "Average"
        case "C": return "Pass"
        case "D": return "Pass"
        case "E": return "Pass"
        case "F": return "Fail"
        default: return grade
        }
    }
}
