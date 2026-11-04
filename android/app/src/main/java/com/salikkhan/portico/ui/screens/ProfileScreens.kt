package com.salikkhan.portico.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.salikkhan.portico.data.FeeReceipt
import com.salikkhan.portico.data.ReceiptDetail
import com.salikkhan.portico.data.formatCurrency
import com.salikkhan.portico.data.formatOneDecimal
import com.salikkhan.portico.ui.components.EmptyState
import com.salikkhan.portico.ui.components.ErrorCard
import com.salikkhan.portico.ui.components.ErrorState
import com.salikkhan.portico.ui.components.LabeledValue
import com.salikkhan.portico.ui.components.LoadingState
import com.salikkhan.portico.ui.components.NoticeCard
import com.salikkhan.portico.ui.components.PorticoTopBar
import com.salikkhan.portico.ui.components.RefreshAction
import com.salikkhan.portico.ui.components.SectionHeader
import com.salikkhan.portico.ui.components.StatusPill
import kotlinx.coroutines.launch

@Composable
fun FeesScreen(model: AppModel, onOpenReceipt: (String) -> Unit, onBack: (() -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { model.loadFeesIfNeeded() }
    val fees = model.fees

    Column(Modifier.fillMaxSize()) {
        PorticoTopBar(
            title = "Fees & receipts",
            onBack = onBack,
            actions = {
                RefreshAction(
                    onClick = { scope.launch { model.loadFees(force = true) } },
                    enabled = !model.isLoadingFees,
                )
            },
        )
        when {
            fees == null && model.isLoadingFees -> LoadingState("Loading fees and receipts…")
            fees == null && model.feesError != null -> ErrorState(
                title = "Fees unavailable",
                message = model.feesError ?: "The portal did not return the fee statement.",
                onRetry = { scope.launch { model.loadFees(force = true) } },
            )
            fees == null -> LoadingState("Loading fees and receipts…")
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (fees.isClear) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.errorContainer,
                        ),
                    ) {
                        Column(Modifier.padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.AccountBalanceWallet,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Portal balance", style = MaterialTheme.typography.labelLarge)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                fees.balanceText,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "${fees.receipts.size} receipts · ₹${fees.totalPaid.formatCurrency()} paid",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
                item {
                    model.feesError?.let { error ->
                        ErrorCard(
                            title = "Fees could not be refreshed",
                            message = error,
                            onRetry = { scope.launch { model.loadFees(force = true) } },
                        )
                    }
                }
                item { SectionHeader("Payment receipts") }
                if (fees.receipts.isEmpty()) {
                    item {
                        Text(
                            "No payment receipts were published.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    for (receipt in fees.receipts) {
                        item(key = receipt.receiptNumber) {
                            ReceiptRow(receipt) { onOpenReceipt(receipt.receiptNumber) }
                        }
                    }
                }
                item {
                    NoticeCard(
                        icon = Icons.Filled.Info,
                        title = "Read-only",
                        message = "Portico reads receipts and the portal balance. It does not initiate a payment or submit a fee form.",
                        container = MaterialTheme.colorScheme.secondaryContainer,
                        content = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReceiptRow(receipt: FeeReceipt, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Receipt ${receipt.receiptNumber}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                "${receipt.type} · ${receipt.date}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(receipt.amountText, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            StatusPill(receipt.status.ifEmpty { "Paid" }, good = receipt.status.equals("Paid", ignoreCase = true))
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

@Composable
fun ReceiptDetailScreen(model: AppModel, receiptNumber: String, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var detail by remember { mutableStateOf<ReceiptDetail?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(receiptNumber) {
        loading = true
        try {
            if (model.fees == null) model.loadFees(false)
            val receipt = model.fees?.receipts?.firstOrNull { it.receiptNumber == receiptNumber }
            if (receipt == null) {
                error = "This receipt is no longer in the fee statement."
            } else {
                detail = model.receiptDetail(receipt)
                if (detail == null) error = model.receiptError ?: "The portal did not return this receipt."
            }
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        PorticoTopBar(title = "Receipt", onBack = onBack)
        when {
            loading -> LoadingState("Reading the portal receipt…")
            error != null -> ErrorState(
                title = "Receipt unavailable",
                message = error ?: "The portal did not return this receipt.",
                onRetry = {
                    scope.launch {
                        loading = true
                        error = null
                        try {
                            val receipt = model.fees?.receipts?.firstOrNull { it.receiptNumber == receiptNumber }
                            detail = receipt?.let { model.receiptDetail(it) }
                            if (detail == null) error = model.receiptError ?: "The portal did not return this receipt."
                        } finally {
                            loading = false
                        }
                    }
                },
            )
            detail == null -> ErrorState("Receipt unavailable", "No receipt details were returned.")
            else -> ReceiptDetailContent(detail!!)
        }
    }
}

@Composable
private fun ReceiptDetailContent(detail: ReceiptDetail) {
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
                    Text("Deposited amount", style = MaterialTheme.typography.labelMedium)
                    Text(
                        detail.depositedAmount,
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "Receipt ${detail.receiptNumber} · ${detail.paymentStatus}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        item {
            DetailCard(
                "Student",
                listOf(
                    "Name" to detail.name,
                    "Registration number" to detail.registrationNumber,
                    "Parentage" to detail.parentage,
                    "Programme" to detail.programme,
                    "Batch" to detail.batch,
                    "Contact" to detail.contact,
                ),
            )
        }
        item {
            DetailCard(
                "Payment",
                listOf(
                    "Deposited date" to detail.depositedDate,
                    "Transaction number" to detail.transactionNumber,
                    "Bank reference" to detail.bankReferenceNumber,
                    "Payment mode" to detail.paymentMode,
                    "Payment status" to detail.paymentStatus,
                    "Account number" to (detail.accountNumber ?: ""),
                ),
            )
        }
        item {
            NoticeCard(
                icon = Icons.Filled.Info,
                title = "Immutable record",
                message = "This receipt is read from the portal. Portico cannot edit or resubmit it.",
                container = MaterialTheme.colorScheme.secondaryContainer,
                content = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun DetailCard(title: String, values: List<Pair<String, String>>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            for ((index, pair) in values.withIndex()) {
                if (pair.second.isNotBlank()) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                        Text(
                            pair.first,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            pair.second,
                            modifier = Modifier.weight(1.2f),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (index < values.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
                    }
                }
            }
        }
    }
}

@Composable
fun RegistrationScreen(model: AppModel, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { model.loadRegistrationIfNeeded() }
    val registration = model.registration

    Column(Modifier.fillMaxSize()) {
        PorticoTopBar(
            title = "Registered courses",
            onBack = onBack,
            actions = {
                RefreshAction(
                    onClick = { scope.launch { model.loadRegistration(force = true) } },
                    enabled = !model.isLoadingRegistration,
                )
            },
        )
        when {
            registration == null && model.isLoadingRegistration -> LoadingState("Reading your registration…")
            registration == null && model.registrationError != null -> ErrorState(
                title = "Registration unavailable",
                message = model.registrationError ?: "The portal did not return your registered courses.",
                onRetry = { scope.launch { model.loadRegistration(force = true) } },
            )
            registration == null -> LoadingState("Reading your registration…")
            else -> LazyColumn(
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
                            Text("Session", style = MaterialTheme.typography.labelMedium)
                            Text(registration.session, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "${registration.courses.size} courses · ${registration.courses.sumOf { it.credits }.formatOneDecimal()} credits",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        LabeledValue("Roll number", registration.rollNumber, Modifier.weight(1f))
                        LabeledValue("Batch", registration.batch, Modifier.weight(1f))
                    }
                }
                item { SectionHeader("Courses") }
                for (course in registration.courses) {
                    item(key = course.code) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Text(course.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "${course.code} · ${course.credits.formatOneDecimal()} credits · ${course.kind}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                if (registration.courses.isEmpty()) {
                    item { Text("The portal did not publish course rows for this session.") }
                }
                item {
                    NoticeCard(
                        icon = Icons.Filled.Info,
                        title = "Read-only registration snapshot",
                        message = "This is the portal's current registration record. Portico does not add, drop, or submit courses.",
                        container = MaterialTheme.colorScheme.secondaryContainer,
                        content = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
fun ProfileScreen(
    model: AppModel,
    onOpenSettings: () -> Unit,
    onOpenFees: () -> Unit,
    onOpenResults: () -> Unit,
    onOpenRegistration: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var showSignOut by remember { mutableStateOf(false) }
    var showPasswordConfirm by remember { mutableStateOf(false) }
    var showPasswordPortal by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        model.loadHome()
        model.loadRegistrationIfNeeded()
    }

    Column(Modifier.fillMaxSize()) {
        PorticoTopBar(title = "Profile", actions = { SettingsIcon(onOpenSettings) })
        val profile = model.profile
        when {
            profile == null && model.isLoadingDashboard -> LoadingState("Loading your profile…")
            profile == null -> ErrorState(
                title = "Profile unavailable",
                message = model.homeError ?: "Portico could not load your portal profile.",
                onRetry = { scope.launch { model.refreshHome() } },
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                profile.initials.ifEmpty { "P" },
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(profile.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(profile.registrationNumber, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                LabeledValue("Programme", profile.programme, Modifier.weight(1f))
                                LabeledValue("Semester", profile.semester, Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                LabeledValue("Batch", profile.batch, Modifier.weight(1f))
                                LabeledValue("Roll number", profile.rollNumber, Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(12.dp))
                            LabeledValue("Parentage", profile.parentage)
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        MiniStat("Attendance", model.overallAttendanceText, Modifier.weight(1f)) {
                            // The attendance tab is one tap away in the bottom bar.
                        }
                        MiniStat("CGPA", model.cgpaText, Modifier.weight(1f), onClick = onOpenResults)
                        MiniStat("Dues", model.duesText, Modifier.weight(1f), onClick = onOpenFees)
                    }
                }
                item { SectionHeader("Academics") }
                item {
                    SettingsRow(
                        icon = Icons.Filled.Description,
                        title = "Registered courses",
                        subtitle = model.registration?.session ?: "Current session",
                        onClick = onOpenRegistration,
                    )
                }
                item {
                    SettingsRow(
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                        title = "Fees & receipts",
                        subtitle = model.fees?.balanceText ?: "Portal balance",
                        onClick = onOpenFees,
                    )
                }
                item {
                    SettingsRow(
                        icon = Icons.Filled.Person,
                        title = "Results",
                        subtitle = "Protected by a human-solved code",
                        onClick = onOpenResults,
                    )
                }
                item { SectionHeader("Portal account") }
                item {
                    SettingsRow(
                        icon = Icons.Filled.Key,
                        title = "Change portal password",
                        subtitle = "Opens the official portal page",
                        onClick = { showPasswordConfirm = true },
                    )
                }
                item {
                    SettingsRow(
                        icon = Icons.Filled.Settings,
                        title = "Settings & privacy",
                        subtitle = "Cache, version, and sign-out",
                        onClick = onOpenSettings,
                    )
                }
                item {
                    SettingsRow(
                        icon = Icons.AutoMirrored.Filled.Logout,
                        title = "Sign out",
                        subtitle = "Clear the portal session from this device",
                        onClick = { showSignOut = true },
                    )
                }
                item {
                    NoticeCard(
                        icon = Icons.Filled.Info,
                        title = "Independent client",
                        message = "Portico is a native reader for the public student portal. It is not an official university app and never bypasses captchas or portal rules.",
                        container = MaterialTheme.colorScheme.secondaryContainer,
                        content = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }

    if (showSignOut) {
        AlertDialog(
            onDismissRequest = { showSignOut = false },
            title = { Text("Sign out?") },
            text = {
                Text("This clears the encrypted portal session and cached snapshots from this device. The portal account itself is unchanged.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOut = false
                        scope.launch { model.signOut() }
                    },
                ) { Text("Sign out", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showSignOut = false }) { Text("Cancel") } },
        )
    }

    if (showPasswordConfirm) {
        AlertDialog(
            onDismissRequest = { showPasswordConfirm = false },
            title = { Text("Open the official password page?") },
            text = {
                Text("This opens the portal's password form. Portico will not fill in, submit, or store anything. Use the portal page deliberately.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPasswordConfirm = false
                        showPasswordPortal = true
                    },
                ) { Text("Open page") }
            },
            dismissButton = { TextButton(onClick = { showPasswordConfirm = false }) { Text("Cancel") } },
        )
    }

    if (showPasswordPortal) {
        com.salikkhan.portico.ui.components.PortalPageDialog(
            model = model,
            title = "Change password",
            path = "https://studentservice.iust.ac.in/Account/ManagePassword",
            onDismiss = { showPasswordPortal = false },
        )
    }
}

@Composable
private fun SettingsIcon(onClick: () -> Unit) {
    androidx.compose.material3.IconButton(onClick = onClick) {
        Icon(Icons.Filled.Settings, contentDescription = "Settings")
    }
}

@Composable
private fun MiniStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SettingsRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
fun SettingsScreen(
    model: AppModel,
    onBack: () -> Unit,
    onOpenFees: () -> Unit,
    onOpenResults: () -> Unit,
    onOpenRegistration: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var showClearCache by remember { mutableStateOf(false) }
    var showSignOut by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        PorticoTopBar(title = "Settings & privacy", onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                NoticeCard(
                    icon = Icons.Filled.Warning,
                    title = "What Portico keeps",
                    message = "Encrypted portal cookies and optional encrypted credentials; read-only snapshots of profile, attendance, results, fees, and registration. It never keeps captcha images or text, raw HTML, or your password in plaintext.",
                )
            }
            item { SectionHeader("Cached data") }
            item {
                SettingsRow(
                    icon = Icons.Filled.DeleteSweep,
                    title = "Clear cached snapshots",
                    subtitle = "Keeps your signed-in portal session",
                    onClick = { showClearCache = true },
                )
            }
            item {
                SettingsRow(
                    icon = Icons.AutoMirrored.Filled.Logout,
                    title = "Sign out",
                    subtitle = "Clears cookies, cache, and optional credentials",
                    onClick = { showSignOut = true },
                )
            }
            item { SectionHeader("Read-only views") }
            item { SettingsRow(Icons.AutoMirrored.Filled.ReceiptLong, "Fees & receipts", "Portal balance", onOpenFees) }
            item { SettingsRow(Icons.Filled.Person, "Results", "Human-solved code", onOpenResults) }
            item { SettingsRow(Icons.Filled.Description, "Registered courses", "Current session", onOpenRegistration) }
            item { SectionHeader("About") }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Portico for Android", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Version ${model.appVersion}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Native portal reader with an official-page fallback. Captchas are always solved by a human. No data is sent to Portico servers.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            item {
                NoticeCard(
                    icon = Icons.Filled.Info,
                    title = "Safety rules",
                    message = "Read-only services are safe to refresh. Write forms are opened on the official portal page and never auto-submitted. Portico never clicks Cancel Bus.",
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    content = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }

    if (showClearCache) {
        AlertDialog(
            onDismissRequest = { showClearCache = false },
            title = { Text("Clear cached data?") },
            text = { Text("This removes cached snapshots only. Your encrypted portal session stays signed in.") },
            confirmButton = {
                TextButton(onClick = {
                    showClearCache = false
                    model.clearCache()
                }) { Text("Clear cache") }
            },
            dismissButton = { TextButton(onClick = { showClearCache = false }) { Text("Cancel") } },
        )
    }

    if (showSignOut) {
        AlertDialog(
            onDismissRequest = { showSignOut = false },
            title = { Text("Sign out?") },
            text = { Text("This clears the portal session, cached snapshots, and optional saved credentials from this device.") },
            confirmButton = {
                TextButton(onClick = {
                    showSignOut = false
                    scope.launch { model.signOut() }
                }) { Text("Sign out", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showSignOut = false }) { Text("Cancel") } },
        )
    }
}
