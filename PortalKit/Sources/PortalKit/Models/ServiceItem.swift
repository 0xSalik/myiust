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
    /// How the service is presented in the app.
    public var behavior: ServiceBehavior
    public var systemImage: String
    public var subtitle: String?
    /// Destructive services keep the official page and the extra warning.
    public var isDestructive: Bool
    /// A short note shown under the service title.
    public var note: String?
    /// The portal's own link for this service, learned from the portal menu.
    /// It can differ from `route` because the portal adds query strings.
    public var liveRoute: String?

    public init(
        title: String,
        route: String,
        group: String,
        kind: ServiceKind = .webForm,
        behavior: ServiceBehavior? = nil,
        systemImage: String = "square.grid.2x2",
        subtitle: String? = nil,
        isDestructive: Bool = false,
        note: String? = nil,
        liveRoute: String? = nil
    ) {
        self.title = title
        self.route = route
        self.group = group
        self.kind = kind
        self.behavior = behavior ?? ServiceItem.defaultBehavior(for: kind)
        self.systemImage = systemImage
        self.subtitle = subtitle
        self.isDestructive = isDestructive
        self.note = note
        self.liveRoute = liveRoute
    }

    /// The URL the app should open for this service.
    public var resolvedRoute: String {
        liveRoute ?? route
    }

    static func defaultBehavior(for kind: ServiceKind) -> ServiceBehavior {
        switch kind {
        case .attendance, .results, .fees, .profile:
            return .dedicated
        case .external:
            return .external
        case .webForm, .fallback:
            return .webPage
        }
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
        // MARK: Registration
        ServiceItem(title: "Attendance", route: "/Services/Atnd_ViewMonthlyAttendance", group: "Registration", kind: .attendance, systemImage: "calendar.badge.clock"),
        ServiceItem(title: "Registered Courses", route: "/Services/RegistrationDetails", group: "Registration", kind: .webForm, behavior: .dedicated, systemImage: "list.bullet.rectangle"),
        ServiceItem(title: "Semester Registration", route: "/Services/RegistrationForm", group: "Registration", kind: .webForm, behavior: .nativeForm, systemImage: "checkmark.seal", note: "Submits the portal's registration form after your confirmation."),
        ServiceItem(title: "Re-Registration", route: "/Services/ReRegistration", group: "Registration", kind: .webForm, behavior: .nativeForm, systemImage: "arrow.clockwise.circle"),
        ServiceItem(title: "View Lecture Plan", route: "/Services/ls-view-lecture-plan", group: "Registration", kind: .webForm, behavior: .nativePage, systemImage: "book"),
        ServiceItem(title: "Acknowledge Lectures", route: "/Services/ls-acknowledge-lecture-plan", group: "Registration", kind: .webForm, behavior: .nativeForm, systemImage: "checkmark.circle"),
        ServiceItem(title: "E-Content", route: "https://iust.ac.in/Index/E-Contents.aspx", group: "Registration", kind: .external, systemImage: "safari"),

        // MARK: Examination
        ServiceItem(title: "Results", route: "/Services/Results", group: "Examination", kind: .results, systemImage: "chart.bar.doc.horizontal"),
        ServiceItem(title: "Awards", route: "/Services/Awards", group: "Examination", kind: .webForm, behavior: .dedicated, systemImage: "rosette"),
        ServiceItem(title: "Re-Evaluation Form", route: "/Services/ReEvaluationNew", group: "Examination", kind: .webForm, behavior: .nativeForm, systemImage: "doc.text.magnifyingglass"),
        ServiceItem(title: "Courses for Exam", route: "/Services/CoursesForExam", group: "Examination", kind: .webForm, behavior: .dedicated, systemImage: "checklist"),

        // MARK: Facilities
        ServiceItem(title: "Transport Apply", route: "/Services/TransportApplication", group: "Facilities", kind: .webForm, behavior: .nativeForm, systemImage: "bus"),
        ServiceItem(title: "Transport Consent", route: "/Services/TransportConsentForm", group: "Facilities", kind: .webForm, behavior: .nativeForm, systemImage: "signature"),
        ServiceItem(title: "Route Change", route: "/Services/TransportRouteChangeForm", group: "Facilities", kind: .webForm, behavior: .nativeForm, systemImage: "arrow.triangle.swap"),
        ServiceItem(title: "Cancel Bus", route: "/Services/TransportCancelForm", group: "Facilities", kind: .webForm, behavior: .webPage, systemImage: "xmark.circle", isDestructive: true, note: "Destructive. Opens the official page with a warning; Portico never submits it."),
        ServiceItem(title: "Hostel Apply", route: "/Services/HostelApplicationForm", group: "Facilities", kind: .webForm, behavior: .nativeForm, systemImage: "building.2"),
        ServiceItem(title: "Hostel Consent", route: "/Services/HostelConsentform", group: "Facilities", kind: .webForm, behavior: .nativeForm, systemImage: "signature"),
        ServiceItem(title: "Cancel Hostel", route: "/Services/HostelCancelForm", group: "Facilities", kind: .webForm, behavior: .webPage, systemImage: "xmark.circle", isDestructive: true, note: "Destructive. Opens the official page with a warning; Portico never submits it."),
        ServiceItem(title: "Library Membership", route: "/Services/LibraryMembershipApply", group: "Facilities", kind: .webForm, behavior: .nativeForm, systemImage: "books.vertical"),
        ServiceItem(title: "Reprint Membership", route: "/Services/LibraryMembershipReprint", group: "Facilities", kind: .webForm, behavior: .nativeForm, systemImage: "printer"),
        ServiceItem(title: "Vehicle Pass", route: "/Services/VehicleParking", group: "Facilities", kind: .webForm, behavior: .nativeForm, systemImage: "car"),

        // MARK: Payment
        ServiceItem(title: "Pending Dues", route: "/Services/AccountDetails", group: "Payment", kind: .fees, systemImage: "indianrupeesign.circle"),
        ServiceItem(title: "Fee Receipts", route: "/Services/PaymentReceipt", group: "Payment", kind: .fees, systemImage: "doc.text"),
        ServiceItem(title: "Security Deposit", route: "/Services/StudentBankAccountDetails", group: "Payment", kind: .webForm, behavior: .nativePage, systemImage: "banknote"),

        // MARK: Feedback
        ServiceItem(title: "Student Feedback", route: "/Services/StudentFeedbackForm", group: "Feedback", kind: .webForm, behavior: .nativeForm, systemImage: "bubble.left.and.bubble.right"),
        ServiceItem(title: "Feedback Questionnaire", route: "https://studentservice.iust.ac.in/Services/Downloads/FeedbackStudent_2025.pdf", group: "Feedback", kind: .external, systemImage: "doc.richtext", subtitle: "PDF from the portal"),

        // MARK: Grievances
        ServiceItem(title: "Compose Grievance", route: "/Services/GrievanceCompose", group: "Grievances", kind: .webForm, behavior: .nativeForm, systemImage: "square.and.pencil"),
        ServiceItem(title: "Grievance Inbox", route: "/Services/GrievanceRedressal", group: "Grievances", kind: .webForm, behavior: .nativePage, systemImage: "tray"),

        // MARK: Student
        ServiceItem(title: "NSS Membership", route: "/Services/nss-membership-apply", group: "Student", kind: .webForm, behavior: .nativeForm, systemImage: "person.3"),
        ServiceItem(title: "Research", route: "/Services/RS_ResearchDefault.aspx", group: "Student", kind: .webForm, behavior: .nativePage, systemImage: "atom", note: "Only enabled for research scholars."),
        ServiceItem(title: "Student Aid Fund", route: "/Services/AID_StudentAidFundInstruction", group: "Student", kind: .webForm, behavior: .nativePage, systemImage: "heart.text.square"),
        ServiceItem(title: "Academic Bank of Credits", route: "/Services/Abc", group: "Student", kind: .webForm, behavior: .nativePage, systemImage: "building.columns"),
        ServiceItem(title: "Particular Correction", route: "/Services/NameChange", group: "Student", kind: .webForm, behavior: .nativeForm, systemImage: "pencil.and.list.clipboard"),
        ServiceItem(title: "PAN Details", route: "/Services/PANDetails", group: "Student", kind: .webForm, behavior: .nativePage, systemImage: "person.text.rectangle"),
        ServiceItem(title: "Examination", route: "/Services/Examination", group: "Student", kind: .webForm, behavior: .nativePage, systemImage: "graduationcap"),

        // MARK: Account
        ServiceItem(title: "Change Password", route: "/Account/ManagePassword", group: "Account", kind: .webForm, behavior: .nativeForm, systemImage: "key", note: "Submits the portal's password form after your confirmation."),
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

    /// Matches the catalog with the portal's own menu.
    ///
    /// The portal's links can carry query strings the catalog does not know
    /// about, and the portal can offer services the catalog has not seen. The
    /// catalog keeps its presentation; the menu supplies the real address.
    public static func resolved(with menu: [PortalMenuItem], baseURL: URL) -> [ServiceItem] {
        var items = all
        var used = Set<String>()

        for index in items.indices {
            guard let match = menuMatch(for: items[index], in: menu) else { continue }
            used.insert(match.href)
            if let absolute = DOM.absoluteURL(match.href, relativeTo: baseURL) {
                items[index].liveRoute = absolute.absoluteString
            }
        }

        for entry in menu where !used.contains(entry.href) {
            guard !entry.isExternal else { continue }
            guard let absolute = DOM.absoluteURL(entry.href, relativeTo: baseURL) else { continue }
            let destructive = entry.title.lowercased().contains("cancel")
            items.append(
                ServiceItem(
                    title: entry.title,
                    route: absolute.absoluteString,
                    group: catalogGroup(for: entry.group),
                    kind: .webForm,
                    behavior: destructive ? .webPage : .nativePage,
                    systemImage: destructive ? "xmark.circle" : "square.grid.2x2",
                    isDestructive: destructive
                )
            )
        }
        return items
    }

    /// Portal captions that differ from the catalog's own wording.
    private static let menuAliases: [String: [String]] = [
        "Transport Apply": ["Apply New"],
        "Hostel Apply": ["Apply New"],
        "Transport Consent": ["Consent Form"],
        "Hostel Consent": ["Consent Form"],
        "Library Membership": ["Library Membership Form"],
        "Reprint Membership": ["Reprint Membership Form"],
        "Student Feedback": ["FeedBack", "Feedback"],
        "Grievance Inbox": ["Grievance Redressal"],
        "Fee Receipts": ["Receipts", "Download Fee Receipt"]
    ]

    private static func menuMatch(for item: ServiceItem, in menu: [PortalMenuItem]) -> PortalMenuItem? {
        let aliases = menuAliases[item.title] ?? []
        let candidates = menu.filter { entry in
            if entry.title.compare(item.title, options: [.caseInsensitive, .diacriticInsensitive]) == .orderedSame {
                return true
            }
            return aliases.contains {
                entry.title.compare($0, options: [.caseInsensitive, .diacriticInsensitive]) == .orderedSame
            }
        }
        guard !candidates.isEmpty else { return nil }
        guard candidates.count > 1 else { return candidates[0] }

        // Two services can share a caption ("Apply New"). The menu's group
        // then decides which one the catalog means.
        let words = item.title.lowercased().split(separator: " ").map(String.init)
        return candidates.first { entry in
            let group = entry.group.lowercased()
            return words.contains { $0.count > 3 && group.contains($0) }
        } ?? candidates[0]
    }

    /// Keeps a menu group inside the app's own group list when it matches.
    private static func catalogGroup(for menuGroup: String) -> String {
        let segments = menuGroup
            .components(separatedBy: "·")
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
        // The more specific segment wins, for example "Grievances".
        for segment in segments.reversed() where groups.contains(segment) {
            return segment
        }
        for segment in segments where groups.contains(segment) {
            return segment
        }
        return segments.first ?? menuGroup
    }
}
