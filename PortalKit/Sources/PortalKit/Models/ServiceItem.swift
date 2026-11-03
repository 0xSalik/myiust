import Foundation

public enum ServiceKind: String, Codable, Sendable, Hashable {
    case attendance
    case results
    case fees
    case profile
    case webForm
    case external
    case fallback
}

public struct ServiceItem: Identifiable, Codable, Sendable, Hashable {
    public var id: String { route.isEmpty ? title : route }
    public var title: String
    public var route: String
    public var group: String
    public var kind: ServiceKind
    public var systemImage: String
    public var subtitle: String?

    public init(
        title: String,
        route: String,
        group: String,
        kind: ServiceKind = .webForm,
        systemImage: String = "square.grid.2x2",
        subtitle: String? = nil
    ) {
        self.title = title
        self.route = route
        self.group = group
        self.kind = kind
        self.systemImage = systemImage
        self.subtitle = subtitle
    }
}

public enum ServiceCatalog {
    public static let groups = [
        "Registration",
        "Examination",
        "Facilities",
        "Payment",
        "Feedback",
        "Grievances",
        "Student",
        "Account"
    ]

    public static let all: [ServiceItem] = [
        ServiceItem(title: "Attendance", route: "/Services/Atnd_ViewMonthlyAttendance", group: "Registration", kind: .attendance, systemImage: "calendar.badge.clock"),
        ServiceItem(title: "Registered Courses", route: "/Services/RegistrationDetails", group: "Registration", kind: .webForm, systemImage: "list.bullet.rectangle"),
        ServiceItem(title: "Semester Registration", route: "/Services/RegistrationForm", group: "Registration", kind: .webForm, systemImage: "checkmark.seal"),
        ServiceItem(title: "Re-Registration", route: "/Services/ReRegistration", group: "Registration", kind: .webForm, systemImage: "arrow.clockwise.circle"),
        ServiceItem(title: "View Lecture Plan", route: "/Services/ls-view-lecture-plan", group: "Registration", kind: .webForm, systemImage: "book"),
        ServiceItem(title: "Acknowledge Lectures", route: "/Services/ls-acknowledge-lecture-plan", group: "Registration", kind: .webForm, systemImage: "checkmark.circle"),
        ServiceItem(title: "E-Content", route: "https://iust.ac.in/Index/E-Contents.aspx", group: "Registration", kind: .external, systemImage: "safari"),

        ServiceItem(title: "Results", route: "/Services/Results", group: "Examination", kind: .results, systemImage: "chart.bar.doc.horizontal"),
        ServiceItem(title: "Awards", route: "/Services/Awards", group: "Examination", kind: .webForm, systemImage: "rosette"),
        ServiceItem(title: "Re-Evaluation Form", route: "/Services/ReEvaluationNew", group: "Examination", kind: .webForm, systemImage: "doc.text.magnifyingglass"),
        ServiceItem(title: "Courses for Exam", route: "/Services/CoursesForExam", group: "Examination", kind: .webForm, systemImage: "checklist"),

        ServiceItem(title: "Transport Apply", route: "/Services/TransportApplication", group: "Facilities", kind: .webForm, systemImage: "bus"),
        ServiceItem(title: "Transport Consent", route: "/Services/TransportConsentForm", group: "Facilities", kind: .webForm, systemImage: "signature"),
        ServiceItem(title: "Route Change", route: "/Services/TransportRouteChangeForm", group: "Facilities", kind: .webForm, systemImage: "arrow.triangle.swap"),
        ServiceItem(title: "Cancel Bus", route: "/Services/TransportCancelForm", group: "Facilities", kind: .webForm, systemImage: "xmark.circle"),
        ServiceItem(title: "Hostel Apply", route: "/Services/HostelApplicationForm", group: "Facilities", kind: .webForm, systemImage: "building.2"),
        ServiceItem(title: "Hostel Consent", route: "/Services/HostelConsentform", group: "Facilities", kind: .webForm, systemImage: "signature"),
        ServiceItem(title: "Cancel Hostel", route: "/Services/HostelCancelForm", group: "Facilities", kind: .webForm, systemImage: "xmark.circle"),
        ServiceItem(title: "Library Membership", route: "/Services/LibraryMembershipApply", group: "Facilities", kind: .webForm, systemImage: "books.vertical"),
        ServiceItem(title: "Reprint Membership", route: "/Services/LibraryMembershipReprint", group: "Facilities", kind: .webForm, systemImage: "printer"),
        ServiceItem(title: "Vehicle Pass", route: "/Services/VehicleParking", group: "Facilities", kind: .webForm, systemImage: "car"),

        ServiceItem(title: "Pending Dues", route: "/Services/AccountDetails", group: "Payment", kind: .fees, systemImage: "indianrupeesign.circle"),
        ServiceItem(title: "Fee Receipts", route: "/Services/PaymentReceipt", group: "Payment", kind: .fees, systemImage: "doc.text"),
        ServiceItem(title: "Security Deposit", route: "/Services/StudentBankAccountDetails", group: "Payment", kind: .webForm, systemImage: "banknote"),

        ServiceItem(title: "Student Feedback", route: "/Services/StudentFeedbackForm", group: "Feedback", kind: .webForm, systemImage: "bubble.left.and.bubble.right"),
        ServiceItem(title: "Feedback Questionnaire", route: "/Services/Downloads/FeedbackStudent_2025.pdf", group: "Feedback", kind: .external, systemImage: "doc.richtext"),

        ServiceItem(title: "Compose Grievance", route: "/Services/GrievanceCompose", group: "Grievances", kind: .webForm, systemImage: "square.and.pencil"),
        ServiceItem(title: "Grievance Inbox", route: "/Services/GrievanceRedressal", group: "Grievances", kind: .webForm, systemImage: "tray"),

        ServiceItem(title: "NSS Membership", route: "/Services/nss-membership-apply", group: "Student", kind: .webForm, systemImage: "person.3"),
        ServiceItem(title: "Research", route: "/Services/RS_ResearchDefault", group: "Student", kind: .webForm, systemImage: "atom"),
        ServiceItem(title: "Student Aid Fund", route: "/Services/AID_StudentAidFundInstruction", group: "Student", kind: .webForm, systemImage: "heart.text.square"),
        ServiceItem(title: "Academic Bank of Credits", route: "/Services/Abc", group: "Student", kind: .webForm, systemImage: "building.columns"),
        ServiceItem(title: "Particular Correction", route: "/Services/NameChange", group: "Student", kind: .webForm, systemImage: "pencil.and.list.clipboard"),
        ServiceItem(title: "PAN Details", route: "/Services/PANDetails", group: "Student", kind: .webForm, systemImage: "person.text.rectangle"),
        ServiceItem(title: "Examination", route: "/Services/Examination", group: "Student", kind: .webForm, systemImage: "graduationcap"),

        ServiceItem(title: "Change Password", route: "/Account/ManagePassword", group: "Account", kind: .webForm, systemImage: "key"),
        ServiceItem(title: "Profile", route: "portico://profile", group: "Account", kind: .profile, systemImage: "person.crop.circle")
    ]

    public static func grouped() -> [(group: String, items: [ServiceItem])] {
        groups.compactMap { group in
            let items = all.filter { $0.group == group }
            return items.isEmpty ? nil : (group, items)
        }
    }

    public static func item(for route: String) -> ServiceItem? {
        all.first { $0.route == route }
    }
}
