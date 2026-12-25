package com.spamcallsblocker

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract.PhoneLookup
import android.util.Log

object CallHandler {
    private const val CALLED_WINDOW_MS = 30L * 24 * 60 * 60 * 1000

    fun decide(context: Context, number: String, label: String?, isEmergency: Boolean, now: Long, knownContact: Boolean = false): Decision {
        val store = Store.get(context)
        val config = store.config.value
        val input = CallInput(
            label = label,
            number = number,
            isContact = knownContact || isContact(context, number),
            isEmergency = isEmergency,
            isRepeatCaller = config.allowRepeatCallers && store.wasRecentlyBlocked(number, now),
            wasCalledByUser = config.allowCalledNumbers && label != null && wasCalledByUser(context, number),
        )
        val decision = CnapRules.decide(input, config, now)
        Log.i(CnapInCallService.TAG, "incoming label=${label ?: "-"} verdict=${decision.verdict} matched=${decision.matched ?: "-"}")
        return decision
    }

    fun prepareBlock(context: Context, number: String, startedAt: Long, exactStart: Boolean): CallLogTarget? =
        if (Store.get(context).config.value.cleanCallLog) CallLogCleaner.prepare(context, number, startedAt, exactStart) else null

    fun afterBlock(context: Context, number: String, label: String?, cleanup: CallLogTarget?) {
        val config = Store.get(context).config.value
        if (config.blockOnPhone && label != null) PhoneBlockList.add(context, number, label)
        if (config.cleanCallLog && cleanup != null) CallLogCleaner.removeWhenLogged(context, cleanup)
    }

    fun record(context: Context, number: String, label: String, decision: Decision, now: Long) {
        val entry = LogEntry(now, number, label, decision.verdict, decision.matched)
        Store.get(context).addLog(entry)
        if (decision.verdict.blocks) Notifications.showBlocked(context, entry)
        Protection.refresh(context)
    }

    private fun granted(context: Context, permission: String) =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun isContact(context: Context, number: String): Boolean {
        if (number.isBlank() || !granted(context, Manifest.permission.READ_CONTACTS)) return false
        val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        return runCatching {
            context.contentResolver.query(uri, arrayOf(PhoneLookup._ID), null, null, null)?.use { it.count > 0 } ?: false
        }.onFailure { Log.w(CnapInCallService.TAG, "contact lookup failed", it) }.getOrDefault(false)
    }

    private fun wasCalledByUser(context: Context, number: String): Boolean {
        val key = CnapRules.digitsKey(number)
        if (key.isEmpty() || !granted(context, Manifest.permission.READ_CALL_LOG)) return false
        val since = System.currentTimeMillis() - CALLED_WINDOW_MS
        return runCatching {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.NUMBER),
                "${CallLog.Calls.TYPE} = ? AND ${CallLog.Calls.DATE} > ?",
                arrayOf(CallLog.Calls.OUTGOING_TYPE.toString(), since.toString()),
                null,
            )?.use { cursor ->
                generateSequence { if (cursor.moveToNext()) cursor.getString(0) else null }
                    .any { CnapRules.digitsKey(it) == key }
            } ?: false
        }.onFailure { Log.w(CnapInCallService.TAG, "call log lookup failed", it) }.getOrDefault(false)
    }
}
