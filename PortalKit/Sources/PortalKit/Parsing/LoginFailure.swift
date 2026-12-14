import Foundation

/// Turns the portal's generic validation text into a precise, non-personal
/// reason. The live login page uses the same “code” wording for an empty image
/// code and for a rejected one, so the distinction is intentionally cautious.
public enum LoginFailure {
    public static func classify(
        messages: [String],
        hasBrowserVerification: Bool,
        statusCode: Int
    ) -> PortalError {
        if statusCode >= 500 {
            return .portalUnavailable("The portal is busy. Try again in a moment.")
        }

        let text = messages.joined(separator: " ").lowercased()
        if text.contains("recaptcha") || text.contains("robot") || text.contains("browser verification") {
            return .browserVerificationRequired
        }
        if text.contains("lock") || text.contains("disabled") || text.contains("blocked") {
            return .accountLocked
        }
        if text.contains("verification code")
            || text.contains("capcha")
            || text.contains("captcha")
            || text.contains("code field")
            || text.contains("enter code") {
            return .captchaIncorrect
        }
        if text.contains("password")
            || text.contains("registration")
            || text.contains("credentials")
            || text.contains("login failed")
            || text.contains("invalid login attempt") {
            return .invalidCredentials
        }

        // The portal embeds invisible reCAPTCHA v3 on the login page. If it
        // returns the form without an explicit message, browser verification
        // is the only remaining explanation we can state honestly.
        if hasBrowserVerification {
            return .browserVerificationRequired
        }
        return .portalUnavailable("The portal did not accept the sign-in. Try the portal sign-in page.")
    }
}
