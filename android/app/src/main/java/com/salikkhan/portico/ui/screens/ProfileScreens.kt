package com.salikkhan.portico.ui.screens

import androidx.core.net.toUri
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ContentCopy
import android.widget.Toast
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import com.salikkhan.portico.AppModel
import com.salikkhan.portico.data.FeeReceipt
import com.salikkhan.portico.data.ReceiptDetail
import com.salikkhan.portico.ui.components.EmptyState
import com.salikkhan.portico.ui.components.ErrorCard
import com.salikkhan.portico.ui.components.ErrorState
import com.salikkhan.portico.ui.components.LoadingState
import com.salikkhan.portico.ui.components.PorticoTopBar
import com.salikkhan.portico.ui.components.RefreshAction
import com.salikkhan.portico.ui.components.StageButton
import com.salikkhan.portico.ui.components.StageCard
import com.salikkhan.portico.ui.components.StageDivider
import com.salikkhan.portico.ui.components.StageFigure
import com.salikkhan.portico.ui.components.StageIconTile
import com.salikkhan.portico.ui.components.StageInitials
import com.salikkhan.portico.ui.components.StageLoading
import com.salikkhan.portico.ui.components.StagePill
import com.salikkhan.portico.ui.components.StageQuietButton
import com.salikkhan.portico.ui.components.StageRow
import com.salikkhan.portico.ui.components.StageScreen
import com.salikkhan.portico.ui.components.StageSection
import com.salikkhan.portico.ui.components.StageTone
import com.salikkhan.portico.ui.components.StageValueRow
import com.salikkhan.portico.ui.theme.Stage
import kotlinx.coroutines.launch

