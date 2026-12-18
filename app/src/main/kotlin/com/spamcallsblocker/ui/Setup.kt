package com.spamcallsblocker.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.core.net.toUri
import com.spamcallsblocker.BootCheck
import com.spamcallsblocker.CallNotificationListener
import com.spamcallsblocker.R
import com.spamcallsblocker.Root
import com.spamcallsblocker.RuleConfig
import com.spamcallsblocker.ShizukuAccess
import com.spamcallsblocker.Store

enum class SetupKind { CALL_ACCESS, NOTIFICATION_ACCESS, NOTIFICATIONS, CONTACTS, CALL_LOG, BATTERY, BACKGROUND, AUTO_LAUNCH, RECENTS_LOCK }

enum class CallAccessAction { RESTART, USE_ROOT, USE_SHIZUKU, OPEN_SHIZUKU, GET_SHIZUKU }

data class SetupItem(
    val kind: SetupKind,
    val title: String,
    val detail: String,
    val done: Boolean?,
    val action: String?,
    val callAccessAction: CallAccessAction? = null,
)

object Setup {
    private const val OP_MANAGE_ONGOING_CALLS = "android:manage_ongoing_calls"
    private const val CONTROL_INCALL_EXPERIENCE = "android.permission.CONTROL_INCALL_EXPERIENCE"
    private const val GUIDE_URL_RU = "https://github.com/copypastedusername/CallGuard/blob/main/docs/setup-guide/README.md"
    private const val GUIDE_URL_KK = "https://github.com/copypastedusername/CallGuard/blob/main/docs/setup-guide/README.kk.md"
    private const val GUIDE_URL_EN = "https://github.com/copypastedusername/CallGuard/blob/main/docs/setup-guide/README.en.md"

    fun setupGuideUrl(context: Context): String =
        setupGuideUrlForLang(com.spamcallsblocker.Lang.current(context))

    internal fun setupGuideUrlForLang(lang: String): String = when (lang) {
        com.spamcallsblocker.Lang.ENGLISH -> GUIDE_URL_EN
        com.spamcallsblocker.Lang.KAZAKH -> GUIDE_URL_KK
        else -> GUIDE_URL_RU
    }

    fun adbCommand(context: Context) = "adb shell appops set ${context.packageName} MANAGE_ONGOING_CALLS allow"

