package com.salikkhan.portico.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocalLibrary
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.salikkhan.portico.ui.theme.Stage

/**
 * Shared chrome. Every screen keeps one gutter, one title style, and the same
 * states for loading, failure and emptiness.
 */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PorticoTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = Stage.colors
    TopAppBar(
        title = {
            Column {
                Text(title, style = Stage.type.title, color = colors.textStrong, maxLines = 1)
                if (!subtitle.isNullOrEmpty()) {
                    Text(subtitle, style = Stage.type.caption, color = colors.text, maxLines = 1)
                }
            }
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.icon,
                    )
                }
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = colors.canvas,
            scrolledContainerColor = colors.canvas,
            titleContentColor = colors.textStrong,
        ),
    )
}

@Composable
fun RefreshAction(onClick: () -> Unit, enabled: Boolean = true, busy: Boolean = false) {
    IconButton(onClick = onClick, enabled = enabled && !busy) {
        if (busy) {
            androidx.compose.material3.CircularProgressIndicator(
                modifier = Modifier.height(16.dp),
                strokeWidth = 2.dp,
                color = Stage.colors.accent,
            )
        } else {
            Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = Stage.colors.icon)
        }
    }
}

/**
 * A screen's scrolling body: one gutter, sections separated by whitespace, and
 * room carried round the bottom.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun StageScreen(
    modifier: Modifier = Modifier,
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val list: @Composable () -> Unit = {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Stage.space.gutter,
                end = Stage.space.gutter,
                top = Stage.space.sm,
                bottom = Stage.space.xxl,
            ),
            verticalArrangement = Arrangement.spacedBy(Stage.space.lg),
            content = content,
        )
    }
    if (onRefresh == null) {
        Box(modifier.fillMaxSize()) { list() }
    } else {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = modifier.fillMaxSize(),
        ) { list() }
    }
}

@Composable
fun LoadingState(message: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        StageLoading(message)
    }
}

@Composable
fun ErrorState(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    title: String = "Could not load this",
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(Stage.space.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StageIconTile(Icons.Filled.CloudOff, tone = StageTone.Bad, size = 40)
            Spacer(Modifier.height(Stage.space.md))
            Text(title, style = Stage.type.title, color = Stage.colors.textStrong)
            Spacer(Modifier.height(Stage.space.xxs))
            Text(
                message,
                style = Stage.type.caption,
                color = Stage.colors.text,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            if (onRetry != null) {
                Spacer(Modifier.height(Stage.space.lg))
                StageQuietButton("Try again", onRetry, modifier = Modifier.fillMaxWidth(0.6f))
            }
        }
    }
}

@Composable
fun EmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Filled.Inbox,
    action: (@Composable () -> Unit)? = null,
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(Stage.space.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StageIconTile(icon, size = 40)
            Spacer(Modifier.height(Stage.space.md))
            Text(title, style = Stage.type.title, color = Stage.colors.textStrong)
            Spacer(Modifier.height(Stage.space.xxs))
            Text(
                message,
                style = Stage.type.caption,
                color = Stage.colors.text,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            if (action != null) {
                Spacer(Modifier.height(Stage.space.lg))
                action()
            }
        }
    }
}

@Composable
fun ErrorCard(message: String, onRetry: (() -> Unit)? = null) {
    StageCard {
        StageMessage(
            title = "The portal did not answer",
            body = message,
            icon = Icons.Filled.CloudOff,
            action = onRetry?.let { { StageQuietButton("Try again", it) } },
        )
    }
}

@Composable
fun NoticeCard(message: String, good: Boolean = false) {
    StageCard {
        StageMessage(
            title = if (good) "Portal response" else "Portal message",
            body = message,
            tone = if (good) StageTone.Good else StageTone.Warn,
            icon = if (good) Icons.Filled.CheckCircle else Icons.Filled.Feedback,
        )
    }
}

@Composable
fun StatusPill(text: String, good: Boolean) {
    StagePill(text, if (good) StageTone.Good else StageTone.Bad)
}

@Composable
fun LabeledValue(label: String, value: String, modifier: Modifier = Modifier) {
    StageValueRow(label, value, modifier)
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = Stage.type.label,
        color = Stage.colors.textFaint,
        modifier = modifier.padding(start = Stage.space.md, bottom = Stage.space.xs),
    )
}

@Composable
fun AttendanceBar(percentage: Double, required: Double, modifier: Modifier = Modifier) {
    val colors = Stage.colors
    StageMeter(
        fraction = percentage / 100.0,
        modifier = modifier.padding(horizontal = Stage.space.row),
        tint = if (percentage >= required) colors.success else colors.danger,
    )
}

@Composable
fun Divider(modifier: Modifier = Modifier) = StageDivider(modifier)

/** One icon family, one size, one opaque colour. */
fun serviceIcon(key: String): ImageVector = when (key) {
    "calendar" -> Icons.Filled.CalendarMonth
    "list" -> Icons.AutoMirrored.Filled.List
    "seal" -> Icons.Filled.Verified
    "refresh" -> Icons.Filled.Refresh
    "book" -> Icons.Filled.Book
    "check" -> Icons.Filled.CheckCircle
    "globe" -> Icons.Filled.Language
    "chart" -> Icons.Filled.BarChart
    "rosette" -> Icons.Filled.Star
    "document" -> Icons.Filled.Description
    "checklist" -> Icons.AutoMirrored.Filled.Assignment
    "bus" -> Icons.Filled.DirectionsBus
    "signature" -> Icons.Filled.Edit
    "swap" -> Icons.Filled.SwapHoriz
    "cancel" -> Icons.Filled.Cancel
    "building" -> Icons.Filled.Business
    "library" -> Icons.Filled.LocalLibrary
    "printer" -> Icons.Filled.Print
    "car" -> Icons.Filled.DirectionsCar
    "rupee" -> Icons.Filled.CurrencyRupee
    "receipt" -> Icons.AutoMirrored.Filled.ReceiptLong
    "bank" -> Icons.Filled.AccountBalance
    "feedback" -> Icons.Filled.Feedback
    "edit" -> Icons.Filled.Edit
    "inbox" -> Icons.Filled.Inbox
    "people" -> Icons.Filled.People
    "atom" -> Icons.Filled.Science
    "heart" -> Icons.Filled.Favorite
    "id" -> Icons.Filled.Badge
    "school" -> Icons.Filled.School
    "key" -> Icons.Filled.Key
    "person" -> Icons.Filled.Person
    else -> Icons.Filled.Apps
}

@Composable
fun ServiceIcon(key: String, destructive: Boolean = false) {
    StageIconTile(
        icon = serviceIcon(key),
        tone = if (destructive) StageTone.Bad else StageTone.Neutral,
        size = 28,
    )
}
