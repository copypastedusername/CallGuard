package com.spamcallsblocker

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import android.text.format.DateFormat
import android.util.Log
import java.util.Calendar
import java.util.Date

object Protection {
    private const val HOUR_MS = 60 * 60 * 1000L

    fun setEnabled(context: Context, enabled: Boolean) {
        Store.get(context).update { it.copy(enabled = enabled, pausedUntil = 0L) }
        refresh(context)
    }

    fun pauseFor(context: Context, hours: Int) {
        Store.get(context).update { it.copy(enabled = true, pausedUntil = System.currentTimeMillis() + hours * HOUR_MS) }
        refresh(context)
    }

    fun resume(context: Context) {
        Store.get(context).update { it.copy(pausedUntil = 0L) }
        refresh(context)
    }

    fun ensureRunning(context: Context) {
        val intent = Intent(context, ProtectionService::class.java)
        runCatching { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent) else context.startService(intent) }
            .onFailure { Log.w(CnapInCallService.TAG, "cannot start foreground service", it) }
    }

    fun refresh(context: Context) {
        ensureRunning(context)
        updateUi(context)
    }

    fun updateUi(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.areNotificationsEnabled()) manager.notify(Notifications.STATUS_ID, Notifications.status(context))
        TileService.requestListeningState(context, ComponentName(context, ProtectionTileService::class.java))
    }

    fun startOfToday(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun formatClock(time: Long): String = DateFormat.format("HH:mm", Date(time)).toString()
}
