package com.salikkhan.portico.data

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** How a portal service is presented in the app. */
enum class ServiceBehavior {
    /** A purpose-built native screen. */
    Dedicated,

    /** A generic native page mirroring the portal's read-only content. */
    NativePage,

    /** A generic native form, submitted only after an explicit confirmation. */
    NativeForm,

    /** The official page, for destructive services Portico never submits. */
    WebPage,

    /** A link that leaves the app. */
    External,
}

/** A read-only value shown on a native portal page. */
data class PortalField(val id: String, val label: String, val value: String)

enum class PortalControlKind {
    Text, Number, Date, Time, Email, Phone, Password, Select, Checkbox, Radio, Textarea, File, Captcha,
}

data class PortalOption(val value: String, val label: String, val isSelected: Boolean = false)

/** An editable control taken from the live portal form. */
data class PortalControl(
    val id: String,
    /** The WebForms field name, used verbatim when the form is submitted. */
    val name: String,
    val label: String,
    val kind: PortalControlKind,
    val value: String = "",
    val options: List<PortalOption> = emptyList(),
    val isRequired: Boolean = false,
    val isDisabled: Boolean = false,
    val isReadOnly: Boolean = false,
    val maxLength: Int? = null,
    val placeholder: String? = null,
    val helpText: String? = null,
    /** The checkbox that unlocks this field, when the portal wires one. */
    val enabledByCheckbox: String? = null,
)

data class PortalAction(
    val id: String,
    val name: String,
    val value: String,
    val label: String,
    val isPrimary: Boolean = false,
)

/** A link the portal page itself offers. */
data class PortalLink(val title: String, val url: String, val isDocument: Boolean = false) {
    val id: String get() = url
}

/**
 * A portal page rendered natively.
 *
 * The model keeps the WebForms control names and hidden state so a read-only
 * postback or a confirmed form submission is sent exactly as a browser would.
 * Nothing here holds credentials, cookies or captcha answers.
 */
data class PortalPage(
    val route: String,
    val heading: String? = null,
    val notices: List<String> = emptyList(),
    val content: List<String> = emptyList(),
    val fields: List<PortalField> = emptyList(),
    val tables: List<PortalTable> = emptyList(),
    val controls: List<PortalControl> = emptyList(),
    val actions: List<PortalAction> = emptyList(),
    val links: List<PortalLink> = emptyList(),
    val captchaImageURL: String? = null,
    val hiddenFields: Map<String, String> = emptyMap(),
    val formAction: String? = null,
    val pageURL: String? = null,
) {
    val hasFileUpload: Boolean get() = controls.any { it.kind == PortalControlKind.File }
    val hasCaptcha: Boolean get() = controls.any { it.kind == PortalControlKind.Captcha }
    val isLinkMenu: Boolean
        get() = fields.isEmpty() && tables.isEmpty() && controls.isEmpty() &&
            content.isEmpty() && links.isNotEmpty()

    /** The values a browser would send for the untouched form. */
    fun submissionValues(): Map<String, String> {
        val values = hiddenFields.toMutableMap()
        for (control in controls) {
            if (control.isDisabled) {
                // A field the portal unlocks from a checkbox is sent once ticked.
                val checkbox = control.enabledByCheckbox ?: continue
                val ticked = controls.firstOrNull { it.name == checkbox }?.value.orEmpty()
                if (ticked.isEmpty()) continue
            }
            when (control.kind) {
                PortalControlKind.Checkbox, PortalControlKind.Radio ->
                    if (control.value.isNotEmpty()) values[control.name] = control.value
                PortalControlKind.File -> Unit
                else -> values[control.name] = control.value
            }
        }
        return values
    }
}

/** One month filter offered by the portal's attendance form. */
data class AttendanceMonthOption(
    val label: String,
    val field: String,
    val monthNumber: Int? = monthNumberFor(label),
) {
    val id: String get() = this.field

    /** The three letter form used by the monthly summary grid. */
    val shortLabel: String
        get() = when (monthNumber) {
            1 -> "JAN"
            2 -> "FEB"
            3 -> "MAR"
            4 -> "APR"
            5 -> "MAY"
            6 -> "JUN"
            7 -> "JUL"
            8 -> "AUG"
            9 -> "SEP"
            10 -> "OCT"
            11 -> "NOV"
            12 -> "DEC"
            else -> label.uppercase(Locale.ROOT)
        }

    companion object {
        fun monthNumberFor(label: String): Int? {
            val key = label.trim().lowercase(Locale.ROOT)
            val full = mapOf(
                "january" to 1, "february" to 2, "march" to 3, "april" to 4,
                "may" to 5, "june" to 6, "july" to 7, "august" to 8,
                "september" to 9, "october" to 10, "november" to 11, "december" to 12,
            )
            full[key]?.let { return it }
            val short = mapOf(
                "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
                "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12,
            )
            return short[key]
        }

        fun fullName(number: Int): String = when (number) {
            1 -> "January"
            2 -> "February"
            3 -> "March"
            4 -> "April"
            5 -> "May"
            6 -> "June"
            7 -> "July"
            8 -> "August"
            9 -> "September"
            10 -> "October"
            11 -> "November"
            12 -> "December"
            else -> ""
        }

        fun fromShortLabel(short: String, field: String = ""): AttendanceMonthOption? {
            val number = monthNumberFor(short) ?: return null
            return AttendanceMonthOption(fullName(number), field, number)
        }
    }
}

/** One date in the portal's daily attendance grid. */
data class AttendanceDay(
    val day: Int,
    val value: String,
    val weekday: String? = null,
    val dateLabel: String? = null,
) {
    val id: String get() = "$day-$value"
    val count: Int? get() = value.trim().toIntOrNull()
}

/** The portal's day-by-day grid for one course and one month. */
data class AttendanceDaily(
    val courseId: String,
    val courseName: String,
    val session: String,
    val month: String,
    val monthNumber: Int? = null,
    val days: List<AttendanceDay> = emptyList(),
    val total: Int? = null,
    val rollNumber: String = "",
) {
    val isEmpty: Boolean get() = days.isEmpty()
}

/**
 * Turns a portal session and a month into calendar dates.
 *
 * The portal prints only day numbers, so the year comes from the session name:
 * an autumn session covers August to December of its year and January of the
 * next, a spring session covers February to July of its year.
 */
object AttendanceCalendar {
    fun yearFor(monthNumber: Int, session: String): Int? {
        val digits = session.filter { it.isDigit() }
        if (digits.length < 4) return null
        val year = digits.takeLast(4).toIntOrNull() ?: return null
        val upper = session.uppercase(Locale.ROOT)
        return when {
            upper.startsWith("AUTUMN") -> if (monthNumber >= 8) year else year + 1
            upper.startsWith("SPRING") -> if (monthNumber in 2..7) year else year - 1
            else -> year
        }
    }

    private fun calendar(day: Int, month: Int, session: String): Calendar? {
        val year = yearFor(month, session) ?: return null
        return Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata"), Locale.US).apply {
            clear()
            set(year, month - 1, day, 12, 0, 0)
        }
    }

    fun weekday(day: Int, month: Int, session: String): String? =
        calendar(day, month, session)?.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.LONG, Locale.US)

    fun dateLabel(day: Int, month: Int, session: String): String? {
        val cal = calendar(day, month, session) ?: return null
        val monthName = cal.getDisplayName(Calendar.MONTH, Calendar.SHORT, Locale.US) ?: return null
        return "$day $monthName ${cal.get(Calendar.YEAR)}"
    }
}
