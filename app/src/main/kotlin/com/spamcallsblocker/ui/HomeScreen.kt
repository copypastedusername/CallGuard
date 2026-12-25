package com.spamcallsblocker.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spamcallsblocker.LogEntry
import com.spamcallsblocker.Protection
import com.spamcallsblocker.R
import com.spamcallsblocker.Root
import com.spamcallsblocker.RuleConfig
import com.spamcallsblocker.ShizukuAccess
import com.spamcallsblocker.ShizukuInstaller
import com.spamcallsblocker.Store
import com.spamcallsblocker.Updater

@Composable
fun HomeScreen(
    config: RuleConfig,
    logs: List<LogEntry>,
    lastBound: Long,
    setupItems: List<SetupItem>,
    onRequestPermission: (String) -> Unit,
    onNeedCallLog: () -> Unit,
    onSetupChanged: () -> Unit,
    canBlock: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val openManually = stringResource(R.string.open_manually)
    val noBrowser = stringResource(R.string.no_browser)
    val shizukuInstallState by ShizukuInstaller.state.collectAsStateWithLifecycle()
    val now = System.currentTimeMillis()
    val paused = config.enabled && config.pausedUntil > now
    val active = config.enabled && !paused
    val noAccess = active && !canBlock
    val statusColor = when {
        noAccess -> ShieldColors.Danger
        active -> ShieldColors.Active
        paused -> ShieldColors.Paused
        else -> ShieldColors.Off
    }
    val today = Protection.startOfToday()
    var showRootDialog by remember { mutableStateOf(false) }
    if (showRootDialog) {
        RootDialog(
            onContinue = {
                showRootDialog = false
                requestRoot(context, onSetupChanged)
            },
            onDismiss = { showRootDialog = false },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
        }
        if (Updater.enabled) item { UpdateCard(onlyWhenNew = true) }
        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_shield), null, tint = statusColor, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            when {
                                noAccess -> stringResource(R.string.status_no_access)
                                active -> stringResource(R.string.status_active)
                                paused -> stringResource(R.string.status_paused_until, Protection.formatClock(config.pausedUntil))
                                else -> stringResource(R.string.status_off)
                            },
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            stringResource(
                                when {
                                    noAccess -> R.string.status_no_access_detail
                                    active -> R.string.status_active_detail
                                    else -> R.string.status_off_detail
                                },
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = config.enabled, onCheckedChange = { Protection.setEnabled(context, it) })
                }
                if (config.enabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
                        if (paused) {
                            AssistChip(onClick = { Protection.resume(context) }, label = { Text(stringResource(R.string.resume_now), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 1) }, modifier = Modifier.weight(1f))
                        } else {
                            listOf(1, 3, 8).forEach { h ->
                                AssistChip(
                                    onClick = { Protection.pauseFor(context, h) },
                                    label = {
                                        Text(
                                            stringResource(R.string.pause_hours, h),
                                            modifier = Modifier.fillMaxWidth(),
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            softWrap = false,
                                            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = MaterialTheme.typography.labelLarge.fontSize),
                                        )
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            Row(modifier = Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard(stringResource(R.string.stat_blocked_today), logs.count { it.verdict.blocks && it.time >= today }.toString(), Modifier.weight(1f).fillMaxHeight())
                StatCard(stringResource(R.string.stat_blocked_total), logs.count { it.verdict.blocks }.toString(), Modifier.weight(1f).fillMaxHeight())
                StatCard(stringResource(R.string.stat_marked), logs.size.toString(), Modifier.weight(1f).fillMaxHeight())
            }
        }
        item {
            Text(
                stringResource(R.string.last_connected, if (lastBound == 0L) stringResource(R.string.never) else formatDateTime(lastBound)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        item {
            SectionCard(title = stringResource(R.string.keep_running)) {
                setupItems.forEachIndexed { index, setup ->
                    if (index > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                    val isShizukuGet = setup.callAccessAction == CallAccessAction.GET_SHIZUKU && ShizukuInstaller.enabled
                    val showInstallStatus = isShizukuGet && shizukuInstallState !is ShizukuInstaller.State.Idle
                    val busy = isShizukuGet && (
                        shizukuInstallState is ShizukuInstaller.State.Checking ||
                            shizukuInstallState is ShizukuInstaller.State.Downloading ||
                            shizukuInstallState is ShizukuInstaller.State.Installing
                        )
                    SetupRow(
                        item = setup,
                        hideAction = busy,
                        isFirst = index == 0,
                        isLast = index == setupItems.lastIndex && !showInstallStatus,
                        onAction = {
                            when (setup.kind) {
                                SetupKind.CALL_ACCESS -> callAccessAction(context, setup, onSetupChanged) { showRootDialog = true }
                                SetupKind.RECENTS_LOCK -> {
                                    Store.get(context).setMark(Store.MARK_RECENTS_LOCKED, System.currentTimeMillis())
                                    onSetupChanged()
                                }
                                SetupKind.AUTO_LAUNCH -> {
                                    Setup.openAutoLaunch(context)
                                    onSetupChanged()
                                }
                                SetupKind.BACKGROUND, SetupKind.BATTERY -> Setup.openBatteryOrBackground(context)
                                SetupKind.CONTACTS -> onRequestPermission(Manifest.permission.READ_CONTACTS)
                                SetupKind.CALL_LOG -> onNeedCallLog()
                                SetupKind.NOTIFICATIONS ->
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Setup.granted(context, Manifest.permission.POST_NOTIFICATIONS)) {
                                        onRequestPermission(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        Setup.intentFor(context, setup.kind)?.let { intent ->
                                            runCatching { context.startActivity(intent) }
                                                .onFailure { Toast.makeText(context, openManually, Toast.LENGTH_SHORT).show() }
                                        }
                                    }
                                else -> Setup.intentFor(context, setup.kind)?.let { intent ->
                                    runCatching { context.startActivity(intent) }
                                        .onFailure { Toast.makeText(context, openManually, Toast.LENGTH_SHORT).show() }
                                }
                            }
                        },
                        onSecondaryAction = {
                            if (setup.kind == SetupKind.AUTO_LAUNCH) {
                                Setup.markAutoLaunchConfirmed(context)
                                onSetupChanged()
                            }
                        },
                    )
                    if (showInstallStatus) {
                        ShizukuInstallStatusBlock(
                            state = shizukuInstallState,
                            bottomPadding = if (index == setupItems.lastIndex) 4.dp else 12.dp,
                            onOpenGithub = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, ShizukuAccess.DOWNLOAD_URL.toUri())) }
                                    .onFailure { Toast.makeText(context, noBrowser, Toast.LENGTH_SHORT).show() }
                            },
                        )
                    }
                }
            }
        }
        item {
            SectionCard(title = stringResource(R.string.quick_access), subtitle = stringResource(R.string.quick_access_subtitle)) {
                QuickOption(
                    stringResource(R.string.quick_tile_title),
                    stringResource(R.string.quick_tile_detail),
                    if (QuickTile.canRequest) stringResource(R.string.quick_tile_action) else null,
                ) { QuickTile.request(context) }
                QuickOption(stringResource(R.string.quick_shortcuts_title), stringResource(R.string.quick_shortcuts_detail), null) {}
                QuickOption(stringResource(R.string.quick_notification_title), stringResource(R.string.quick_notification_detail), null) {}
            }
        }
    }
}

@Composable
private fun QuickOption(title: String, detail: String, action: String?, onAction: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (action != null) {
            FilledTonalButton(onClick = onAction, modifier = Modifier.padding(top = 8.dp)) { Text(action) }
        }
    }
}

