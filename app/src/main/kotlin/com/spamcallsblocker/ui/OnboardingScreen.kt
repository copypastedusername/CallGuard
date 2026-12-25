package com.spamcallsblocker.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spamcallsblocker.CallLogCleaner
import com.spamcallsblocker.Lang
import com.spamcallsblocker.Presets
import com.spamcallsblocker.ProtectionPreset
import com.spamcallsblocker.R
import com.spamcallsblocker.Root
import com.spamcallsblocker.RuleConfig
import com.spamcallsblocker.SetupRegion
import com.spamcallsblocker.ShizukuAccess
import com.spamcallsblocker.ShizukuInstaller

private enum class OnboardingStep { REGION, MODE, ACCESS, PERMISSIONS }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    initialConfig: RuleConfig,
    isFirstRun: Boolean = false,
    resumeTick: Int,
    onApply: (SetupRegion, ProtectionPreset) -> Unit,
    onRequestPermission: (String) -> Unit,
    onNeedCallLog: () -> Unit,
    onSetupChanged: () -> Unit,
    onSkip: () -> Unit,
    onFinish: () -> Unit,
) {
    val context = LocalContext.current
    val currentLang = Lang.current(context)
    val showAccessStep = remember { !Root.isAvailable() && !Setup.canBlock(context) }
    val steps = remember(showAccessStep) {
        if (showAccessStep) OnboardingStep.entries
        else listOf(OnboardingStep.REGION, OnboardingStep.MODE, OnboardingStep.PERMISSIONS)
    }

    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    var regionManuallyPicked by rememberSaveable { mutableStateOf(false) }
    var lastLang by rememberSaveable { mutableStateOf(currentLang) }
    var regionName by rememberSaveable {
        mutableStateOf(Presets.initialRegion(initialConfig, currentLang, isFirstRun).name)
    }
    LaunchedEffect(isFirstRun, currentLang) {
        if (isFirstRun && !regionManuallyPicked && lastLang != currentLang) {
            lastLang = currentLang
            regionName = Presets.defaultRegionForLanguage(currentLang).name
        }
    }
    var presetName by rememberSaveable {
        mutableStateOf(initialPreset(initialConfig).name)
    }

    val safeIndex = stepIndex.coerceIn(0, steps.lastIndex)
    val step = steps[safeIndex]
    val region = SetupRegion.valueOf(regionName)
    val preset = ProtectionPreset.valueOf(presetName)
    val canBlock = remember(resumeTick) { Setup.canBlock(context) }
    val noBrowser = stringResource(R.string.no_browser)
    val openManually = stringResource(R.string.open_manually)
    val shizukuInstallState by ShizukuInstaller.state.collectAsStateWithLifecycle()
    val shizukuInstalled = remember(resumeTick, shizukuInstallState) { Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && ShizukuAccess.isInstalled(context) }
    val shizukuRunning = remember(resumeTick, shizukuInstalled) { shizukuInstalled && ShizukuAccess.isRunning() }
    val shizukuGranted = remember(resumeTick) { Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && Setup.hasCallAccess(context) }
    val presetConfig = Presets.applyQuickSetup(initialConfig, region, preset)
    val contactsDone = remember(resumeTick) { Setup.granted(context, Manifest.permission.READ_CONTACTS) }
    val notifDone = remember(resumeTick) { Setup.notificationsOn(context) }
    val needsCallLog = presetConfig.cleanCallLog || presetConfig.allowCalledNumbers
    val callLogDone = remember(resumeTick, needsCallLog, presetConfig.cleanCallLog) {
        if (!needsCallLog) true
        else if (presetConfig.cleanCallLog) CallLogCleaner.canClean(context)
        else CallLogCleaner.canRead(context)
    }
    val batteryDone = remember(resumeTick) { Setup.ignoringBattery(context) }
    val showAutoLaunch = remember { Setup.needsAutoLaunch() }
    val autoLaunchState = remember(resumeTick, showAutoLaunch) {
        if (showAutoLaunch) Setup.autoLaunchState(context) else null
    }
    val allDone = contactsDone && notifDone && callLogDone && batteryDone
    var showSetupGuide by remember { mutableStateOf(false) }
    if (showSetupGuide) SetupGuideDialog(onDismiss = { showSetupGuide = false })

    Scaffold(
        topBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            stringResource(R.string.onboarding_step, safeIndex + 1, steps.size),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = onSkip) { Text(stringResource(R.string.onboarding_skip)) }
                    }
                    LinearProgressIndicator(
                        progress = { (safeIndex + 1f) / steps.size },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                }
            }
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background, tonalElevation = 2.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (safeIndex > 0) {
                        OutlinedButton(
                            onClick = { stepIndex = (safeIndex - 1).coerceAtLeast(0) },
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Text(stringResource(R.string.onboarding_back))
                        }
                    }
                    when (step) {
                        OnboardingStep.REGION -> Button(
                            onClick = { stepIndex = safeIndex + 1 },
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) { Text(stringResource(R.string.onboarding_next)) }

                        OnboardingStep.MODE -> Button(
                            onClick = {
                                onApply(region, preset)
                                stepIndex = safeIndex + 1
                            },
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) { Text(stringResource(R.string.onboarding_next)) }

                        OnboardingStep.ACCESS -> if (canBlock) {
                            Button(
                                onClick = { stepIndex = safeIndex + 1 },
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) { Text(stringResource(R.string.onboarding_next)) }
                        } else {
                            OutlinedButton(
                                onClick = { stepIndex = safeIndex + 1 },
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) { Text(stringResource(R.string.onboarding_later)) }
                        }

                        OnboardingStep.PERMISSIONS -> Button(
                            onClick = {
                                onApply(region, preset)
                                onFinish()
                            },
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) { Text(stringResource(R.string.onboarding_finish)) }
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxWidth().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (step) {
                OnboardingStep.REGION -> {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            AppBrandBadge(size = 64.dp)
                            Spacer(Modifier.height(12.dp))
                            Text(stringResource(R.string.onboarding_region_title), style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                stringResource(R.string.onboarding_region_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    item {
                        SectionCard(title = stringResource(R.string.language)) {
                            LanguageSelector()
                        }
                    }
                    item {
                        Column(Modifier.padding(top = 4.dp)) {
                            Text(stringResource(R.string.onboarding_region_heading), style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                stringResource(R.string.onboarding_region_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    item {
                        OptionCard(
                            title = stringResource(R.string.region_ru),
                            detail = stringResource(R.string.onboarding_region_ru_detail),
                            selected = region == SetupRegion.RUSSIA,
                            onClick = { regionManuallyPicked = true; regionName = SetupRegion.RUSSIA.name },
                        )
                    }
                    item {
                        OptionCard(
                            title = stringResource(R.string.region_kz),
                            detail = stringResource(R.string.onboarding_region_kz_detail),
                            selected = region == SetupRegion.KAZAKHSTAN,
                            onClick = { regionManuallyPicked = true; regionName = SetupRegion.KAZAKHSTAN.name },
                        )
                    }
                    item {
                        OptionCard(
                            title = stringResource(R.string.onboarding_region_both),
                            detail = stringResource(R.string.onboarding_region_both_detail),
                            selected = region == SetupRegion.BOTH,
                            onClick = { regionManuallyPicked = true; regionName = SetupRegion.BOTH.name },
                        )
                    }
                }

                OnboardingStep.MODE -> {
                    item {
                        Column {
                            Text(stringResource(R.string.onboarding_mode_title), style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                stringResource(R.string.onboarding_mode_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    item {
                        OptionCard(
                            title = stringResource(R.string.onboarding_mode_balanced),
                            detail = stringResource(R.string.onboarding_mode_balanced_detail),
                            selected = preset == ProtectionPreset.BALANCED,
                            onClick = { presetName = ProtectionPreset.BALANCED.name },
                        )
                    }
                    item {
                        OptionCard(
                            title = stringResource(R.string.onboarding_mode_relaxed),
                            detail = stringResource(R.string.onboarding_mode_relaxed_detail),
                            selected = preset == ProtectionPreset.RELAXED,
                            onClick = { presetName = ProtectionPreset.RELAXED.name },
                        )
                    }
                    item {
                        OptionCard(
                            title = stringResource(R.string.onboarding_mode_strict),
                            detail = stringResource(R.string.onboarding_mode_strict_detail),
                            selected = preset == ProtectionPreset.STRICT,
                            onClick = { presetName = ProtectionPreset.STRICT.name },
                        )
                    }
                }

                OnboardingStep.ACCESS -> {
                    item {
                        Column {
                            Text(stringResource(R.string.onboarding_access_title), style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                stringResource(R.string.onboarding_access_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (canBlock) {
                        item {
                            StepStatusCard(
                                title = stringResource(R.string.setup_call_access),
                                detail = stringResource(R.string.onboarding_access_done),
                                done = true,
                            )
                        }
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        item {
                            StepStatusCard(
                                title = stringResource(R.string.onboarding_shizuku_step1_title),
                                detail = stringResource(if (shizukuInstalled) R.string.onboarding_shizuku_step1_done else R.string.onboarding_shizuku_step1_detail),
                                done = shizukuInstalled,
                            ) {
                                if (!shizukuInstalled) {
                                    val openShizukuGithub = {
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, ShizukuAccess.DOWNLOAD_URL.toUri())) }
                                            .onFailure { Toast.makeText(context, noBrowser, Toast.LENGTH_SHORT).show() }
                                        Unit
                                    }
                                    if (ShizukuInstaller.enabled) {
                                        if (!ShizukuProgress(shizukuInstallState)) {
                                            when (val state = shizukuInstallState) {
                                                ShizukuInstaller.State.NeedsPermission -> {
                                                    Text(
                                                        stringResource(R.string.shizuku_install_needs_permission),
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                    Spacer(Modifier.height(8.dp))
                                                }
                                                is ShizukuInstaller.State.Failed -> {
                                                    Text(
                                                        stringResource(state.message),
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MaterialTheme.colorScheme.error,
                                                    )
                                                    Spacer(Modifier.height(8.dp))
                                                }
                                                else -> Unit
                                            }
                                            val primaryLabel = if (shizukuInstallState is ShizukuInstaller.State.Failed) {
                                                stringResource(R.string.update_retry)
                                            } else {
                                                stringResource(R.string.action_install_shizuku)
                                            }
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(onClick = { ShizukuInstaller.downloadAndInstall(context) }) {
                                                    Icon(painterResource(R.drawable.ic_download), null, modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(primaryLabel)
                                                }
                                                OutlinedButton(onClick = openShizukuGithub) { Text(stringResource(R.string.action_open_shizuku_github)) }
                                            }
                                        }
                                    } else {
                                        FilledTonalButton(onClick = openShizukuGithub) { Text(stringResource(R.string.action_get_shizuku)) }
                                    }
                                }
                            }
                        }
                        item {
                            StepStatusCard(
                                title = stringResource(R.string.onboarding_shizuku_step2_title),
                                detail = stringResource(if (shizukuRunning) R.string.onboarding_shizuku_step2_done else R.string.onboarding_shizuku_step2_detail),
                                done = shizukuRunning,
                            ) {
                                if (!shizukuRunning) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (shizukuInstalled) {
                                            Button(onClick = {
                                                runCatching {
                                                    val launch = context.packageManager.getLaunchIntentForPackage(ShizukuAccess.PACKAGE)
                                                        ?: error("no launch intent")
                                                    context.startActivity(launch)
                                                }.onFailure { Toast.makeText(context, openManually, Toast.LENGTH_SHORT).show() }
                                            }) { Text(stringResource(R.string.action_open_shizuku)) }
                                        }
                                        OutlinedButton(onClick = {
                                            runCatching { context.startActivity(Setup.developerOptionsIntent()) }
                                                .recoverCatching { context.startActivity(Setup.deviceInfoIntent()) }
                                                .onFailure { Toast.makeText(context, openManually, Toast.LENGTH_SHORT).show() }
                                        }) { Text(stringResource(R.string.onboarding_action_dev_options)) }
                                    }
                                }
                            }
                        }
                        item {
                            StepStatusCard(
                                title = stringResource(R.string.onboarding_shizuku_step3_title),
                                detail = stringResource(if (shizukuGranted) R.string.onboarding_shizuku_step3_done else R.string.onboarding_shizuku_step3_detail),
                                done = shizukuGranted,
                            ) {
                                if (!shizukuGranted) {
                                    Button(
                                        onClick = { Setup.requestShizukuCallAccess(context, onSetupChanged) },
                                        enabled = shizukuRunning,
                                    ) { Text(stringResource(R.string.action_use_shizuku)) }
                                }
                            }
                        }
                        item {
                            OutlinedButton(
                                onClick = { showSetupGuide = true },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                            ) {
                                Icon(painterResource(R.drawable.ic_info), null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.setup_guide_action))
                            }
                        }
                        item {
                            var showAdb by remember { mutableStateOf(false) }
                            val adbCmd = remember { Setup.adbCommand(context) }
                            val copiedMsg = stringResource(R.string.onboarding_command_copied)
                            SectionCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable { showAdb = !showAdb },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(stringResource(R.string.onboarding_adb_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    Icon(
                                        painterResource(if (showAdb) R.drawable.ic_check else R.drawable.ic_tune),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                AnimatedVisibility(showAdb) {
                                    Column(Modifier.padding(top = 10.dp)) {
                                        Text(
                                            stringResource(R.string.onboarding_adb_detail),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(
                                                adbCmd,
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                                modifier = Modifier.padding(10.dp),
                                            )
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        OutlinedButton(onClick = {
                                            context.getSystemService(ClipboardManager::class.java)
                                                ?.setPrimaryClip(ClipData.newPlainText("adb", adbCmd))
                                            Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                                        }) { Text(stringResource(R.string.onboarding_copy_command)) }
                                    }
                                }
                            }
                        }
                    } else {
                        item {
                            StepStatusCard(
                                title = stringResource(R.string.onboarding_notif_step_title),
                                detail = stringResource(if (canBlock) R.string.onboarding_notif_step_done else R.string.onboarding_notif_step_detail),
                                done = canBlock,
                            ) {
                                if (!canBlock) {
                                    FilledTonalButton(onClick = {
                                        Setup.intentFor(context, SetupKind.NOTIFICATION_ACCESS)?.let { intent ->
                                            runCatching { context.startActivity(intent) }
                                                .onFailure { Toast.makeText(context, openManually, Toast.LENGTH_SHORT).show() }
                                        }
                                    }) { Text(stringResource(R.string.action_allow)) }
                                }
                            }
                        }
                    }
                }

                OnboardingStep.PERMISSIONS -> {
                    item {
                        Column {
                            Text(stringResource(R.string.onboarding_perms_title), style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                stringResource(R.string.onboarding_perms_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    item {
                        StepStatusCard(
                            title = stringResource(R.string.setup_contacts),
                            detail = stringResource(R.string.setup_contacts_detail),
                            done = contactsDone,
                        ) {
                            if (!contactsDone) {
                                FilledTonalButton(onClick = { onRequestPermission(Manifest.permission.READ_CONTACTS) }) {
                                    Text(stringResource(R.string.action_allow))
                                }
                            }
                        }
                    }
                    item {
                        StepStatusCard(
                            title = stringResource(R.string.setup_notifications),
                            detail = stringResource(R.string.setup_notifications_detail),
                            done = notifDone,
                        ) {
                            if (!notifDone) {
                                FilledTonalButton(onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Setup.granted(context, Manifest.permission.POST_NOTIFICATIONS)) {
                                        onRequestPermission(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        Setup.intentFor(context, SetupKind.NOTIFICATIONS)?.let { intent ->
                                            runCatching { context.startActivity(intent) }
                                                .onFailure { Toast.makeText(context, openManually, Toast.LENGTH_SHORT).show() }
                                        }
                                    }
                                }) { Text(stringResource(R.string.action_allow)) }
                            }
                        }
                    }
                    if (needsCallLog) {
                        item {
                            StepStatusCard(
                                title = stringResource(R.string.setup_call_log),
                                detail = stringResource(if (presetConfig.cleanCallLog) R.string.setup_call_log_clean_detail else R.string.setup_call_log_detail),
                                done = callLogDone,
                            ) {
                                if (!callLogDone) {
                                    FilledTonalButton(onClick = onNeedCallLog) { Text(stringResource(R.string.action_allow)) }
                                }
                            }
                        }
                    }
                    item {
                        StepStatusCard(
                            title = stringResource(R.string.setup_battery),
                            detail = stringResource(R.string.setup_battery_detail),
                            done = batteryDone,
                        ) {
                            if (!batteryDone) {
                                FilledTonalButton(onClick = { Setup.openBatteryOrBackground(context) }) {
                                    Text(stringResource(R.string.action_exempt))
                                }
                            }
                        }
                    }
                    if (showAutoLaunch && autoLaunchState != null) {
                        val autoLaunchDone = autoLaunchState == AutoLaunchState.VERIFIED_BY_BOOT ||
                            autoLaunchState == AutoLaunchState.CONFIRMED_MANUALLY
                        item {
                            StepStatusCard(
                                title = stringResource(R.string.setup_auto_launch),
                                detail = when (autoLaunchState) {
                                    AutoLaunchState.VERIFIED_BY_BOOT -> stringResource(R.string.setup_auto_launch_done)
                                    AutoLaunchState.CONFIRMED_MANUALLY -> stringResource(R.string.setup_auto_launch_manual_done)
                                    AutoLaunchState.FAILED_AFTER_REBOOT -> stringResource(R.string.setup_auto_launch_failed, Setup.autoLaunchPath(context))
                                    AutoLaunchState.PENDING -> stringResource(R.string.setup_auto_launch_onboarding, Setup.autoLaunchPath(context))
                                },
                                done = autoLaunchDone,
                                action = if (!autoLaunchDone) {
                                    {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            FilledTonalButton(onClick = { Setup.openAutoLaunch(context); onSetupChanged() }) {
                                                Text(stringResource(R.string.action_open))
                                            }
                                            OutlinedButton(onClick = { Setup.markAutoLaunchConfirmed(context); onSetupChanged() }) {
                                                Text(stringResource(R.string.action_mark_done))
                                            }
                                        }
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                    if (Root.isAvailable() && !canBlock) {
                        item {
                            SectionCard {
                                Text(
                                    stringResource(R.string.onboarding_root_note),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (allDone) {
                        item {
                            StepStatusCard(
                                title = stringResource(R.string.onboarding_finish),
                                detail = stringResource(R.string.onboarding_perms_all_done),
                                done = true,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionCard(
    title: String,
    detail: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            RadioButton(selected = selected, onClick = onClick, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun StepStatusCard(
    title: String,
    detail: String,
    done: Boolean,
    action: (@Composable () -> Unit)? = null,
) {
    SectionCard {
        Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
            Icon(
                painterResource(if (done) R.drawable.ic_check else R.drawable.ic_warning),
                contentDescription = null,
                tint = if (done) ShieldColors.Active else ShieldColors.Paused,
                modifier = Modifier.padding(top = 2.dp).size(22.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (action != null) {
                    Spacer(Modifier.height(10.dp))
                    action()
                }
            }
        }
    }
}

private fun initialPreset(config: RuleConfig): ProtectionPreset = when {
    config.enabledPresets.isEmpty() -> ProtectionPreset.STRICT
    !config.blockUnmarkedPlaceholder && (config.allowRepeatCallers || config.allowCalledNumbers) -> ProtectionPreset.RELAXED
    else -> ProtectionPreset.BALANCED
}
