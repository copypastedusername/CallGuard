package com.spamcallsblocker

import android.app.Notification
import android.content.Context
import android.content.res.Resources
import android.util.Log
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView

/** Call cards drawn as a custom layout (Honor MagicOS): inflates it like the status bar does. */
object CustomCallView {
    private val NAME_IDS = listOf("hncard_view_message_text_2", "name")

    private val HANGUP_IDS = listOf("hangup")

    class Found(val name: String?, private val hangup: View) {
        fun hangUp() = check(hangup.performClick()) { "hang-up button has no action" }
    }

    /** Main thread only. */
    fun read(context: Context, pkg: String, notification: Notification): Found? {
        val res = runCatching { context.packageManager.getResourcesForApplication(pkg) }.getOrNull() ?: return null
        @Suppress("DEPRECATION")
        val layouts = listOfNotNull(notification.headsUpContentView, notification.contentView, notification.bigContentView)
        for (layout in layouts) {
            val root = inflate(context, layout) ?: continue
            val hangup = HANGUP_IDS.firstNotNullOfOrNull { find<View>(root, res, pkg, it) } ?: continue
            val name = NAME_IDS.firstNotNullOfOrNull { id ->
                find<TextView>(root, res, pkg, id)?.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            }
            return Found(name, hangup)
        }
        return null
    }

    private fun inflate(context: Context, layout: RemoteViews): View? =
        runCatching { layout.apply(context, FrameLayout(context)) }
            .onFailure { Log.w(CnapInCallService.TAG, "cannot build the call notification layout", it) }
            .getOrNull()

    private inline fun <reified T : View> find(root: View, res: Resources, pkg: String, name: String): T? {
        val id = res.getIdentifier(name, "id", pkg).takeIf { it != 0 } ?: return null
        return root.findViewById<View>(id) as? T
    }
}
