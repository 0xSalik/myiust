package com.salikkhan.portico.data

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.util.Locale

/**
 * Turns portal element ids such as `ctl00$cphMain_txtName` into readable labels.
 * The portal rarely uses `<label for>` on its legacy pages.
 */
object PortalLabels {
    private val prefixes = listOf(
        "txt", "lbl", "ddl", "rdo", "chk", "hdn", "grd", "pnl", "lstd",
        "rbtn", "uvw", "dgv", "dg", "hyp", "img", "btn", "spn", "tb", "uc",
        "ftb", "cal", "dd", "lb", "tx", "ch", "rb", "hd", "hf",
    )

    private val replacements = mapOf(
        "prg code" to "Programme", "prg" to "Programme",
        "reg no" to "Registration No", "registration no" to "Registration No",
        "regd no" to "Registration No", "roll no" to "Roll No",
        "sess" to "Session", "sem" to "Semester", "crs" to "Course",
        "sub" to "Subject", "dt" to "Date", "amt" to "Amount",
        "no" to "No", "yrs" to "Years", "yr" to "Year",
    )

    fun humanize(id: String): String {
        var name = id.substringAfterLast('$')
        // WebForms nests names with underscores: keep the control's own part.
        val parts = name.split('_').filter { it.isNotEmpty() }
        parts.lastOrNull { part -> !part.all { it.isDigit() } }?.let { name = it }
        // Drop a Hungarian prefix such as txt, lbl or hf.
        for (prefix in prefixes) {
            if (!name.lowercase(Locale.ROOT).startsWith(prefix)) continue
            val rest = name.drop(prefix.length)
            if (rest.firstOrNull()?.isUpperCase() == true) {
                name = rest
                break
            }
        }

        val words = mutableListOf<String>()
        var current = StringBuilder()
        for (character in name) {
            if (character.isUpperCase() && current.isNotEmpty()) {
                words.add(current.toString())
                current = StringBuilder()
            }
            current.append(character)
        }
        if (current.isNotEmpty()) words.add(current.toString())

        val cleaned = words.filterIndexed { index, word ->
            val lower = word.lowercase(Locale.ROOT)
            !(index == 0 && prefixes.contains(lower)) && lower != "ctl" && lower != "cphmain"
        }.ifEmpty { words }

        val joined = cleaned.joinToString(" ")
        replacements[joined.lowercase(Locale.ROOT)]?.let { return it }
        return cleaned.joinToString(" ") { word ->
            val lower = word.lowercase(Locale.ROOT)
            replacements[lower] ?: if (lower.length <= 2) {
                word.uppercase(Locale.ROOT)
            } else {
                word.replaceFirstChar { it.uppercase(Locale.ROOT) }
            }
        }
    }

    fun clean(label: String): String {
        var value = DOM.normalized(label)
        while (value.endsWith(":")) value = value.dropLast(1)
        while (value.startsWith(":")) value = value.drop(1)
        return value
    }
}

/**
 * Parses any authenticated portal page into a native, structured model.
 *
 * Most of a portal page's markup is machinery, not student data: hidden
 * viewstate, validator markers, update-panel containers and an opaque
 * `#payload` span. Only what a student would read or fill in is kept.
 */
object PortalPageParser {
    fun parse(html: String, route: String, pageURL: String? = null): PortalPage {
        val document = try {
            DOM.document(html)
        } catch (_: Exception) {
            return PortalPage(route = route, pageURL = pageURL)
        }
        val state = try {
            PageState.extract(html, pageURL)
        } catch (_: Exception) {
            PageState(pageURL = pageURL)
        }
        val scope = contentScope(document)
        val notices = notices(scope)
        val (controls, actions) = controls(scope)
        val controlIds = controls.map { it.id }.toSet()

        return PortalPage(
            route = route,
            heading = heading(scope) ?: heading(document) ?: titleHeading(document),
            notices = notices,
            content = contentBlocks(scope),
            fields = fields(scope, controlIds, notices.map { it.lowercase(Locale.ROOT) }.toSet()),
            tables = tables(scope),
            controls = controls,
            actions = actions,
            links = links(scope, pageURL),
            captchaImageURL = captchaImageURL(scope, pageURL),
            hiddenFields = state.hiddenFields,
            formAction = state.absoluteActionURL().ifEmpty { null },
            pageURL = pageURL,
        )
    }

