package com.salikkhan.portico.data

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

object ProfileParser {
    fun parse(html: String): StudentProfile {
        val document = DOM.document(html)
        fun value(id: String): String = DOM.normalized(DOM.attr(DOM.byId(document, id), "value"))

        val name = value("cphMain_txtName")
        val registration = value("cphMain_txtRegistrationNo")
        if (name.isEmpty() || registration.isEmpty()) {
            throw PortalError.Parse("profile", "identity fields")
        }
        return StudentProfile(
            name = name,
            parentage = value("cphMain_txtParentage"),
            registrationNumber = registration,
            rollNumber = "",
            programme = value("cphMain_txtPrgCode"),
            batch = "",
            semester = value("cphMain_txtSemester"),
        )
    }

    fun balance(html: String): String? {
        val document = try {
            DOM.document(html)
        } catch (_: Exception) {
            return null
        }
        val value = DOM.normalized(DOM.attr(DOM.byId(document, "cphMain_txtBalance"), "value"))
        return value.ifEmpty { null }
    }
}

object RegistrationParser {
    fun sessions(html: String): List<String> {
        val document = try {
            DOM.document(html)
        } catch (_: Exception) {
            return emptyList()
        }
        return DOM.select(document, "select#cphMain_dlSession option").mapNotNull { option ->
            DOM.attr(option, "value").ifEmpty { null }
        }
    }

    fun selectedSession(html: String): String? {
        val document = try {
            DOM.document(html)
        } catch (_: Exception) {
            return null
        }
        DOM.first(document, "select#cphMain_dlSession option[selected]")?.let { selected ->
            DOM.attr(selected, "value").ifEmpty { null }?.let { return it }
        }
        return sessions(html).firstOrNull()
    }

    fun parse(html: String, fallbackSession: String? = null): RegistrationSnapshot {
        val document = DOM.document(html)
        val session = selectedSession(html) ?: fallbackSession.orEmpty()
        val registration = DOM.normalized(DOM.attr(DOM.byId(document, "cphMain_lbRegistrationNo"), "value"))
        val name = DOM.normalized(DOM.attr(DOM.byId(document, "cphMain_lbName"), "value"))
        if (registration.isEmpty() || name.isEmpty()) {
            throw PortalError.Parse("registration", "identity fields")
        }

        val courses = mutableListOf<RegisteredCourse>()
        val table = DOM.byId(document, "cphMain_grdCoursesList")
        if (table != null) {
            val rows = DOM.directRows(table)
            val headerRow = rows.firstOrNull { DOM.select(it, "th").isNotEmpty() }
            val headers = headerRow?.let { row -> DOM.cellTexts(row).map { it.lowercase() } } ?: emptyList()
            fun index(needle: String): Int? = headers.indexOfFirst { it.contains(needle) }.takeIf { it >= 0 }
            val codeIndex = index("course code") ?: 1
            val titleIndex = index("course title") ?: 2
            val semesterIndex = index("semester") ?: 3
            val creditsIndex = index("credits") ?: 4
            val typeIndex = index("type") ?: 5

            for (row in rows) {
                if (row === headerRow) continue
                val cells = DOM.cellTexts(row)
                if (cells.size <= maxOf(codeIndex, titleIndex, creditsIndex)) continue
                val code = cells[codeIndex]
                if (code.isEmpty() || DOM.integer(cells.firstOrNull().orEmpty()) == null) continue
                courses.add(
                    RegisteredCourse(
                        code = code,
                        title = cells.getOrElse(titleIndex) { "" },
                        semester = cells.getOrElse(semesterIndex) { "" },
                        credits = DOM.number(cells.getOrElse(creditsIndex) { "" }) ?: 0.0,
                        kind = cells.getOrElse(typeIndex) { "" },
                    ),
                )
            }
        }

        return RegistrationSnapshot(
            session = session,
            registrationNumber = registration,
            name = name,
            parentage = DOM.normalized(DOM.attr(DOM.byId(document, "cphMain_lblParentage"), "value")),
            programme = DOM.normalized(DOM.attr(DOM.byId(document, "cphMain_lblProgramme"), "value")),
            batch = DOM.normalized(DOM.attr(DOM.byId(document, "cphMain_lblCrsBatch"), "value")),
            rollNumber = DOM.normalized(DOM.attr(DOM.byId(document, "cphMain_lblRollNo"), "value")),
            courses = courses,
        )
    }
}

