package com.salikkhan.portico.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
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
import com.salikkhan.portico.AppModel
import com.salikkhan.portico.data.CourseResult
import com.salikkhan.portico.data.SemesterResult
import com.salikkhan.portico.ui.components.EmptyState
import com.salikkhan.portico.ui.components.ErrorCard
import com.salikkhan.portico.ui.components.LoadingState
import com.salikkhan.portico.ui.components.PorticoTopBar
import com.salikkhan.portico.ui.components.RefreshAction
import com.salikkhan.portico.ui.components.StageButton
import com.salikkhan.portico.ui.components.StageCard
import com.salikkhan.portico.ui.components.StageDivider
import com.salikkhan.portico.ui.components.StageFigure
import com.salikkhan.portico.ui.components.StagePill
import com.salikkhan.portico.ui.components.StageRow
import com.salikkhan.portico.ui.components.StageScreen
import com.salikkhan.portico.ui.components.StageSection
import com.salikkhan.portico.ui.components.StageTone
import com.salikkhan.portico.ui.components.StageValueRow
import com.salikkhan.portico.ui.theme.Stage
import kotlinx.coroutines.launch

/** Results: the calculated CGPA leads, then each semester's own record. */
@Composable
fun ResultsScreen(
    model: AppModel,
    onOpenCourse: (Int, String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val results = model.results
    var expanded by remember { mutableStateOf<Set<Int>>(emptySet()) }
    LaunchedEffect(results?.lastUpdated) {
        results?.latestSemester?.let { expanded = setOf(it.number) }
    }

    Column {
        PorticoTopBar(
            title = "Results",
            actions = {
                RefreshAction(
                    onClick = { scope.launch { model.beginResults() } },
                    busy = model.isLoadingChallenge,
                )
            },
        )
        when {
            results == null && model.isLoadingChallenge -> LoadingState("Requesting a fresh portal code…")
            results == null -> EmptyState(
                title = "Results are protected",
                message = model.resultsError
                    ?: "The portal asks for a human-solved image code before it shows results. Portico never solves it for you.",
                icon = Icons.Filled.Lock,
                action = {
                    StageButton(
                        text = "Get results",
                        onClick = { scope.launch { model.beginResults() } },
                        modifier = Modifier.fillMaxWidth(0.7f),
                    )
                },
            )
            else -> StageScreen(
                isRefreshing = model.isLoadingChallenge,
                onRefresh = { scope.launch { model.beginResults() } },
            ) {
                item {
                    StageSection(
                        title = "Standing",
                        footer = "The portal publishes SGPA per semester. This CGPA is credit-weighted across the courses Portico can read.",
                    ) {
                        Column {
                            StageFigure(
                                value = results.calculatedCGPA?.let { String.format("%.2f", it) } ?: "—",
                                caption = "${results.semesters.size} semesters · ${results.totalCredits.toInt()} credits",
                                trailing = {
                                    results.latestSemester?.sgpa?.let {
                                        StagePill(String.format("SGPA %.2f", it), StageTone.Accent)
                                    }
                                },
                            )
                        }
                    }
                }

                model.resultsError?.let { error ->
                    item { ErrorCard(error, onRetry = { scope.launch { model.beginResults() } }) }
                }

                results.sortedSemesters.reversed().forEach { semester ->
                    item(key = semester.number) {
                        SemesterSection(
                            semester = semester,
                            expanded = semester.number in expanded,
                            onToggle = {
                                expanded = if (semester.number in expanded) expanded - semester.number else expanded + semester.number
                            },
                            onOpenCourse = { onOpenCourse(semester.number, it.courseCode) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SemesterSection(
    semester: SemesterResult,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenCourse: (CourseResult) -> Unit,
) {
    StageSection(title = "Semester ${semester.number}") {
        Column {
            StageRow(
                title = semester.session.ifEmpty { "Semester ${semester.number}" },
                subtitle = "${semester.courses.size} courses · ${semester.totalCredits.toInt()} credits",
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        semester.sgpa?.let {
                            Text(String.format("%.2f", it), style = Stage.type.figure, color = Stage.colors.textStrong)
                        }
                        Icon(
                            if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (expanded) "Collapse" else "Expand",
                            tint = Stage.colors.iconFaint,
                        )
                    }
                },
                onClick = onToggle,
            )
            if (expanded) {
                semester.courses.forEach { course ->
                    StageDivider()
                    StageRow(
                        title = course.title,
                        subtitle = "${course.courseCode} · ${course.credits.toInt()} credits",
                        trailing = {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(course.grade, style = Stage.type.bodyStrong, color = Stage.colors.textStrong)
                                Spacer(Modifier.height(Stage.space.xxs))
                                Text(
                                    String.format("%.0f", course.marks),
                                    style = Stage.type.caption,
                                    color = Stage.colors.text,
                                )
                            }
                        },
                        onClick = { onOpenCourse(course) },
                    )
                }
                if (semester.declarationDate.isNotEmpty()) {
                    StageDivider()
                    StageValueRow("Declared", semester.declarationDate)
                }
            }
        }
    }
}

/** One course: its grade, and the components the portal published. */
@Composable
fun ResultsCourseDetailScreen(
    model: AppModel,
    semesterNumber: Int,
    courseCode: String,
    onBack: () -> Unit,
) {
    val semester = model.results?.semesters?.firstOrNull { it.number == semesterNumber }
    val course = semester?.courses?.firstOrNull { it.courseCode == courseCode }

    Column {
        PorticoTopBar(title = course?.title ?: "Course", onBack = onBack)
        if (course == null) {
            EmptyState(title = "Course unavailable", message = "This course is not in the loaded results.")
            return@Column
        }
        StageScreen {
            item {
                StageSection(title = "Grade") {
                    Column {
                        StageFigure(
                            value = course.grade,
                            caption = course.courseCode,
                            trailing = {
                                StagePill(String.format("%.0f marks", course.marks), StageTone.Accent)
                            },
                        )
                        StageValueRow("Credits", course.credits.toInt().toString())
                        StageDivider()
                        StageValueRow("Semester", "${semester?.number ?: semesterNumber}")
                    }
                }
            }
            if (course.components.isNotEmpty()) {
                item {
                    StageSection(title = "Components") {
                        Column {
                            course.components.forEachIndexed { index, component ->
                                if (index > 0) StageDivider()
                                StageValueRow(component.name, String.format("%.0f", component.marks))
                            }
                        }
                    }
                }
            }
            item {
                Text(
                    "Marks and grades are the portal's own. Portico does not recalculate them.",
                    style = Stage.type.caption,
                    color = Stage.colors.textFaint,
                    modifier = Modifier.padding(horizontal = Stage.space.md),
                )
            }
        }
    }
}
