package com.salikkhan.portico.data

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URI
import java.nio.charset.StandardCharsets
import kotlin.math.roundToInt

/** Small, forgiving helpers around Jsoup. Legacy portal HTML is never trusted to be complete. */
object DOM {
    fun document(html: String): Document = Jsoup.parse(html)

    fun select(root: Element, query: String): List<Element> = root.select(query).toList()

    fun first(root: Element, query: String): Element? = root.selectFirst(query)

    fun byId(root: Document, id: String): Element? = root.getElementById(id)

    fun text(element: Element?): String = element?.text()?.let(::normalized).orEmpty()

    fun ownText(element: Element?): String = element?.ownText()?.let(::normalized).orEmpty()

    fun attr(element: Element?, name: String): String =
        element?.attr(name)?.let(::normalized).orEmpty()

    fun tag(element: Element): String = element.tagName().lowercase()

    fun directRows(table: Element): List<Element> {
        var rows = mutableListOf<Element>()
        for (child in table.children()) {
            when (tag(child)) {
                "tr" -> rows.add(child)
                "tbody", "thead", "tfoot" -> rows.addAll(child.children().filter { tag(it) == "tr" })
            }
        }
        if (rows.isEmpty()) rows = select(table, "tr").toMutableList()
        return rows
    }

    fun directCells(row: Element): List<Element> {
        val cells = row.children().filter { tag(it) == "td" || tag(it) == "th" }
        return if (cells.isEmpty()) select(row, "td, th") else cells
    }

    fun cellTexts(row: Element): List<String> = directCells(row).map(::text)

    fun normalized(value: String): String = value
        .replace('\u00A0', ' ')
        .replace(Regex("\\s+"), " ")
        .trim()

    fun number(value: String): Double? {
        val cleaned = normalized(value)
            .replace("%", "")
            .replace(",", "")
            .trim()
        if (cleaned.isEmpty() || cleaned.equals("n/a", ignoreCase = true) || cleaned == "-") return null
        return cleaned.toDoubleOrNull()
    }

    fun integer(value: String): Int? = number(value)?.roundToInt()

