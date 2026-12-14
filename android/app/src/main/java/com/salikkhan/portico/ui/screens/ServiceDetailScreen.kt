package com.salikkhan.portico.ui.screens

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Attachment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.salikkhan.portico.AppModel
import com.salikkhan.portico.data.PortalAction
import com.salikkhan.portico.data.PortalControl
import com.salikkhan.portico.data.PortalControlKind
import com.salikkhan.portico.data.PortalLink
import com.salikkhan.portico.data.PortalTable
import com.salikkhan.portico.data.ServiceBehavior
import com.salikkhan.portico.data.ServiceCatalog
import com.salikkhan.portico.data.ServiceItem
import com.salikkhan.portico.isLocked
import com.salikkhan.portico.ui.components.CaptchaCodeField
import com.salikkhan.portico.ui.components.ErrorCard
import com.salikkhan.portico.ui.components.PorticoTopBar
import com.salikkhan.portico.ui.components.RefreshAction
import com.salikkhan.portico.ui.components.StageButton
import com.salikkhan.portico.ui.components.StageCard
import com.salikkhan.portico.ui.components.StageDivider
import com.salikkhan.portico.ui.components.StageLoading
import com.salikkhan.portico.ui.components.StageMessage
import com.salikkhan.portico.ui.components.StageQuietButton
import com.salikkhan.portico.ui.components.StageRow
import com.salikkhan.portico.ui.components.StageScreen
import com.salikkhan.portico.ui.components.StageSection
import com.salikkhan.portico.ui.components.StageTone
import com.salikkhan.portico.ui.components.StageValueRow
import com.salikkhan.portico.ui.theme.Stage
import kotlinx.coroutines.launch

/**
 * A portal service rendered natively.
 *
 * Read-only services show the portal's own words, values and grids. Form
 * services render the portal's real controls, and every submission goes through
 * an explicit confirmation that lists what will be sent.
 */