data class AttendanceFormDescriptor(
    val sessionField: String,
    val courseField: String,
    val monthFields: List<String>,
    val submitField: String,
    val submitValue: String,
    val hfSessionField: String = "ctl00\$cphMain\$hfSession",
    val hfSectionField: String = "ctl00\$cphMain\$hfSection",
    val monthOptions: List<AttendanceMonthOption> = emptyList(),
    /** The portal's "Daily Attendance" postback button, once results are shown. */
    val dailyButtonField: String? = null,
    val dailyButtonValue: String = "Daily Attendance",
) {
    fun monthOption(label: String): AttendanceMonthOption? {
        val target = label.trim().lowercase(java.util.Locale.ROOT)
        return monthOptions.firstOrNull { it.label.trim().lowercase(java.util.Locale.ROOT) == target }
    }

    fun monthOptionForShort(short: String): AttendanceMonthOption? {
        val target = short.trim().uppercase(java.util.Locale.ROOT)
        return monthOptions.firstOrNull { it.shortLabel == target }
    }
}

object AttendanceParser {
    fun formDescriptor(html: String): AttendanceFormDescriptor? {
        val document = try {
            DOM.document(html)
        } catch (_: Exception) {
            return null
        }
        val session = DOM.byId(document, "cphMain_dlSession") ?: return null
        val courses = DOM.byId(document, "cphMain_dlCourses") ?: return null
        val checkboxes = DOM.select(document, "table#cphMain_dlMonth input[type=checkbox]")
        val monthFields = checkboxes.map { DOM.attr(it, "name") }.filter { it.isNotEmpty() }
        val monthOptions = checkboxes.mapNotNull { checkbox ->
            val field = DOM.attr(checkbox, "name")
            if (field.isEmpty()) return@mapNotNull null
            AttendanceMonthOption(monthLabel(checkbox, document), field)
        }
        val submits = DOM.select(document, "input[type=submit]")
        val submit = submits.firstOrNull { DOM.attr(it, "id").lowercase().contains("btngetdetails") }
            ?: submits.firstOrNull()
            ?: return null
        val daily = submits.firstOrNull { DOM.attr(it, "id").lowercase().contains("btndailyattendance") }
        return AttendanceFormDescriptor(
            sessionField = DOM.attr(session, "name"),
            courseField = DOM.attr(courses, "name"),
            monthFields = monthFields,
            submitField = DOM.attr(submit, "name"),
            submitValue = DOM.attr(submit, "value").ifEmpty { "Get Details" },
            monthOptions = monthOptions,
            dailyButtonField = daily?.let { DOM.attr(it, "name") },
            dailyButtonValue = daily?.let { DOM.attr(it, "value").ifEmpty { "Daily Attendance" } } ?: "Daily Attendance",
        )
    }

    /** The month checkbox caption, taken from its `<label for>` element. */
    private fun monthLabel(checkbox: Element, document: Document): String {
        val id = DOM.attr(checkbox, "id")
        if (id.isNotEmpty()) {
            for (label in DOM.select(document, "label")) {
                if (DOM.attr(label, "for") != id) continue
                val text = DOM.normalized(DOM.text(label))
                if (text.isNotEmpty()) return text
            }
        }
        return DOM.normalized(DOM.text(checkbox.previousElementSibling()))
    }

