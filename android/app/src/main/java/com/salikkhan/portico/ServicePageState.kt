package com.salikkhan.portico

import com.salikkhan.portico.data.PortalControl
import com.salikkhan.portico.data.PortalControlKind
import com.salikkhan.portico.data.PortalPage

/**
 * The state of one generic portal service rendered natively.
 *
 * Values the user types live here in memory only. They are never cached,
 * logged, or written to disk.
 */
data class ServicePageState(
    val page: PortalPage? = null,
    val values: Map<String, String> = emptyMap(),
    val isLoading: Boolean = false,
    val isSubmitting: Boolean = false,
    val error: String? = null,
    val resultNotice: String? = null,
)

/** A day's grid is remembered per course and month. */
fun dailyKey(courseId: String, month: String): String = "$courseId|${month.uppercase()}"

/** The values a browser would send for the untouched form. */
fun initialValues(page: PortalPage): Map<String, String> {
    val values = mutableMapOf<String, String>()
    for (control in page.controls) {
        when (control.kind) {
            PortalControlKind.Radio -> if (control.value.isNotEmpty()) values[control.name] = control.value
            else -> values[control.name] = control.value
        }
    }
    return values
}

/** The values that will actually be sent, with the user's edits applied. */
fun submissionValues(page: PortalPage, overrides: Map<String, String>): Map<String, String> {
    val values = page.submissionValues().toMutableMap()
    for (control in page.controls) {
        val override = overrides[control.name] ?: continue
        when (control.kind) {
            PortalControlKind.Checkbox, PortalControlKind.Radio ->
                if (override.isEmpty()) values.remove(control.name) else values[control.name] = override
            else -> values[control.name] = override
        }
    }
    return values
}

/** A field the portal locks until its row checkbox is ticked. */
fun isLocked(control: PortalControl, values: Map<String, String>): Boolean {
    if (!control.isDisabled) return false
    val checkbox = control.enabledByCheckbox ?: return true
    return values[checkbox].orEmpty().isEmpty()
}
