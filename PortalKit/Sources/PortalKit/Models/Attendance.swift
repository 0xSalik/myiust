import Foundation

public struct AttendanceMonth: Codable, Sendable, Equatable, Hashable, Identifiable {
    public var id: String { month }
    public var month: String
    public var attended: Int

    public init(month: String, attended: Int) {
        self.month = month
        self.attended = attended
    }

    /// Academic-year order used by the portal, which prints JAN before AUG.
    public var sortIndex: Int {
        switch month.uppercased() {
        case "AUG": return 0
        case "SEP": return 1
        case "OCT": return 2
        case "NOV": return 3
        case "DEC": return 4
        case "JAN": return 5
        case "FEB": return 6
        case "MAR": return 7
        case "APR": return 8
        case "MAY": return 9
        case "JUN": return 10
        case "JUL": return 11
        default: return 99
        }
    }
}

public struct AttendanceSnapshot: Codable, Sendable, Equatable, Identifiable {
    public var id: String { courseId }
    public var courseId: String
    public var courseName: String
    public var session: String
    public var months: [AttendanceMonth]
    public var attended: Int
    public var held: Int
    public var percentage: Double
    public var status: String
    public var requiredPercentage: Double
    public var lastUpdated: Date

    public init(
        courseId: String,
        courseName: String,
        session: String,
        months: [AttendanceMonth],
        attended: Int,
        held: Int,
        percentage: Double,
        status: String,
        requiredPercentage: Double,
        lastUpdated: Date = .now
    ) {
        self.courseId = courseId
        self.courseName = courseName
        self.session = session
        self.months = months.sorted { $0.sortIndex < $1.sortIndex }
        self.attended = attended
        self.held = held
        self.percentage = percentage
        self.status = status
        self.requiredPercentage = requiredPercentage
        self.lastUpdated = lastUpdated
    }

    public var isBelowRequired: Bool {
        held > 0 && percentage < requiredPercentage
    }

    public var statusSymbol: String {
        isBelowRequired ? "exclamationmark.triangle.fill" : "checkmark.circle.fill"
    }

    public var projection: AttendanceProjection {
        AttendanceCalculator.projection(
            attended: attended,
            held: held,
            requiredPercentage: requiredPercentage
        )
    }
}

public struct AttendanceOverview: Codable, Sendable, Equatable {
    public var courses: [AttendanceSnapshot]
    public var requiredPercentage: Double
    public var lastUpdated: Date

    public init(courses: [AttendanceSnapshot], requiredPercentage: Double, lastUpdated: Date = .now) {
        self.courses = courses
        self.requiredPercentage = requiredPercentage
        self.lastUpdated = lastUpdated
    }

    public var totalAttended: Int { courses.reduce(0) { $0 + $1.attended } }
    public var totalHeld: Int { courses.reduce(0) { $0 + $1.held } }
    public var overallPercentage: Double {
        guard totalHeld > 0 else { return 0 }
        return Double(totalAttended) / Double(totalHeld) * 100
    }
    public var coursesBelowRequired: Int { courses.filter(\.isBelowRequired).count }
    public var isEmpty: Bool { courses.isEmpty }
}

public struct AttendanceProjection: Sendable, Equatable {
    /// How many future classes can be missed while remaining at or above the requirement.
    public var canMiss: Int
    /// How many consecutive future classes must be attended to reach the requirement.
    public var mustAttend: Int
    /// Percentage after attending `mustAttend` classes.
    public var percentageAfterAttending: Double

    public init(canMiss: Int, mustAttend: Int, percentageAfterAttending: Double) {
        self.canMiss = canMiss
        self.mustAttend = mustAttend
        self.percentageAfterAttending = percentageAfterAttending
    }
}

public enum AttendanceCalculator {
    /// Required percentage is expressed on a 0...100 scale.
    public static func projection(
        attended: Int,
        held: Int,
        requiredPercentage: Double
    ) -> AttendanceProjection {
        let required = min(max(requiredPercentage / 100, 0), 1)
        guard held >= 0, attended >= 0, attended <= held else {
            return AttendanceProjection(canMiss: 0, mustAttend: 0, percentageAfterAttending: 0)
        }
        guard held > 0 else {
            return AttendanceProjection(canMiss: 0, mustAttend: 0, percentageAfterAttending: 0)
        }

        let current = Double(attended) / Double(held)

        if current >= required {
            if required <= 0 {
                return AttendanceProjection(canMiss: 10_000, mustAttend: 0, percentageAfterAttending: current * 100)
            }
            let canMiss = Int(floor((Double(attended) / required) - Double(held)))
            return AttendanceProjection(
                canMiss: max(0, canMiss),
                mustAttend: 0,
                percentageAfterAttending: current * 100
            )
        }

        guard required < 1 else {
            let needed = held - attended
            return AttendanceProjection(
                canMiss: 0,
                mustAttend: needed,
                percentageAfterAttending: needed == 0 ? 100 : Double(attended + needed) / Double(held + needed) * 100
            )
        }

        let needed = Int(ceil((required * Double(held) - Double(attended)) / (1 - required)))
        let futureHeld = held + max(0, needed)
        let futureAttended = attended + max(0, needed)
        return AttendanceProjection(
            canMiss: 0,
            mustAttend: max(0, needed),
            percentageAfterAttending: futureHeld == 0 ? 0 : Double(futureAttended) / Double(futureHeld) * 100
        )
    }
}