@Composable
fun ServiceDetailScreen(
    model: AppModel,
    item: ServiceItem,
    onBack: () -> Unit,
    onOpenService: (ServiceItem) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val state = model.serviceState(item.route)
    var pendingAction by remember { mutableStateOf<PortalAction?>(null) }
    var showPortal by remember { mutableStateOf(false) }

    LaunchedEffect(item.route) { model.loadServicePage(item) }

    Column {
        PorticoTopBar(
            title = item.title,
            subtitle = state.page?.heading?.takeIf { it != item.title },
            onBack = onBack,
            actions = {
                RefreshAction(
                    busy = state.isLoading,
                    onClick = { scope.launch { model.loadServicePage(item, force = true) } },
                )
            },
        )
        StageScreen(
            isRefreshing = state.isLoading,
            onRefresh = { scope.launch { model.loadServicePage(item, force = true) } },
        ) {
            state.error?.let { error ->
                item {
                    ErrorCard(error, onRetry = { scope.launch { model.loadServicePage(item, force = true) } })
                }
            }
            state.resultNotice?.let { notice ->
                item {
                    StageCard {
                        StageMessage(
                            title = "Portal response",
                            body = notice,
                            tone = StageTone.Good,
                            icon = Icons.Filled.CheckCircle,
                        )
                    }
                }
            }

            val page = state.page
            if (page == null) {
                item { StageCard { StageLoading("Loading the portal page…") } }
            } else {
                if (page.notices.isNotEmpty()) {
                    item {
                        StageSection(title = "Portal message") {
                            Column {
                                page.notices.forEachIndexed { index, notice ->
                                    if (index > 0) StageDivider()
                                    StageRow(title = notice)
                                }
                            }
                        }
                    }
                }

                if (page.content.isNotEmpty()) {
                    item {
                        StageSection(title = "Information") {
                            Column(Modifier.padding(Stage.space.row)) {
                                page.content.forEachIndexed { index, block ->
                                    if (index > 0) Spacer(Modifier.height(Stage.space.md))
                                    Text(block, style = Stage.type.body, color = Stage.colors.text)
                                }
                            }
                        }
                    }
                }

                if (page.fields.isNotEmpty()) {
                    item {
                        StageSection(title = "Details") {
                            Column {
                                page.fields.forEachIndexed { index, field ->
                                    if (index > 0) StageDivider()
                                    StageValueRow(field.label, field.value)
                                }
                            }
                        }
                    }
                }

                if (page.hasCaptcha && page.captchaImageURL != null) {
                    item {
                        StageSection(
                            title = "Portal code",
                            footer = "Type the characters you see. Portico never reads or solves the image for you.",
                        ) {
                            Column(Modifier.padding(Stage.space.row)) {
                                val data = model.serviceCaptchaImages[item.route]
                                val bitmap = remember(data) {
                                    data?.let {
                                        runCatching {
                                            android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size)
                                        }.getOrNull()
                                    }
                                }
                                if (bitmap != null) {
                                    Image(
                                        bitmap = bitmap.asImageBitmap(),
                                        contentDescription = "Portal code image",
                                        modifier = Modifier.height(44.dp),
                                    )
                                } else {
                                    StageLoading("Loading the portal code…")
                                }
                                Spacer(Modifier.height(Stage.space.sm))
                                StageQuietButton(
                                    text = "New code",
                                    icon = Icons.Filled.Refresh,
                                    onClick = { scope.launch { model.loadServiceCaptcha(item) } },
                                )
                            }
                        }
                    }
                }

                val controls = groupedControls(page.controls)
                if (controls.isNotEmpty()) {
                    item {
                        StageSection(
                            title = if (item.behavior == ServiceBehavior.NativeForm) "Form" else "Options",
                            footer = if (item.behavior == ServiceBehavior.NativeForm) {
                                "These are the portal's own fields. Nothing is sent until you confirm a submission."
                            } else {
                                "Changing an option and pressing the portal's button refreshes this page."
                            },
                        ) {
                            Column(Modifier.padding(Stage.space.sm)) {
                                controls.forEachIndexed { index, control ->
                                    if (index > 0) Spacer(Modifier.height(Stage.space.md))
                                    ControlEditor(
                                        control = control,
                                        page = page,
                                        values = state.values,
                                        enabled = !state.isSubmitting,
                                        onChange = { model.setServiceValue(item.route, control.name, it) },
                                    )
                                }
                            }
                        }
                    }
                }

                page.tables.forEachIndexed { index, table ->
                    item(key = "table-$index") {
                        StageSection(title = table.caption ?: "Portal table") {
                            StageTable(table)
                        }
                    }
                }

                if (page.links.isNotEmpty()) {
                    item {
                        StageSection(title = if (page.isLinkMenu) "Open" else "Links") {
                            Column {
                                page.links.forEachIndexed { index, link ->
                                    if (index > 0) StageDivider()
                                    LinkRow(
                                        link = link,
                                        onOpenDocument = {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, link.url.toUri()))
                                            }
                                        },
                                        onOpenService = onOpenService,
                                        fallbackGroup = item.group,
                                    )
                                }
                            }
                        }
                    }
                }

                if (page.hasFileUpload) {
                    item {
                        StageCard {
                            StageMessage(
                                title = "This form needs a file",
                                body = "Portico cannot attach files. Complete this form on the official page.",
                                tone = StageTone.Warn,
                                icon = Icons.Filled.Attachment,
                            )
                        }
                    }
                }

                if (page.actions.isNotEmpty() && !page.hasFileUpload) {
                    item {
                        Column {
                            page.actions.forEachIndexed { index, action ->
                                if (index > 0) Spacer(Modifier.height(Stage.space.sm))
                                StageButton(
                                    text = action.label,
                                    busy = state.isSubmitting,
                                    onClick = { pendingAction = action },
                                )
                            }
                            Spacer(Modifier.height(Stage.space.sm))
                            Text(
                                "Portico asks for confirmation before it sends anything to the portal.",
                                style = Stage.type.caption,
                                color = Stage.colors.textFaint,
                                modifier = Modifier.padding(horizontal = Stage.space.md),
                            )
                        }
                    }
                }
            }

            item {
                StageQuietButton(
                    text = "Open the official page",
                    icon = Icons.Filled.Description,
                    onClick = { showPortal = true },
                )
            }
        }
    }

    pendingAction?.let { action ->
        val page = state.page
        val filled = page?.controls?.mapNotNull { control ->
            val value = (state.values[control.name] ?: control.value).trim()
            if (value.isEmpty()) return@mapNotNull null
            // A password is never echoed back, not even on screen.
            if (control.kind == PortalControlKind.Password) "${control.label}: set" else "${control.label}: $value"
        }.orEmpty()
        AlertDialog(
            onDismissRequest = { pendingAction = null },
            title = { Text("Send this to the portal?", style = Stage.type.title) },
            text = {
                Column {
                    if (filled.isNotEmpty()) {
                        Text("You are sending these values:", style = Stage.type.label, color = Stage.colors.text)
                        Spacer(Modifier.height(Stage.space.xs))
                        filled.take(8).forEach {
                            Text(it, style = Stage.type.caption, color = Stage.colors.textStrong)
                        }
                        if (filled.size > 8) {
                            Text("…and ${filled.size - 8} more.", style = Stage.type.caption, color = Stage.colors.text)
                        }
                        Spacer(Modifier.height(Stage.space.md))
                    }
                    Text(
                        "This sends “${action.label}” for ${item.title} to the university portal.",
                        style = Stage.type.body,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val chosen = action
                    pendingAction = null
                    scope.launch { model.submitServicePage(item, chosen) }
                }) { Text("Send to portal", color = Stage.colors.accentText) }
            },
            dismissButton = { TextButton(onClick = { pendingAction = null }) { Text("Cancel") } },
            shape = Stage.shape.xl,
            containerColor = Stage.colors.surface,
        )
    }

    if (showPortal) {
        com.salikkhan.portico.ui.components.PortalPageDialog(
            model = model,
            title = item.title,
            path = item.resolvedRoute,
            destructive = item.isDestructive,
            onDismiss = { showPortal = false },
        )
    }
}