    /**
     * The portal's daily grid for one course and month: `SNo`, `RollNo`, one
     * column per date that had a class, and `Total`.
     */
    fun parseDailyPage(
        html: String,
        course: Course? = null,
        session: String? = null,
        month: String? = null,
    ): AttendanceDaily {
        val document = DOM.document(html)
        val table = DOM.byId(document, "cphMain_grdList")
            ?: throw PortalError.Parse("daily attendance", "grid")
        val rows = DOM.directRows(table)
        val headerIndex = rows.indexOfFirst { DOM.select(it, "th").isNotEmpty() }
        if (headerIndex < 0) throw PortalError.Parse("daily attendance", "header")
        val headers = DOM.cellTexts(rows[headerIndex]).map { DOM.normalized(it).uppercase(java.util.Locale.ROOT) }
        val dataRow = rows.drop(headerIndex + 1).firstOrNull { DOM.directCells(it).isNotEmpty() }
            ?: throw PortalError.Parse("daily attendance", "row")
        val cells = DOM.cellTexts(dataRow)

        val days = mutableListOf<AttendanceDay>()
        var total: Int? = null
        var rollNumber = ""
        headers.forEachIndexed { offset, header ->
            if (offset >= cells.size) return@forEachIndexed
            val cell = DOM.normalized(cells[offset])
            when {
                header == "TOTAL" || header == "TOTALCLASSES" -> total = DOM.integer(cell)
                header == "ROLLNO" || header == "ROLL NO" -> rollNumber = cell
                header == "SNO" || header == "S NO" || header == "SR NO" -> Unit
                else -> {
                    val day = DOM.integer(header) ?: return@forEachIndexed
                    if (day in 1..31) days.add(AttendanceDay(day, cell))
                }
            }
        }

        val hiddenSession = DOM.normalized(DOM.attr(DOM.byId(document, "cphMain_hfSession"), "value"))
        val hiddenCourse = DOM.normalized(DOM.attr(DOM.byId(document, "cphMain_hfCrsId"), "value"))
        val hiddenMonth = DOM.normalized(DOM.attr(DOM.byId(document, "cphMain_hfForTheMonth"), "value"))
        val resolvedMonth = month ?: hiddenMonth
        val monthNumber = AttendanceMonthOption.monthNumberFor(resolvedMonth) ?: hiddenMonth.toIntOrNull()
        val resolvedSession = session ?: hiddenSession

        // The grid prints day numbers only; the session gives the year.
        val dated = if (monthNumber != null) {
            days.map {
                AttendanceDay(
                    it.day, it.value,
                    AttendanceCalendar.weekday(it.day, monthNumber, resolvedSession),
                    AttendanceCalendar.dateLabel(it.day, monthNumber, resolvedSession),
                )
            }
        } else {
            days
        }

        return AttendanceDaily(
            courseId = course?.id ?: hiddenCourse,
            courseName = course?.name ?: "",
            session = resolvedSession,
            month = resolvedMonth,
            monthNumber = monthNumber,
            days = dated.sortedBy { it.day },
            total = total,
            rollNumber = rollNumber,
        )
    }

    fun sessions(html: String): List<String> {
        val document = try {
            DOM.document(html)
        } catch (_: Exception) {
            return emptyList()
        }
        return DOM.select(document, "select#cphMain_dlSession option").mapNotNull {
            DOM.attr(it, "value").ifEmpty { null }
        }
    }

    fun selectedSession(html: String): String? {
        val document = try {
            DOM.document(html)
        } catch (_: Exception) {
            return null
        }
        DOM.first(document, "select#cphMain_dlSession option[selected]")?.let {
            DOM.attr(it, "value").ifEmpty { null }?.let { selected -> return selected }
        }
        return sessions(html).firstOrNull()
    }

    fun courses(html: String): List<Course> {
        val document = try {
            DOM.document(html)
        } catch (_: Exception) {
            return emptyList()
        }
        return DOM.select(document, "select#cphMain_dlCourses option").mapNotNull { option ->
            val id = DOM.attr(option, "value")
            val name = DOM.normalized(DOM.text(option))
            if (id.isEmpty() || name.isEmpty() || name.equals("select", ignoreCase = true)) null
            else Course(id, name)
        }
    }

    fun requiredPercentage(html: String): Double {
        val document = try {
            DOM.document(html)
        } catch (_: Exception) {
            return 75.0
        }
        val input = DOM.byId(document, "cphMain_txtShortagePercentage") ?: return 75.0
        return DOM.number(DOM.attr(input, "value")) ?: 75.0
    }

    fun hiddenSession(html: String): String? {
        val document = try {
            DOM.document(html)
        } catch (_: Exception) {
            return null
        }
        return DOM.normalized(DOM.attr(DOM.byId(document, "cphMain_hfSession"), "value")).ifEmpty { null }
    }

