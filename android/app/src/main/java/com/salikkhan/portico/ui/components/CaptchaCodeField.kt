package com.salikkhan.portico.ui.components

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.focusable

/**
 * A focused code box with a self-contained ASCII keypad. It intentionally does
 * not open the system IME; the keypad and hardware keyboards both work, and
 * clipboard paste is explicit. Captcha text never leaves this composable.
 */
@Composable
fun CaptchaCodeField(
    value: String,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var focused by remember { mutableStateOf(false) }
    var shift by remember { mutableStateOf(true) }
    val focusRequester = remember { FocusRequester() }
    val context = LocalContext.current
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager

    fun append(text: String) {
        if (!enabled) return
        val filtered = text.filter { it.code in 33..126 && !it.isWhitespace() }
        if (filtered.isNotEmpty()) onValueChange((value + filtered).take(16))
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Column(modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused }
                .onPreviewKeyEvent { event ->
                    if (!enabled) return@onPreviewKeyEvent false
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.Backspace -> {
                            if (value.isNotEmpty()) onValueChange(value.dropLast(1))
                            true
                        }
                        Key.Enter -> {
                            onDone()
                            true
                        }
                        Key.Delete -> {
                            onValueChange("")
                            true
                        }
                        else -> {
                            val unicode = event.nativeKeyEvent.unicodeChar
                            if (unicode in 33..126) {
                                val char = unicode.toChar()
                                if (!char.isWhitespace()) {
                                    append(char.toString())
                                    true
                                } else false
                            } else {
                                val pressed = event.nativeKeyEvent
                                val meta = pressed.metaState
                                if (android.view.KeyEvent.metaStateHasNoModifiers(meta)) {
                                    when (event.key) {
                                        Key.V -> {
                                            val text = clipboard?.primaryClip
                                                ?.takeIf { it.itemCount > 0 }
                                                ?.getItemAt(0)
                                                ?.coerceToText(context)
                                                ?.toString()
                                            if (!text.isNullOrEmpty()) {
                                                append(text)
                                                true
                                            } else false
                                        }
                                        else -> false
                                    }
                                } else false
                            }
                        }
                    }
                }
                .semantics { contentDescription = "Captcha code" }
                .focusable()
                .clickable { focusRequester.requestFocus() }
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                .border(
                    width = if (focused) 2.dp else 1.dp,
                    color = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    shape = RoundedCornerShape(12.dp),
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = value.ifEmpty { "Enter the portal code" },
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 2.sp,
                    ),
                    color = if (value.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                if (focused) {
                    Text("|", color = MaterialTheme.colorScheme.primary, fontFamily = FontFamily.Monospace)
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            "Use the keypad below, a hardware keyboard, or Paste. The image is shown exactly as the portal sent it.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))

        // Ten columns keep every ASCII letter visible on a phone without
        // opening a language-specific system keyboard.
        KeypadRow(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), enabled) { append(it) }
        Spacer(Modifier.height(4.dp))
        KeypadRow(if (shift) "QWERTYUIOP".map { it.toString() } else "qwertyuiop".map { it.toString() }, enabled) { append(it) }
        Spacer(Modifier.height(4.dp))
        KeypadRow(if (shift) "ASDFGHJKL".map { it.toString() } else "asdfghjkl".map { it.toString() }, enabled) { append(it) }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
            KeypadKey(
                label = if (shift) "SHIFT" else "shift",
                modifier = Modifier.weight(1.5f),
                selected = shift,
                enabled = enabled,
                onClick = { shift = !shift },
            )
            for (char in (if (shift) "ZXCVBNM" else "zxcvbnm")) {
                KeypadKey(
                    label = char.toString(),
                    modifier = Modifier.weight(1f),
                    enabled = enabled,
                    onClick = { append(char.toString()) },
                )
            }
            KeypadKey(
                icon = Icons.AutoMirrored.Filled.Backspace,
                description = "Backspace",
                modifier = Modifier.weight(1.3f),
                enabled = enabled,
                onClick = { if (value.isNotEmpty()) onValueChange(value.dropLast(1)) },
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            KeypadKey(
                label = "Paste",
                icon = Icons.Filled.ContentPaste,
                modifier = Modifier.weight(1.4f),
                enabled = enabled,
                onClick = {
                    val text = clipboard?.primaryClip
                        ?.takeIf { it.itemCount > 0 }
                        ?.getItemAt(0)
                        ?.coerceToText(context)
                        ?.toString()
                    if (!text.isNullOrEmpty()) append(text)
                },
            )
            KeypadKey(
                label = "Clear",
                modifier = Modifier.weight(1f),
                enabled = enabled,
                onClick = { onValueChange("") },
            )
            KeypadKey(
                label = "Done",
                modifier = Modifier.weight(1.2f),
                primary = true,
                enabled = enabled && value.isNotEmpty(),
                onClick = onDone,
            )
        }
    }
}

@Composable
private fun KeypadRow(keys: List<String>, enabled: Boolean, onClick: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        for (key in keys) {
            KeypadKey(
                label = key,
                modifier = Modifier.weight(1f),
                enabled = enabled,
                onClick = { onClick(key) },
            )
        }
    }
}

@Composable
private fun KeypadKey(
    modifier: Modifier = Modifier,
    label: String? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    description: String? = null,
    selected: Boolean = false,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val background = when {
        primary -> MaterialTheme.colorScheme.primary
        selected -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val foreground = when {
        primary -> MaterialTheme.colorScheme.onPrimary
        selected -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .height(38.dp)
            .background(background.copy(alpha = if (enabled) 1f else 0.4f), RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = description ?: label,
                tint = foreground.copy(alpha = if (enabled) 1f else 0.5f),
                modifier = Modifier.height(18.dp),
            )
        } else {
            Text(
                label.orEmpty(),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Center,
                ),
                fontWeight = FontWeight.Medium,
                color = foreground.copy(alpha = if (enabled) 1f else 0.5f),
                maxLines = 1,
            )
        }
    }
}
