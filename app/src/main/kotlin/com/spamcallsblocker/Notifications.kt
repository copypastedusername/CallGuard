package com.spamcallsblocker

import android.os.Build
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.spamcallsblocker.ui.MainActivity

object Notifications {
    const val CHANNEL_STATUS = "status"
    const val CHANNEL_BLOCKED = "blocked"
    const val STATUS_ID = 1
    private const val BLOCKED_BASE_ID = 1000

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val c = Lang.wrap(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_STATUS, c.getString(R.string.channel_status), NotificationManager.IMPORTANCE_LOW).apply {
                description = c.getString(R.string.channel_status_detail)
                setShowBadge(false)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_BLOCKED, c.getString(R.string.channel_blocked), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = c.getString(R.string.channel_blocked_detail)
                setSound(null, null)
            },
        )
    }

    /** Android 7 has no notification channels, so the builder takes the priority instead. */
    @Suppress("DEPRECATION")
    private fun builder(context: Context, channel: String): Notification.Builder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(context, channel)
        else Notification.Builder(context).apply {
            if (channel == CHANNEL_STATUS) setPriority(Notification.PRIORITY_LOW) else setDefaults(Notification.DEFAULT_LIGHTS)
        }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun action(context: Context, code: Int, action: String, extra: String? = null, notificationId: Int = -1): PendingIntent =
        PendingIntent.getBroadcast(
            context, code,
            Intent(context, ActionReceiver::class.java)
                .setAction(action)
                .putExtra(ActionReceiver.EXTRA_VALUE, extra)
                .putExtra(ActionReceiver.EXTRA_NOTIFICATION_ID, notificationId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun status(context: Context): Notification {
        val c = Lang.wrap(context)
        val store = Store.get(context)
        val config = store.config.value
        val now = System.currentTimeMillis()
        val paused = config.pausedUntil > now
        val noAccess = config.enabled && !paused && !com.spamcallsblocker.ui.Setup.canBlock(context)
        val title = when {
            !config.enabled -> c.getString(R.string.notif_off)
            paused -> c.getString(R.string.notif_paused)
            noAccess -> c.getString(R.string.status_no_access)
            else -> c.getString(R.string.status_active)
        }
        val today = store.blockedSince(Protection.startOfToday())
        val text = when {
            paused -> c.getString(R.string.notif_resumes, Protection.formatClock(config.pausedUntil))
            noAccess -> c.getString(R.string.status_no_access_detail)
            else -> c.getString(R.string.notif_counts, today, store.blockedSince(0))
        }
        val builder = builder(context, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_status_shield)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openApp(context))
            .setOngoing(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_SERVICE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        if (config.enabled && !paused) {
            builder.addAction(Notification.Action.Builder(null, c.getString(R.string.notif_pause), action(context, 1, ActionReceiver.ACTION_PAUSE_HOUR)).build())
            builder.addAction(Notification.Action.Builder(null, c.getString(R.string.notif_turn_off), action(context, 2, ActionReceiver.ACTION_DISABLE)).build())
        } else {
            builder.addAction(Notification.Action.Builder(null, c.getString(R.string.notif_turn_on), action(context, 3, ActionReceiver.ACTION_ENABLE)).build())
        }
        return builder.build()
    }

    private fun blockedId(entry: LogEntry) = BLOCKED_BASE_ID + (entry.time % 100_000).toInt()

    fun refreshBlocked(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val open = manager.activeNotifications.map { it.id }.filter { it >= BLOCKED_BASE_ID }.toSet()
        if (open.isEmpty()) return
        Store.get(context).logs.value.filter { it.verdict.blocks && blockedId(it) in open }.distinctBy { blockedId(it) }
            .forEach { showBlocked(context, it) }
    }

    fun showBlocked(context: Context, entry: LogEntry) {
        val c = Lang.wrap(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        val id = blockedId(entry)
        val notification = builder(context, CHANNEL_BLOCKED)
            .setSmallIcon(R.drawable.ic_status_shield)
            .setContentTitle(c.getString(R.string.notif_blocked, entry.label))
            .setContentText("${entry.number} · ${c.getString(entry.verdict.label)}${entry.matched?.let { " «$it»" }.orEmpty()}")
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .addAction(
                Notification.Action.Builder(null, c.getString(R.string.notif_always_allow), action(context, id, ActionReceiver.ACTION_ALLOW_NUMBER, entry.number, id)).build(),
            )
            .build()
        if (manager.areNotificationsEnabled()) manager.notify(id, notification)
    }
}
