package com.salikkhan.portico.ui.screens

import android.content.Intent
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.salikkhan.portico.AppModel
import com.salikkhan.portico.data.PortalSession
import com.salikkhan.portico.data.ServiceCatalog
import com.salikkhan.portico.data.ServiceItem
import com.salikkhan.portico.data.ServiceKind
import com.salikkhan.portico.ui.components.PorticoTopBar
import com.salikkhan.portico.ui.components.SectionHeader
import com.salikkhan.portico.ui.components.ServiceIcon

@Composable
fun ServicesScreen(
    model: AppModel,
    onOpenAttendance: () -> Unit,
    onOpenResults: () -> Unit,
    onOpenFees: () -> Unit,
    onOpenRegistration: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenAwards: () -> Unit,
    onOpenCoursesForExam: () -> Unit,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var pendingService by remember { mutableStateOf<ServiceItem?>(null) }
    var webService by remember { mutableStateOf<ServiceItem?>(null) }
    var externalError by remember { mutableStateOf<String?>(null) }

    fun open(service: ServiceItem) {
        when {
            service.kind == ServiceKind.Attendance -> onOpenAttendance()
            service.kind == ServiceKind.Results || service.title == "Results" -> onOpenResults()
            service.kind == ServiceKind.Fees -> onOpenFees()
            service.kind == ServiceKind.Profile -> onOpenProfile()
            service.title == "Awards" -> onOpenAwards()
            service.title == "Courses for Exam" -> onOpenCoursesForExam()
            service.title == "Registered Courses" -> onOpenRegistration()
            service.kind == ServiceKind.External -> {
                val url = if (service.route.startsWith("http")) service.route
                else PortalSession.PORTAL_BASE_URL + service.route.removePrefix("/")
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                }.onFailure {
                    externalError = "No browser or viewer is available for this portal link."
                }
            }
            else -> pendingService = service
        }
    }

    Column(Modifier.fillMaxSize()) {
        PorticoTopBar(title = "Services")
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search portal services") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Read-only services load in the app. Forms and unusual pages open the official portal page; Portico never submits them.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            val filteredGroups = ServiceCatalog.grouped().mapNotNull { (group, items) ->
                val matching = items.filter { service ->
                    query.isBlank() ||
                        service.title.contains(query, ignoreCase = true) ||
                        service.group.contains(query, ignoreCase = true) ||
                        (service.subtitle?.contains(query, ignoreCase = true) == true)
                }
                if (matching.isEmpty()) null else group to matching
            }

            if (filteredGroups.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(40.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("No matching services", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Try a different word, or clear the search.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                for ((group, items) in filteredGroups) {
                    if (query.isBlank()) {
                        item(key = "header-$group") { SectionHeader(group) }
                    } else {
                        item(key = "header-$group") { SectionHeader(group) }
                    }
                    for (service in items) {
                        item(key = "${group}-${service.id}") {
                            ServiceRow(service) { open(service) }
                        }
                    }
                }
            }
        }
    }

    pendingService?.let { service ->
        val destructive = service.title.startsWith("Cancel") ||
            service.title == "Re-Registration" ||
            service.title == "Route Change"
        AlertDialog(
            onDismissRequest = { pendingService = null },
            icon = {
                Icon(
                    if (destructive) Icons.Filled.Warning else Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            },
            title = { Text(if (destructive) "Open a destructive form?" else "Open the official portal page?") },
            text = {
                Text(
                    if (service.title == "Cancel Bus") {
                        "This is the portal's Cancel Bus form. Portico will never click or submit it. The page opens read-only from the app's perspective; any cancellation must be done deliberately by you on the portal page."
                    } else if (destructive) {
                        "This form can change or cancel a service. Portico will only open the official page. It will not fill in, click, or submit anything."
                    } else {
                        "This page is not a native reader. Portico will open the official portal page. It will not fill in, click, or submit the form."
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingService = null
                        webService = service
                    },
                ) {
                    Text(if (destructive) "Open anyway" else "Open page")
                }
            },
            dismissButton = { TextButton(onClick = { pendingService = null }) { Text("Cancel") } },
        )
    }

    webService?.let { service ->
        com.salikkhan.portico.ui.components.PortalPageDialog(
            model = model,
            title = service.title,
            path = service.route,
            destructive = service.title.startsWith("Cancel") ||
                service.title == "Re-Registration" ||
                service.title == "Route Change",
            onDismiss = { webService = null },
        )
    }

    externalError?.let { error ->
        AlertDialog(
            onDismissRequest = { externalError = null },
            title = { Text("Could not open link") },
            text = { Text(error) },
            confirmButton = { TextButton(onClick = { externalError = null }) { Text("OK") } },
        )
    }
}

@Composable
private fun ServiceRow(service: ServiceItem, onClick: () -> Unit) {
    val destructive = service.title.startsWith("Cancel")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ServiceIcon(service.icon, tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                service.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                service.subtitle ?: subtitleFor(service),
                style = MaterialTheme.typography.labelSmall,
                color = if (destructive) MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        when {
            destructive -> Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.errorContainer,
            ) {
                Text(
                    "Destructive",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            service.kind == ServiceKind.External -> Icon(
                Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = "Opens outside the app",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            isNativeService(service) -> Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    "Native",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            else -> Text(
                "Official page",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun isNativeService(service: ServiceItem): Boolean =
    service.kind in setOf(ServiceKind.Attendance, ServiceKind.Results, ServiceKind.Fees, ServiceKind.Profile) ||
        service.title in setOf("Awards", "Courses for Exam", "Registered Courses")

private fun subtitleFor(service: ServiceItem): String = when {
    service.kind == ServiceKind.Attendance -> "Native monthly attendance"
    service.kind == ServiceKind.Results -> "Native results with human-solved code"
    service.kind == ServiceKind.Fees -> "Native balance and receipts"
    service.kind == ServiceKind.Profile -> "Native profile"
    service.kind == ServiceKind.External -> "Opens outside the app"
    service.title == "Awards" -> "Native table with human-solved code"
    service.title == "Courses for Exam" -> "Native table with human-solved code"
    service.title == "Registered Courses" -> "Native registration snapshot"
    service.title.startsWith("Cancel") -> "Official page · Portico never submits it"
    else -> "Official portal page"
}
