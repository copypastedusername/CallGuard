package com.spamcallsblocker

import android.content.Context
import android.os.SystemClock
import kotlin.math.abs

object BootCheck {
    private const val SAME_BOOT_TOLERANCE_MS = 60_000L
    private const val BOOT_GRACE_MS = 5 * 60_000L

    fun bootTime(): Long = System.currentTimeMillis() - SystemClock.elapsedRealtime()

    fun autoLaunchWorked(context: Context): Boolean? {
        val store = Store.get(context)
        val boot = bootTime()
        if (abs(store.getMark(Store.MARK_BOOT_RECEIVED) - boot) < SAME_BOOT_TOLERANCE_MS) return true
        val installed = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        val pending = installed > boot ||
            store.getMark(Store.MARK_AUTO_LAUNCH_OPENED) > boot ||
            SystemClock.elapsedRealtime() < BOOT_GRACE_MS
        return if (pending) null else false
    }
}