@Composable
private fun ShizukuInstallStatusBlock(
    state: ShizukuInstaller.State,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onOpenGithub: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(start = 34.dp, top = 2.dp, bottom = bottomPadding)) {
        if (!ShizukuProgress(state)) {
            when (state) {
                ShizukuInstaller.State.NeedsPermission -> {
                    Text(stringResource(R.string.shizuku_install_needs_permission), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = onOpenGithub) { Text(stringResource(R.string.action_open_shizuku_github)) }
                }
                is ShizukuInstaller.State.Failed -> {
                    Text(stringResource(state.message), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onOpenGithub) { Text(stringResource(R.string.action_open_shizuku_github)) }
                }
                else -> Unit
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupRow(
    item: SetupItem,
    hideAction: Boolean = false,
    isFirst: Boolean = false,
    isLast: Boolean = false,
    onAction: () -> Unit,
    onSecondaryAction: () -> Unit = {},
) {
    val showPrimary = !hideAction && item.action != null && item.done != true
    val showSecondary = !hideAction && item.secondaryAction != null && item.done != true
    val (icon, tint) = when (item.done) {
        true -> R.drawable.ic_check to ShieldColors.Active
        false -> R.drawable.ic_warning to ShieldColors.Blocked
        null -> R.drawable.ic_warning to ShieldColors.Paused
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                top = if (isFirst) 4.dp else 12.dp,
                bottom = if (isLast) 4.dp else 12.dp,
            ),
    ) {
        Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
            Icon(painterResource(icon), null, tint = tint, modifier = Modifier.padding(top = 2.dp).size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(3.dp))
                Text(item.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (showPrimary || showSecondary) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(start = 34.dp, top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (showPrimary) {
                    FilledTonalButton(onClick = onAction) { Text(item.action!!) }
                }
                if (showSecondary) {
                    OutlinedButton(onClick = onSecondaryAction) { Text(item.secondaryAction!!) }
                }
            }
        }
    }
}

@Composable
private fun StatCard(title: String, value: String, modifier: Modifier = Modifier) {
    SectionCard(modifier = modifier) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        Text(
            title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = MaterialTheme.typography.bodyMedium.fontSize),
        )
    }
}

