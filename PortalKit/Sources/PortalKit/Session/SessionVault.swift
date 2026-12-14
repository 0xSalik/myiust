import Foundation
import Security

public struct StoredCredentials: Codable, Sendable, Equatable {
    public var registrationNumber: String
    public var password: String

    public init(registrationNumber: String, password: String) {
        self.registrationNumber = registrationNumber
        self.password = password
    }
}

/// Hand-written Keychain wrapper. No third-party dependency, no logging of values.
public enum KeychainStore {
    public static func set(
        _ data: Data,
        service: String,
        account: String,
        accessible: CFString = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
    ) throws {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account
        ]
        let attributes: [String: Any] = [
            kSecValueData as String: data,
            kSecAttrAccessible as String: accessible
        ]
        let status = SecItemCopyMatching(query as CFDictionary, nil)
        if status == errSecSuccess {
            let updateStatus = SecItemUpdate(query as CFDictionary, attributes as CFDictionary)
            guard updateStatus == errSecSuccess else { throw KeychainError(status: updateStatus) }
        } else if status == errSecItemNotFound {
            var insert = query
            insert.merge(attributes) { _, new in new }
            let addStatus = SecItemAdd(insert as CFDictionary, nil)
            guard addStatus == errSecSuccess else { throw KeychainError(status: addStatus) }
        } else {
            throw KeychainError(status: status)
        }
    }

    public static func get(service: String, account: String) throws -> Data? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne
        ]
        var result: CFTypeRef?
        let status = SecItemCopyMatching(query as CFDictionary, &result)
        if status == errSecItemNotFound { return nil }
        guard status == errSecSuccess else { throw KeychainError(status: status) }
        return result as? Data
    }

    public static func delete(service: String, account: String) {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account
        ]
        SecItemDelete(query as CFDictionary)
    }
}

public struct KeychainError: Error, Equatable {
    public let status: OSStatus
    public init(status: OSStatus) { self.status = status }
}

/// Owns everything secret: persisted cookies and optional credentials.
/// The vault never logs values and never writes them to the filesystem.
public actor SessionVault {
    public static let shared = SessionVault()

    private let service: String
    private let cookieAccount = "portal.cookies"
    private let credentialAccount = "portal.credentials"
    private let encoder = JSONEncoder()
    private let decoder = JSONDecoder()

    public init(service: String = "com.salikkhan.portico.portal") {
        self.service = service
        encoder.dateEncodingStrategy = .iso8601
        decoder.dateDecodingStrategy = .iso8601
    }

    public func saveCookies(_ jar: CookieJar) {
        guard let data = try? encoder.encode(jar) else { return }
        try? KeychainStore.set(data, service: service, account: cookieAccount)
    }

    public func loadCookies() -> CookieJar? {
        guard let data = try? KeychainStore.get(service: service, account: cookieAccount),
              let jar = try? decoder.decode(CookieJar.self, from: data) else {
            return nil
        }
        let migrated = jar.allCookies().map { cookie -> StoredCookie in
            guard cookie.isSessionCookie else { return cookie }
            return StoredCookie(name: cookie.name, value: cookie.value, domain: cookie.domain, path: cookie.path, expiresAt: nil, isSecure: cookie.isSecure, isHTTPOnly: cookie.isHTTPOnly, sameSite: cookie.sameSite, createdAt: cookie.createdAt, isSessionCookie: true)
        }.filter { !$0.isExpired() }
        return CookieJar(cookies: migrated, syntheticLifetime: jar.syntheticLifetime)
    }

    public func saveCredentials(_ credentials: StoredCredentials) {
        guard let data = try? encoder.encode(credentials) else { return }
        try? KeychainStore.set(
            data,
            service: service,
            account: credentialAccount,
            accessible: kSecAttrAccessibleWhenUnlockedThisDeviceOnly
        )
    }

    public func loadCredentials() -> StoredCredentials? {
        guard let data = try? KeychainStore.get(service: service, account: credentialAccount),
              let credentials = try? decoder.decode(StoredCredentials.self, from: data) else {
            return nil
        }
        return credentials
    }

    public func deleteCredentials() {
        KeychainStore.delete(service: service, account: credentialAccount)
    }

    public func deleteAll() {
        KeychainStore.delete(service: service, account: cookieAccount)
        KeychainStore.delete(service: service, account: credentialAccount)
    }
}
