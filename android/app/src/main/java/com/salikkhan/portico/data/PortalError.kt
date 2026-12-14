package com.salikkhan.portico.data

/**
 * Every failure the portal layer can surface to the UI. Messages deliberately
 * contain no response bodies, credentials, cookies, or personal data.
 */
sealed class PortalError(message: String) : Exception(message) {
    data object SessionExpired : PortalError("Your session ended. Sign in to refresh.")
    data object NotAuthenticated : PortalError("Sign in to continue.")
    data object InvalidCredentials : PortalError("Incorrect registration number or password.")
    data object CaptchaRequired : PortalError("Enter the code shown in the image.")
    data object CaptchaIncorrect : PortalError(
        "That code was not accepted. Try the new code, or use the portal sign-in page if it keeps failing.",
    )
    data object BrowserVerificationRequired : PortalError(
        "MyIUST could not complete the portal's invisible Google browser check. Use the portal sign-in page, or try signing in again.",
    )
    data object AccountLocked : PortalError("This account is locked. Contact the university office.")
    data class PortalUnavailable(val detail: String? = null) :
        PortalError(detail ?: "The portal is unavailable right now.")
    data class Parse(val page: String, val reason: String) :
        PortalError("Could not read the $page page. The portal may have changed.")
    data class Network(val detail: String? = null) :
        PortalError(detail ?: "Could not reach the portal. Check your connection.")
    data class Http(val code: Int) : PortalError("The portal returned an error ($code).")
    data class Unsupported(val feature: String) : PortalError("$feature is not available in the app yet.")

    /** The portal temporarily blocks a client that asks too quickly. */
    data class RateLimited(val untilMillis: Long? = null) : PortalError(message(untilMillis)) {
        companion object {
            private fun message(untilMillis: Long?): String {
                if (untilMillis == null) {
                    return "The portal is limiting requests right now. Wait a few minutes and try again. Nothing was submitted."
                }
                val minutes = maxOf(1, Math.ceil((untilMillis - System.currentTimeMillis()) / 60000.0).toInt())
                val plural = if (minutes == 1) "" else "s"
                return "The portal is limiting requests right now. Try again in about $minutes minute$plural. Nothing was submitted."
            }
        }
    }

    val diagnosticCode: String
        get() = when (this) {
            SessionExpired -> "session-expired"
            NotAuthenticated -> "not-authenticated"
            InvalidCredentials -> "invalid-credentials"
            CaptchaRequired -> "captcha-required"
            CaptchaIncorrect -> "captcha-incorrect"
            BrowserVerificationRequired -> "browser-verification-required"
            AccountLocked -> "account-locked"
            is PortalUnavailable -> "portal-unavailable"
            is Parse -> "parse:$page:$reason"
            is Network -> "network"
            is Http -> "http:$code"
            is RateLimited -> "rate-limited"
            is Unsupported -> "unsupported:$feature"
        }
}
