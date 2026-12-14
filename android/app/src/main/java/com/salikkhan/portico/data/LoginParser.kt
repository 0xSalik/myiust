package com.salikkhan.portico.data

import org.jsoup.nodes.Element

data class LoginPage(
    val pageState: PageState,
    val pageURL: String,
    val formActionURL: String,
    val captchaURL: String?,
    val captchaFieldName: String,
    val registrationFieldName: String,
    val passwordFieldName: String,
    val rememberFieldName: String?,
    val rememberValue: String? = null,
    val recaptchaFieldName: String?,
    val submitName: String,
    val submitValue: String,
    val validationMessages: List<String> = emptyList(),
)

object LoginParser {
    fun parse(html: String, pageURL: String): LoginPage {
        val document = DOM.document(html)
        val state = PageState.extract(html, pageURL)
        val actionURL = state.absoluteActionURL().ifEmpty { pageURL }
        val inputs = DOM.select(document, "form input")

        fun named(needles: List<String>): Element? = inputs.firstOrNull { input ->
            val name = DOM.attr(input, "name")
            needles.any { name.contains(it, ignoreCase = true) }
        }

        val registration = named(listOf("RegistrationNumber"))
            ?: throw PortalError.Parse("login", "registration field")
        val password = named(listOf("Password"))
            ?: throw PortalError.Parse("login", "password field")
        val captcha = named(listOf("Capcha", "Captcha"))
            ?: throw PortalError.Parse("login", "captcha field")

        val submits = DOM.select(document, "form input[type=submit]")
        val submit = submits.firstOrNull { DOM.attr(it, "value").contains("log in", ignoreCase = true) }
            ?: submits.firstOrNull()
            ?: throw PortalError.Parse("login", "submit button")

        val captchaImage = DOM.select(document, "img").firstOrNull { image ->
            DOM.attr(image, "src").lowercase().contains("capcha") ||
                DOM.attr(image, "id").lowercase().contains("image1")
        }
        val captchaURL = captchaImage?.let {
            DOM.absoluteURL(DOM.attr(it, "src"), pageURL)
        }
        val remember = named(listOf("RememberMe"))
        val recaptcha = inputs.firstOrNull {
            DOM.attr(it, "name").equals("g-recaptcha-response", ignoreCase = true)
        }

        return LoginPage(
            pageState = state,
            pageURL = pageURL,
            formActionURL = actionURL,
            captchaURL = captchaURL,
            captchaFieldName = DOM.attr(captcha, "name"),
            registrationFieldName = DOM.attr(registration, "name"),
            passwordFieldName = DOM.attr(password, "name"),
            rememberFieldName = remember?.let { DOM.attr(it, "name") },
            rememberValue = remember?.let { DOM.attr(it, "value") },
            recaptchaFieldName = recaptcha?.let { DOM.attr(it, "name") },
            submitName = DOM.attr(submit, "name"),
            submitValue = DOM.attr(submit, "value").ifEmpty { "Log in" },
            validationMessages = validationMessages(document),
        )
    }

    fun validationMessages(html: String): List<String> = validationMessages(DOM.document(html))

    private fun validationMessages(document: org.jsoup.nodes.Document): List<String> {
        val selectors = listOf(
            ".field-validation-error",
            ".field-validation-valid",
            ".validation-summary-errors li",
            ".validation-summary-errors",
            ".alert-danger",
            ".text-danger",
        )
        val seen = mutableSetOf<String>()
        val result = mutableListOf<String>()
        for (selector in selectors) {
            for (element in DOM.select(document, selector)) {
                val message = DOM.normalized(DOM.text(element))
                if (message.isNotEmpty() && seen.add(message)) result.add(message)
            }
        }
        return result
    }

    fun hasPasswordField(html: String): Boolean {
        val lower = html.lowercase()
        return lower.contains("maincontent_password") && lower.contains("maincontent_capcha")
    }
}

object LoginFailure {
    fun classify(messages: List<String>, hasBrowserVerification: Boolean, statusCode: Int): PortalError {
        if (statusCode >= 500) return PortalError.PortalUnavailable("The portal is busy. Try again in a moment.")
        val text = messages.joinToString(" ").lowercase()
        if (text.contains("recaptcha") || text.contains("robot") || text.contains("browser verification")) {
            return PortalError.BrowserVerificationRequired
        }
        if (text.contains("lock") || text.contains("disabled") || text.contains("blocked")) {
            return PortalError.AccountLocked
        }
        if (text.contains("verification code") || text.contains("capcha") || text.contains("captcha") ||
            text.contains("code field") || text.contains("enter code")
        ) {
            return PortalError.CaptchaIncorrect
        }
        if (text.contains("password") || text.contains("registration") ||
            text.contains("credentials") || text.contains("login failed") ||
            text.contains("invalid login attempt")
        ) {
            return PortalError.InvalidCredentials
        }
        if (hasBrowserVerification) return PortalError.BrowserVerificationRequired
        return PortalError.PortalUnavailable("The portal did not accept the sign-in. Try the portal sign-in page.")
    }
}

data class CaptchaForm(
    val pageState: PageState,
    val pageURL: String,
    val formActionURL: String,
    val imageURL: String,
    val fieldName: String,
    val submitName: String,
    val submitValue: String,
    val extraValues: Map<String, String> = emptyMap(),
    val contextLabel: String? = null,
)

object CaptchaFormParser {
    fun parse(html: String, pageURL: String, contextLabel: String? = null): CaptchaForm {
        val document = DOM.document(html)
        val state = PageState.extract(html, pageURL)
        val actionURL = state.absoluteActionURL().ifEmpty { pageURL }

        val captchaInput = DOM.select(document, "form input").firstOrNull { input ->
            val name = DOM.attr(input, "name").lowercase()
            val id = DOM.attr(input, "id").lowercase()
            name.contains("capcha") || name.contains("captcha") ||
                id.contains("capcha") || id.contains("captcha")
        } ?: throw PortalError.CaptchaRequired

        val image = DOM.select(document, "img").firstOrNull { image ->
            val src = DOM.attr(image, "src").lowercase()
            src.contains("capcha") || src.contains("captcha") ||
                DOM.attr(image, "id").lowercase().contains("image1")
        } ?: throw PortalError.CaptchaRequired
        val imageURL = DOM.absoluteURL(DOM.attr(image, "src"), pageURL)
            ?: throw PortalError.CaptchaRequired

        val submits = DOM.select(document, "form input[type=submit]")
        val submit = submits.firstOrNull { input ->
            val name = DOM.attr(input, "name").lowercase()
            name.contains("btngetdetails") || name.contains("btncapcha") || name.contains("btnsubmit")
        } ?: submits.firstOrNull()
        ?: throw PortalError.Parse("captcha", "submit button")

        val extras = state.submissionValues()
        extras.keys.filter {
            it.lowercase().contains("capcha") || it.lowercase().contains("captcha")
        }.forEach(extras::remove)
        extras.remove(DOM.attr(submit, "name"))

        return CaptchaForm(
            pageState = state,
            pageURL = pageURL,
            formActionURL = actionURL,
            imageURL = imageURL,
            fieldName = DOM.attr(captchaInput, "name"),
            submitName = DOM.attr(submit, "name"),
            submitValue = DOM.attr(submit, "value").ifEmpty { "Get Details" },
            extraValues = extras,
            contextLabel = contextLabel,
        )
    }

    fun hasCaptcha(html: String): Boolean {
        val lower = html.lowercase()
        return lower.contains("capcha") || lower.contains("captcha")
    }
}
