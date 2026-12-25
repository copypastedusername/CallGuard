package com.spamcallsblocker

import android.app.Notification
import android.app.Person
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.telecom.TelecomManager
import android.util.Log
import com.spamcallsblocker.ui.Setup

/** Android 7 to 11 without root: reads the label from the call notification and presses Decline. */
class CallNotificationListener : NotificationListenerService() {
    /** So a re-posted notification isn't judged twice. */
    private val handled = mutableMapOf<String, String>()

    /** So a card re-posted while the declined call ends isn't counted twice. */
    private var lastBlockedNumber = ""
    private var lastBlockedAt = 0L

    override fun onListenerConnected() {
        connected = true
        Log.i(CnapInCallService.TAG, "notification listener connected")
        // A call can start while Android is binding the listener, before posted callbacks arrive.
        val pending = runCatching { activeNotifications.orEmpty() }
            .onFailure { Log.w(CnapInCallService.TAG, "cannot read active call notifications", it) }
            .getOrDefault(emptyArray())
        pending.forEach { onNotificationPosted(it) }
    }

    override fun onListenerDisconnected() {
        connected = false
        Log.i(CnapInCallService.TAG, "notification listener disconnected")
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        handled.remove(sbn.key)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val notification = sbn.notification ?: return
        if (!isCallUi(sbn.packageName)) return
        // Some dialers drop the category from snapshots after reconnection; the Decline action still identifies the call.
        if (notification.category != null && notification.category != Notification.CATEGORY_CALL) return
        if (Setup.hasCallAccess(this)) return
        val people = peopleUris(notification.extras)
        val actions = notification.actions.orEmpty()
        val decline = CallNotification.declineIndex(actions.map { it.title?.toString().orEmpty() }, phoneAppDeclineLabels(sbn.packageName))
        if (decline >= 0) {
            val note = CallNotification.read(notification.extras.getCharSequence(Notification.EXTRA_TITLE), people)
            judge(sbn, note) { actions[decline].actionIntent.send() }
            return
        }
        val custom = CustomCallView.read(this, sbn.packageName, notification) ?: return
        val note = CallNotification.read(custom.name, people)
        judge(sbn, note) { custom.hangUp() }
    }

    private fun judge(sbn: StatusBarNotification, note: CallNote, decline: () -> Unit) {
        val seen = note.label ?: ""
        if (handled[sbn.key] == seen) return
        handled[sbn.key] = seen

        val now = System.currentTimeMillis()
        if (note.number.isNotEmpty() && note.number == lastBlockedNumber && now - lastBlockedAt < SAME_CALL_MS) return
        Store.get(this).markBound(now)
        val decision = CallHandler.decide(this, note.number, note.label, isEmergency = false, now = now, knownContact = note.isContact)
        if (decision.verdict.blocks) {
            val cleanup = CallHandler.prepareBlock(this, note.number, sbn.postTime.takeIf { it > 0 } ?: now, exactStart = false)
            val sent = runCatching { decline() }
                .onFailure { Log.w(CnapInCallService.TAG, "decline button failed", it) }
                .isSuccess
            if (!sent) handled.remove(sbn.key)
            if (sent) {
                lastBlockedNumber = note.number
                lastBlockedAt = now
                CallHandler.afterBlock(this, note.number, note.label, cleanup)
            }
        }
        if (note.label != null) CallHandler.record(this, note.number, note.label, decision, now)
    }

    /** Caller links: Android 7 and 8 keep them as strings, Android 9 and later as Person objects. */
    private fun peopleUris(extras: Bundle): List<String> {
        @Suppress("DEPRECATION")
        val legacy = extras.getStringArray(Notification.EXTRA_PEOPLE)?.toList().orEmpty()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return legacy
        @Suppress("DEPRECATION")
        val persons = extras.getParcelableArrayList<Person>(Notification.EXTRA_PEOPLE_LIST).orEmpty()
        return legacy + persons.mapNotNull { it.uri }
    }

    private fun isCallUi(pkg: String): Boolean =
        pkg in CallNotification.CALL_UI_PACKAGES || pkg == getSystemService(TelecomManager::class.java)?.defaultDialerPackage

    private fun phoneAppDeclineLabels(pkg: String): List<String> = runCatching {
        val res = packageManager.getResourcesForApplication(pkg)
        CallNotification.DECLINE_RESOURCE_NAMES.mapNotNull { name ->
            res.getIdentifier(name, "string", pkg).takeIf { it != 0 }?.let { res.getString(it) }
        }
    }.getOrDefault(emptyList())

    companion object {
        /** Android can take about 10 seconds to reconnect; asking again restarts that wait. */
        private const val RECONNECT_WAIT_MS = 30_000L

        private const val SAME_CALL_MS = 10_000L

        @Volatile
        var connected = false
            private set

        @Volatile
        private var lastReconnect = 0L

        private fun component(context: Context) = ComponentName(context, CallNotificationListener::class.java)

        fun isAllowed(context: Context): Boolean {
            val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            return enabled.split(':').mapNotNull { ComponentName.unflattenFromString(it) }.any { it == component(context) }
        }

        /** After a force-stop Android doesn't always rebind the listener; toggling the component makes it. */
        fun reconnectIfNeeded(context: Context) {
            if (connected || !isAllowed(context)) return
            val now = System.currentTimeMillis()
            if (now - lastReconnect < RECONNECT_WAIT_MS) return
            lastReconnect = now
            val pm = context.packageManager
            val component = component(context)
            runCatching {
                requestRebind(component)
                pm.setComponentEnabledSetting(component, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
                pm.setComponentEnabledSetting(component, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
                Log.i(CnapInCallService.TAG, "asked Android to reconnect the notification listener")
            }.onFailure { Log.w(CnapInCallService.TAG, "notification listener reconnect failed", it) }
        }
    }
}