    /** Content lives in `div.body-content`; the shared menu and footer do not. */
    private fun contentScope(document: Document): Element =
        DOM.first(document, "div.body-content")
            ?: DOM.first(document, "div.container")
            ?: DOM.first(document, "form")
            ?: document.body()
            ?: document

    private fun isMachinery(element: Element): Boolean {
        val id = DOM.attr(element, "id").lowercase(Locale.ROOT)
        val classes = DOM.attr(element, "class").lowercase(Locale.ROOT)
        if (DOM.attr(element, "data-val").isNotEmpty()) return true
        if (DOM.attr(element, "data-valsummary").isNotEmpty()) return true
        if (classes.contains("validation") || classes.contains("validator")) return true
        val noise = listOf(
            "payload", "updateprogress", "validationsummary", "validator",
            "uppnl", "pnl", "rfv", "rev", "cv_", "imgupdate",
            "invisible-text", "navbar", "dropdown",
        )
        return noise.any { id.contains(it) || classes.contains(it) }
    }

    private fun isHidden(element: Element): Boolean {
        val style = DOM.attr(element, "style").lowercase(Locale.ROOT).replace(" ", "")
        if (style.contains("display:none") || style.contains("visibility:hidden")) return true
        if (element.hasAttr("hidden")) return true
        val classes = DOM.attr(element, "class").lowercase(Locale.ROOT)
        return classes.contains("invisible-text") || classes.contains("hidden")
    }

    private fun isLeafValue(element: Element): Boolean =
        DOM.select(element, "input, select, textarea, table, div, ul, ol, form").isEmpty()

    private fun heading(root: Element): String? {
        for (id in listOf(
            "cphMain_lblTitle", "cphMain_lblHeading", "cphMain_lblPageTitle",
            "cphMain_h1Title", "cphMain_lblHeader",
        )) {
            val value = PortalLabels.clean(DOM.text(DOM.first(root, "#$id")))
            if (value.isNotEmpty()) return value
        }
        for (query in listOf("h1", "h2", "h3", "h4", "h5")) {
            for (element in DOM.select(root, query)) {
                if (isMachinery(element) || isHidden(element)) continue
                if (element.parents().any { DOM.tag(it) == "a" }) continue
                val value = PortalLabels.clean(DOM.text(element))
                if (value.isEmpty() || value.length > 120) continue
                val lower = value.lowercase(Locale.ROOT)
                if (lower.contains("student services") || lower.contains("copyright")) continue
                return value
            }
        }
        return null
    }

    private fun titleHeading(document: Document): String? {
        val title = PortalLabels.clean(DOM.text(DOM.first(document, "title")))
        if (title.isEmpty()) return null
        for (separator in listOf(" - ", " | ", " – ", " — ")) {
            val index = title.indexOf(separator)
            if (index > 0) {
                val head = PortalLabels.clean(title.substring(0, index))
                if (head.isNotEmpty()) return head
            }
        }
        return if (title.length <= 90) title else null
    }

    private fun notices(root: Element): List<String> {
        val messages = mutableListOf<String>()
        val selectors = listOf(
            "#cphMain_lblMessage", "#cphMain_lblError", "#cphMain_lblSuccess",
            "#cphMain_lblStatus", "#cphMain_lblMsg", "#validationSummary",
            ".validation-summary-errors", ".field-validation-error",
            "[id*=lblMessage]", "[id*=lblError]", "[role=alert]",
        )
        for (selector in selectors) {
            for (element in DOM.select(root, selector)) {
                if (isHidden(element)) continue
                val text = PortalLabels.clean(DOM.text(element))
                if (text.isEmpty() || text.length > 600) continue
                if (text.equals("error", ignoreCase = true) || text == "*") continue
                messages.add(text)
            }
        }
        val seen = mutableSetOf<String>()
        return messages.filter { seen.add(it.lowercase(Locale.ROOT)) }
    }

