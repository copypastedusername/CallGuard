package com.spamcallsblocker.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spamcallsblocker.Lang
import com.spamcallsblocker.Notifications
import com.spamcallsblocker.Presets
import com.spamcallsblocker.Protection
import com.spamcallsblocker.R
import com.spamcallsblocker.ShizukuInstaller
import com.spamcallsblocker.Shortcuts
import com.spamcallsblocker.Store
import com.spamcallsblocker.Updater
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {
    private var resumeTick by mutableIntStateOf(0)
    private var pendingFallback: Intent? = null
    private var pendingHadRationale = false
    private var pendingRequestAt = 0L
    private var pendingPermissions: List<String> = emptyList()
    private val shizukuReceived = Shizuku.OnBinderReceivedListener { runOnUiThread { resumeTick++ } }
    private val shizukuDead = Shizuku.OnBinderDeadListener { runOnUiThread { resumeTick++ } }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            resumeTick++
            Protection.refresh(this)
            val fallback = pendingFallback
            val hadRationale = pendingHadRationale
            val requestedAt = pendingRequestAt
            val requested = pendingPermissions
            pendingFallback = null
            pendingHadRationale = false
            pendingRequestAt = 0L
            pendingPermissions = emptyList()
            if (fallback != null && requested.isNotEmpty()) {
                markPermissionsAsked(requested)
                val stillDenied = requested.filter { !Setup.granted(this, it) }
                if (
                    stillDenied.isNotEmpty() &&
                    !hadRationale &&
                    stillDenied.none { shouldShowRequestPermissionRationale(it) } &&
                    (SystemClock.elapsedRealtime() - requestedAt) < SILENT_DENIAL_MS
                ) {
                    openPermissionFallback(fallback)
                }
            }
        }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Lang.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Lang.syncSystem(this)
        ThemeMode.load(this)
        applySystemBars(isDarkNow())
        Notifications.createChannels(this)
        Shortcuts.publish(this)
        Updater.check(this, force = false)
        val store = Store.get(this)
        if (savedInstanceState == null && !store.needsOnboarding() && (!Setup.notificationsOn(this) || !Setup.granted(this, Manifest.permission.READ_CONTACTS))) {
            val wanted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                arrayOf(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.READ_CONTACTS)
            } else {
                arrayOf(Manifest.permission.READ_CONTACTS)
            }
            permissionLauncher.launch(wanted)
        }
        setContent {
            val dark = ThemeMode.isDark()
            LaunchedEffect(dark) { applySystemBars(dark) }
            ShieldTheme(dark) {
                val config by store.config.collectAsStateWithLifecycle()
                val logs by store.logs.collectAsStateWithLifecycle()
                val lastBound by store.lastBound.collectAsStateWithLifecycle()
                val shizukuInstallState by ShizukuInstaller.state.collectAsStateWithLifecycle()
                var showOnboarding by rememberSaveable { mutableStateOf(store.needsOnboarding()) }
                var onboardingFirstRun by rememberSaveable { mutableStateOf(store.needsOnboarding()) }
                var tab by rememberSaveable { mutableIntStateOf(0) }
                if (showOnboarding) {
                    OnboardingScreen(
                        initialConfig = config,
                        isFirstRun = onboardingFirstRun,
                        resumeTick = resumeTick,
                        onApply = { region, preset ->
                            store.update { Presets.applyQuickSetup(it, region, preset) }
                            Protection.updateUi(this)
                        },
                        onRequestPermission = { requestRuntimePermissions(arrayOf(it)) },
                        onNeedCallLog = { requestRuntimePermissions(Setup.CALL_LOG_PERMISSIONS) },
                        onSetupChanged = { resumeTick++; Protection.updateUi(this) },
                        onSkip = {
                            store.markOnboardingDone()
                            onboardingFirstRun = false
                            showOnboarding = false
                            resumeTick++
                            Protection.refresh(this)
                        },
                        onFinish = {
                            store.markOnboardingDone()
                            onboardingFirstRun = false
                            showOnboarding = false
                            resumeTick++
                            Protection.refresh(this)
                        },
                    )
                } else {
                    Scaffold(
                        bottomBar = {
                            NavigationBar {
                                Tab.entries.forEachIndexed { index, item ->
                                    NavigationBarItem(
                                        selected = tab == index,
                                        onClick = { tab = index },
                                        icon = { Icon(painterResource(item.icon), contentDescription = null) },
                                        label = {
                                            Text(
                                                stringResource(item.title),
                                                modifier = Modifier.padding(horizontal = 2.dp),
                                                maxLines = 1,
                                                softWrap = false,
                                                autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = MaterialTheme.typography.labelMedium.fontSize),
                                            )
                                        },
                                    )
                                }
                            }
                        },
                    ) { padding ->
                        val modifier = Modifier.padding(padding)
                        when (Tab.entries[tab]) {
                            Tab.HOME -> HomeScreen(
                                config = config,
                                logs = logs,
                                lastBound = lastBound,
                                setupItems = remember(resumeTick, shizukuInstallState, config.allowCalledNumbers, config.cleanCallLog) {
                                    Setup.items(this, config)
                                },
                                onRequestPermission = { requestRuntimePermissions(arrayOf(it)) },
                                onNeedCallLog = { requestRuntimePermissions(Setup.CALL_LOG_PERMISSIONS) },
                                canBlock = remember(resumeTick) { Setup.canBlock(this) },
                                onSetupChanged = { resumeTick++; Protection.updateUi(this) },
                                modifier = modifier,
                            )
                            Tab.RULES -> RulesScreen(
                                config = config,
                                onChange = { transform -> store.update(transform); Protection.updateUi(this) },
                                onNeedCallLog = { requestRuntimePermissions(Setup.CALL_LOG_PERMISSIONS) },
                                onOpenQuickSetup = {
                                    onboardingFirstRun = false
                                    showOnboarding = true
                                },
                                modifier = modifier,
                            )
                            Tab.LOG -> LogScreen(
                                logs = logs,
                                config = config,
                                onChange = { transform -> store.update(transform) },
                                onClear = { store.clearLogs(); Protection.updateUi(this) },
                                modifier = modifier,
                            )
                            Tab.ABOUT -> AboutScreen(modifier = modifier)
                        }
                    }
                }
            }
        }
    }

    private fun requestRuntimePermissions(permissions: Array<String>) {
        val fallback = if (Manifest.permission.POST_NOTIFICATIONS in permissions) {
            Setup.intentFor(this, SetupKind.NOTIFICATIONS) ?: Setup.appInfo(this)
        } else {
            Setup.appInfo(this)
        }
        val missing = permissions.filter { !Setup.granted(this, it) }
        if (missing.isEmpty()) {
            openPermissionFallback(fallback)
            return
        }
        val asked = getSharedPreferences(PREFS_PERMISSION_PROMPTS, MODE_PRIVATE)
            .getStringSet(KEY_ASKED_PERMISSIONS, emptySet())
            .orEmpty()
        if (missing.all { it in asked } && missing.none { shouldShowRequestPermissionRationale(it) }) {
            openPermissionFallback(fallback)
            return
        }
        pendingFallback = fallback
        pendingHadRationale = missing.any { shouldShowRequestPermissionRationale(it) }
        pendingRequestAt = SystemClock.elapsedRealtime()
        pendingPermissions = missing
        permissionLauncher.launch(missing.toTypedArray())
    }

    private fun markPermissionsAsked(permissions: List<String>) {
        val prefs = getSharedPreferences(PREFS_PERMISSION_PROMPTS, MODE_PRIVATE)
        val updated = prefs.getStringSet(KEY_ASKED_PERMISSIONS, emptySet()).orEmpty() + permissions
        prefs.edit { putStringSet(KEY_ASKED_PERMISSIONS, updated) }
    }

    private fun openPermissionFallback(intent: Intent) {
        runCatching { startActivity(intent) }
            .onFailure { Toast.makeText(this, getString(R.string.open_manually), Toast.LENGTH_SHORT).show() }
    }

    private fun isDarkNow(): Boolean = when (ThemeMode.current) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        else -> resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }

    private fun applySystemBars(dark: Boolean) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
            navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { dark },
        )
        window.setBackgroundDrawable(ColorDrawable(if (dark) DARK_BACKGROUND else LIGHT_BACKGROUND))
    }

    override fun onStart() {
        super.onStart()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                Shizuku.addBinderReceivedListenerSticky(shizukuReceived)
                Shizuku.addBinderDeadListener(shizukuDead)
            }
        }
    }

    override fun onStop() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                Shizuku.removeBinderReceivedListener(shizukuReceived)
                Shizuku.removeBinderDeadListener(shizukuDead)
            }
        }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        ShizukuInstaller.onResume(this)
        resumeTick++
        Protection.refresh(this)
    }

    private enum class Tab(val title: Int, val icon: Int) {
        HOME(R.string.tab_home, R.drawable.ic_shield),
        RULES(R.string.tab_settings, R.drawable.ic_tune),
        LOG(R.string.tab_calls, R.drawable.ic_history),
        ABOUT(R.string.tab_about, R.drawable.ic_info),
    }

    private companion object {
        val LIGHT_SCRIM = Color.argb(0xE6, 0xFF, 0xFF, 0xFF)
        val DARK_SCRIM = Color.argb(0x80, 0x1B, 0x1B, 0x1B)
        const val LIGHT_BACKGROUND = 0xFFF7F8FC.toInt()
        const val DARK_BACKGROUND = 0xFF101318.toInt()
        const val PREFS_PERMISSION_PROMPTS = "permission_prompts"
        const val KEY_ASKED_PERMISSIONS = "asked"
        const val SILENT_DENIAL_MS = 500L
    }
}
