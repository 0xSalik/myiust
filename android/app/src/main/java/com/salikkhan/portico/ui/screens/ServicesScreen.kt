package com.salikkhan.portico.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import com.salikkhan.portico.AppModel
import com.salikkhan.portico.data.ServiceBehavior
import com.salikkhan.portico.data.ServiceCatalog
import com.salikkhan.portico.data.ServiceItem
import com.salikkhan.portico.data.ServiceKind
import com.salikkhan.portico.ui.components.EmptyState
import com.salikkhan.portico.ui.components.PorticoTopBar
import com.salikkhan.portico.ui.components.ServiceIcon
import com.salikkhan.portico.ui.components.StageCard
import com.salikkhan.portico.ui.components.StageDivider
import com.salikkhan.portico.ui.components.StagePill
import com.salikkhan.portico.ui.components.StageRow
import com.salikkhan.portico.ui.components.StageScreen
import com.salikkhan.portico.ui.components.StageTone
import com.salikkhan.portico.ui.theme.Stage

/**
 * Every portal service, grouped as the portal groups them.
 *
 * Destructive services never open a native form: they ask first, then hand the
 * student to the official page. Portico never fills or submits them.
 */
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
    onOpenService: (ServiceItem) -> Unit = {},
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var pendingPortal by remember { mutableStateOf<ServiceItem?>(null) }
    var webService by remember { mutableStateOf<ServiceItem?>(null) }

    fun open(service: ServiceItem) {
        when (service.behavior) {
            ServiceBehavior.NativePage, ServiceBehavior.NativeForm -> onOpenService(service)
            ServiceBehavior.WebPage -> pendingPortal = service
            ServiceBehavior.External -> {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, service.resolvedRoute.toUri()))
                }
            }
            ServiceBehavior.Dedicated -> when {
                service.kind == ServiceKind.Attendance -> onOpenAttendance()
                service.kind == ServiceKind.Results -> onOpenResults()
                service.kind == ServiceKind.Fees -> onOpenFees()
                service.kind == ServiceKind.Profile -> onOpenProfile()
                service.route == "/Services/RegistrationDetails" -> onOpenRegistration()
                service.route == "/Services/Awards" -> onOpenAwards()
                service.route == "/Services/CoursesForExam" -> onOpenCoursesForExam()
                else -> onOpenService(service)
            }
        }
    }

    val services = model.dashboard?.services ?: ServiceCatalog.all
    val filtered = services.filter {
        query.isBlank() || it.title.contains(query, ignoreCase = true) ||
            it.group.contains(query, ignoreCase = true)
    }
    val groups = ServiceCatalog.grouped(filtered)

    Column {
        PorticoTopBar(title = "Services", subtitle = "${services.size} portal services")
        StageScreen {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search services", style = Stage.type.body) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = Stage.colors.icon) },
                    singleLine = true,
                    shape = Stage.shape.md,
                    modifier = Modifier.padding(horizontal = Stage.space.xxs),
                )
            }

            if (groups.isEmpty()) {
                item {
                    StageCard {
                        StageRow(title = "No service matches “$query”", subtitle = "Try a shorter word.")
                    }
                }
            }

            groups.forEach { (group, items) ->
                item(key = "group-$group") {
                    com.salikkhan.portico.ui.components.StageSection(title = group) {
                        Column {
                            items.forEachIndexed { index, service ->
                                if (index > 0) StageDivider()
                                StageRow(
                                    title = service.title,
                                    subtitle = service.note ?: service.subtitle,
                                    leading = { ServiceIcon(service.icon, service.isDestructive) },
                                    trailing = {
                                        if (service.isDestructive) {
                                            StagePill("Care", StageTone.Bad)
                                        } else {
                                            Icon(
                                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                contentDescription = null,
                                                tint = Stage.colors.iconFaint,
                                            )
                                        }
                                    },
                                    onClick = { open(service) },
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "Every service is shown natively. Portico sends a form only after you confirm it, and destructive services always open the official page with a warning.",
                    style = Stage.type.caption,
                    color = Stage.colors.textFaint,
                    modifier = Modifier.padding(horizontal = Stage.space.md),
                )
            }
        }
    }

    pendingPortal?.let { service ->
        val isBus = service.title.contains("bus", ignoreCase = true)
        AlertDialog(
            onDismissRequest = { pendingPortal = null },
            icon = {
                Icon(
                    Icons.Filled.Warning,
                    contentDescription = null,
                    tint = Stage.colors.danger,
                )
            },
            title = { Text("Open ${service.title}?", style = Stage.type.title) },
            text = {
                Text(
                    if (isBus) {
                        "This opens the official Cancel Bus page. It has no portal-side confirmation dialog. Portico will not click or submit anything, but the next action you take on the portal page is real. Continue only if you intend to cancel your bus service."
                    } else {
                        "This page can change or cancel a service immediately. Portico will only open the official page; it never fills or submits the form for you. Check every choice before acting."
                    },
                    style = Stage.type.body,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingPortal = null
                    webService = service
                }) {
                    Text("Open official page", color = Stage.colors.dangerText)
                }
            },
            dismissButton = { TextButton(onClick = { pendingPortal = null }) { Text("Cancel") } },
            shape = Stage.shape.xl,
            containerColor = Stage.colors.surface,
        )
    }

    webService?.let { service ->
        com.salikkhan.portico.ui.components.PortalPageDialog(
            model = model,
            title = service.title,
            path = service.resolvedRoute,
            destructive = true,
            onDismiss = { webService = null },
        )
    }
}