    private fun contentBlocks(root: Element): List<String> {
        val blocks = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        for (element in DOM.select(root, "p, li")) {
            if (isMachinery(element) || isHidden(element)) continue
            val inNav = element.parents().any {
                val classes = DOM.attr(it, "class").lowercase(Locale.ROOT)
                classes.contains("navbar") || classes.contains("dropdown") || DOM.tag(it) == "nav"
            }
            if (inNav) continue
            if (DOM.select(element, "input, select, textarea, table").isNotEmpty()) continue
            val text = PortalLabels.clean(DOM.text(element))
            if (text.length < 25 || text.length > 900) continue
            if (text.lowercase(Locale.ROOT).contains("copyright")) continue
            if (!seen.add(text.lowercase(Locale.ROOT))) continue
            blocks.add(text)
            if (blocks.size >= 14) break
        }
        return blocks
    }

    private fun links(root: Element, pageURL: String?): List<PortalLink> {
        val result = mutableListOf<PortalLink>()
        val seen = mutableSetOf<String>()
        for (anchor in DOM.select(root, "a[href]")) {
            if (isHidden(anchor)) continue
            val href = DOM.attr(anchor, "href")
            if (href.isEmpty() || href == "#") continue
            val lower = href.lowercase(Locale.ROOT)
            if (lower.startsWith("javascript:") || lower.startsWith("mailto:") || lower.startsWith("tel:")) continue
            val title = PortalLabels.clean(DOM.text(anchor))
            if (title.isEmpty() || title.length > 90) continue
            if (lower(title).contains("log off") || lower(title).contains("logout")) continue
            val url = DOM.absoluteURL(href, pageURL) ?: continue
            if (!seen.add(url)) continue
            val path = url.substringBefore('?').lowercase(Locale.ROOT)
            val isDocument = listOf(".pdf", ".doc", ".docx", ".xls", ".xlsx").any { path.endsWith(it) }
            result.add(PortalLink(title, url, isDocument))
            if (result.size >= 20) break
        }
        return result
    }

    private fun lower(value: String) = value.lowercase(Locale.ROOT)

    private fun tables(root: Element): List<PortalTable> =
        DOM.select(root, "table").mapIndexedNotNull { index, element ->
            if (isMachinery(element) || isHidden(element)) return@mapIndexedNotNull null
            val hasControls = DOM.select(element, "input, select, textarea").isNotEmpty()
            val hasHeaders = DOM.select(element, "th").isNotEmpty()
            // A table that only lays out controls (the month filters) is not data.
            if (hasControls && !hasHeaders) return@mapIndexedNotNull null
            val table = PortalTableParser.tableFrom(element, "table-$index") ?: return@mapIndexedNotNull null
            val flat = (table.headers + table.rows.take(3).flatten()).joinToString(" ").lowercase(Locale.ROOT)
            if (flat.contains("student services") || flat.contains("copyright")) return@mapIndexedNotNull null
            if (table.rows.none { row -> row.any { it.isNotEmpty() } }) return@mapIndexedNotNull null
            table
        }

    private fun fields(root: Element, excluding: Set<String>, alreadyShown: Set<String>): List<PortalField> {
        val result = mutableListOf<PortalField>()
        val seen = mutableSetOf<String>()
        for (element in DOM.select(root, "span[id], label[id], p[id], td[id], input[disabled], input[readonly]")) {
            val id = DOM.attr(element, "id")
            if (id.isEmpty() || excluding.contains(id) || seen.contains(id)) continue
            if (isMachinery(element) || isHidden(element)) continue
            // A <label for> captions a control the app already renders.
            if (DOM.attr(element, "for").isNotEmpty()) continue
            if (id.lowercase(Locale.ROOT).endsWith("label")) continue
            if (DOM.select(element, "[data-val], [data-valsummary]").isNotEmpty()) continue

            if (DOM.tag(element) == "input") {
                if (DOM.attr(element, "type").lowercase(Locale.ROOT) == "hidden") continue
                val value = PortalLabels.clean(DOM.attr(element, "value"))
                if (value.isEmpty() || value.length > 300) continue
                if (alreadyShown.contains(value.lowercase(Locale.ROOT))) continue
                seen.add(id)
                result.add(PortalField(id, label(element, root) ?: PortalLabels.humanize(id), value))
                continue
            }

            if (element.parents().any { DOM.tag(it) == "table" }) continue
            if (!isLeafValue(element)) continue
            val value = PortalLabels.clean(DOM.text(element))
            if (value.isEmpty() || value.length > 300 || value == "*") continue
            if (alreadyShown.contains(value.lowercase(Locale.ROOT))) continue
            seen.add(id)
            result.add(PortalField(id, label(element, root) ?: PortalLabels.humanize(id), value))
        }
        return result
    }

