package com.spamcallsblocker

import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.HandlerThread
import android.provider.BlockedNumberContract.BlockedNumbers
import android.provider.CallLog
import android.util.Log

/** Root only. Writing the phone's block list needs the WRITE_SMS app-op (Root.allowPhoneBlockList). */
object PhoneBlockList {
    private val handler by lazy { Handler(HandlerThread("phone-block-list").apply { start() }.looper) }

    fun cleanNumber(number: String): String {
        val digits = number.filter { it.isDigit() }
        return if (number.trimStart().startsWith("+") && digits.isNotEmpty()) "+$digits" else digits
    }

    fun canWrite(context: Context): Boolean = runCatching {
        context.contentResolver.query(BlockedNumbers.CONTENT_URI, arrayOf(BlockedNumbers.COLUMN_ID), null, null, null)?.close()
        true
    }.getOrDefault(false)

    fun add(context: Context, number: String, label: String) {
        val app = context.applicationContext
        handler.post { addBlocking(app, number, label) }
    }

    private fun addBlocking(context: Context, number: String, label: String) {
        val clean = cleanNumber(number)
        if (CnapRules.digitsKey(clean).isEmpty()) return
        val store = Store.get(context)
        if (store.phoneBlocked().containsKey(CnapRules.digitsKey(clean))) return
        runCatching {
            val values = ContentValues().apply { put(BlockedNumbers.COLUMN_ORIGINAL_NUMBER, clean) }
            context.contentResolver.insert(BlockedNumbers.CONTENT_URI, values)
            store.addPhoneBlocked(clean, label)
            if (store.getMark(Store.MARK_PHONE_BLOCK_SEEN) == 0L) store.setMark(Store.MARK_PHONE_BLOCK_SEEN, System.currentTimeMillis())
            Log.i(CnapInCallService.TAG, "added a number to the phone's block list")
        }.onFailure { Log.w(CnapInCallService.TAG, "phone block list write failed", it) }
    }

    /** Only numbers CallGuard put there. */
    fun remove(context: Context, numbers: Collection<String>) {
        val store = Store.get(context)
        numbers.forEach { number ->
            runCatching {
                context.contentResolver.delete(BlockedNumbers.CONTENT_URI, "${BlockedNumbers.COLUMN_ORIGINAL_NUMBER} = ?", arrayOf(number))
            }.onFailure { Log.w(CnapInCallService.TAG, "phone block list delete failed", it) }
            store.removePhoneBlocked(number)
        }
    }

    fun removeAll(context: Context) = remove(context, Store.get(context).phoneBlocked().values.map { it.number })

    fun removeAllowed(context: Context, config: RuleConfig) {
        val app = context.applicationContext
        val allowedNumbers = config.allowNumbers.map { CnapRules.digitsKey(it) }.filter { it.isNotEmpty() }.toSet()
        val allowedNames = config.allAllowNames()
        val stale = Store.get(app).phoneBlocked().filter { (key, item) ->
            if (key in allowedNumbers) return@filter true
            if (config.forceBlockWords.any { CnapRules.matches(item.label, it) }) return@filter false
            allowedNames.any { CnapRules.matches(item.label, it) } ||
                (!config.blockUnmarkedPlaceholder && CnapRules.isUnmarkedPlaceholder(item.label))
        }.values.map { it.number }
        if (stale.isNotEmpty()) handler.post { remove(app, stale) }
    }

    fun watch(context: Context): ContentObserver? {
        val app = context.applicationContext
        if (!CallLogCleaner.canRead(app)) return null
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) = processBlockedCalls(app)
        }
        try {
            app.contentResolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer)
        } catch (error: SecurityException) {
            Log.w(CnapInCallService.TAG, "call history watcher skipped: no permission", error)
            return null
        }
        handler.post { processBlockedCalls(app) }
        return observer
    }

    private fun processBlockedCalls(context: Context) {
        val store = Store.get(context)
        val blocked = store.phoneBlocked()
        if (blocked.isEmpty() || !CallLogCleaner.canRead(context)) return
        val seen = store.getMark(Store.MARK_PHONE_BLOCK_SEEN)
        runCatching {
            val rows = context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.DATE),
                "${CallLog.Calls.TYPE} = ? AND ${CallLog.Calls.DATE} > ?",
                arrayOf(CallLog.Calls.BLOCKED_TYPE.toString(), seen.toString()),
                "${CallLog.Calls.DATE} ASC",
            )?.use { cursor ->
                buildList { while (cursor.moveToNext()) add(Triple(cursor.getLong(0), cursor.getString(1).orEmpty(), cursor.getLong(2))) }
            }.orEmpty()
            if (rows.isEmpty()) return
            store.setMark(Store.MARK_PHONE_BLOCK_SEEN, rows.maxOf { it.third })
            val ours = rows.filter { CnapRules.digitsKey(it.second) in blocked }
            ours.forEach { (_, number, date) ->
                val entry = LogEntry(date, number, blocked.getValue(CnapRules.digitsKey(number)).label, Verdict.BLOCK_PHONE_LIST, null)
                store.addLog(entry)
                Notifications.showBlocked(context, entry)
            }
            if (ours.isNotEmpty()) Protection.updateUi(context)
            if (ours.isNotEmpty() && store.config.value.cleanCallLog && CallLogCleaner.canClean(context)) {
                val removed = context.contentResolver.delete(
                    CallLog.Calls.CONTENT_URI,
                    "${CallLog.Calls._ID} IN (${ours.joinToString(",") { it.first.toString() }})",
                    null,
                )
                Log.i(CnapInCallService.TAG, "removed $removed phone-blocked call(s) from call history")
            }
        }.onFailure { Log.w(CnapInCallService.TAG, "phone-blocked call check failed", it) }
    }
}
