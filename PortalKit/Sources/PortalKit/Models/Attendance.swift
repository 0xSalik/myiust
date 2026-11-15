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

/// One month filter offered by the portal's attendance form.
public struct AttendanceMonthOption: Sendable, Equatable, Hashable, Identifiable {
    public var id: String { field }
    /// The portal's own label, for example "August".
    public var label: String
    /// The WebForms field name of the month checkbox.
    public var field: String
    /// The calendar month number when the label is a known month.
    public var monthNumber: Int?

    public init(label: String, field: String, monthNumber: Int? = nil) {
        self.label = label
        self.field = field
        self.monthNumber = monthNumber
    }

    public init(label: String, field: String) {
        self.init(label: label, field: field, monthNumber: AttendanceMonthOption.monthNumber(for: label))
    }

    /// The portal's own three letter month, for example "NOV".
    public init?(shortLabel: String, field: String = "") {
        let target = shortLabel.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        guard let number = AttendanceMonthOption.monthNumber(for: target) else { return nil }
        self.init(label: AttendanceMonthOption.fullName(for: number), field: field, monthNumber: number)
    }

    /// The portal's full month name for a calendar month number.
    public static func fullName(for number: Int) -> String {
        switch number {
        case 1: return "January"
        case 2: return "February"
        case 3: return "March"
        case 4: return "April"
        case 5: return "May"
        case 6: return "June"
        case 7: return "July"
        case 8: return "August"
        case 9: return "September"
        case 10: return "October"
        case 11: return "November"
        case 12: return "December"
        default: return ""
        }
    }

    public static func monthNumber(for label: String) -> Int? {
        let key = label.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let months = [
            "january": 1, "february": 2, "march": 3, "april": 4, "may": 5, "june": 6,
            "july": 7, "august": 8, "september": 9, "october": 10, "november": 11, "december": 12
        ]
        if let value = months[key] { return value }
        let short = [
            "jan": 1, "feb": 2, "mar": 3, "apr": 4, "jun": 6, "jul": 7,
            "aug": 8, "sep": 9, "oct": 10, "nov": 11, "dec": 12
        ]
        return short[key]
    }

    /// The three letter form used by the monthly summary grid.
    public var shortLabel: String {
        switch monthNumber {
        case 1: return "JAN"
        case 2: return "FEB"
        case 3: return "MAR"
        case 4: return "APR"
        case 5: return "MAY"
        case 6: return "JUN"
        case 7: return "JUL"
        case 8: return "AUG"
        case 9: return "SEP"
        case 10: return "OCT"
        case 11: return "NOV"
        case 12: return "DEC"
        default: return label.uppercased()
        }
    }
}

/// One date in the portal's daily attendance grid.
public struct AttendanceDay: Codable, Sendable, Equatable, Hashable, Identifiable {
    public var id: String { "\(day)-\(value)" }
    /// Day of the month.
    public var day: Int
    /// The portal's own value for that date.
    public var value: String
    /// The value as a number when the portal uses a numeric mark.
    public var count: Int?
    /// The weekday of that date, for example "Monday".
    public var weekday: String?
    /// The calendar date, when the session makes it unambiguous.
    public var date: Date?

    public init(day: Int, value: String, weekday: String? = nil, date: Date? = nil) {
        self.day = day
        self.value = value
        self.count = Int(value.trimmingCharacters(in: .whitespacesAndNewlines))
        self.weekday = weekday
        self.date = date
    }
}

/// Turns a portal session and a month into calendar dates.
///
/// The portal prints only day numbers in its daily grid, so the year comes from
/// the session name: an autumn session covers August to December of its year and
/// January of the next, a spring session covers February to July of its year.
public enum AttendanceCalendar {
    public static func year(forMonth monthNumber: Int, session: String) -> Int? {
        let digits = session.compactMap { $0.isNumber ? $0 : nil }
        guard digits.count >= 4 else { return nil }
        let year = Int(String(digits.suffix(4)))
        guard let year else { return nil }
        let upper = session.uppercased()
        if upper.hasPrefix("AUTUMN") {
            return monthNumber >= 8 ? year : year + 1
        }
        if upper.hasPrefix("SPRING") {
            return monthNumber >= 2 && monthNumber <= 7 ? year : year - 1
        }
        return year
    }

    public static func date(day: Int, month: Int, session: String) -> Date? {
        guard let year = year(forMonth: month, session: session) else { return nil }
        var components = DateComponents()
        components.year = year
        components.month = month
        components.day = day
        components.hour = 12
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Asia/Kolkata") ?? .current
        return calendar.date(from: components)
    }

    public static func weekdayName(for date: Date) -> String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "EEEE"
        return formatter.string(from: date)
    }

    public static func shortDate(for date: Date) -> String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "d MMM yyyy"
        return formatter.string(from: date)
    }
}

/// The portal's day-by-day attendance grid for one course and one month.
public struct AttendanceDaily: Codable, Sendable, Equatable {
    public var courseId: String
    public var courseName: String
    public var session: String
    /// The month label, for example "November".
    public var month: String
    public var monthNumber: Int?
    public var days: [AttendanceDay]
    /// The grid's own total for the month.
    public var total: Int?
    public var rollNumber: String

    public init(
        courseId: String,
        courseName: String,
        session: String,
        month: String,
        monthNumber: Int? = nil,
        days: [AttendanceDay] = [],
        total: Int? = nil,
        rollNumber: String = ""
    ) {
        self.courseId = courseId
        self.courseName = courseName
        self.session = session
        self.month = month
        self.monthNumber = monthNumber
        self.days = days
        self.total = total
        self.rollNumber = rollNumber
    }

    public var isEmpty: Bool { days.isEmpty }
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
