package com.salikkhan.portico.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import com.salikkhan.portico.CaptchaModule
import com.salikkhan.portico.ui.components.PorticoTopBar
import com.salikkhan.portico.ui.components.StageButton
import com.salikkhan.portico.ui.components.StageCard
import com.salikkhan.portico.ui.components.StageMessage
import com.salikkhan.portico.ui.components.StageQuietButton
import com.salikkhan.portico.ui.components.StageScreen
import com.salikkhan.portico.ui.components.StageSection
import com.salikkhan.portico.ui.components.StageTone
import com.salikkhan.portico.ui.theme.Stage
import kotlinx.coroutines.launch

/** Awards: a semester, then the portal's human-solved code. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AwardsScreen(model: AppModel, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var semester by remember {
        mutableStateOf(model.profile?.semester?.filter { it.isDigit() }?.takeIf { it.isNotEmpty() } ?: "1")
    }
    var expanded by remember { mutableStateOf(false) }
    var showPortal by remember { mutableStateOf(false) }
    val tables = (model.captchaTablesModule as? CaptchaModule.Awards)?.let { model.captchaTables }

    Column {
        PorticoTopBar(title = "Awards", onBack = onBack)
        StageScreen {
            if (tables != null) {
                tables.tables.forEachIndexed { index, table ->
                    item(key = "table-$index") {
                        StageSection(title = table.caption ?: "Awards") { StageTable(table) }
                    }
                }
                item {
                    StageQuietButton("New query", onClick = { model.clearCaptchaTables() })
                }
            } else {
                item {
                    StageCard {
                        StageMessage(
                            title = "Protected query",
                            body = "Awards sits behind the portal's image code. Choose a semester, then type the code yourself. Portico never solves or stores it.",
                            tone = StageTone.Accent,
                            icon = Icons.Filled.Lock,
                        )
                    }
                }
                item {
                    StageSection(title = "Semester") {
                        ExposedDropdownMenuBox(
                            expanded = expanded,
                            onExpandedChange = { if (!model.isLoadingChallenge) expanded = it },
                            modifier = Modifier.padding(Stage.space.sm),
                        ) {
                            OutlinedTextField(
                                value = "Semester $semester",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Semester", style = Stage.type.label) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                                shape = Stage.shape.md,
                                modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true).padding(horizontal = Stage.space.xs),
                            )
                            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                for (number in 1..8) {
                                    DropdownMenuItem(
                                        text = { Text("Semester $number", style = Stage.type.body) },
                                        onClick = {
                                            expanded = false
                                            semester = number.toString()
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                item {
                    StageButton(
                        text = "Get awards",
                        busy = model.isLoadingChallenge,
                        onClick = { scope.launch { model.beginAwards(semester) } },
                    )
                }
            }
            item {
                StageQuietButton("Open the official Awards page", onClick = { showPortal = true })
            }
        }
    }

    if (showPortal) {
        com.salikkhan.portico.ui.components.PortalPageDialog(
            model = model,
            title = "Awards",
            path = "/Services/Awards",
            onDismiss = { showPortal = false },
        )
    }
}

/** Courses for Exam: a session, then the portal's code. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoursesForExamScreen(model: AppModel, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var session by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var showPortal by remember { mutableStateOf(false) }
    val tables = (model.captchaTablesModule as? CaptchaModule.CoursesForExam)?.let { model.captchaTables }

    LaunchedEffect(Unit) {
        model.loadAvailableSessions()
        if (session.isEmpty()) {
            session = model.sessionName ?: model.availableSessions.firstOrNull() ?: "AUTUMN-2026"
        }
    }
    val options = (listOf(session) + model.availableSessions).filter { it.isNotEmpty() }.distinct()

    Column {
        PorticoTopBar(title = "Courses for Exam", onBack = onBack)
        StageScreen {
            if (tables != null) {
                tables.tables.forEachIndexed { index, table ->
                    item(key = "table-$index") {
                        StageSection(title = table.caption ?: "Courses") { StageTable(table) }
                    }
                }
                item { StageQuietButton("New query", onClick = { model.clearCaptchaTables() }) }
            } else {
                item {
                    StageCard {
                        StageMessage(
                            title = "Protected query",
                            body = "The portal asks for a session, then a human-solved image code, before it lists exam courses. This is a read-only eligibility view.",
                            tone = StageTone.Accent,
                            icon = Icons.Filled.Lock,
                        )
                    }
                }
                item {
                    StageSection(title = "Session") {
                        ExposedDropdownMenuBox(
                            expanded = expanded,
                            onExpandedChange = { if (!model.isLoadingChallenge) expanded = it },
                            modifier = Modifier.padding(Stage.space.sm),
                        ) {
                            OutlinedTextField(
                                value = session,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Term", style = Stage.type.label) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                                shape = Stage.shape.md,
                                modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true).padding(horizontal = Stage.space.xs),
                            )
                            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                options.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option, style = Stage.type.body) },
                                        onClick = {
                                            expanded = false
                                            session = option
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                item {
                    StageButton(
                        text = "Get courses",
                        busy = model.isLoadingChallenge,
                        enabled = session.isNotEmpty(),
                        onClick = { scope.launch { model.beginCoursesForExam(session) } },
                    )
                }
            }
            item {
                StageQuietButton("Open the official page", onClick = { showPortal = true })
            }
        }
    }

    if (showPortal) {
        com.salikkhan.portico.ui.components.PortalPageDialog(
            model = model,
            title = "Courses for Exam",
            path = "/Services/CoursesForExam",
            onDismiss = { showPortal = false },
        )
    }
}
