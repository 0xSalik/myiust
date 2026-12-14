import Foundation

public struct DashboardSnapshot: Sendable, Equatable {
    public var profile: StudentProfile
    public var services: [ServiceItem]
    public var balanceText: String
    public var lastUpdated: Date

    public init(
        profile: StudentProfile,
        services: [ServiceItem] = ServiceCatalog.all,
        balanceText: String = "",
        lastUpdated: Date = .now
    ) {
        self.profile = profile
        self.services = services
        self.balanceText = balanceText
        self.lastUpdated = lastUpdated
    }
}

/// A human-solved captcha challenge. The image is forwarded from the portal
/// untouched; nothing here attempts to read or solve it.
public struct LoginChallenge: Sendable {
    public var pageState: PageState
    public var pageURL: URL
    public var formActionURL: URL
    public var captchaImageData: Data
    public var captchaImageContentType: String
    public var captchaFieldName: String
    public var registrationFieldName: String
    public var passwordFieldName: String
    public var rememberFieldName: String?
    public var rememberValue: String?
    /// Present when the portal embeds invisible Google reCAPTCHA v3. The
    /// native form cannot generate this token; keep the browser fallback
    /// visible and explain the limitation instead of blaming the image code.
    public var recaptchaFieldName: String?
    public var submitName: String
    public var submitValue: String

    public var hasBrowserVerification: Bool {
        recaptchaFieldName != nil
    }

    public init(
        pageState: PageState,
        pageURL: URL,
        formActionURL: URL,
        captchaImageData: Data,
        captchaImageContentType: String,
        captchaFieldName: String,
        registrationFieldName: String,
        passwordFieldName: String,
        rememberFieldName: String?,
        rememberValue: String? = nil,
        recaptchaFieldName: String? = nil,
        submitName: String,
        submitValue: String
    ) {
        self.pageState = pageState
        self.pageURL = pageURL
        self.formActionURL = formActionURL
        self.captchaImageData = captchaImageData
        self.captchaImageContentType = captchaImageContentType
        self.captchaFieldName = captchaFieldName
        self.registrationFieldName = registrationFieldName
        self.passwordFieldName = passwordFieldName
        self.rememberFieldName = rememberFieldName
        self.rememberValue = rememberValue
        self.recaptchaFieldName = recaptchaFieldName
        self.submitName = submitName
        self.submitValue = submitValue
    }
}

public enum CaptchaPurpose: String, Codable, Sendable, Hashable {
    case results
    case awards
    case coursesForExam

    public var title: String {
        switch self {
        case .results: return "Results"
        case .awards: return "Awards"
        case .coursesForExam: return "Courses for Exam"
        }
    }
}

/// A captcha that guards a portal module other than sign-in. The same
/// human-forwarding rules apply: the image comes from the portal, the human
/// types the code, and a failure is never retried automatically.
public struct CaptchaChallenge: Sendable, Identifiable {
    public var id: UUID
    public var purpose: CaptchaPurpose
    public var pageState: PageState
    public var pageURL: URL
    public var formActionURL: URL
    public var imageData: Data
    public var imageContentType: String
    public var fieldName: String
    public var submitName: String
    public var submitValue: String
    /// Prefilled text inputs (for example Name/Parentage) that the browser
    /// would send along with the captcha. Values are public page data only.
    public var extraValues: [String: String]
    public var contextLabel: String?

    public init(
        id: UUID = UUID(),
        purpose: CaptchaPurpose,
        pageState: PageState,
        pageURL: URL,
        formActionURL: URL,
        imageData: Data,
        imageContentType: String,
        fieldName: String,
        submitName: String,
        submitValue: String,
        extraValues: [String: String] = [:],
        contextLabel: String? = nil
    ) {
        self.id = id
        self.purpose = purpose
        self.pageState = pageState
        self.pageURL = pageURL
        self.formActionURL = formActionURL
        self.imageData = imageData
        self.imageContentType = imageContentType
        self.fieldName = fieldName
        self.submitName = submitName
        self.submitValue = submitValue
        self.extraValues = extraValues
        self.contextLabel = contextLabel
    }
}

/// A neutral table used to display modules that the app does not model yet.
public struct PortalTable: Sendable, Equatable, Identifiable, Hashable {
    public var id: String
    public var caption: String?
    public var headers: [String]
    public var rows: [[String]]

    public init(id: String = UUID().uuidString, caption: String? = nil, headers: [String], rows: [[String]]) {
        self.id = id
        self.caption = caption
        self.headers = headers
        self.rows = rows
    }
}

public struct CaptchaSubmission: Sendable {
    public var tables: [PortalTable]
    public var message: String?

    public init(tables: [PortalTable], message: String? = nil) {
        self.tables = tables
        self.message = message
    }
}
