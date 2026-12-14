package com.salikkhan.portico.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/**
 * A portal code field backed by the normal system keyboard.
 *
 * The early versions of this field used a plain text field and people
 * typing with a non-English keyboard active got non-ASCII characters
 * (and autocorrected ones) into the code, so the portal rejected it. A
 * custom on-screen keypad was built to dodge that, at the cost of an
 * unfamiliar keyboard everywhere.
 *
 * The system keyboard stays, with the actual problem fixed at the field
 * level instead:
 * - [KeyboardType.Ascii] asks the IME for an ASCII keyboard whatever
 *   language is active, so letters and digits come out as typed.
 * - Capitalization and autocorrect are off, so nothing rewrites the code.
 * - Input keeps only printable ASCII characters ([sanitizeCaptchaCode]),
 *   so a stray character from a hardware keyboard or an IME cannot slip
 *   through.
 */
@Composable
fun CaptchaCodeField(
    value: String,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(sanitizeCaptchaCode(it)) },
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Captcha code" },
        enabled = enabled,
        placeholder = { Text("Enter the portal code") },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        textStyle = androidx.compose.material3.MaterialTheme.typography.titleMedium.copy(
            fontFamily = FontFamily.Monospace,
        ),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
    )
}

/** Printable ASCII only, capped at a generous portal-code length. */
internal fun sanitizeCaptchaCode(value: String): String =
    value.filter { it.code in 33..126 }.take(MAX_CAPTCHA_CODE_LENGTH)

internal const val MAX_CAPTCHA_CODE_LENGTH = 16