/** Radio buttons share one field name, so they render as one picker. */
private fun groupedControls(controls: List<PortalControl>): List<PortalControl> {
    val seen = mutableSetOf<String>()
    return controls.filter { it.kind != PortalControlKind.Radio || seen.add(it.name) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ControlEditor(
    control: PortalControl,
    page: com.salikkhan.portico.data.PortalPage,
    values: Map<String, String>,
    enabled: Boolean,
    onChange: (String) -> Unit,
) {
    val current = values[control.name] ?: control.value
    val locked = isLocked(control, values) || !enabled

    when (control.kind) {
        PortalControlKind.Select -> {
            var expanded by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { if (!locked) expanded = it }) {
                OutlinedTextField(
                    value = control.options.firstOrNull { it.value == current }?.label ?: current,
                    onValueChange = {},
                    readOnly = true,
                    enabled = !locked,
                    label = { Text(control.label, style = Stage.type.label) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                    shape = Stage.shape.md,
                    modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true).fillMaxWidth(),
                )
                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    control.options.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label.ifEmpty { option.value }, style = Stage.type.body) },
                            onClick = {
                                expanded = false
                                onChange(option.value)
                            },
                        )
                    }
                }
            }
        }
        PortalControlKind.Radio -> {
            val options = page.controls.filter { it.name == control.name }
            var expanded by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { if (!locked) expanded = it }) {
                OutlinedTextField(
                    value = options.firstOrNull { it.value == current }?.label ?: current,
                    onValueChange = {},
                    readOnly = true,
                    enabled = !locked,
                    label = { Text(control.label, style = Stage.type.label) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                    shape = Stage.shape.md,
                    modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true).fillMaxWidth(),
                )
                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    options.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label, style = Stage.type.body) },
                            onClick = {
                                expanded = false
                                onChange(option.value)
                            },
                        )
                    }
                }
            }
        }
        PortalControlKind.Checkbox -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = current.isNotEmpty(),
                    onCheckedChange = { onChange(if (it) control.value.ifEmpty { "on" } else "") },
                    enabled = !locked,
                )
                Spacer(Modifier.width(Stage.space.sm))
                Text(control.label, style = Stage.type.body, color = Stage.colors.textStrong)
            }
        }
        PortalControlKind.Textarea -> {
            OutlinedTextField(
                value = current,
                onValueChange = onChange,
                enabled = !locked && !control.isReadOnly,
                label = { Text(control.label, style = Stage.type.label) },
                shape = Stage.shape.md,
                minLines = 4,
                modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp),
            )
        }
        PortalControlKind.Captcha -> {
            Column {
                Text(control.label, style = Stage.type.label, color = Stage.colors.text)
                Spacer(Modifier.height(Stage.space.xs))
                CaptchaCodeField(
                    value = current,
                    onValueChange = onChange,
                    onDone = {},
                )
            }
        }
        PortalControlKind.File -> {
            StageRow(
                title = control.label + if (control.isRequired) " (required)" else "",
                subtitle = "Attach this on the official page",
                leading = {
                    Icon(Icons.Filled.Attachment, contentDescription = null, tint = Stage.colors.icon)
                },
            )
        }
        else -> {
            OutlinedTextField(
                value = current,
                onValueChange = onChange,
                enabled = !locked && !control.isReadOnly,
                label = { Text(control.label, style = Stage.type.label) },
                singleLine = control.kind != PortalControlKind.Textarea,
                shape = Stage.shape.md,
                visualTransformation = if (control.kind == PortalControlKind.Password) {
                    PasswordVisualTransformation()
                } else {
                    androidx.compose.ui.text.input.VisualTransformation.None
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = when (control.kind) {
                        PortalControlKind.Number -> KeyboardType.Number
                        PortalControlKind.Phone -> KeyboardType.Phone
                        PortalControlKind.Email -> KeyboardType.Email
                        PortalControlKind.Password -> KeyboardType.Password
                        else -> KeyboardType.Text
                    },
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun LinkRow(
    link: PortalLink,
    onOpenDocument: () -> Unit,
    onOpenService: (ServiceItem) -> Unit,
    fallbackGroup: String,
) {
    if (link.isDocument) {
        StageRow(
            title = link.title,
            leading = { Icon(Icons.Filled.Description, contentDescription = null, tint = Stage.colors.icon) },
            onClick = onOpenDocument,
        )
        return
    }
    val path = runCatching { link.url.toUri().path }.getOrNull()
    val known = ServiceCatalog.all.firstOrNull {
        it.resolvedRoute == link.url || runCatching { it.resolvedRoute.toUri().path }.getOrNull() == path
    }
    val destructive = link.title.contains("cancel", ignoreCase = true)
    val target = known ?: ServiceItem(
        title = link.title,
        route = link.url,
        group = fallbackGroup,
        behavior = if (destructive) ServiceBehavior.WebPage else ServiceBehavior.NativePage,
        isDestructive = destructive,
    )
    StageRow(
        title = link.title,
        leading = { com.salikkhan.portico.ui.components.ServiceIcon(target.icon, destructive) },
        onClick = { onOpenService(target) },
    )
}

/** A portal grid, scrolled sideways when it is wider than the display. */
@Composable
fun StageTable(table: PortalTable) {
    val scroll = rememberScrollState()
    Column(
        Modifier
            .horizontalScroll(scroll)
            .padding(Stage.space.row),
    ) {
        if (table.headers.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(Stage.space.lg)) {
                table.headers.forEach { header ->
                    Text(
                        header,
                        style = Stage.type.label,
                        color = Stage.colors.textFaint,
                        modifier = Modifier.width(110.dp),
                    )
                }
            }
            Spacer(Modifier.height(Stage.space.sm))
        }
        table.rows.forEachIndexed { index, row ->
            if (index > 0) Spacer(Modifier.height(Stage.space.sm))
            Row(horizontalArrangement = Arrangement.spacedBy(Stage.space.lg)) {
                val columns = maxOf(table.headers.size, row.size)
                for (column in 0 until columns) {
                    Text(
                        row.getOrElse(column) { "—" },
                        style = Stage.type.body,
                        color = Stage.colors.textStrong,
                        modifier = Modifier.width(110.dp),
                    )
                }
            }
        }
    }
}