    fun absoluteURL(value: String, relativeTo: String?): String? {
        val trimmed = normalized(value)
        if (trimmed.isEmpty()) return null
        if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(trimmed)) return trimmed
        val base = relativeTo ?: return null
        return try {
            URI(base).resolve(trimmed).toString()
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Hidden fields and control values that make an ASP.NET WebForms page a
 * stateful unit. Nothing here is persisted.
 */
data class PageState(
    val hiddenFields: MutableMap<String, String> = linkedMapOf(),
    val formValues: MutableMap<String, String> = linkedMapOf(),
    val formAction: String? = null,
    val formMethod: String = "post",
    val pageURL: String? = null,
) {
    fun absoluteActionURL(): String {
        val action = formAction
        if (action.isNullOrBlank()) return pageURL ?: ""
        return try {
            URI(pageURL ?: "").resolve(action).toString()
        } catch (_: Exception) {
            action
        }
    }

    fun merging(newFields: Map<String, String>): PageState {
        val mergedFields = hiddenFields.toMutableMap()
        mergedFields.putAll(newFields)
        return copy(
            hiddenFields = mergedFields,
            formValues = formValues.toMutableMap(),
        )
    }

    fun submissionValues(overrides: Map<String, String> = emptyMap()): LinkedHashMap<String, String> {
        val result = linkedMapOf<String, String>()
        result.putAll(hiddenFields)
        result.putAll(formValues)
        result.putAll(overrides)
        return result
    }

    companion object {
        fun extract(html: String, pageURL: String? = null): PageState {
            val document = DOM.document(html)
            val form = document.selectFirst("form") ?: return PageState(pageURL = pageURL)
            val hidden = linkedMapOf<String, String>()
            val values = linkedMapOf<String, String>()

            for (input in form.select("input")) {
                val name = DOM.attr(input, "name")
                if (name.isEmpty()) continue
                val type = DOM.attr(input, "type").lowercase()
                val value = input.attr("value")
                when (type) {
                    "hidden" -> hidden[name] = value
                    "submit", "button", "reset", "file", "image" -> Unit
                    "checkbox" -> if (input.hasAttr("checked")) values[name] = value.ifEmpty { "on" }
                    "radio" -> if (input.hasAttr("checked")) values[name] = value
                    else -> values[name] = value
                }
            }

            for (select in form.select("select")) {
                val name = DOM.attr(select, "name")
                if (name.isEmpty()) continue
                val selected = select.selectFirst("option[selected]") ?: select.selectFirst("option")
                if (selected != null) values[name] = selected.attr("value")
            }

            for (textarea in form.select("textarea")) {
                val name = DOM.attr(textarea, "name")
                if (name.isEmpty()) continue
                values[name] = textarea.text()
            }

            val action = form.attr("action").takeIf { it.isNotBlank() }
            val method = form.attr("method").lowercase().ifEmpty { "post" }
            return PageState(hidden, values, action, method, pageURL)
        }
    }
}

object PostBack {
    private const val ALLOWED = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-._*"

    /** Sorted for deterministic tests; ASP.NET does not care about order. */
    fun encode(fields: Map<String, String>): String = fields.keys.sorted().joinToString("&") { key ->
        "${encodeComponent(key)}=${encodeComponent(fields[key].orEmpty())}"
    }

    fun encodeComponent(value: String): String {
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        val output = StringBuilder()
        for (byte in bytes) {
            val c = byte.toInt() and 0xFF
            val char = c.toChar()
            when {
                char in ALLOWED -> output.append(char)
                char == ' ' -> output.append('+')
                else -> output.append('%').append(c.toString(16).uppercase().padStart(2, '0'))
            }
        }
        return output.toString()
    }

    fun body(
        pageState: PageState,
        values: Map<String, String> = emptyMap(),
        eventTarget: String? = null,
        eventArgument: String? = null,
        submit: Pair<String, String>? = null,
    ): LinkedHashMap<String, String> {
        val fields = linkedMapOf<String, String>()
        fields.putAll(pageState.hiddenFields)
        fields["__EVENTTARGET"] = eventTarget ?: fields["__EVENTTARGET"] ?: ""
        fields["__EVENTARGUMENT"] = eventArgument ?: fields["__EVENTARGUMENT"] ?: ""
        fields.putAll(values)
        if (submit != null) fields[submit.first] = submit.second
        return fields
    }

    fun autoPostBackBody(
        pageState: PageState,
        eventTarget: String,
        values: Map<String, String> = emptyMap(),
    ): LinkedHashMap<String, String> = body(pageState, values, eventTarget, "")
}

object PortalTableParser {
    fun tableFrom(element: Element, id: String = java.util.UUID.randomUUID().toString()): PortalTable? {
        val rows = DOM.directRows(element)
        val headerRow = DOM.first(element, "thead tr")
            ?: rows.firstOrNull { DOM.select(it, "th").isNotEmpty() }
        val headers = headerRow?.let(DOM::cellTexts) ?: emptyList()
        val dataRows = rows.filter { it !== headerRow }.mapNotNull { row ->
            DOM.cellTexts(row).takeIf { it.isNotEmpty() }
        }
        if (headers.isEmpty() && dataRows.isEmpty()) return null
        val caption = DOM.text(DOM.first(element, "caption")).ifEmpty { null }
        return PortalTable(id, caption, headers, dataRows)
    }

    fun tables(html: String): List<PortalTable> {
        val document = try {
            DOM.document(html)
        } catch (_: Exception) {
            return emptyList()
        }
        return DOM.select(document, "table").mapIndexedNotNull { index, element ->
            tableFrom(element, "table-$index")
        }
    }

    fun meaningfulTables(html: String): List<PortalTable> = tables(html).filter { table ->
        val flat = (table.headers.joinToString(" ") + " " +
            table.rows.take(3).flatMap { it }.joinToString(" ")).lowercase()
        if (flat.contains("student services") || flat.contains("copyright")) return@filter false
        table.rows.any { it.isNotEmpty() }
    }
}