    val CALL_LOG_PERMISSIONS = arrayOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG)

    fun items(context: Context, config: RuleConfig): List<SetupItem> = buildList {
        val s = { id: Int -> context.getString(id) }
        add(callAccessItem(context))
        add(SetupItem(SetupKind.NOTIFICATIONS, s(R.string.setup_notifications), s(R.string.setup_notifications_detail), notificationsOn(context), s(R.string.action_allow)))
        add(SetupItem(SetupKind.CONTACTS, s(R.string.setup_contacts), s(R.string.setup_contacts_detail), granted(context, Manifest.permission.READ_CONTACTS), s(R.string.action_allow)))
        if (config.cleanCallLog || config.allowCalledNumbers) {
            val needed = if (config.cleanCallLog) CALL_LOG_PERMISSIONS.toList() else listOf(Manifest.permission.READ_CALL_LOG)
            val detail = s(if (config.cleanCallLog) R.string.setup_call_log_clean_detail else R.string.setup_call_log_detail)
            add(SetupItem(SetupKind.CALL_LOG, s(R.string.setup_call_log), detail, needed.all { granted(context, it) }, s(R.string.action_allow)))
        }
        if (isColorOs()) {
            val allowed = ignoringBattery(context)
            add(
                SetupItem(
                    SetupKind.BACKGROUND, s(R.string.setup_background),
                    if (allowed) s(R.string.setup_background_done)
                    else s(R.string.setup_background_missing),
                    allowed, s(R.string.action_allow),
                ),
            )
            val autoLaunch = BootCheck.autoLaunchWorked(context)
            add(
                SetupItem(
                    SetupKind.AUTO_LAUNCH, s(R.string.setup_auto_launch),
                    when (autoLaunch) {
                        true -> s(R.string.setup_auto_launch_done)
                        false -> s(R.string.setup_auto_launch_failed)
                        null -> s(R.string.setup_auto_launch_pending)
                    },
                    autoLaunch, s(R.string.action_open),
                ),
            )
            val locked = Store.get(context).getMark(Store.MARK_RECENTS_LOCKED) > 0
            add(
                SetupItem(
                    SetupKind.RECENTS_LOCK, s(R.string.setup_recents),
                    if (locked) s(R.string.setup_recents_done)
                    else s(R.string.setup_recents_missing),
                    if (locked) true else null, s(R.string.action_mark_done),
                ),
            )
        } else {
            add(SetupItem(SetupKind.BATTERY, s(R.string.setup_battery), s(R.string.setup_battery_detail), ignoringBattery(context), s(R.string.action_exempt)))
        }
    }

    fun appInfo(context: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())

    fun developerOptionsIntent() = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)

    fun deviceInfoIntent() = Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)

    fun requestShizukuCallAccess(context: Context, onSetupChanged: () -> Unit) {
        ShizukuAccess.grantCallAccess(context) { outcome ->
            val message = when (outcome) {
                ShizukuAccess.Outcome.GRANTED -> R.string.root_granted
                ShizukuAccess.Outcome.DENIED -> R.string.shizuku_denied
                ShizukuAccess.Outcome.NOT_RUNNING -> R.string.shizuku_not_running
                ShizukuAccess.Outcome.FAILED -> R.string.root_failed
            }
            Toast.makeText(context, context.getString(message), Toast.LENGTH_LONG).show()
            onSetupChanged()
        }
    }

    @SuppressLint("BatteryLife")
    fun intentFor(context: Context, kind: SetupKind): Intent? = when (kind) {
        SetupKind.BATTERY, SetupKind.BACKGROUND -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:${context.packageName}".toUri())
        SetupKind.AUTO_LAUNCH -> Intent(Settings.ACTION_APPLICATION_SETTINGS)
        SetupKind.NOTIFICATION_ACCESS -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        SetupKind.NOTIFICATIONS ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            else appInfo(context)
        else -> null
    }

    private fun callAccessItem(context: Context): SetupItem {
        val s = { id: Int -> context.getString(id) }
        val title = s(R.string.setup_call_access)
        if (hasCallAccess(context)) {
            return SetupItem(SetupKind.CALL_ACCESS, title, s(R.string.setup_call_access_done), true, null)
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return notificationAccessItem(context, title)
        val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val bootTime = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        val restartPending = !modern && Store.get(context).getMark(Store.MARK_SYSTEM_APP_PENDING) > bootTime
        val shizuku = modern && ShizukuAccess.isInstalled(context)
        return when {
            restartPending -> SetupItem(SetupKind.CALL_ACCESS, title, s(R.string.setup_call_access_restart), false, s(R.string.action_restart), CallAccessAction.RESTART)
            shizuku && ShizukuAccess.isRunning() ->
                SetupItem(SetupKind.CALL_ACCESS, title, s(R.string.setup_call_access_shizuku), false, s(R.string.action_use_shizuku), CallAccessAction.USE_SHIZUKU)
            Root.isAvailable() -> {
                val viaNotif = !modern && CallNotificationListener.isAllowed(context)
                SetupItem(
                    SetupKind.CALL_ACCESS, title,
                    s(
                        when {
                            modern -> R.string.setup_call_access_root
                            viaNotif -> R.string.setup_call_access_root_optional
                            else -> R.string.setup_call_access_root_old
                        },
                    ),
                    done = if (viaNotif) null else false,
                    action = s(R.string.action_use_root),
                    callAccessAction = CallAccessAction.USE_ROOT,
                )
            }
            shizuku -> SetupItem(SetupKind.CALL_ACCESS, title, s(R.string.setup_call_access_shizuku_start), false, s(R.string.action_open_shizuku), CallAccessAction.OPEN_SHIZUKU)
            modern -> SetupItem(SetupKind.CALL_ACCESS, title, s(R.string.setup_call_access_get_shizuku), false, s(R.string.action_get_shizuku), CallAccessAction.GET_SHIZUKU)
            else -> notificationAccessItem(context, title)
        }
    }

    private fun notificationAccessItem(context: Context, title: String): SetupItem {
        val allowed = CallNotificationListener.isAllowed(context)
        return SetupItem(
            SetupKind.NOTIFICATION_ACCESS, title,
            context.getString(if (allowed) R.string.setup_notification_access_done else R.string.setup_notification_access),
            allowed, if (allowed) null else context.getString(R.string.action_allow),
        )
    }

    fun canBlock(context: Context): Boolean =
        hasCallAccess(context) || (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && CallNotificationListener.isAllowed(context))

    fun hasCallAccess(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return granted(context, CONTROL_INCALL_EXPERIENCE)
        }
        val appOps = context.getSystemService(AppOpsManager::class.java)
        val mode = runCatching {
            appOps.checkOpNoThrow(OP_MANAGE_ONGOING_CALLS, Process.myUid(), context.packageName)
        }.getOrDefault(AppOpsManager.MODE_ERRORED)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun isColorOs() = Build.MANUFACTURER.lowercase() in setOf("oppo", "realme", "oneplus")

    fun granted(context: Context, permission: String) =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    fun notificationsOn(context: Context) =
        context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    fun ignoringBattery(context: Context) =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
}
