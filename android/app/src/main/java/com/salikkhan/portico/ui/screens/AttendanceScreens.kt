package com.salikkhan.portico.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.salikkhan.portico.AppModel
import com.salikkhan.portico.dailyKey
import com.salikkhan.portico.data.AttendanceMonthOption
import com.salikkhan.portico.data.AttendanceSnapshot
import com.salikkhan.portico.data.Course
import com.salikkhan.portico.ui.components.ErrorCard
import com.salikkhan.portico.ui.components.ErrorState
import com.salikkhan.portico.ui.components.LoadingState
import com.salikkhan.portico.ui.components.PorticoTopBar
import com.salikkhan.portico.ui.components.RefreshAction
import com.salikkhan.portico.ui.components.StageCard
import com.salikkhan.portico.ui.components.StageDivider
import com.salikkhan.portico.ui.components.StageFigure
import com.salikkhan.portico.ui.components.StageLoading
import com.salikkhan.portico.ui.components.StageMeter
import com.salikkhan.portico.ui.components.StagePill
import com.salikkhan.portico.ui.components.StageRow
import com.salikkhan.portico.ui.components.StageScreen
import com.salikkhan.portico.ui.components.StageSection
import com.salikkhan.portico.ui.components.StageTone
import com.salikkhan.portico.ui.components.StageValueRow
import com.salikkhan.portico.ui.theme.Stage
import kotlinx.coroutines.launch

/** Attendance: the term's standing, then every course. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttendanceScreen(
    model: AppModel,
    onOpenCourse: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { model.loadAttendanceIfNeeded() }

    Column {
        PorticoTopBar(
            title = "Attendance",
            subtitle = model.sessionName,
            actions = {
                RefreshAction(
                    onClick = { scope.launch { model.loadAttendance(force = true) } },
                    busy = model.isLoadingAttendance,
                )
            },
        )
        val attendance = model.attendance
        when {
            attendance == null && model.isLoadingAttendance ->
                LoadingState("Reading attendance for every course…")
            attendance == null && model.attendanceError != null ->
                ErrorState(
                    message = model.attendanceError!!,
                    onRetry = { scope.launch { model.loadAttendance(force = true) } },
                )
            attendance == null -> LoadingState("Reading attendance…")
            else -> StageScreen(
                isRefreshing = model.isLoadingAttendance,
                onRefresh = { scope.launch { model.loadAttendance(force = true) } },
            ) {
                item {
                    StageSection(title = "This term") {
                        Column {
                            StageFigure(
                                value = String.format("%.1f", attendance.overallPercentage),
                                unit = "%",
                                caption = "${attendance.totalAttended} attended of ${attendance.totalHeld} held",
                                trailing = {
                                    StagePill(
                                        if (attendance.coursesBelowRequired > 0) {
                                            "${attendance.coursesBelowRequired} below"
                                        } else {
                                            "On track"
                                        },
                                        if (attendance.coursesBelowRequired > 0) StageTone.Bad else StageTone.Good,
                                    )
                                },
                            )
                            StageMeter(
                                fraction = attendance.overallPercentage / 100.0,
                                modifier = Modifier.padding(horizontal = Stage.space.row),
                                tint = if (attendance.overallPercentage >= attendance.requiredPercentage) {
                                    Stage.colors.success
                                } else {
                                    Stage.colors.danger
                                },
                            )
                            Spacer(Modifier.height(Stage.space.sm))
                            StageValueRow("Required", "${attendance.requiredPercentage.toInt()}%")
                        }
                    }
                }

                if (model.availableSessions.isNotEmpty()) {
                    item {
                        StageSection(
                            title = "Session",
                            footer = "Changing the session reads that term from the portal.",
                        ) {
                            var expanded by remember { mutableStateOf(false) }
                            ExposedDropdownMenuBox(
                                expanded = expanded,
                                onExpandedChange = { expanded = it },
                                modifier = Modifier.padding(Stage.space.sm),
                            ) {
                                OutlinedTextField(
                                    value = model.sessionName ?: model.availableSessions.first(),
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Term") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                                    shape = Stage.shape.md,
                                    modifier = Modifier
                                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true)
                                        .padding(horizontal = Stage.space.xs),
                                )
                                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                    model.availableSessions.forEach { session ->
                                        DropdownMenuItem(
                                            text = { Text(session, style = Stage.type.body) },
                                            onClick = {
                                                expanded = false
                                                scope.launch { model.loadAttendance(session = session) }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    StageSection(
                        title = "Courses",
                        footer = "Figures come from the portal's own totals. Tap a course for its months.",
                    ) {
                        Column {
                            val sorted = attendance.courses.sortedWith(
                                compareByDescending<AttendanceSnapshot> { it.isBelowRequired }
                                    .thenBy { it.courseName },
                            )
                            sorted.forEachIndexed { index, course ->
                                if (index > 0) StageDivider()
                                StageRow(
                                    title = course.courseName,
                                    subtitle = "${course.attended} of ${course.held} classes",
                                    trailing = {
                                        Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                                            Text(
                                                String.format("%.0f%%", course.percentage),
                                                style = Stage.type.bodyStrong,
                                                color = if (course.isBelowRequired) Stage.colors.dangerText else Stage.colors.textStrong,
                                            )
                                            Spacer(Modifier.height(Stage.space.xxs))
                                            Text(
                                                if (course.held == 0) "No classes" else if (course.isBelowRequired) "Shortage" else "Clear",
                                                style = Stage.type.caption,
                                                color = if (course.isBelowRequired) Stage.colors.dangerText else Stage.colors.text,
                                            )
                                        }
                                    },
                                    onClick = { onOpenCourse(course.courseId) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One course: its summary, then a row per month that opens that month's dates. */
