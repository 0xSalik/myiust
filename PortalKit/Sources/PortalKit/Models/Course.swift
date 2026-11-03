import Foundation

public struct Course: Codable, Sendable, Equatable, Hashable, Identifiable {
    public var id: String
    public var name: String

    public init(id: String, name: String) {
        self.id = id
        self.name = name
    }
}

public struct RegisteredCourse: Codable, Sendable, Equatable, Hashable, Identifiable {
    public var id: String { code }
    public var code: String
    public var title: String
    public var semester: String
    public var credits: Double
    public var kind: String

    public init(code: String, title: String, semester: String, credits: Double, kind: String) {
        self.code = code
        self.title = title
        self.semester = semester
        self.credits = credits
        self.kind = kind
    }
}

public struct RegistrationSnapshot: Codable, Sendable, Equatable {
    public var session: String
    public var registrationNumber: String
    public var name: String
    public var parentage: String
    public var programme: String
    public var batch: String
    public var rollNumber: String
    public var courses: [RegisteredCourse]
    public var lastUpdated: Date

    public init(
        session: String,
        registrationNumber: String,
        name: String,
        parentage: String,
        programme: String,
        batch: String,
        rollNumber: String,
        courses: [RegisteredCourse],
        lastUpdated: Date = .now
    ) {
        self.session = session
        self.registrationNumber = registrationNumber
        self.name = name
        self.parentage = parentage
        self.programme = programme
        self.batch = batch
        self.rollNumber = rollNumber
        self.courses = courses
        self.lastUpdated = lastUpdated
    }
}