    fun parseCoursePage(
        html: String,
        course: Course,
        session: String,
        requiredPercentage: Double,
    ): AttendanceSnapshot? {
        val document = DOM.document(html)
        val table = DOM.byId(document, "cphMain_grdStudentList") ?: return null
        val rows = DOM.directRows(table)
        val headerIndex = rows.indexOfFirst { DOM.select(it, "th").isNotEmpty() }
        if (headerIndex < 0) return null
        val headerRow = rows[headerIndex]
        val headers = DOM.cellTexts(headerRow).map { DOM.normalized(it).uppercase() }
        fun index(name: String): Int? = headers.indexOfFirst { it == name }.takeIf { it >= 0 }

        val heldIndex = index("TOTALCLASSESHELD") ?: return null
        val dataRow = rows.drop(headerIndex + 1).firstOrNull { row ->
            val cells = DOM.cellTexts(row)
            cells.size > heldIndex && DOM.integer(cells[heldIndex]) != null
        } ?: return null
        val cells = DOM.cellTexts(dataRow)

        fun value(names: List<String>): String {
            for (name in names) {
                val i = index(name)
                if (i != null && i < cells.size) return cells[i]
            }
            return ""
        }

        val monthNames = listOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")
        val months = monthNames.mapNotNull { month ->
            val i = index(month)
            if (i != null && i < cells.size) AttendanceMonth(month, DOM.integer(cells[i]) ?: 0) else null
        }.sortedBy { it.sortIndex }

        val attended = DOM.integer(value(listOf("TOTALCLASSESATTENDED", "TOTAL CLASSES ATTENDED"))) ?: 0
        val held = DOM.integer(value(listOf("TOTALCLASSESHELD", "TOTAL CLASSES HELD"))) ?: 0
        val percentage = DOM.number(value(listOf("PERCENTAGE")))
            ?: if (held > 0) attended.toDouble() / held * 100 else 0.0
        val status = value(listOf("STATUS"))

        return AttendanceSnapshot(
            courseId = course.id,
            courseName = course.name,
            session = session,
            months = months,
            attended = attended,
            held = held,
            percentage = percentage,
            status = status,
            requiredPercentage = requiredPercentage,
        )
    }
}

object ResultsParser {
    fun parse(html: String): ResultsSnapshot {
        val document = DOM.document(html)
        val semesters = mutableListOf<SemesterResult>()

        for (table in DOM.select(document, "table")) {
            val headers = headerNames(table)
            if (!headers.contains("sgpa") || !headers.contains("semester")) continue
            val rows = DOM.directRows(table)
            if (rows.isEmpty()) continue

            for ((index, row) in rows.withIndex()) {
                val cells = DOM.cellTexts(row)
                val isSummary = DOM.attr(row, "class").lowercase().contains("accordion-header") ||
                    (cells.size >= 9 && DOM.integer(cells.firstOrNull().orEmpty()) != null)
                if (!isSummary || cells.size < 7) continue

                fun cell(name: String, fallback: Int): String {
                    val column = headers.indexOf(name)
                    return if (column >= 0 && column < cells.size) cells[column]
                    else cells.getOrElse(fallback) { "" }
                }

                val number = cell("semester", 2).toIntOrNull() ?: (semesters.size + 1)
                val detailRow = rows.getOrNull(index + 1)
                val courseTable = detailRow?.let { DOM.first(it, "table") }
                val courses = courseTable?.let(::parseCourses) ?: emptyList()

                semesters.add(
                    SemesterResult(
                        number = number,
                        programme = cell("programme", 1),
                        batch = cell("batch", 3),
                        session = cell("session", 4),
                        notification = cell("notification no.", 5),
                        declarationDate = cell("declaration date", 6),
                        sgpa = DOM.number(cell("sgpa", 7)),
                        percentageText = cell("percentage", 8),
                        courses = courses,
                    ),
                )
            }
        }

        if (semesters.isEmpty()) throw PortalError.Parse("results", "no semesters")

        // Some legacy pages repeat a semester summary across layout tables.
        // Keep the copy with the most parsed courses.
        val byNumber = linkedMapOf<Int, SemesterResult>()
        for (semester in semesters) {
            val existing = byNumber[semester.number]
            if (existing != null && existing.courses.size >= semester.courses.size) continue
            byNumber[semester.number] = semester
        }
        return ResultsSnapshot(byNumber.values.sortedBy { it.number })
    }

