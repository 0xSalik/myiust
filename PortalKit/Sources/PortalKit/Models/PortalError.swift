import Foundation

/// Every failure the portal layer can surface to the UI.
/// Messages are deliberately non-personal so they are safe to log.
public enum PortalError: Error, LocalizedError, Equatable, Sendable {
    case sessionExpired
    case notAuthenticated
    case invalidCredentials
    case captchaRequired
    case captchaIncorrect
    case browserVerificationRequired
    case accountLocked
    case portalUnavailable(String?)
    /// The portal temporarily blocks a client that asks too quickly.
    case rateLimited(until: Date?)
    case parse(page: String, reason: String)
    case network(String)
    case http(Int)
    case unsupported(String)

    public var errorDescription: String? {
        switch self {
        case .sessionExpired:
            return "Your session ended. Sign in to refresh."
        case .notAuthenticated:
            return "Sign in to continue."
        case .invalidCredentials:
            return "Incorrect registration number or password."
        case .captchaRequired:
            return "Enter the code shown in the image."
        case .captchaIncorrect:
            return "That code was not accepted. Try the new code, or use the portal sign-in page if it keeps failing."
        case .browserVerificationRequired:
            return "MyIUST could not complete the portal's invisible Google browser check. Use the portal sign-in page, or try signing in again."
        case .accountLocked:
            return "This account is locked. Contact the university office."
        case .portalUnavailable(let detail):
            return detail ?? "The portal is unavailable right now."
        case .rateLimited(let until):
            if let until {
                let minutes = max(1, Int(until.timeIntervalSinceNow / 60.rounded(.up)))
                return "The portal is limiting requests right now. Try again in about \(minutes) minute\(minutes == 1 ? "" : "s"). Nothing was submitted."
            }
            return "The portal is limiting requests right now. Wait a few minutes and try again. Nothing was submitted."
        case .parse(let page, _):
            return "Could not read the \(page) page. The portal may have changed."
        case .network:
            return "Could not reach the portal. Check your connection."
        case .http(let code):
            return "The portal returned an error (\(code))."
        case .unsupported(let feature):
            return "\(feature) is not available in the app yet."
        }
    }

    /// Safe to show in diagnostics; never includes response bodies or personal data.
    public var diagnosticCode: String {
        switch self {
        case .sessionExpired: return "session-expired"
        case .notAuthenticated: return "not-authenticated"
        case .invalidCredentials: return "invalid-credentials"
        case .captchaRequired: return "captcha-required"
        case .captchaIncorrect: return "captcha-incorrect"
        case .browserVerificationRequired: return "browser-verification-required"
        case .accountLocked: return "account-locked"
        case .portalUnavailable: return "portal-unavailable"
        case .rateLimited: return "rate-limited"
        case .parse(let page, let reason): return "parse:\(page):\(reason)"
        case .network: return "network"
        case .http(let code): return "http:\(code)"
        case .unsupported(let feature): return "unsupported:\(feature)"
        }
    }
}