@Composable
fun AttendanceDetailScreen(
    model: AppModel,
    courseId: String,
    onBack: () -> Unit,
    onOpenMonth: (String, String) -> Unit = { _, _ -> },
) {
    val scope = rememberCoroutineScope()
    val course = model.attendance?.courses?.firstOrNull { it.courseId == courseId }
    LaunchedEffect(Unit) { model.loadAttendanceMonthsIfNeeded() }

    Column {
        PorticoTopBar(title = course?.courseName ?: "Course", onBack = onBack)
        if (course == null) {
            ErrorState("This course is not in the loaded term.", title = "Course unavailable")
            return@Column
        }
        StageScreen(
            isRefreshing = model.isLoadingAttendance,
            onRefresh = { scope.launch { model.loadAttendance(force = true) } },
        ) {
            item {
                StageSection(title = "Summary") {
                    Column {
                        StageFigure(
                            value = String.format("%.1f", course.percentage),
                            unit = "%",
                            caption = "${course.attended} attended · ${course.held} held",
                            trailing = {
                                StagePill(
                                    if (course.held == 0) "No classes" else if (course.isBelowRequired) "Shortage" else "Clear",
                                    if (course.held == 0) StageTone.Neutral else if (course.isBelowRequired) StageTone.Bad else StageTone.Good,
                                )
                            },
                        )
                        StageMeter(
                            fraction = course.percentage / 100.0,
                            modifier = Modifier.padding(horizontal = Stage.space.row),
                            tint = when {
                                course.held == 0 -> Stage.colors.iconFaint
                                course.isBelowRequired -> Stage.colors.danger
                                else -> Stage.colors.success
                            },
                        )
                        Spacer(Modifier.height(Stage.space.sm))
                        StageValueRow("Required", "${course.requiredPercentage.toInt()}%")
                        StageDivider()
                        StageValueRow("Session", course.session)
                    }
                }
            }

            item {
                StageSection(
                    title = "By month",
                    footer = "Tap a month to see every class date the portal recorded for it.",
                ) {
                    Column {
                        if (course.months.isEmpty()) {
                            StageRow(title = "No monthly classes recorded yet")
                        } else {
                            course.months.forEachIndexed { index, month ->
                                if (index > 0) StageDivider()
                                StageRow(
                                    title = month.month,
                                    subtitle = "${month.attended} attended",
                                    leading = { StageIconTileMonth() },
                                    trailing = {
                                        Icon(
                                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = Stage.colors.iconFaint,
                                        )
                                    },
                                    onClick = { onOpenMonth(course.courseId, month.month) },
                                )
                            }
                        }
                    }
                }
            }

            item {
                val projection = course.projection
                StageSection(
                    title = "Projection",
                    footer = "An estimate. It assumes every future class counts toward this course.",
                ) {
                    Column {
                        when {
                            course.held == 0 -> StageRow(title = "No classes recorded yet, so there is no projection.")
                            course.isBelowRequired -> {
                                StageRow(
                                    title = if (projection.mustAttend == 0) {
                                        "You are at the required level."
                                    } else {
                                        "Attend ${projection.mustAttend} more ${if (projection.mustAttend == 1) "class" else "classes"} to reach ${course.requiredPercentage.toInt()}%"
                                    },
                                )
                                if (projection.mustAttend > 0) {
                                    StageDivider()
                                    StageValueRow(
                                        "Estimated after that",
                                        String.format("%.1f%%", projection.percentageAfterAttending),
                                    )
                                }
                            }
                            else -> StageRow(
                                title = if (projection.canMiss == 0) {
                                    "Every future class needs attention to stay above the requirement."
                                } else {
                                    "You can miss ${projection.canMiss} ${if (projection.canMiss == 1) "class" else "classes"} and stay at or above ${course.requiredPercentage.toInt()}%"
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StageIconTileMonth() {
    com.salikkhan.portico.ui.components.StageIconTile(Icons.Filled.CalendarMonth)
}

/**
 * The portal's day-by-day grid for one course and month: the weekday and the
 * full date beside the count the portal recorded.
 */
@Composable
fun AttendanceDailyScreen(
    model: AppModel,
    courseId: String,
    monthShort: String,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val course = model.attendance?.courses?.firstOrNull { it.courseId == courseId }
    val option = model.attendanceMonths.firstOrNull { it.shortLabel == monthShort }
        ?: AttendanceMonthOption.fromShortLabel(monthShort)

    LaunchedEffect(courseId, monthShort) {
        model.loadAttendanceMonthsIfNeeded()
        val resolved = model.attendanceMonths.firstOrNull { it.shortLabel == monthShort }
            ?: AttendanceMonthOption.fromShortLabel(monthShort)
        if (course != null && resolved != null) {
            model.loadDailyAttendance(Course(course.courseId, course.courseName), course.session, resolved)
        }
    }

    val daily = option?.let { model.dailyAttendance[dailyKey(courseId, it.label)] }

    Column {
        PorticoTopBar(
            title = option?.label ?: monthShort,
            subtitle = course?.courseName,
            onBack = onBack,
            actions = {
                RefreshAction(
                    busy = model.isLoadingDaily,
                    onClick = {
                        val resolved = option ?: return@RefreshAction
                        if (course != null) {
                            scope.launch {
                                model.loadDailyAttendance(
                                    Course(course.courseId, course.courseName),
                                    course.session,
                                    resolved,
                                    force = true,
                                )
                            }
                        }
                    },
                )
            },
        )
        StageScreen(
            isRefreshing = model.isLoadingDaily,
            onRefresh = {
                val resolved = option
                if (course != null && resolved != null) {
                    scope.launch {
                        model.loadDailyAttendance(
                            Course(course.courseId, course.courseName),
                            course.session,
                            resolved,
                            force = true,
                        )
                    }
                }
            },
        ) {
            when {
                model.isLoadingDaily && daily == null ->
                    item { StageCard { StageLoading("Reading the portal's daily grid…") } }
                daily != null && daily.days.isNotEmpty() -> {
                    item {
                        StageSection(
                            title = "Class dates",
                            footer = "Each number is the class count the portal recorded for that date.",
                        ) {
                            Column {
                                daily.days.forEachIndexed { index, day ->
                                    if (index > 0) StageDivider()
                                    StageRow(
                                        title = day.weekday?.let { "$it, ${day.day} ${option?.label ?: monthShort}" }
                                            ?: "Day ${day.day}",
                                        subtitle = day.dateLabel,
                                        trailing = {
                                            Text(
                                                day.value,
                                                style = Stage.type.figure,
                                                color = if ((day.count ?: 0) > 0) Stage.colors.textStrong else Stage.colors.textFaint,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                    item {
                        StageSection(title = "Summary") {
                            Column {
                                StageValueRow(
                                    "Month total",
                                    "${daily.total ?: daily.days.sumOf { it.count ?: 0 }}",
                                    emphasise = true,
                                )
                                course?.let {
                                    StageDivider()
                                    StageValueRow("Course total", "${it.attended}")
                                }
                                StageDivider()
                                StageValueRow("Session", daily.session)
                            }
                        }
                    }
                }
                daily != null -> item {
                    StageCard {
                        StageRow(
                            title = "No class dates recorded",
                            subtitle = "The portal has nothing for this course in ${option?.label ?: monthShort}.",
                        )
                    }
                }
                model.dailyError != null -> item {
                    ErrorCard(model.dailyError!!) {
                        val resolved = option ?: return@ErrorCard
                        if (course != null) {
                            scope.launch {
                                model.loadDailyAttendance(
                                    Course(course.courseId, course.courseName),
                                    course.session,
                                    resolved,
                                    force = true,
                                )
                            }
                        }
                    }
                }
                else -> item { StageCard { StageLoading("Reading the portal's daily grid…") } }
            }

            item {
                Text(
                    "Attendance is read-only in Portico. The portal is authoritative.",
                    style = Stage.type.caption,
                    color = Stage.colors.textFaint,
                    modifier = Modifier.padding(horizontal = Stage.space.md),
                )
            }
        }
    }
}
