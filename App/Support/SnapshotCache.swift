import Foundation
import SwiftData
import PortalKit

@Model
final class CachedSnapshot {
    @Attribute(.unique) var key: String
    var payload: Data
    var updatedAt: Date

    init(key: String, payload: Data, updatedAt: Date = .now) {
        self.key = key
        self.payload = payload
        self.updatedAt = updatedAt
    }
}

/// On-device cache of read-only portal snapshots. Cookies, credentials,
/// captcha images, and raw HTML are never stored here.
@MainActor
final class SnapshotCache {
    private let container: ModelContainer
    private let context: ModelContext
    private let encoder: JSONEncoder
    private let decoder: JSONDecoder

    init() throws {
        let schema = Schema([CachedSnapshot.self])
        let configuration = ModelConfiguration("PorticoCache", schema: schema)
        container = try ModelContainer(for: schema, configurations: [configuration])
        context = ModelContext(container)
        encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .iso8601
        decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
    }

    func save<T: Encodable>(_ value: T, key: String) {
        guard let data = try? encoder.encode(value) else { return }
        if let existing = record(for: key) {
            existing.payload = data
            existing.updatedAt = .now
        } else {
            context.insert(CachedSnapshot(key: key, payload: data))
        }
        try? context.save()
    }

    func load<T: Decodable>(_ type: T.Type, key: String) -> T? {
        guard let record = record(for: key),
              let value = try? decoder.decode(type, from: record.payload) else {
            return nil
        }
        return value
    }

    private func record(for key: String) -> CachedSnapshot? {
        guard let records = try? context.fetch(FetchDescriptor<CachedSnapshot>()) else {
            return nil
        }
        return records.first { $0.key == key }
    }

    func clear() {
        guard let records = try? context.fetch(FetchDescriptor<CachedSnapshot>()) else { return }
        for record in records { context.delete(record) }
        try? context.save()
    }
}
