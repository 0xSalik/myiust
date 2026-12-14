package com.salikkhan.portico.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.salikkhan.portico.AppModel
import com.salikkhan.portico.ui.components.ErrorCard
import com.salikkhan.portico.ui.components.PorticoTopBar
import com.salikkhan.portico.ui.components.RefreshAction
import com.salikkhan.portico.ui.components.StageButton
import com.salikkhan.portico.ui.components.StageCard
import com.salikkhan.portico.ui.components.StageDivider
import com.salikkhan.portico.ui.components.StageFigure
import com.salikkhan.portico.ui.components.StageIconTile
import com.salikkhan.portico.ui.components.StageInitials
import com.salikkhan.portico.ui.components.StageLoading
import com.salikkhan.portico.ui.components.StageMeter
import com.salikkhan.portico.ui.components.StagePill
import com.salikkhan.portico.ui.components.StageQuietButton
import com.salikkhan.portico.ui.components.StageRow
import com.salikkhan.portico.ui.components.StageScreen
import com.salikkhan.portico.ui.components.StageSection
import com.salikkhan.portico.ui.components.StageTone
import com.salikkhan.portico.ui.components.StageValueRow
import com.salikkhan.portico.ui.theme.Stage
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

/**
 * Home: the student's standing at a glance. One number leads each card; the
 * rest are lines. Nothing is repeated between the header and the rows.
 */
@Composable
fun HomeScreen(
    model: AppModel,
    onOpenAttendance: () -> Unit,
    onOpenResults: () -> Unit,
    onOpenFees: () -> Unit,
    onOpenServices: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { model.loadHome() }

    Column {
        PorticoTopBar(
            title = greeting(model.profile?.name),
            subtitle = model.profile?.programme?.ifEmpty { null } ?: "IUST student portal",
            actions = {
                RefreshAction(onClick = { scope.launch { model.refreshHome() } }, busy = model.isLoadingDashboard)
            },
        )
        StageScreen(
            isRefreshing = model.isLoadingDashboard,
            onRefresh = { scope.launch { model.refreshHome() } },
        ) {
            if (model.isLoadingDashboard && model.dashboard == null) {
                item { StageCard { StageLoading("Reading your portal record…") } }
            }

            model.homeError?.let { error ->
                item {
                    ErrorCard(error, onRetry = { scope.launch { model.refreshHome() } })
                }
            }

            item {
                StageSection(title = "Attendance") {
                    Column {
                        val attendance = model.attendance
                        StageFigure(
                            value = attendance?.let { String.format("%.0f", it.overallPercentage) } ?: "—",
                            unit = if (attendance != null) "%" else null,
                            caption = attendance?.let {
                                "${it.totalAttended} of ${it.totalHeld} classes attended"
                            } ?: "Open attendance to load this term",
                            trailing = {
                                if (attendance != null) {
                                    StagePill(
                                        text = if (attendance.coursesBelowRequired > 0) {
                                            "${attendance.coursesBelowRequired} below"
                                        } else {
                                            "On track"
                                        },
                                        tone = if (attendance.coursesBelowRequired > 0) StageTone.Bad else StageTone.Good,
                                    )
                                }
                            },
                        )
                        if (attendance != null) {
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
                        StageDivider()
                        StageRow(
                            title = "Every course, month by month",
                            subtitle = "Tap a month for its class dates",
                            leading = { StageIconTile(Icons.Filled.CalendarMonth) },
                            trailing = { Chevron() },
                            onClick = onOpenAttendance,
                        )
                    }
                }
            }

            item {
                StageSection(title = "Academics") {
                    Column {
                        StageRow(
                            title = "Results",
                            subtitle = model.results?.calculatedCGPA?.let {
                                String.format("Calculated CGPA %.2f", it)
                            } ?: "Semester results and course marks",
                            leading = { StageIconTile(Icons.Filled.BarChart) },
                            trailing = { Chevron() },
                            onClick = onOpenResults,
                        )
                        StageDivider()
                        StageRow(
                            title = "Fees and receipts",
                            subtitle = model.dashboard?.balanceText?.ifEmpty { null } ?: "Balance and payment history",
                            leading = { StageIconTile(Icons.Filled.CurrencyRupee) },
                            trailing = { Chevron() },
                            onClick = onOpenFees,
                        )
                    }
                }
            }

            item {
                StageSection(title = "Portal") {
                    Column {
                        StageRow(
                            title = "All services",
                            subtitle = "Every portal service, native",
                            leading = { StageIconTile(Icons.Filled.Apps, tone = StageTone.Accent) },
                            trailing = { Chevron() },
                            onClick = onOpenServices,
                        )
                    }
                }
            }

            model.profile?.let { profile ->
                item {
                    StageSection(title = "Student") {
                        Column {
                            StageRow(
                                title = profile.name.ifEmpty { "Profile" },
                                subtitle = listOf(profile.registrationNumber, profile.rollNumber)
                                    .filter { it.isNotEmpty() }.joinToString(" · "),
                                leading = { StageInitials(profile.name.ifEmpty { "P" }) },
                            )
                            if (profile.batch.isNotEmpty() || profile.semester.isNotEmpty()) {
                                StageDivider()
                                StageValueRow(
                                    "Batch and semester",
                                    listOfNotNull(
                                        profile.batch.takeIf { it.isNotEmpty() },
                                        profile.semester.takeIf { it.isNotEmpty() }?.let { "Sem $it" },
                                    ).joinToString(" · "),
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "Portico reads the portal. The university's own record is always authoritative.",
                    style = Stage.type.caption,
                    color = Stage.colors.textFaint,
                    modifier = Modifier.padding(horizontal = Stage.space.md),
                )
            }
        }
    }
}

@Composable
private fun Chevron() {
    Icon(
        Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = Stage.colors.iconFaint,
    )
}

private fun greeting(name: String?): String {
    val first = name?.trim()?.split(" ")?.firstOrNull()?.takeIf { it.isNotEmpty() }
    return if (first == null) "Welcome" else "Hello, $first"
}
