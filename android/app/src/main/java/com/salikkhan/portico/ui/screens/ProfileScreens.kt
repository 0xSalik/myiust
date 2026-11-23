package com.salikkhan.portico.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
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
            else -> StageScreen {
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
            else -> StageScreen {
                val d = detail!!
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
                StageScreen {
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
    Column {
        PorticoTopBar(
            title = "Profile",
            actions = {
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = Stage.colors.icon)
                }
            },
        )
        StageScreen {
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
                            StageValueRow("Registration", record.registrationNumber)
                            StageDivider()
                            StageValueRow("Roll number", record.rollNumber)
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
                                if (!record.email.isNullOrEmpty()) StageValueRow("Email", record.email)
                                if (!record.phone.isNullOrEmpty()) {
                                    StageDivider()
                                    StageValueRow("Phone", record.phone)
                                }
                                if (!record.abcID.isNullOrEmpty()) {
                                    StageDivider()
                                    StageValueRow("ABC ID", record.abcID)
                                }
                            }
                        }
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
private fun Arrow() {
    Icon(
        Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = Stage.colors.iconFaint,
    )
}

/** Settings: privacy, cache and signing out. */
@Composable
fun SettingsScreen(model: AppModel, onBack: () -> Unit) {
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
