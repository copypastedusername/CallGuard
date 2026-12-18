package com.spamcallsblocker

import android.app.Service
import android.content.Intent
import android.database.ContentObserver
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log

class ProtectionService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var blockedCallWatcher: ContentObserver? = null
    private val ticker = object : Runnable {
        override fun run() {
            val config = Store.get(this@ProtectionService).config.value
            if (config.pausedUntil in 1..System.currentTimeMillis()) {
                Store.get(this@ProtectionService).update { it.copy(pausedUntil = 0L) }
            }
            ensureCallLogWatcher()
            Protection.updateUi(this@ProtectionService)
            CallNotificationListener.reconnectIfNeeded(this@ProtectionService)
            handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(Notifications.STATUS_ID, Notifications.status(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(Notifications.STATUS_ID, Notifications.status(this))
            }
        }.onFailure { Log.w(CnapInCallService.TAG, "startForeground failed", it) }
        CallNotificationListener.reconnectIfNeeded(this)
        ensureCallLogWatcher()
        handler.removeCallbacks(ticker)
        handler.postDelayed(ticker, FIRST_TICK_MS)
        return START_STICKY
    }

    private fun ensureCallLogWatcher() {
        if (blockedCallWatcher == null) blockedCallWatcher = PhoneBlockList.watch(this)
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        blockedCallWatcher?.let { contentResolver.unregisterContentObserver(it) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TICK_MS = 60_000L
        private const val FIRST_TICK_MS = 5_000L
    }
}