    /** The column header above a control that lives inside a data grid. */
    private fun columnHeader(element: Element): String? {
        val cell = element.parents().firstOrNull { DOM.tag(it) == "td" || DOM.tag(it) == "th" } ?: return null
        val row = cell.parent() ?: return null
        val table = row.parents().firstOrNull { DOM.tag(it) == "table" } ?: return null
        val column = DOM.directCells(row).indexOfFirst { it === cell }
        if (column < 0) return null
        val headerRow = DOM.directRows(table).firstOrNull { DOM.select(it, "th").isNotEmpty() } ?: return null
        val headers = DOM.cellTexts(headerRow)
        if (column >= headers.size) return null
        return PortalLabels.clean(headers[column]).ifEmpty { null }
    }

    /** A grid row's own name, so identical columns and buttons stay apart. */
    private fun rowContext(element: Element): String? {
        val row = element.parents().firstOrNull { DOM.tag(it) == "tr" } ?: return null
        var fallback: String? = null
        for (cell in DOM.directCells(row)) {
            // A cell may carry a hidden id or a tick box alongside its caption.
            if (DOM.select(cell, "input:not([type=hidden]):not([type=checkbox]):not([type=radio]), select, textarea").isNotEmpty()) continue
            val text = PortalLabels.clean(DOM.text(cell))
            if (text.isEmpty() || text.length > 40) continue
            if (text.length <= 3 && text.toIntOrNull() != null) continue
            if (fallback == null) fallback = text
            if (text.length >= 4) return text
        }
        return fallback
    }

    private fun captchaImageURL(root: Element, pageURL: String?): String? {
        for (image in DOM.select(root, "img")) {
            val src = DOM.attr(image, "src").lowercase(Locale.ROOT)
            val id = DOM.attr(image, "id").lowercase(Locale.ROOT)
            if (!src.contains("capcha") && !src.contains("captcha") &&
                !id.contains("capcha") && !id.contains("captcha")
            ) continue
            return DOM.absoluteURL(DOM.attr(image, "src"), pageURL)
        }
        return null
    }

