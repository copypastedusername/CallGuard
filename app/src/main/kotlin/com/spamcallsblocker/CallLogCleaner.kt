package com.spamcallsblocker

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.HandlerThread
import android.provider.CallLog
import android.util.Log

data class CallLogRow(val id: Long, val number: String?, val date: Long, val type: Int)

data class CallLogTarget(
    val number: String,
    val startedAt: Long,
    val exactStart: Boolean,
    val existingIds: Set<Long>,
)

object CallLogMatch {
    /** Notification timestamps can differ from the actual call start. */
    const val SLACK_MS = 10_000L

    fun findRow(rows: List<CallLogRow>, target: CallLogTarget): CallLogRow? {
        val numberKey = CnapRules.digitsKey(target.number)
        if (numberKey.isEmpty()) return null
        return rows.filter { row ->
            row.id !in target.existingIds &&
                row.type in setOf(CallLog.Calls.REJECTED_TYPE, CallLog.Calls.BLOCKED_TYPE) &&
                CnapRules.digitsKey(row.number.orEmpty()) == numberKey &&
                if (target.exactStart) row.date == target.startedAt
                else row.date in (target.startedAt - SLACK_MS)..(target.startedAt + SLACK_MS)
        }.singleOrNull()
    }
}

object CallLogCleaner {
    private const val WATCH_MS = 60_000L
    private val handler by lazy { Handler(HandlerThread("call-log-cleaner").apply { start() }.looper) }

    fun canRead(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED

    fun canClean(context: Context): Boolean =
        listOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG)
            .all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    /** Must run before rejecting the call, so existing rows can never be mistaken for it. */
    fun prepare(context: Context, number: String, startedAt: Long, exactStart: Boolean): CallLogTarget? {
        if (!canClean(context) || CnapRules.digitsKey(number).isEmpty()) return null
        return runCatching {
            val rows = readRows(context, startedAt, exactStart) ?: return@runCatching null
            CallLogTarget(number, startedAt, exactStart, rows.map { it.id }.toSet())
        }.onFailure { Log.w(CnapInCallService.TAG, "call log snapshot failed", it) }.getOrNull()
    }

    fun removeWhenLogged(context: Context, target: CallLogTarget) {
        val app = context.applicationContext
        if (!canClean(app)) {
            Log.w(CnapInCallService.TAG, "call log cleaning skipped: no permission")
            return
        }
        val resolver = app.contentResolver
        val observer = object : ContentObserver(handler) {
            private var finished = false

            override fun onChange(selfChange: Boolean) {
                if (!finished && removeMatching(app, target) > 0) finish()
            }

            fun finish() {
                if (finished) return
                finished = true
                resolver.unregisterContentObserver(this)
            }
        }
        try {
            resolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer)
        } catch (error: SecurityException) {
            Log.w(CnapInCallService.TAG, "call log cleaning skipped: no permission", error)
            return
        }
        handler.post { observer.onChange(false) }
        handler.postDelayed({ observer.finish() }, WATCH_MS)
    }

    private fun readRows(context: Context, startedAt: Long, exactStart: Boolean): List<CallLogRow>? =
        context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            arrayOf(CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.DATE, CallLog.Calls.TYPE),
            if (exactStart) "${CallLog.Calls.DATE} = ?"
            else "${CallLog.Calls.DATE} >= ? AND ${CallLog.Calls.DATE} <= ?",
            if (exactStart) arrayOf(startedAt.toString())
            else arrayOf((startedAt - CallLogMatch.SLACK_MS).toString(), (startedAt + CallLogMatch.SLACK_MS).toString()),
            null,
        )?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(CallLogRow(cursor.getLong(0), cursor.getString(1), cursor.getLong(2), cursor.getInt(3)))
                }
            }
        }

    private fun removeMatching(context: Context, target: CallLogTarget): Int = runCatching {
        val rows = readRows(context, target.startedAt, target.exactStart) ?: return@runCatching 0
        val row = CallLogMatch.findRow(rows, target) ?: return@runCatching 0
        val removed = context.contentResolver.delete(
            CallLog.Calls.CONTENT_URI,
            "${CallLog.Calls._ID} = ? AND ${CallLog.Calls.DATE} = ? AND ${CallLog.Calls.TYPE} = ? AND ${CallLog.Calls.NUMBER} = ?",
            arrayOf(row.id.toString(), row.date.toString(), row.type.toString(), row.number.orEmpty()),
        )
        Log.i(CnapInCallService.TAG, "removed $removed blocked call(s) from call history (id=${row.id})")
        removed
    }.onFailure { Log.w(CnapInCallService.TAG, "call log cleaning failed", it) }.getOrDefault(0)
}
