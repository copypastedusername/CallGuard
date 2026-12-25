package com.spamcallsblocker

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi

/** Published from code so the labels follow the app's language, not the phone's. */
object Shortcuts {
    fun publish(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return
        val c = Lang.wrap(context)
        val items = listOf(
            item(context, c, "protect_on", ActionReceiver.ACTION_ENABLE, R.string.shortcut_on_short, R.string.shortcut_on),
            item(context, c, "protect_off", ActionReceiver.ACTION_DISABLE, R.string.shortcut_off_short, R.string.shortcut_off),
            item(context, c, "pause_hour", ActionReceiver.ACTION_PAUSE_HOUR, R.string.shortcut_pause_short, R.string.shortcut_pause),
        )
        runCatching { context.getSystemService(ShortcutManager::class.java).dynamicShortcuts = items }
            .onFailure { Log.w(CnapInCallService.TAG, "Could not publish shortcuts", it) }
    }

    @RequiresApi(Build.VERSION_CODES.N_MR1)
    private fun item(context: Context, c: Context, id: String, action: String, short: Int, long: Int): ShortcutInfo =
        ShortcutInfo.Builder(context, id)
            .setShortLabel(c.getString(short))
            .setLongLabel(c.getString(long))
            .setIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(Intent(action).setClass(context, ShortcutActivity::class.java))
            .build()
}
