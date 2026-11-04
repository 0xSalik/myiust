package com.salikkhan.portico.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.salikkhan.portico.AppModel
import com.salikkhan.portico.data.formatTimestamp
import com.salikkhan.portico.ui.components.ErrorCard
import com.salikkhan.portico.ui.components.ErrorState
import com.salikkhan.portico.ui.components.LabeledValue
import com.salikkhan.portico.ui.components.LoadingState
import com.salikkhan.portico.ui.components.NoticeCard
import com.salikkhan.portico.ui.components.PorticoTopBar
import com.salikkhan.portico.ui.components.RefreshAction
import com.salikkhan.portico.ui.components.SectionHeader
import kotlinx.coroutines.launch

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

    Column(Modifier.fillMaxSize()) {
        PorticoTopBar(
            title = "Home",
            actions = {
                RefreshAction(
                    onClick = { scope.launch { model.refreshHome() } },
                    enabled = !model.isLoadingDashboard,
                )
            },
        )
        when {
            model.profile == null && model.isLoadingDashboard -> LoadingState("Loading your dashboard…")
            model.profile == null && model.homeError != null -> ErrorState(
                title = "Dashboard unavailable",
                message = model.homeError ?: "Portico could not read the dashboard from the portal.",
                onRetry = { scope.launch { model.refreshHome() } },
            )
            model.profile == null -> LoadingState("Loading your dashboard…")
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = 28.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item {
                        WelcomeCard(
                            model = model,
                            onOpenProfile = onOpenServices,
                        )
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            StatCard(
                                icon = Icons.Filled.CalendarMonth,
                                label = "Attendance",
                                value = model.overallAttendanceText,
                                supporting = "Required ${model.requiredAttendance.toInt()}%",
                                modifier = Modifier.weight(1f),
                                onClick = onOpenAttendance,
                            )
                            StatCard(
                                icon = Icons.Filled.BarChart,
                                label = "Calculated CGPA",
                                value = model.cgpaText,
                                supporting = "From loaded results",
                                modifier = Modifier.weight(1f),
                                onClick = onOpenResults,
                            )
                            StatCard(
                                icon = Icons.Filled.CurrencyRupee,
                                label = "Dues",
                                value = model.duesText,
                                supporting = "Portal balance",
                                modifier = Modifier.weight(1f),
                                onClick = onOpenFees,
                            )
                        }
                    }
                    item {
                        model.homeError?.let { error ->
                            ErrorCard(
                                title = "Some dashboard details could not be refreshed",
                                message = error,
                                onRetry = { scope.launch { model.refreshHome() } },
                            )
                        }
                    }
                    item {
                        SectionHeader("Quick actions")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            QuickAction(
                                title = "Attendance",
                                subtitle = "Monthly view",
                                icon = Icons.Filled.CalendarMonth,
                                modifier = Modifier.weight(1f),
                                onClick = onOpenAttendance,
                            )
                            QuickAction(
                                title = "Results",
                                subtitle = "Protected by code",
                                icon = Icons.Filled.BarChart,
                                modifier = Modifier.weight(1f),
                                onClick = onOpenResults,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            QuickAction(
                                title = "Fees",
                                subtitle = "Receipts & dues",
                                icon = Icons.Filled.CurrencyRupee,
                                modifier = Modifier.weight(1f),
                                onClick = onOpenFees,
                            )
                            QuickAction(
                                title = "Services",
                                subtitle = "All portal forms",
                                icon = Icons.Filled.ChevronRight,
                                modifier = Modifier.weight(1f),
                                onClick = onOpenServices,
                            )
                        }
                    }
                    item {
                        SectionHeader("Student")
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                val profile = model.profile
                                if (profile != null) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                        LabeledValue("Programme", profile.programme, Modifier.weight(1f))
                                        LabeledValue("Semester", profile.semester, Modifier.weight(1f))
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                        LabeledValue("Batch", profile.batch, Modifier.weight(1f))
                                        LabeledValue("Roll number", profile.rollNumber, Modifier.weight(1f))
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    LabeledValue("Parentage", profile.parentage)
                                    Spacer(Modifier.height(10.dp))
                                    TextButton(onClick = onOpenServices, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                                        Text("Open student services")
                                        Icon(Icons.Filled.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                    item {
                        NoticeCard(
                            icon = Icons.Filled.Lock,
                            title = "Read-only by default",
                            message = "Portico reads portal pages for you. It never submits a form unless you confirm it, and it never clicks Cancel Bus.",
                            container = MaterialTheme.colorScheme.secondaryContainer,
                            content = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    item {
                        Text(
                            "Last updated ${model.dashboard?.lastUpdated?.formatTimestamp() ?: "—"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeCard(model: AppModel, onOpenProfile: () -> Unit) {
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    val greeting = when {
        hour < 12 -> "Good morning"
        hour < 17 -> "Good afternoon"
        else -> "Good evening"
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.primaryContainer,
                        ),
                    ),
                )
                .padding(20.dp),
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "$greeting, ${model.firstName}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Text(
                            model.profile?.registrationNumber.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                        )
                    }
                    TextButton(onClick = onOpenProfile) {
                        Text("Services", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    model.profile?.name.orEmpty(),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    listOf(model.profile?.programme, model.profile?.batch)
                        .filterNotNull()
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun StatCard(
    icon: ImageVector,
    label: String,
    value: String,
    supporting: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(Modifier.padding(12.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(8.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                supporting,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun QuickAction(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}
