import Foundation

/// How a portal service is presented in the app.
public enum ServiceBehavior: String, Codable, Sendable, Hashable {
    /// A purpose-built native screen (attendance, results, registration, fees).
    case dedicated
    /// A generic native page that mirrors the portal's read-only content.
    case nativePage
    /// A generic native form. The user fills it and Portico submits it only
    /// after an explicit confirmation.
    case nativeForm
    /// The official portal page, opened in the app's web view after a
    /// confirmation. Reserved for destructive services Portico never submits.
    case webPage
    /// A link that leaves the app.
    case external
}

/// A read-only value shown on a native portal page.
public struct PortalField: Sendable, Equatable, Hashable, Identifiable {
    public var id: String
    public var label: String
    public var value: String

    public init(id: String, label: String, value: String) {
        self.id = id
        self.label = label
        self.value = value
    }
}

/// The kind of an editable portal control.
public enum PortalControlKind: String, Codable, Sendable, Hashable {
    case text
    case number
    case date
    case time
    case email
    case phone
    case password
    case select
    case checkbox
    case radio
    case textarea
    case file
    /// A human-solved portal image code.
    case captcha

    public var isTextual: Bool {
        switch self {
        case .text, .number, .date, .time, .email, .phone, .password, .textarea, .captcha:
            return true
        case .select, .checkbox, .radio, .file:
            return false
        }
    }
}

/// One option of a select or radio group.
public struct PortalOption: Sendable, Equatable, Hashable, Identifiable {
    public var id: String { value }
    public var value: String
    public var label: String
    public var isSelected: Bool

    public init(value: String, label: String, isSelected: Bool = false) {
        self.value = value
        self.label = label
        self.isSelected = isSelected
    }
}

/// An editable control taken from the live portal form.
public struct PortalControl: Sendable, Equatable, Hashable, Identifiable {
    public var id: String
    /// The WebForms field name, used verbatim when the form is submitted.
    public var name: String
    public var label: String
    public var kind: PortalControlKind
    public var value: String
    public var options: [PortalOption]
    public var isRequired: Bool
    public var isDisabled: Bool
    public var isReadOnly: Bool
    public var maxLength: Int?
    public var placeholder: String?
    public var helpText: String?
    /// The checkbox that unlocks this field, when the portal wires one.
    public var enabledByCheckbox: String?

    public init(
        id: String,
        name: String,
        label: String,
        kind: PortalControlKind,
        value: String = "",
        options: [PortalOption] = [],
        isRequired: Bool = false,
        isDisabled: Bool = false,
        isReadOnly: Bool = false,
        maxLength: Int? = nil,
        placeholder: String? = nil,
        helpText: String? = nil,
        enabledByCheckbox: String? = nil
    ) {
        self.id = id
        self.name = name
        self.label = label
        self.kind = kind
        self.value = value
        self.options = options
        self.isRequired = isRequired
        self.isDisabled = isDisabled
        self.isReadOnly = isReadOnly
        self.maxLength = maxLength
        self.placeholder = placeholder
        self.helpText = helpText
        self.enabledByCheckbox = enabledByCheckbox
    }

    /// Radio buttons share one field name. The app sends only the chosen value.
    public var isRadio: Bool { kind == .radio }
}

/// A submit control on a portal page.
public struct PortalAction: Sendable, Equatable, Hashable, Identifiable {
    public var id: String
    public var name: String
    public var value: String
    public var label: String
    public var isPrimary: Bool

    public init(id: String, name: String, value: String, label: String, isPrimary: Bool = false) {
        self.id = id
        self.name = name
        self.value = value
        self.label = label
        self.isPrimary = isPrimary
    }
}

/// A link the portal page itself offers.
public struct PortalLink: Sendable, Equatable, Hashable, Identifiable {
    public var id: String { url }
    public var title: String
    public var url: String
    /// A document the portal serves for download, such as a PDF form.
    public var isDocument: Bool

    public init(title: String, url: String, isDocument: Bool = false) {
        self.title = title
        self.url = url
        self.isDocument = isDocument
    }
}

/// A portal page rendered natively.
///
/// The model keeps the WebForms control names and hidden state so a read-only
/// postback or a confirmed form submission is sent exactly as a browser would
/// send it. Nothing here contains credentials, cookies, or captcha answers.
public struct PortalPage: Sendable, Equatable {
    public var route: String
    public var heading: String?
    public var notices: [String]
    /// The page's own prose: instructions, guidance, and list items.
    public var content: [String]
    public var fields: [PortalField]
    public var tables: [PortalTable]
    public var controls: [PortalControl]
    public var actions: [PortalAction]
    /// Links the page offers inside its content area.
    public var links: [PortalLink]
    /// The portal's captcha image, when the page asks for a code.
    public var captchaImageURL: String?
    public var hiddenFields: [String: String]
    public var formAction: String?
    public var pageURL: URL?

    public init(
        route: String,
        heading: String? = nil,
        notices: [String] = [],
        content: [String] = [],
        fields: [PortalField] = [],
        tables: [PortalTable] = [],
        controls: [PortalControl] = [],
        actions: [PortalAction] = [],
        links: [PortalLink] = [],
        captchaImageURL: String? = nil,
        hiddenFields: [String: String] = [:],
        formAction: String? = nil,
        pageURL: URL? = nil
    ) {
        self.route = route
        self.heading = heading
        self.notices = notices
        self.content = content
        self.fields = fields
        self.tables = tables
        self.controls = controls
        self.actions = actions
        self.links = links
        self.captchaImageURL = captchaImageURL
        self.hiddenFields = hiddenFields
        self.formAction = formAction
        self.pageURL = pageURL
    }

    /// True when the page has nothing to show but its own links.
    public var isLinkMenu: Bool {
        fields.isEmpty && tables.isEmpty && controls.isEmpty && content.isEmpty && !links.isEmpty
    }

    public var hasFileUpload: Bool {
        controls.contains { $0.kind == .file }
    }

    public var hasEditableControls: Bool {
        controls.contains { $0.kind != .file }
    }

    /// A page that asks for a portal image code needs the human captcha flow.
    public var hasCaptcha: Bool {
        controls.contains { $0.kind == .captcha }
    }

    /// The value a browser would submit for the untouched form.
    public var submissionValues: [String: String] {
        var values = hiddenFields
        for control in controls {
            // A field the portal unlocks from a checkbox is sent once ticked.
            if control.isDisabled {
                guard let checkbox = control.enabledByCheckbox,
                      let ticked = controls.first(where: { $0.name == checkbox })?.value,
                      !ticked.isEmpty else { continue }
            }
            switch control.kind {
            case .checkbox:
                if control.value == "on" || control.value == "true" {
                    values[control.name] = control.value
                }
            case .radio:
                if !control.value.isEmpty {
                    values[control.name] = control.value
                }
            case .file:
                continue
            default:
                values[control.name] = control.value
            }
        }
        return values
    }
}
