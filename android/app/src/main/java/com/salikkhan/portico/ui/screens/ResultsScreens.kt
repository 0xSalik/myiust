package com.salikkhan.portico.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.salikkhan.portico.AppModel
import com.salikkhan.portico.data.CourseResult
import com.salikkhan.portico.data.GradeScale
import com.salikkhan.portico.data.SemesterResult
import com.salikkhan.portico.data.formatOneDecimal
import com.salikkhan.portico.data.formatTwoDecimals
import com.salikkhan.portico.ui.components.EmptyState
import com.salikkhan.portico.ui.components.ErrorCard
import com.salikkhan.portico.ui.components.LabeledValue
import com.salikkhan.portico.ui.components.LoadingState
import com.salikkhan.portico.ui.components.NoticeCard
import com.salikkhan.portico.ui.components.PorticoTopBar
import com.salikkhan.portico.ui.components.RefreshAction
import com.salikkhan.portico.ui.components.SectionHeader
import kotlinx.coroutines.launch

@Composable
fun ResultsScreen(
    model: AppModel,
    onOpenCourse: (Int, String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val results = model.results
    var expandedSemesters by remember { mutableStateOf<Set<Int>>(emptySet()) }

    LaunchedEffect(results?.lastUpdated) {
        results?.latestSemester?.let { expandedSemesters = setOf(it.number) }
    }

    Column(Modifier.fillMaxSize()) {
        PorticoTopBar(
            title = "Results",
            actions = {
                RefreshAction(
                    onClick = { scope.launch { model.beginResults() } },
                    enabled = !model.isLoadingChallenge,
                )
            },
        )
        when {
            results == null && model.isLoadingChallenge -> LoadingState("Requesting a fresh portal code…")
            results == null -> EmptyState(
                icon = Icons.Filled.Lock,
                title = "Results are protected",
                message = model.resultsError
                    ?: "The portal requires a human-solved image code before it will show results. Portico never solves it for you.",
                actionLabel = "Get results",
                onAction = { scope.launch { model.beginResults() } },
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item { ResultsSummaryCard(model) }
                item {
                    model.resultsError?.let { error ->
                        ErrorCard(
                            title = "Results could not be refreshed",
                            message = error,
                            onRetry = { scope.launch { model.beginResults() } },
                        )
                    }
                }
                item { SectionHeader("Semesters") }
                for (semester in results.sortedSemesters.reversed()) {
                    item(key = semester.number) {
                        SemesterCard(
                            semester = semester,
                            expanded = semester.number in expandedSemesters,
                            onToggle = {
                                expandedSemesters = if (semester.number in expandedSemesters) {
                                    expandedSemesters - semester.number
                                } else {
                                    expandedSemesters + semester.number
                                }
                            },
                            onOpenCourse = { course -> onOpenCourse(semester.number, course.courseCode) },
                        )
                    }
                }
                item {
                    NoticeCard(
                        icon = Icons.Filled.Info,
                        title = "Calculated CGPA",
                        message = "The portal publishes SGPA for each semester. The CGPA here is credit-weighted across the courses Portico can read, using the standard 10-point grade scale.",
                        container = MaterialTheme.colorScheme.secondaryContainer,
                        content = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun ResultsSummaryCard(model: AppModel) {
    val results = model.results ?: return
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text("Calculated CGPA", style = MaterialTheme.typography.labelMedium)
                    Text(
                        results.calculatedCGPA?.formatTwoDecimals() ?: "—",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Credits", style = MaterialTheme.typography.labelSmall)
                    Text(
                        results.totalCredits.formatOneDecimal(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "${results.semesters.size} ${if (results.semesters.size == 1) "semester" else "semesters"} · " +
                    "${results.semesters.sumOf { it.courses.size }} courses read from the portal",
                style = MaterialTheme.typography.bodySmall,
            )
            val latest = results.latestSemester
            if (latest != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Latest SGPA ${latest.sgpa?.formatTwoDecimals() ?: "—"} · ${latest.session}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SemesterCard(
    semester: SemesterResult,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenCourse: (CourseResult) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Semester ${semester.number}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "${semester.session} · ${semester.declarationDate}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "SGPA ${semester.sgpa?.formatTwoDecimals() ?: "—"}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        "${semester.totalCredits.formatOneDecimal()} credits",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse semester" else "Expand semester",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        LabeledValue("Programme", semester.programme, Modifier.weight(1f))
                        LabeledValue("Batch", semester.batch, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth()) {
                        LabeledValue("Notification", semester.notification, Modifier.weight(1f))
                        LabeledValue("Percentage", semester.percentageText, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    for ((index, course) in semester.courses.withIndex()) {
                        CourseResultRow(course) { onOpenCourse(course) }
                        if (index < semester.courses.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
                        }
                    }
                    if (semester.courses.isEmpty()) {
                        Text(
                            "No course rows were published for this semester.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CourseResultRow(course: CourseResult, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                course.title.ifEmpty { course.courseCode },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${course.courseCode} · ${course.credits.formatOneDecimal()} credits",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                course.grade.ifEmpty { "—" },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (course.grade.uppercase() == "F") MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.primary,
            )
            Text(
                "${course.marks.formatOneDecimal()} marks",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
fun ResultsCourseDetailScreen(
    model: AppModel,
    semesterNumber: Int,
    courseCode: String,
    onBack: () -> Unit,
) {
    val semester = model.results?.semesters?.firstOrNull { it.number == semesterNumber }
    val course = semester?.courses?.firstOrNull { it.courseCode == courseCode }
    Column(Modifier.fillMaxSize()) {
        PorticoTopBar(title = "Course result", onBack = onBack)
        if (semester == null || course == null) {
            EmptyState(
                icon = Icons.Filled.BarChart,
                title = "Course unavailable",
                message = "The loaded results no longer contain this course.",
                actionLabel = "Back",
                onAction = onBack,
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
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Text(course.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${course.courseCode} · ${course.courseId}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(14.dp))
                        Row {
                            Column(Modifier.weight(1f)) {
                                Text("Grade", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    course.grade.ifEmpty { "—" },
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(GradeScale.label(course.grade), style = MaterialTheme.typography.labelSmall)
                            }
                            Column(Modifier.weight(1f)) {
                                Text("Credits", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    course.credits.formatOneDecimal(),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text("Marks", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    course.marks.formatOneDecimal(),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LabeledValue("Semester", "${semester.number}", Modifier.weight(1f))
                    LabeledValue("Session", semester.session, Modifier.weight(1f))
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LabeledValue("SGPA", semester.sgpa?.formatTwoDecimals() ?: "—", Modifier.weight(1f))
                    LabeledValue("Declaration", semester.declarationDate, Modifier.weight(1f))
                }
            }
            item { SectionHeader("Grade components") }
            item {
                if (course.components.isEmpty()) {
                    Text(
                        "The portal did not publish component marks for this course.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            for ((index, component) in course.components.withIndex()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(component.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        component.marks.formatOneDecimal(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                if (index < course.components.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
                                }
                            }
                        }
                    }
                }
            }
            item {
                NoticeCard(
                    icon = Icons.Filled.Info,
                    title = "What the portal published",
                    message = "Marks, grades, and component names are shown as the portal returned them. Portico does not recompute a grade or submit a re-evaluation.",
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    content = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}