private fun callAccessAction(context: Context, setup: SetupItem, onSetupChanged: () -> Unit, onAskRoot: () -> Unit) {
    when (setup.callAccessAction) {
        CallAccessAction.RESTART -> Root.restart()
        CallAccessAction.USE_ROOT -> onAskRoot()
        CallAccessAction.USE_SHIZUKU -> Setup.requestShizukuCallAccess(context, onSetupChanged)
        CallAccessAction.OPEN_SHIZUKU ->
            runCatching {
                val launch = context.packageManager.getLaunchIntentForPackage(ShizukuAccess.PACKAGE) ?: error("no launch intent")
                context.startActivity(launch)
            }.onFailure { Toast.makeText(context, context.getString(R.string.open_manually), Toast.LENGTH_SHORT).show() }
        CallAccessAction.GET_SHIZUKU ->
            if (ShizukuInstaller.enabled) ShizukuInstaller.downloadAndInstall(context)
            else runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, ShizukuAccess.DOWNLOAD_URL.toUri())) }
                .onFailure { Toast.makeText(context, context.getString(R.string.no_browser), Toast.LENGTH_SHORT).show() }
        null -> Unit
    }
}

private fun requestRoot(context: Context, onSetupChanged: () -> Unit) {
    Toast.makeText(context, context.getString(R.string.root_asking), Toast.LENGTH_LONG).show()
    Root.grantCallAccess(context) { outcome ->
        val message = when (outcome) {
            Root.Outcome.GRANTED -> R.string.root_granted
            Root.Outcome.RESTART_NEEDED -> R.string.root_restart_needed
            Root.Outcome.DENIED -> R.string.root_denied
            Root.Outcome.FAILED -> R.string.root_failed
        }
        Toast.makeText(context, context.getString(message), Toast.LENGTH_LONG).show()
        onSetupChanged()
    }
}
