import Foundation

public struct StudentProfile: Codable, Sendable, Equatable {
    public var name: String
    public var parentage: String
    public var registrationNumber: String
    public var rollNumber: String
    public var programme: String
    public var batch: String
    public var semester: String
    public var email: String?
    public var phone: String?
    public var dateOfBirth: String?
    public var address: String?
    public var abcID: String?
    public var lastUpdated: Date

    public init(
        name: String,
        parentage: String,
        registrationNumber: String,
        rollNumber: String,
        programme: String,
        batch: String,
        semester: String,
        email: String? = nil,
        phone: String? = nil,
        dateOfBirth: String? = nil,
        address: String? = nil,
        abcID: String? = nil,
        lastUpdated: Date = .now
    ) {
        self.name = name
        self.parentage = parentage
        self.registrationNumber = registrationNumber
        self.rollNumber = rollNumber
        self.programme = programme
        self.batch = batch
        self.semester = semester
        self.email = email
        self.phone = phone
        self.dateOfBirth = dateOfBirth
        self.address = address
        self.abcID = abcID
        self.lastUpdated = lastUpdated
    }

    public var initials: String {
        let parts = name.split(separator: " ").prefix(2)
        return parts.compactMap(\.first).map(String.init).joined().uppercased()
    }
}
