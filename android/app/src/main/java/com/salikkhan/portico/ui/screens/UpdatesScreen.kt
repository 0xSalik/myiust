package com.salikkhan.portico.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.salikkhan.portico.AppModel
import com.salikkhan.portico.BuildConfig
import com.salikkhan.portico.data.ChangelogBlock
import com.salikkhan.portico.data.GitHubReleaseInfo
import com.salikkhan.portico.data.GitHubUpdateClient
import com.salikkhan.portico.data.UpdateUiState
import com.salikkhan.portico.ui.components.ErrorCard
import com.salikkhan.portico.ui.components.PorticoTopBar
import com.salikkhan.portico.ui.components.RefreshAction
import com.salikkhan.portico.ui.components.StageButton
import com.salikkhan.portico.ui.components.StageCard
import com.salikkhan.portico.ui.components.StageDivider
import com.salikkhan.portico.ui.components.StageIconTile
import com.salikkhan.portico.ui.components.StageLoading
import com.salikkhan.portico.ui.components.StageMessage
import com.salikkhan.portico.ui.components.StagePill
import com.salikkhan.portico.ui.components.StageQuietButton
import com.salikkhan.portico.ui.components.StageRow
import com.salikkhan.portico.ui.components.StageScreen
import com.salikkhan.portico.ui.components.StageSection
import com.salikkhan.portico.ui.components.StageTone
import com.salikkhan.portico.ui.components.StageValueRow
import com.salikkhan.portico.ui.theme.Stage
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/** The update prompt shown once after a launch when a newer release exists. */
@Composable
fun UpdateAvailableDialog(
    model: AppModel,
    onUpdateNow: (GitHubReleaseInfo) -> Unit,
) {
    val state = model.updateState as? UpdateUiState.Available ?: return
    if (!model.updateDialogVisible) return
    val info = state.info
    androidx.compose.ui.window.Dialog(onDismissRequest = { model.dismissUpdateForVersion() }) {
        androidx.compose.material3.Surface(
            shape = Stage.shape.xl,
            color = Stage.colors.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(Stage.space.xxl)) {
                Icon(
                    Icons.Filled.SystemUpdate,
                    contentDescription = null,
                    tint = Stage.colors.accent,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                Spacer(Modifier.height(Stage.space.md))
                Text(
                    "Update available",
                    style = Stage.type.title,
                    color = Stage.colors.textStrong,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(Stage.space.sm))
                Text(
                    "Portico ${info.versionName} is ready to install.",
                    style = Stage.type.body,
                    color = Stage.colors.text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(Stage.space.md))
                GitHubUpdateClient.parseChangelog(info.body).take(4).forEach { block ->
                    when (block) {
                        is ChangelogBlock.Heading -> Text(
                            block.text,
                            style = Stage.type.label,
                            color = Stage.colors.textStrong,
                        )
                        is ChangelogBlock.Paragraph -> Text(
                            block.text,
                            style = Stage.type.caption,
                            color = Stage.colors.text,
                        )
                        is ChangelogBlock.Bullet -> Text(
                            "• ${block.text}",
                            style = Stage.type.caption,
                            color = Stage.colors.text,
                        )
                        is ChangelogBlock.Code -> Text(
                            block.text,
                            style = Stage.type.caption,
                            color = Stage.colors.textFaint,
                        )
                    }
                }
                Spacer(Modifier.height(Stage.space.lg))
                StageButton(text = "Update now", onClick = { onUpdateNow(info) })
                Spacer(Modifier.height(Stage.space.sm))
                StageQuietButton(
                    "Don't show for this version again",
                    onClick = { model.dismissUpdateForVersion() },
                )
                Spacer(Modifier.height(Stage.space.xs))
                TextButton(
                    onClick = { model.neverShowUpdates() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Never show", color = Stage.colors.text)
                }
            }
        }
    }
}

/**
 * App info and updates: the current version, what is new, and one button that
 * downloads the release APK and hands it to the system installer.
 */
@Composable
fun UpdatesScreen(model: AppModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = model.updateState
    var canInstall by remember { mutableStateOf(canRequestInstalls(context)) }
    var launchedFor by remember { mutableStateOf<Set<String>>(emptySet()) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canInstall = canRequestInstalls(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        if (state is UpdateUiState.Idle) model.requestUpdateCheck(force = true)
    }
    LaunchedEffect(state, canInstall) {
        val ready = state as? UpdateUiState.ReadyToInstall
        if (ready != null && canInstall && !launchedFor.contains(ready.file.absolutePath)) {
            launchedFor = launchedFor + ready.file.absolutePath
            launchInstaller(context, ready.file)
        }
    }

    Column {
        PorticoTopBar(
            title = "Updates",
            subtitle = "Installed version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            onBack = onBack,
            actions = {
                RefreshAction(
                    busy = state is UpdateUiState.Checking,
                    onClick = { model.requestUpdateCheck(force = true) },
                )
            },
        )
        StageScreen {
            item {
                StageSection(title = "This app") {
                    Column {
                        StageValueRow("Installed version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                        StageDivider()
                        StageValueRow("Updates from", "GitHub releases")
                    }
                }
            }

            when (state) {
                UpdateUiState.Idle, UpdateUiState.Checking -> item {
                    StageCard { StageLoading("Checking GitHub for the newest release…") }
                }

                is UpdateUiState.UpToDate -> {
                    item {
                        StageCard {
                            StageMessage(
                                title = "You're up to date",
                                body = "The newest GitHub release is ${state.latestTag}.",
                                tone = StageTone.Good,
                                icon = Icons.Filled.CheckCircle,
                            )
                        }
                    }
                    item {
                        StageQuietButton("Check again", onClick = { model.requestUpdateCheck(force = true) })
                    }
                }

                is UpdateUiState.Available -> {
                    item { VersionCard(state.info, trailing = { StagePill("New", StageTone.Accent) }) }
                    item { ChangelogCard(state.info) }
                    item {
                        Column {
                            StageButton(
                                text = "Download update",
                                icon = Icons.Filled.CloudDownload,
                                onClick = { model.requestUpdateDownload(state.info) },
                            )
                            Spacer(Modifier.height(Stage.space.sm))
                            StageQuietButton(
                                "Don't show for this version again",
                                onClick = { model.dismissUpdateForVersion() },
                            )
                            Spacer(Modifier.height(Stage.space.sm))
                            StageQuietButton(
                                "Never show update prompts",
                                onClick = { model.neverShowUpdates() },
                            )
                        }
                    }
                }

                is UpdateUiState.Downloading -> {
                    item { VersionCard(state.info) }
                    item {
                        StageCard {
                            Column(Modifier.padding(Stage.space.row)) {
                                Text(
                                    "Downloading Portico ${state.info.versionName}…",
                                    style = Stage.type.bodyStrong,
                                    color = Stage.colors.textStrong,
                                )
                                Spacer(Modifier.height(Stage.space.md))
                                if (state.fraction != null) {
                                    LinearProgressIndicator(
                                        progress = { state.fraction!! },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = Stage.colors.accent,
                                        trackColor = Stage.colors.well,
                                    )
                                    Spacer(Modifier.height(Stage.space.xs))
                                    Text(
                                        "${(state.fraction!! * 100).toInt()}%",
                                        style = Stage.type.caption,
                                        color = Stage.colors.text,
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier.fillMaxWidth(),
                                        color = Stage.colors.accent,
                                        trackColor = Stage.colors.well,
                                    )
                                }
                                Spacer(Modifier.height(Stage.space.md))
                                StageQuietButton("Cancel download", onClick = { model.cancelUpdateDownload() })
                            }
                        }
                    }
                    item { ChangelogCard(state.info) }
                }

                is UpdateUiState.ReadyToInstall -> {
                    item { VersionCard(state.info, trailing = { StagePill("Ready", StageTone.Good) }) }
                    item {
                        Column {
                            if (canInstall) {
                                StageButton(
                                    text = "Install update",
                                    icon = Icons.Filled.SystemUpdate,
                                    onClick = { launchInstaller(context, state.file) },
                                )
                            } else {
                                StageMessage(
                                    title = "Android approval needed",
                                    body = "Allow Portico to install updates, then return here and tap Install.",
                                    tone = StageTone.Warn,
                                    icon = Icons.Filled.Info,
                                )
                                Spacer(Modifier.height(Stage.space.md))
                                StageButton(
                                    text = "Allow installs",
                                    icon = Icons.Filled.SystemUpdate,
                                    onClick = { openInstallPermissionSettings(context) },
                                )
                            }
                            Spacer(Modifier.height(Stage.space.sm))
                            Text(
                                "Android will show its installer. The download was checked against the release checksum before this step.",
                                style = Stage.type.caption,
                                color = Stage.colors.textFaint,
                                modifier = Modifier.padding(horizontal = Stage.space.md),
                            )
                        }
                    }
                    item { ChangelogCard(state.info) }
                }

                is UpdateUiState.Error -> {
                    item {
                        ErrorCard(state.message) {
                            if (state.info != null) {
                                scope.launch { model.downloadUpdate(state.info) }
                            } else {
                                model.requestUpdateCheck(force = true)
                            }
                        }
                    }
                    state.info?.let { info ->
                        item { ChangelogCard(info) }
                    }
                }
            }
        }
    }
}

@Composable
private fun VersionCard(info: GitHubReleaseInfo, trailing: (@Composable () -> Unit)? = null) {
    StageSection(title = "Available") {
        Column {
            StageRow(
                title = info.name.ifEmpty { info.tagName },
                subtitle = listOfNotNull(
                    info.publishedAt.takeIf { it.length >= 10 }?.take(10),
                    if (info.apkAsset.sizeBytes > 0) {
                        String.format(Locale.US, "%.1f MB", info.apkAsset.sizeBytes / 1_000_000.0)
                    } else {
                        null
                    },
                ).joinToString(" · "),
                leading = { StageIconTile(Icons.Filled.SystemUpdate, tone = StageTone.Accent) },
                trailing = trailing,
            )
            StageDivider()
            StageValueRow("Version", info.versionName)
            StageDivider()
            StageValueRow("From", "GitHub · ${info.tagName}")
        }
    }
}

@Composable
private fun ChangelogCard(info: GitHubReleaseInfo) {
    val blocks = remember(info.body) { GitHubUpdateClient.parseChangelog(info.body) }
    StageSection(title = "What's new") {
        SelectionContainer {
            Column(Modifier.padding(Stage.space.row)) {
                if (blocks.isEmpty()) {
                    Text(
                        "This release has no notes.",
                        style = Stage.type.body,
                        color = Stage.colors.text,
                    )
                }
                blocks.forEachIndexed { index, block ->
                    if (index > 0) Spacer(Modifier.height(Stage.space.sm))
                    when (block) {
                        is ChangelogBlock.Heading -> Text(
                            block.text,
                            style = if (block.level <= 2) Stage.type.title else Stage.type.bodyStrong,
                            color = Stage.colors.textStrong,
                        )
                        is ChangelogBlock.Paragraph -> Text(
                            block.text,
                            style = Stage.type.body,
                            color = Stage.colors.text,
                        )
                        is ChangelogBlock.Bullet -> Row {
                            Text("•  ", style = Stage.type.body, color = Stage.colors.text)
                            Text(block.text, style = Stage.type.body, color = Stage.colors.text, modifier = Modifier.weight(1f))
                        }
                        is ChangelogBlock.Code -> Text(
                            block.text,
                            style = Stage.type.caption,
                            color = Stage.colors.textFaint,
                        )
                    }
                }
            }
        }
    }
}

internal fun canRequestInstalls(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

internal fun openInstallPermissionSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        Uri.parse("package:${context.packageName}"),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

internal fun launchInstaller(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}
