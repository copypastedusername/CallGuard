package com.spamcallsblocker

import android.app.Activity
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val isBoot = action in BOOT_ACTIONS
        if (!isBoot && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (isBoot) {
            Store.get(context).setMark(Store.MARK_BOOT_RECEIVED, BootCheck.bootTime())
        }
        Notifications.createChannels(context)
        Protection.refresh(context)
    }

    private companion object {
        val BOOT_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON",
        )
    }
}

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_ENABLE -> Protection.setEnabled(context, true)
            ACTION_DISABLE -> Protection.setEnabled(context, false)
            ACTION_PAUSE_HOUR -> Protection.pauseFor(context, 1)
            ACTION_ALLOW_NUMBER -> {
                val number = intent.getStringExtra(EXTRA_VALUE).orEmpty()
                if (number.isNotBlank()) {
                    Store.get(context).update { config ->
                        if (config.allowNumbers.any { CnapRules.digitsKey(it) == CnapRules.digitsKey(number) }) config
                        else config.copy(allowNumbers = config.allowNumbers + number)
                    }
                    Toast.makeText(context, Lang.wrap(context).getString(R.string.toast_number_allowed, number), Toast.LENGTH_SHORT).show()
                }
                val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
                val manager = context.getSystemService(NotificationManager::class.java)
                if (notificationId >= 0) manager.cancel(notificationId)
                Protection.refresh(context)
            }
        }
    }

    companion object {
        const val ACTION_ENABLE = "com.spamcallsblocker.ENABLE"
        const val ACTION_DISABLE = "com.spamcallsblocker.DISABLE"
        const val ACTION_PAUSE_HOUR = "com.spamcallsblocker.PAUSE_HOUR"
        const val ACTION_ALLOW_NUMBER = "com.spamcallsblocker.ALLOW_NUMBER"
        const val EXTRA_VALUE = "value"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
    }
}

class ShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        when (intent?.action) {
            ActionReceiver.ACTION_ENABLE -> {
                Protection.setEnabled(this, true)
                Toast.makeText(this, Lang.wrap(this).getString(R.string.toast_on), Toast.LENGTH_SHORT).show()
            }
            ActionReceiver.ACTION_DISABLE -> {
                Protection.setEnabled(this, false)
                Toast.makeText(this, Lang.wrap(this).getString(R.string.toast_off), Toast.LENGTH_SHORT).show()
            }
            ActionReceiver.ACTION_PAUSE_HOUR -> {
                Protection.pauseFor(this, 1)
                Toast.makeText(this, Lang.wrap(this).getString(R.string.toast_paused), Toast.LENGTH_SHORT).show()
            }
        }
        finish()
    }
}