    private fun controls(root: Element): Pair<List<PortalControl>, List<PortalAction>> {
        val controls = mutableListOf<PortalControl>()
        val actions = mutableListOf<PortalAction>()
        val seen = mutableSetOf<String>()

        // The portal wires "tick this box to edit that field" in its own onclick
        // handlers. Read that wiring so the native form behaves alike.
        val nameById = mutableMapOf<String, String>()
        for (element in DOM.select(root, "input")) {
            val id = DOM.attr(element, "id")
            if (id.isNotEmpty()) nameById[id] = DOM.attr(element, "name")
        }
        val enabledBy = mutableMapOf<String, String>()
        for (element in DOM.select(root, "[onclick]")) {
            val handler = DOM.attr(element, "onclick")
            if (!handler.contains("enableTextBox")) continue
            val args = handler.substringAfterLast('(').substringBefore(')')
            val parts = args.split(',').map { it.trim() }
            if (parts.size < 2) continue
            val checkboxName = nameById[parts[0]].orEmpty()
            if (checkboxName.isNotEmpty()) enabledBy[parts[1]] = checkboxName
        }

        for (element in DOM.select(root, "input, select, textarea")) {
            val name = DOM.attr(element, "name")
            val id = DOM.attr(element, "id")
            val tag = DOM.tag(element)
            val type = DOM.attr(element, "type").lowercase(Locale.ROOT)

            // Hidden fields are WebForms state, never something to show or edit.
            if (type == "hidden") continue

            if (tag == "input" && type in listOf("submit", "button", "reset", "image")) {
                if (name.isEmpty()) continue
                val value = DOM.attr(element, "value")
                var label = PortalLabels.clean(value.ifEmpty { PortalLabels.humanize(name) })
                if (label.isEmpty()) label = "Submit"
                rowContext(element)?.let { label = "$label · $it" }
                actions.add(
                    PortalAction(
                        id = id.ifEmpty { name },
                        name = name,
                        value = value,
                        label = label,
                        isPrimary = type == "submit",
                    ),
                )
                continue
            }

            if (name.isEmpty()) continue
            val key = id.ifEmpty { name }
            if (!seen.add(key)) continue

            val isDisabled = element.hasAttr("disabled")
            val isReadOnly = element.hasAttr("readonly")
            val isCaptcha = name.lowercase(Locale.ROOT).contains("capcha") ||
                name.lowercase(Locale.ROOT).contains("captcha") ||
                id.lowercase(Locale.ROOT).contains("capcha") ||
                id.lowercase(Locale.ROOT).contains("captcha")
            val label = when {
                isCaptcha -> "Enter the code shown in the image"
                columnHeader(element) != null -> {
                    val column = columnHeader(element)!!
                    rowContext(element)?.let { "$column · $it" } ?: column
                }
                else -> label(element, root) ?: PortalLabels.humanize(name)
            }
            val isRequired = element.hasAttr("required") || DOM.attr(element, "aria-required") == "true"
            val maxLength = DOM.attr(element, "maxlength").toIntOrNull()
            val placeholder = DOM.attr(element, "placeholder").ifEmpty { null }

            when {
                tag == "select" -> {
                    val options = DOM.select(element, "option").map { option ->
                        val value = DOM.attr(option, "value")
                        val text = PortalLabels.clean(DOM.text(option))
                        PortalOption(value, text.ifEmpty { value }, option.hasAttr("selected"))
                    }
                    val selected = options.firstOrNull { it.isSelected }?.value
                        ?: options.firstOrNull()?.value.orEmpty()
                    controls.add(
                        PortalControl(
                            key, name, label, PortalControlKind.Select, selected, options,
                            isRequired, isDisabled, isReadOnly, maxLength, placeholder, helpText(element),
                        ),
                    )
                }
                tag == "textarea" -> controls.add(
                    PortalControl(
                        key, name, label, PortalControlKind.Textarea, DOM.text(element),
                        emptyList(), isRequired, isDisabled, isReadOnly, maxLength, placeholder, helpText(element),
                    ),
                )
                type == "checkbox" -> controls.add(
                    PortalControl(
                        key, name, label, PortalControlKind.Checkbox,
                        if (element.hasAttr("checked")) DOM.attr(element, "value").ifEmpty { "on" } else "",
                        emptyList(), isRequired, isDisabled, isReadOnly, null, null, helpText(element),
                    ),
                )
                type == "radio" -> controls.add(
                    PortalControl(
                        key, name, label, PortalControlKind.Radio,
                        if (element.hasAttr("checked")) DOM.attr(element, "value") else "",
                        emptyList(), isRequired, isDisabled, isReadOnly, null, null, helpText(element),
                    ),
                )
                type == "file" -> controls.add(
                    PortalControl(
                        key, name, label, PortalControlKind.File, "",
                        emptyList(), isRequired, isDisabled, isReadOnly, null, null, helpText(element),
                    ),
                )
                isCaptcha -> controls.add(
                    PortalControl(
                        key, name, label, PortalControlKind.Captcha, "",
                        emptyList(), true, isDisabled, isReadOnly, maxLength,
                    ),
                )
                else -> {
                    val kind = when (type) {
                        "number", "range" -> PortalControlKind.Number
                        "date" -> PortalControlKind.Date
                        "time", "datetime-local" -> PortalControlKind.Time
                        "email" -> PortalControlKind.Email
                        "tel" -> PortalControlKind.Phone
                        "password" -> PortalControlKind.Password
                        else -> PortalControlKind.Text
                    }
                    controls.add(
                        PortalControl(
                            key, name, label, kind, DOM.attr(element, "value"),
                            emptyList(), isRequired, isDisabled, isReadOnly, maxLength,
                            placeholder, helpText(element), enabledBy[id],
                        ),
                    )
                }
            }
        }
        return controls to actions
    }