/** Fees: the balance leads, then every receipt the portal holds. */
@Composable
fun FeesScreen(model: AppModel, onOpenReceipt: (String) -> Unit, onBack: (() -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { model.loadFeesIfNeeded() }
    val fees = model.fees

    Column {
        PorticoTopBar(
            title = "Fees",
            onBack = onBack,
            actions = {
                RefreshAction(onClick = { scope.launch { model.loadFees(force = true) } }, busy = model.isLoadingFees)
            },
        )
        when {
            fees == null && model.isLoadingFees -> LoadingState("Reading your fee record…")
            fees == null && model.feesError != null -> ErrorState(
                message = model.feesError!!,
                onRetry = { scope.launch { model.loadFees(force = true) } },
            )
            fees == null -> LoadingState("Reading your fee record…")
            else -> StageScreen(
                isRefreshing = model.isLoadingFees,
                onRefresh = { scope.launch { model.loadFees(force = true) } },
            ) {
                item {
                    StageSection(title = "Balance") {
                        Column {
                            StageFigure(
                                value = fees.balanceText.ifEmpty { "—" },
                                caption = "${fees.receipts.size} receipts on record",
                                trailing = {
                                    StagePill(
                                        if (fees.isClear) "Clear" else "Dues pending",
                                        if (fees.isClear) StageTone.Good else StageTone.Warn,
                                    )
                                },
                            )
                            StageValueRow("Total paid", String.format("₹%,.0f", fees.totalPaid))
                        }
                    }
                }
                model.feesError?.let { error ->
                    item { ErrorCard(error, onRetry = { scope.launch { model.loadFees(force = true) } }) }
                }
                item {
                    StageSection(title = "Receipts", footer = "Tap a receipt for the portal's printed detail.") {
                        Column {
                            if (fees.receipts.isEmpty()) {
                                StageRow(title = "No receipts on record")
                            } else {
                                fees.receipts.forEachIndexed { index, receipt ->
                                    if (index > 0) StageDivider()
                                    StageRow(
                                        title = "₹${String.format("%,.0f", receipt.amount)}",
                                        subtitle = "${receipt.type} · ${receipt.date}",
                                        leading = { StageIconTile(Icons.AutoMirrored.Filled.ReceiptLong) },
                                        trailing = {
                                            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                                                Text(receipt.receiptNumber, style = Stage.type.caption, color = Stage.colors.text)
                                                Spacer(Modifier.height(Stage.space.xxs))
                                                Text(receipt.status, style = Stage.type.caption, color = Stage.colors.successText)
                                            }
                                        },
                                        onClick = { onOpenReceipt(receipt.receiptNumber) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The portal's printed receipt, read natively. */
@Composable
fun ReceiptDetailScreen(model: AppModel, receiptNumber: String, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var detail by remember { mutableStateOf<ReceiptDetail?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(receiptNumber) {
        loading = true
        val receipt = model.fees?.receipts?.firstOrNull { it.receiptNumber == receiptNumber }
        detail = receipt?.let { model.receiptDetail(it) }
        loading = false
    }

    Column {
        PorticoTopBar(title = "Receipt $receiptNumber", onBack = onBack)
        when {
            loading -> LoadingState("Asking the portal to print this receipt…")
            detail == null -> ErrorState(
                message = model.receiptError ?: "The portal did not return this receipt.",
                onRetry = {
                    scope.launch {
                        loading = true
                        val receipt = model.fees?.receipts?.firstOrNull { it.receiptNumber == receiptNumber }
                        detail = receipt?.let { model.receiptDetail(it) }
                        loading = false
                    }
                },
            )
            else -> {
                val d = detail!!
                StageScreen {
                item {
                    StageSection(title = "Payment") {
                        Column {
                            StageFigure(
                                value = "₹${d.depositedAmount}",
                                caption = "Deposited ${d.depositedDate}",
                                trailing = { StagePill(d.paymentStatus.ifEmpty { "Paid" }, StageTone.Good) },
                            )
                            StageValueRow("Receipt number", d.receiptNumber)
                            StageDivider()
                            StageValueRow("Mode", d.paymentMode)
                        }
                    }
                }
                item {
                    StageSection(title = "Student") {
                        Column {
                            StageValueRow("Name", d.name)
                            StageDivider()
                            StageValueRow("Registration", d.registrationNumber)
                            StageDivider()
                            StageValueRow("Parentage", d.parentage)
                            StageDivider()
                            StageValueRow("Programme", d.programme)
                            StageDivider()
                            StageValueRow("Batch", d.batch)
                        }
                    }
                }
                item {
                    StageQuietButton(
                        text = "Share receipt details",
                        icon = Icons.Filled.Share,
                        onClick = {
                            val text = buildString {
                                appendLine("Fee receipt")
                                appendLine("Receipt: ${d.receiptNumber}")
                                appendLine("Amount: ₹${d.depositedAmount}")
                                appendLine("Deposited: ${d.depositedDate}")
                                appendLine("Mode: ${d.paymentMode}")
                                appendLine("Status: ${d.paymentStatus}")
                                if (d.transactionNumber.isNotEmpty()) appendLine("Transaction: ${d.transactionNumber}")
                                if (d.bankReferenceNumber.isNotEmpty()) appendLine("Bank reference: ${d.bankReferenceNumber}")
                            }.trim()
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Fee receipt ${d.receiptNumber}")
                                putExtra(Intent.EXTRA_TEXT, text)
                            }
                            runCatching { context.startActivity(Intent.createChooser(send, "Share receipt")) }
                        },
                    )
                }
                item {
                    StageSection(title = "Bank") {
                        Column {
                            StageValueRow("Transaction", d.transactionNumber)
                            StageDivider()
                            StageValueRow("Bank reference", d.bankReferenceNumber)
                            StageDivider()
                            StageValueRow("Account", d.accountNumber ?: "—")
                        }
                    }
                }
                }
            }
        }
    }
}

/** Registered courses for the selected session. */
@Composable
fun RegistrationScreen(model: AppModel, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { model.loadRegistrationIfNeeded() }
    val registration = model.registration

    Column {
        PorticoTopBar(
            title = "Registered courses",
            subtitle = registration?.session,
            onBack = onBack,
            actions = {
                RefreshAction(onClick = { scope.launch { model.loadRegistration(force = true) } }, busy = model.isLoadingRegistration)
            },
        )
        when {
            registration == null && model.isLoadingRegistration -> LoadingState("Reading your registration…")
            registration == null -> ErrorState(
                message = model.registrationError ?: "The portal did not return your registration.",
                onRetry = { scope.launch { model.loadRegistration(force = true) } },
            )
            else -> {
                val record = registration!!
                StageScreen(
                    isRefreshing = model.isLoadingRegistration,
                    onRefresh = { scope.launch { model.loadRegistration(force = true) } },
                ) {
                item {
                    StageSection(title = "This session") {
                        Column {
                            StageFigure(
                                value = "${record.courses.size}",
                                unit = "courses",
                                caption = "${record.courses.sumOf { it.credits }.toInt()} credits registered",
                            )
                            StageValueRow("Roll number", record.rollNumber)
                            StageDivider()
                            StageValueRow("Batch", record.batch)
                        }
                    }
                }
                item {
                    StageSection(title = "Courses") {
                        Column {
                            record.courses.forEachIndexed { index, course ->
                                if (index > 0) StageDivider()
                                StageRow(
                                    title = course.title,
                                    subtitle = "${course.code} · ${course.kind}",
                                    trailing = {
                                        Text(
                                            "${course.credits.toInt()} cr",
                                            style = Stage.type.figure,
                                            color = Stage.colors.text,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
                }
            }
        }
    }
}

/** Profile and the routes into the rest of the app. */
@Composable
fun ProfileScreen(
    model: AppModel,
    onOpenSettings: () -> Unit,
    onOpenFees: () -> Unit,
    onOpenResults: () -> Unit,
    onOpenRegistration: () -> Unit,
) {
    val profile = model.profile
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    LaunchedEffect(Unit) {
        model.loadHome()
        model.loadRegistrationIfNeeded()
    }
    fun copyValue(label: String, value: String) {
        clipboard.setText(AnnotatedString(value))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }
    fun openExternal(uri: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri.toUri())) }
    }
    Column {
        PorticoTopBar(
            title = "Profile",
            actions = {
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = Stage.colors.icon)
                }
            },
        )
        StageScreen(
            isRefreshing = model.isLoadingDashboard,
            onRefresh = { scope.launch { model.refreshHome() } },
        ) {
            item {
                StageCard {
                    StageRow(
                        title = profile?.name?.ifEmpty { "Student" } ?: "Student",
                        subtitle = listOfNotNull(
                            profile?.programme?.takeIf { it.isNotEmpty() },
                            profile?.semester?.takeIf { it.isNotEmpty() }?.let { "Semester $it" },
                        ).joinToString(" · "),
                        leading = { StageInitials(profile?.name?.ifEmpty { "S" } ?: "S") },
                    )
                }
            }
            if (profile != null) {
                val record = profile!!
                item {
                    StageSection(title = "Record") {
                        Column {
                            StageValueRow(
                                "Registration",
                                record.registrationNumber,
                                onClick = { copyValue("Registration number", record.registrationNumber) },
                                trailing = { CopyMark() },
                            )
                            StageDivider()
                            StageValueRow(
                                "Roll number",
                                record.rollNumber,
                                onClick = { copyValue("Roll number", record.rollNumber) },
                                trailing = { CopyMark() },
                            )
                            StageDivider()
                            StageValueRow("Parentage", record.parentage)
                            StageDivider()
                            StageValueRow("Batch", record.batch)
                            if (record.dateOfBirth.orEmpty().isNotEmpty()) {
                                StageDivider()
                                StageValueRow("Date of birth", record.dateOfBirth.orEmpty())
                            }
                        }
                    }
                }
                if (!record.email.isNullOrEmpty() || !record.phone.isNullOrEmpty() || !record.abcID.isNullOrEmpty()) {
                    item {
                        StageSection(title = "Contact") {
                            Column {
                                if (!record.email.isNullOrEmpty()) {
                                    StageValueRow(
                                        "Email",
                                        record.email!!,
                                        valueColor = Stage.colors.accentText,
                                        onClick = { openExternal("mailto:${record.email}") },
                                        trailing = { StageIconTile(Icons.Filled.Email, tone = StageTone.Accent, size = 24) },
                                    )
                                }
                                if (!record.phone.isNullOrEmpty()) {
                                    StageDivider()
                                    StageValueRow(
                                        "Phone",
                                        record.phone!!,
                                        valueColor = Stage.colors.accentText,
                                        onClick = { openExternal("tel:${record.phone.filter { it.isDigit() || it == '+' }}") },
                                        trailing = { StageIconTile(Icons.Filled.Phone, tone = StageTone.Accent, size = 24) },
                                    )
                                }
                                if (!record.address.isNullOrEmpty()) {
                                    StageDivider()
                                    StageValueRow("Address", record.address!!)
                                }
                                if (!record.abcID.isNullOrEmpty()) {
                                    StageDivider()
                                    StageValueRow(
                                        "ABC ID",
                                        record.abcID!!,
                                        onClick = { copyValue("ABC ID", record.abcID!!) },
                                        trailing = { CopyMark() },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item {
                StageSection(title = "Academics") {
                    Column {
                        StageValueRow("Calculated CGPA", model.cgpaText)
                        StageDivider()
                        StageValueRow("Attendance", model.overallAttendanceText)
                        StageDivider()
                        StageValueRow("Dues", model.duesText)
                    }
                }
            }
            item {
                StageSection(title = "Shortcuts") {
                    Column {
                        StageRow(
                            title = "Registered courses",
                            leading = { StageIconTile(Icons.Filled.Person) },
                            trailing = { Arrow() },
                            onClick = onOpenRegistration,
                        )
                        StageDivider()
                        StageRow(
                            title = "Fees and receipts",
                            leading = { StageIconTile(Icons.Filled.CurrencyRupee) },
                            trailing = { Arrow() },
                            onClick = onOpenFees,
                        )
                        StageDivider()
                        StageRow(
                            title = "Results",
                            leading = { StageIconTile(Icons.AutoMirrored.Filled.ReceiptLong) },
                            trailing = { Arrow() },
                            onClick = onOpenResults,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CopyMark() {
    Icon(
        Icons.Filled.ContentCopy,
        contentDescription = "Copy",
        tint = Stage.colors.iconFaint,
        modifier = Modifier.size(16.dp),
    )
}

@Composable
private fun Arrow() {
    Icon(
        Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = Stage.colors.iconFaint,
    )
}

/** Settings: privacy, cache and signing out. */
@Composable
fun SettingsScreen(model: AppModel, onBack: () -> Unit, onOpenUpdates: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    var confirmSignOut by remember { mutableStateOf(false) }

    Column {
        PorticoTopBar(title = "Settings", onBack = onBack)
        StageScreen {
            item {
                StageSection(title = "This device") {
                    Column {
                        StageRow(
                            title = "Clear cached snapshots",
                            subtitle = "Attendance, results, fees and profile kept for quick relaunches",
                            leading = { StageIconTile(Icons.Filled.CleaningServices) },
                            onClick = { model.clearCache() },
                        )
                    }
                }
            }
            item {
                StageSection(
                    title = "Privacy",
                    footer = "Cookies and any saved credentials are encrypted with the Android Keystore. Captcha images and codes are never stored.",
                ) {
                    Column {
                        StageRow(
                            title = "Captchas stay human",
                            subtitle = "Portico shows the portal image untouched and never reads or solves it.",
                            leading = { StageIconTile(Icons.Filled.Info) },
                        )
                        StageDivider()
                        StageRow(
                            title = "Write forms need confirmation",
                            subtitle = "Nothing is sent to the portal until you confirm it. Cancel Bus and Cancel Hostel always open the official page.",
                            leading = { StageIconTile(Icons.Filled.Info) },
                        )
                    }
                }
            }
            item {
                StageSection(title = "About") {
                    Column {
                        StageValueRow("Version", model.appVersion)
                        StageDivider()
                        StageValueRow("Portal", "studentservice.iust.ac.in")
                        StageDivider()
                        StageRow(
                            title = "App updates",
                            subtitle = when (val updateState = model.updateState) {
                                is com.salikkhan.portico.data.UpdateUiState.Available ->
                                    "Portico ${updateState.info.versionName} is available"
                                is com.salikkhan.portico.data.UpdateUiState.ReadyToInstall ->
                                    "Portico ${updateState.info.versionName} is downloaded"
                                is com.salikkhan.portico.data.UpdateUiState.Downloading -> "Downloading an update"
                                is com.salikkhan.portico.data.UpdateUiState.Checking -> "Checking GitHub…"
                                is com.salikkhan.portico.data.UpdateUiState.UpToDate -> "You are up to date"
                                is com.salikkhan.portico.data.UpdateUiState.Error -> "Update check failed"
                                else -> "Check GitHub for the newest release"
                            },
                            leading = { StageIconTile(Icons.Filled.SystemUpdate, tone = StageTone.Accent) },
                            trailing = {
                                if (model.updateState is com.salikkhan.portico.data.UpdateUiState.Available ||
                                    model.updateState is com.salikkhan.portico.data.UpdateUiState.ReadyToInstall
                                ) {
                                    StagePill("New", StageTone.Accent)
                                } else {
                                    Arrow()
                                }
                            },
                            onClick = onOpenUpdates,
                        )
                    }
                }
            }
            item {
                StageButton(
                    text = "Sign out",
                    icon = Icons.AutoMirrored.Filled.Logout,
                    destructive = true,
                    onClick = { confirmSignOut = true },
                )
            }
        }
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Sign out?", style = Stage.type.title) },
            text = {
                Text(
                    "This clears the portal session, saved credentials and cached snapshots on this device.",
                    style = Stage.type.body,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmSignOut = false
                    scope.launch { model.signOut() }
                }) { Text("Sign out", color = Stage.colors.dangerText) }
            },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancel") } },
            shape = Stage.shape.xl,
            containerColor = Stage.colors.surface,
        )
    }
}