    fun parseCourses(table: Element): List<CourseResult> {
        val courseRows = DOM.select(table, "tr.accordion-toggle")
        val componentTables = DOM.select(table, "div.accordian-body table")
        val headers = courseColumns(table)
        val results = mutableListOf<CourseResult>()

        for ((index, row) in courseRows.withIndex()) {
            val cells = DOM.cellTexts(row)
            if (cells.size < 6) continue
            val columns = headers.adapting(cells.size)
            fun value(column: Int?, fallback: Int): String {
                val i = column ?: fallback
                return cells.getOrElse(i) { "" }
            }
            val firstCell = DOM.directCells(row).firstOrNull()
            val idSpan = firstCell?.let { DOM.first(it, "span[id*=lblCrsid]") }
            val code = value(columns.code, 1)
            val title = value(columns.title, 2)
            val credits = DOM.number(value(columns.credits, 3)) ?: 0.0
            val grade = value(columns.grade, 4)
            val marks = DOM.number(value(columns.marks, 5)) ?: 0.0
            val idFromColumn = value(columns.courseId, -1)
            val spanText = DOM.text(idSpan)
            val courseId = if (spanText.isEmpty()) idFromColumn else spanText

            val components = mutableListOf<GradeComponent>()
            val componentTable = componentTables.getOrNull(index)
            if (componentTable != null) {
                for (componentRow in DOM.directRows(componentTable)) {
                    val componentCells = DOM.cellTexts(componentRow)
                    if (componentCells.size < 2) continue
                    val componentMarks = DOM.number(componentCells[1]) ?: continue
                    val name = componentCells[0]
                    if (name.isEmpty() || name.equals("componentname", ignoreCase = true)) continue
                    components.add(GradeComponent(name, componentMarks))
                }
            }

            results.add(
                CourseResult(
                    courseId = courseId.ifEmpty { code },
                    courseCode = code,
                    title = title,
                    credits = credits,
                    grade = grade,
                    marks = marks,
                    components = components,
                ),
            )
        }
        return results
    }

    private data class CourseColumns(
        val headerCount: Int,
        val courseId: Int?,
        val code: Int?,
        val title: Int?,
        val credits: Int?,
        val grade: Int?,
        val marks: Int?,
    ) {
        fun adapting(cellCount: Int): CourseColumns {
            val courseIdIndex = courseId ?: return this
            if (headerCount != cellCount + 1) return this
            fun adjust(index: Int?): Int? = index?.let { if (it > courseIdIndex) it - 1 else it }
            return CourseColumns(
                headerCount = cellCount,
                courseId = null,
                code = adjust(code),
                title = adjust(title),
                credits = adjust(credits),
                grade = adjust(grade),
                marks = adjust(marks),
            )
        }

        companion object {
            fun defaults(cellCount: Int): CourseColumns = if (cellCount >= 7) {
                CourseColumns(cellCount, 1, 2, 3, 4, 5, 6)
            } else {
                CourseColumns(cellCount, null, 1, 2, 3, 4, 5)
            }
        }
    }

    private fun courseColumns(table: Element): CourseColumns {
        val rows = DOM.directRows(table)
        val headerRow = rows.firstOrNull { DOM.select(it, "th").isNotEmpty() }
        val headers = headerRow?.let { DOM.cellTexts(it).map(::normalizedHeader) } ?: emptyList()
        val sampleCellCount = DOM.select(table, "tr.accordion-toggle").firstOrNull()
            ?.let { DOM.cellTexts(it).size } ?: 0
        if (headers.isEmpty()) return CourseColumns.defaults(sampleCellCount)

        fun index(needle: String): Int? = headers.indexOfFirst { it.contains(needle) }.takeIf { it >= 0 }
        return CourseColumns(
            headerCount = headers.size,
            courseId = index("course id"),
            code = index("course code"),
            title = index("course name") ?: index("course title"),
            credits = index("credit"),
            grade = index("grade"),
            marks = index("marks obtained"),
        )
    }

    private fun normalizedHeader(value: String): String = DOM.normalized(value)
        .lowercase()
        .replace(".", "")

    private fun headerNames(table: Element): List<String> {
        val row = DOM.first(table, "thead tr")
            ?: DOM.directRows(table).firstOrNull { DOM.select(it, "th").isNotEmpty() }
            ?: return emptyList()
        return DOM.cellTexts(row).map { it.lowercase() }
    }
}

