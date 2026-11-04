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
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.salikkhan.portico.AppModel
import com.salikkhan.portico.CaptchaModule
import com.salikkhan.portico.data.PortalTable
import com.salikkhan.portico.ui.components.LoadingState
import com.salikkhan.portico.ui.components.NoticeCard
import com.salikkhan.portico.ui.components.PorticoTopBar
import com.salikkhan.portico.ui.components.SectionHeader
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AwardsScreen(model: AppModel, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var semester by remember { mutableStateOf(model.profile?.semester?.filter { it.isDigit() }?.takeIf { it.isNotEmpty() } ?: "1") }
    var menuExpanded by remember { mutableStateOf(false) }
    var showWeb by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }
    val tablesModule = model.captchaTablesModule
    val awardsModule = tablesModule as? CaptchaModule.Awards

    Column(Modifier.fillMaxSize()) {
        PorticoTopBar(
            title = "Awards",
            onBack = onBack,
            actions = {
                TextButton(onClick = { showConfirm = true }) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Portal")
                }
            },
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                NoticeCard(
                    icon = Icons.Filled.Info,
                    title = "Protected query",
                    message = "Awards is behind the portal's image code. Choose a semester, then enter the code yourself in the dialog. Portico does not solve or store it.",
                )
            }
            item {
                ExposedDropdownMenuBox(
                    expanded = menuExpanded,
                    onExpandedChange = { if (!model.isLoadingChallenge) menuExpanded = !menuExpanded },
                ) {
                    OutlinedTextField(
                        value = "Semester $semester",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Semester") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(),
                        shape = RoundedCornerShape(14.dp),
                    )
                    ExposedDropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        for (number in 1..8) {
                            DropdownMenuItem(
                                text = { Text("Semester $number") },
                                onClick = {
                                    semester = number.toString()
                                    menuExpanded = false
                                },
                            )
                        }
                    }
                }
            }
            item {
                Button(
                    onClick = { scope.launch { model.beginAwards(semester) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    enabled = !model.isLoadingChallenge,
                    shape = RoundedCornerShape(14.dp),
                ) {
                    if (model.isLoadingChallenge) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (model.isLoadingChallenge) "Requesting code…" else "Get awards")
                }
            }
            if (awardsModule != null) {
                item {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Semester ${awardsModule.semester}",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                "Read-only table from the portal",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = { model.clearCaptchaTables() }) { Text("New query") }
                    }
                }
                val tables = model.captchaTables?.tables.orEmpty()
                if (tables.isEmpty()) {
                    item { Text("The portal returned no award rows.", style = MaterialTheme.typography.bodyMedium) }
                } else {
                    for (table in tables) {
                        item(key = table.id) { PortalTableView(table) }
                    }
                }
                item {
                    NoticeCard(
                        icon = Icons.Filled.Star,
                        title = "Portal record only",
                        message = "Awards are read from the portal and not submitted anywhere. Confirm details with the examination office.",
                        container = MaterialTheme.colorScheme.secondaryContainer,
                        content = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("Open the official Awards page?") },
            text = { Text("Portico will open the portal page and will not submit anything. The native table is the safer read-only path.") },
            confirmButton = {
                TextButton(onClick = { showConfirm = false; showWeb = true }) { Text("Open page") }
            },
            dismissButton = { TextButton(onClick = { showConfirm = false }) { Text("Cancel") } },
        )
    }
    if (showWeb) {
        com.salikkhan.portico.ui.components.PortalPageDialog(
            model = model,
            title = "Awards",
            path = "/Services/Awards",
            onDismiss = { showWeb = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoursesForExamScreen(model: AppModel, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var session by remember { mutableStateOf(model.sessionName ?: model.registration?.session ?: "") }
    var menuExpanded by remember { mutableStateOf(false) }
    var showWeb by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        model.loadAvailableSessions()
        if (session.isEmpty()) {
            session = model.availableSessions.firstOrNull()
                ?: model.registration?.session
                ?: model.attendance?.courses?.firstOrNull()?.session
                ?: ""
        }
    }

    val tablesModule = model.captchaTablesModule
    val coursesModule = tablesModule as? CaptchaModule.CoursesForExam

    Column(Modifier.fillMaxSize()) {
        PorticoTopBar(
            title = "Courses for Exam",
            onBack = onBack,
            actions = {
                TextButton(onClick = { showConfirm = true }) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Portal")
                }
            },
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                NoticeCard(
                    icon = Icons.Filled.Info,
                    title = "Protected query",
                    message = "This list is behind the portal's image code. Portico requests it only when you choose a session and enter the code yourself.",
                )
            }
            item {
                if (model.availableSessions.isNotEmpty()) {
                    ExposedDropdownMenuBox(
                        expanded = menuExpanded,
                        onExpandedChange = { if (!model.isLoadingChallenge) menuExpanded = !menuExpanded },
                    ) {
                        OutlinedTextField(
                            value = session.ifEmpty { "Choose a session" },
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Session") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(),
                            shape = RoundedCornerShape(14.dp),
                        )
                        ExposedDropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            for (option in model.availableSessions) {
                                DropdownMenuItem(
                                    text = { Text(option) },
                                    onClick = {
                                        session = option
                                        menuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = session,
                        onValueChange = { session = it },
                        label = { Text("Session") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )
                }
            }
            item {
                Button(
                    onClick = { scope.launch { model.beginCoursesForExam(session) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    enabled = !model.isLoadingChallenge && session.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    if (model.isLoadingChallenge) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (model.isLoadingChallenge) "Requesting code…" else "Get course list")
                }
            }
            if (coursesModule != null) {
                item {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                coursesModule.session,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                "Read-only table from the portal",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = { model.clearCaptchaTables() }) { Text("New query") }
                    }
                }
                val tables = model.captchaTables?.tables.orEmpty()
                if (tables.isEmpty()) {
                    item { Text("The portal returned no course rows.", style = MaterialTheme.typography.bodyMedium) }
                } else {
                    for (table in tables) {
                        item(key = table.id) { PortalTableView(table) }
                    }
                }
                item {
                    NoticeCard(
                        icon = Icons.AutoMirrored.Filled.Assignment,
                        title = "Portal record only",
                        message = "This is the portal's current list. Portico does not submit an exam form or change your registration.",
                        container = MaterialTheme.colorScheme.secondaryContainer,
                        content = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("Open the official page?") },
            text = { Text("Portico will open the portal's Courses for Exam page and will not click or submit anything.") },
            confirmButton = {
                TextButton(onClick = { showConfirm = false; showWeb = true }) { Text("Open page") }
            },
            dismissButton = { TextButton(onClick = { showConfirm = false }) { Text("Cancel") } },
        )
    }
    if (showWeb) {
        com.salikkhan.portico.ui.components.PortalPageDialog(
            model = model,
            title = "Courses for Exam",
            path = "/Services/CoursesForExam",
            onDismiss = { showWeb = false },
        )
    }
}

@Composable
fun PortalTableView(table: PortalTable) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                table.caption ?: "Portal table",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            if (table.rows.isEmpty()) {
                Text(
                    "No rows were published.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                for ((rowIndex, row) in table.rows.withIndex()) {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        for (cellIndex in row.indices) {
                            val label = table.headers.getOrElse(cellIndex) { "Column ${cellIndex + 1}" }
                            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                Text(
                                    label,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    row[cellIndex],
                                    modifier = Modifier.weight(1.3f),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                    if (rowIndex < table.rows.lastIndex) {
                        androidx.compose.material3.HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f),
                        )
                    }
                }
            }
        }
    }
}