    private fun label(element: Element, root: Element): String? {
        val id = DOM.attr(element, "id")
        if (id.isNotEmpty()) {
            for (label in DOM.select(root, "label")) {
                if (DOM.attr(label, "for") != id) continue
                val text = PortalLabels.clean(DOM.text(label))
                if (text.isNotEmpty()) return text
            }
        }
        val ancestors = element.parents().toList()

        for (ancestor in ancestors) {
            if (DOM.tag(ancestor) != "td" && DOM.tag(ancestor) != "th") continue
            val previous = ancestor.previousElementSibling()
            val text = PortalLabels.clean(DOM.text(previous))
            if (text.isNotEmpty() && text.length <= 80) return text
            break
        }
        ancestors.firstOrNull { DOM.tag(it) == "tr" }?.let { row ->
            val first = DOM.directCells(row).firstOrNull()
            if (first != null && first !== element) {
                val text = PortalLabels.clean(DOM.text(first))
                if (text.isNotEmpty() && text.length <= 80) return text
            }
        }
        for (ancestor in ancestors.take(3)) {
            val previous = ancestor.previousElementSibling() ?: continue
            val text = PortalLabels.clean(DOM.text(previous))
            if (text.isNotEmpty() && text.length <= 80) return text
        }
        element.previousElementSibling()?.let { previous ->
            val text = PortalLabels.clean(DOM.text(previous))
            if (text.isNotEmpty() && text.length <= 80) return text
        }
        return null
    }

    private fun helpText(element: Element): String? {
        val describedBy = DOM.attr(element, "aria-describedby")
        if (describedBy.isNotEmpty()) {
            element.ownerDocument()?.let { document ->
                DOM.byId(document, describedBy)?.let { help ->
                    val text = PortalLabels.clean(DOM.text(help))
                    if (text.isNotEmpty()) return text
                }
            }
        }
        return DOM.attr(element, "title").ifEmpty { null }
    }
}

/**
 * Reads the portal's navigation menu, so the app uses the portal's real service
 * links (including their query strings) instead of guessing routes.
 */
object PortalMenuParser {
    data class Item(val group: String, val title: String, val href: String, val isExternal: Boolean)

    fun items(html: String): List<Item> {
        val document = try {
            DOM.document(html)
        } catch (_: Exception) {
            return emptyList()
        }
        val result = mutableListOf<Item>()
        val seen = mutableSetOf<String>()
        for (menu in DOM.select(document, "ul.dropdown-menu")) {
            for (link in DOM.select(menu, "a.dropdown-item")) {
                if (closestMenu(link) !== menu) continue
                val title = DOM.normalized(DOM.text(link))
                val href = DOM.attr(link, "href")
                if (title.isEmpty() || href.isEmpty() || href == "#") continue
                val lower = title.lowercase(Locale.ROOT)
                if (lower.contains("log off") || lower.contains("logout") || lower.contains("log out")) continue
                if (!seen.add(href)) continue
                result.add(Item(groupName(link), title, href, href.lowercase(Locale.ROOT).startsWith("http")))
            }
        }
        return result
    }

    private fun closestMenu(link: Element): Element? = link.parents().firstOrNull {
        DOM.tag(it) == "ul" && DOM.attr(it, "class").contains("dropdown-menu")
    }

    private fun groupName(link: Element): String {
        var sub = ""
        var outer = ""
        for (ancestor in link.parents()) {
            if (DOM.tag(ancestor) != "li") continue
            val toggle = sanitized(directToggle(ancestor))
            if (toggle.isEmpty()) continue
            val classes = DOM.attr(ancestor, "class").lowercase(Locale.ROOT)
            if (classes.contains("dropdown-submenu")) {
                if (sub.isEmpty()) sub = toggle
            } else if (outer.isEmpty()) {
                outer = toggle
            }
        }
        if (outer.isNotEmpty() && sub.isNotEmpty() && outer != sub) return "$outer · $sub"
        return sub.ifEmpty { outer }
    }

    private fun directToggle(parent: Element): String {
        for (child in parent.children()) {
            if (DOM.tag(child) != "a") continue
            if (DOM.attr(child, "class").lowercase(Locale.ROOT).contains("dropdown-toggle")) {
                return DOM.normalized(DOM.text(child))
            }
        }
        return ""
    }

    /** The last menu is labelled with the student's registration number. */
    private fun sanitized(text: String): String {
        if (text.isEmpty()) return text
        return if (text.any { it.isDigit() } && !text.contains(" ")) "Account" else text
    }
}