object FeesParser {
    fun parseStatement(html: String, balanceText: String? = null): FeeStatement {
        val document = DOM.document(html)
        val table = DOM.byId(document, "cphMain_grdPayment")
        val receipts = mutableListOf<FeeReceipt>()

        if (table != null) {
            val rows = DOM.directRows(table)
            val headerRow = rows.firstOrNull { DOM.select(it, "th").isNotEmpty() }
            val headers = headerRow?.let { DOM.cellTexts(it).map { value -> value.lowercase() } } ?: emptyList()
            fun index(needle: String, fallback: Int): Int =
                headers.indexOfFirst { it.contains(needle) }.takeIf { it >= 0 } ?: fallback

            val numberIndex = index("receipt no", 1)
            val typeIndex = index("type of fee", 2)
            val amountIndex = index("amount", 3)
            val dateIndex = index("dated", 4)
            val statusIndex = index("status", 5)

            for (row in rows) {
                if (row === headerRow) continue
                val cells = DOM.cellTexts(row)
                val minimum = maxOf(numberIndex, amountIndex, dateIndex, statusIndex)
                if (cells.size <= minimum) continue
                val receiptNumber = cells[numberIndex]
                if (receiptNumber.isEmpty() || DOM.number(receiptNumber) == null) continue
                val printInput = DOM.select(row, "input[type=submit]").firstOrNull {
                    DOM.attr(it, "name").lowercase().contains("print")
                }
                val amountText = cells.getOrElse(amountIndex) { "" }
                receipts.add(
                    FeeReceipt(
                        receiptNumber = receiptNumber,
                        type = cells.getOrElse(typeIndex) { "" },
                        amount = DOM.number(amountText) ?: 0.0,
                        amountText = amountText,
                        date = cells.getOrElse(dateIndex) { "" },
                        status = cells.getOrElse(statusIndex) { "" },
                        printFieldName = printInput?.let { DOM.attr(it, "name") },
                    ),
                )
            }
        }

        val balance = DOM.normalized(balanceText.orEmpty())
        val isClear = balance.isEmpty() ||
            balance.lowercase().contains("no dues") ||
            (DOM.number(balance) ?: 0.0) <= 0
        if (receipts.isEmpty() && balance.isEmpty()) throw PortalError.Parse("fees", "receipt table")

        return FeeStatement(
            balanceText = balance.ifEmpty { "Not published" },
            isClear = isClear,
            receipts = receipts,
        )
    }

    fun parseReceiptDetail(html: String): ReceiptDetail {
        val document = DOM.document(html)
        val values = labelValuePairs(document)
        fun value(labels: List<String>): String {
            for (label in labels) {
                values[label.lowercase()]?.let { return it }
            }
            return ""
        }
        val receiptValue = value(listOf("receipt number"))
        val separator = receiptValue.indexOf(" - ")
        val receiptNumber = if (separator >= 0) receiptValue.substring(0, separator).trim() else receiptValue
        if (receiptNumber.isEmpty()) throw PortalError.Parse("receipt", "receipt number")

        return ReceiptDetail(
            receiptNumber = receiptNumber,
            registrationNumber = value(listOf("registration number")),
            name = value(listOf("name")),
            parentage = value(listOf("parentage")),
            batch = value(listOf("batch")),
            programme = value(listOf("programme")),
            contact = value(listOf("contact")),
            dated = value(listOf("dated")),
            depositedAmount = value(listOf("deposited amount")),
            depositedDate = value(listOf("deposited date")),
            transactionNumber = value(listOf("transaction number")),
            bankReferenceNumber = value(listOf("bank reference number")),
            paymentMode = value(listOf("payment mode")),
            paymentStatus = value(listOf("payment status")),
            accountNumber = value(listOf("account no", "account number")).ifEmpty { null },
        )
    }

    private fun labelValuePairs(document: Document): Map<String, String> {
        val result = linkedMapOf<String, String>()
        for (row in DOM.select(document, "table tr")) {
            val cells = DOM.select(row, "td, th")
            if (cells.size < 2) continue
            var index = 0
            while (index + 1 < cells.size) {
                val label = DOM.normalized(DOM.text(cells[index])).lowercase()
                val value = DOM.normalized(DOM.text(cells[index + 1]))
                if (label.isNotEmpty() && value.isNotEmpty()) result[label] = value
                index += 2
            }
        }
        return result
    }
}
