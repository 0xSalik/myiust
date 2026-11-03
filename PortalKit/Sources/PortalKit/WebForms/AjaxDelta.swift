import Foundation

public struct AjaxDeltaSegment: Sendable, Equatable {
    public var type: String
    public var id: String
    public var content: String

    public init(type: String, id: String, content: String) {
        self.type = type
        self.id = id
        self.content = content
    }
}

/// Parser for the MicrosoftAjax partial-rendering wire format:
/// `<length>|<type>|<id>|<content>|`.
public struct AjaxDelta: Sendable, Equatable {
    public var segments: [AjaxDeltaSegment]
    public var version4: Bool

    public init(segments: [AjaxDeltaSegment]) {
        self.segments = segments
        self.version4 = segments.first(where: { $0.type == "#" })
            .flatMap { Double($0.content) }.map { $0 >= 4 } ?? false
    }

    public var updatePanels: [AjaxDeltaSegment] {
        segments.filter { $0.type == "updatePanel" }
    }

    public var hiddenFields: [String: String] {
        var result: [String: String] = [:]
        for segment in segments where segment.type == "hiddenField" {
            result[segment.id] = segment.content
        }
        return result
    }

    public var pageRedirect: String? {
        segments.first { $0.type == "pageRedirect" }?.content
    }

    public var pageTitle: String? {
        segments.first { $0.type == "pageTitle" }?.content
    }

    public var formAction: String? {
        segments.first { $0.type == "formAction" }?.content
    }

    public var errorMessage: String? {
        segments.first { $0.type == "asyncPostBackError" }?.content
    }

    public var panelHTML: String? {
        updatePanels.first?.content
    }

    public func mergingHiddenFields(into state: PageState) -> PageState {
        state.merging(hiddenFields: hiddenFields)
    }

    public static func parse(_ text: String) throws -> AjaxDelta {
        var segments: [AjaxDeltaSegment] = []
        var index = text.startIndex

        while index < text.endIndex {
            guard let lengthPipe = text[index...].firstIndex(of: "|") else { break }
            let lengthString = String(text[index..<lengthPipe])
            guard let length = Int(lengthString), length >= 0 else {
                throw PortalError.parse(page: "ajax-delta", reason: "invalid length")
            }
            var cursor = text.index(after: lengthPipe)

            guard let typePipe = text[cursor...].firstIndex(of: "|") else {
                throw PortalError.parse(page: "ajax-delta", reason: "missing type")
            }
            let type = String(text[cursor..<typePipe])
            cursor = text.index(after: typePipe)

            guard let idPipe = text[cursor...].firstIndex(of: "|") else {
                throw PortalError.parse(page: "ajax-delta", reason: "missing id")
            }
            let id = String(text[cursor..<idPipe])
            cursor = text.index(after: idPipe)

            guard let contentEnd = text.index(cursor, offsetBy: length, limitedBy: text.endIndex) else {
                throw PortalError.parse(page: "ajax-delta", reason: "content overrun")
            }
            let content = String(text[cursor..<contentEnd])
            guard contentEnd < text.endIndex, text[contentEnd] == "|" else {
                throw PortalError.parse(page: "ajax-delta", reason: "missing terminator")
            }
            segments.append(AjaxDeltaSegment(type: type, id: id, content: content))
            index = text.index(after: contentEnd)
        }

        guard !segments.isEmpty || text.isEmpty else {
            throw PortalError.parse(page: "ajax-delta", reason: "empty")
        }
        return AjaxDelta(segments: segments)
    }
}
