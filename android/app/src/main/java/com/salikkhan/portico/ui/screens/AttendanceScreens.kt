package com.salikkhan.portico.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.salikkhan.portico.AppModel
import com.salikkhan.portico.data.AttendanceProjection
import com.salikkhan.portico.data.AttendanceSnapshot
import com.salikkhan.portico.data.formatOneDecimal
import com.salikkhan.portico.ui.components.AttendanceBar
import com.salikkhan.portico.ui.components.ErrorCard
import com.salikkhan.portico.ui.components.ErrorState
import com.salikkhan.portico.ui.components.LabeledValue
import com.salikkhan.portico.ui.components.LoadingState
import com.salikkhan.portico.ui.components.NoticeCard
import com.salikkhan.portico.ui.components.PorticoTopBar
import com.salikkhan.portico.ui.components.RefreshAction
import com.salikkhan.portico.ui.components.SectionHeader
import com.salikkhan.portico.ui.components.StatusPill
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttendanceScreen(
    model: AppModel,
    onOpenCourse: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { model.loadAttendanceIfNeeded() }
    var menuExpanded by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        PorticoTopBar(
            title = "Attendance",
            actions = {
                RefreshAction(
                    onClick = { scope.launch { model.loadAttendance(force = true) } },
                    enabled = !model.isLoadingAttendance,
                )
            },
        )
        val overview = model.attendance
        when {
            overview == null && model.isLoadingAttendance -> LoadingState("Reading your monthly attendance…")
            overview == null && model.attendanceError != null -> ErrorState(
                title = "Attendance unavailable",
                message = model.attendanceError ?: "The portal did not return attendance.",
                onRetry = { scope.launch { model.loadAttendance(force = true) } },
            )
            overview == null -> LoadingState("Reading your monthly attendance…")
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    OverallAttendanceCard(
                        percentage = overview.overallPercentage,
                        attended = overview.totalAttended,
                        held = overview.totalHeld,
                        required = overview.requiredPercentage,
                        below = overview.coursesBelowRequired,
                    )
                }
                if (model.availableSessions.isNotEmpty()) {
                    item {
                        ExposedDropdownMenuBox(
                            expanded = menuExpanded,
                            onExpandedChange = { if (!model.isLoadingAttendance) menuExpanded = !menuExpanded },
                        ) {
                            OutlinedTextField(
                                value = model.sessionName ?: model.availableSessions.first(),
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Session") },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuExpanded)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(),
                                shape = RoundedCornerShape(14.dp),
                            )
                            ExposedDropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                            ) {
                                for (session in model.availableSessions) {
                                    DropdownMenuItem(
                                        text = { Text(session) },
                                        onClick = {
                                            menuExpanded = false
                                            scope.launch { model.loadAttendance(session) }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                item {
                    model.attendanceError?.let { error ->
                        ErrorCard(
                            title = "Attendance could not be refreshed",
                            message = error,
                            onRetry = { scope.launch { model.loadAttendance(force = true) } },
                        )
                    }
                }
                item { SectionHeader("Courses") }
                if (overview.courses.isEmpty()) {
                    item {
                        NoticeCard(
                            icon = Icons.Filled.Info,
                            title = "No records",
                            message = "The portal did not publish monthly attendance for this session.",
                        )
                    }
                } else {
                    val sorted = overview.courses.sortedWith(
                        compareBy<AttendanceSnapshot> { if (it.isBelowRequired) 0 else 1 }
                            .thenBy { it.courseName },
                    )
                    for (course in sorted) {
                        item(key = course.courseId) {
                            CourseAttendanceRow(course) { onOpenCourse(course.courseId) }
                        }
                    }
                }
                item {
                    NoticeCard(
                        icon = Icons.Filled.Info,
                        title = "About this view",
                        message = "Monthly counts and the status text come from the portal. Eligibility arrows are calculated from those counts and the portal's required percentage.",
                        container = MaterialTheme.colorScheme.secondaryContainer,
                        content = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun OverallAttendanceCard(
    percentage: Double,
    attended: Int,
    held: Int,
    required: Double,
    below: Int,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (below > 0) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "${percentage.formatOneDecimal()}%",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = if (below > 0) MaterialTheme.colorScheme.onErrorContainer
                    else MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "attended",
                    modifier = Modifier.padding(bottom = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (below > 0) MaterialTheme.colorScheme.onErrorContainer
                    else MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { (percentage / 100.0).coerceIn(0.0, 1.0).toFloat() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp),
                color = if (below > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "$attended of $held classes · required ${required.formatOneDecimal()}%",
                style = MaterialTheme.typography.bodySmall,
                color = if (below > 0) MaterialTheme.colorScheme.onErrorContainer
                else MaterialTheme.colorScheme.onPrimaryContainer,
            )
            if (below > 0) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Warning, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "$below ${if (below == 1) "course is" else "courses are"} below the required percentage.",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CourseAttendanceRow(course: AttendanceSnapshot, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        course.courseName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "${course.attended} / ${course.held} classes",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "${course.percentage.formatOneDecimal()}%",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (course.isBelowRequired) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary,
                    )
                    StatusPill(if (course.isBelowRequired) "Below" else "Clear", good = !course.isBelowRequired)
                }
                Icon(
                    Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .size(18.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            AttendanceBar(course.percentage, course.requiredPercentage)
        }
    }
}

@Composable
fun AttendanceDetailScreen(model: AppModel, courseId: String, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val course = model.attendance?.courses?.firstOrNull { it.courseId == courseId }
    Column(Modifier.fillMaxSize()) {
        PorticoTopBar(
            title = "Course attendance",
            onBack = onBack,
            actions = {
                RefreshAction(
                    onClick = { scope.launch { model.loadAttendance(force = true) } },
                    enabled = !model.isLoadingAttendance,
                )
            },
        )
        if (course == null) {
            ErrorState(
                title = "Course unavailable",
                message = "The attendance snapshot no longer contains this course.",
                onRetry = onBack,
            )
            return@Column
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (course.isBelowRequired) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.primaryContainer,
                    ),
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Text(course.courseName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "${course.percentage.formatOneDecimal()}%",
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "${course.attended} attended of ${course.held} held · required ${course.requiredPercentage.formatOneDecimal()}%",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(10.dp))
                        AttendanceBar(course.percentage, course.requiredPercentage)
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LabeledValue("Session", course.session, Modifier.weight(1f))
                    LabeledValue("Portal status", course.status, Modifier.weight(1f))
                }
            }
            item { SectionHeader("Monthly record") }
            if (course.months.isEmpty()) {
                item {
                    Text(
                        "The portal did not publish month-by-month counts for this course.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            for ((index, month) in course.months.withIndex()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        month.month,
                                        modifier = Modifier.width(52.dp),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    LinearProgressIndicator(
                                        progress = { (month.attended / course.held.coerceAtLeast(1).toDouble()).coerceIn(0.0, 1.0).toFloat() },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(7.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        "${month.attended}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                                if (index < course.months.lastIndex) {
                                    androidx.compose.material3.HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item { SectionHeader("Eligibility calculator") }
            item { ProjectionCard(course.projection, course.requiredPercentage) }
            item {
                NoticeCard(
                    icon = Icons.Filled.Info,
                    title = "A projection, not a decision",
                    message = "This uses the portal's counts and required percentage. Department rules may differ, so treat it as a planning aid.",
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    content = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

@Composable
private fun ProjectionCard(projection: AttendanceProjection, required: Double) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp)) {
            if (projection.mustAttend > 0) {
                Text(
                    "Attend the next ${projection.mustAttend} ${if (projection.mustAttend == 1) "class" else "classes"}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "At that point the calculated percentage is about ${projection.percentageAfterAttending.formatOneDecimal()}% (target ${required.formatOneDecimal()}%).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    "You can miss ${projection.canMiss} ${if (projection.canMiss == 1) "class" else "classes"}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "This keeps the calculated percentage at or above ${required.formatOneDecimal()}%. Past performance never guarantees future eligibility.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
