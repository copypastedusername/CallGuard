package com.spamcallsblocker

import android.os.Build
import android.content.Intent
import android.os.IBinder
import android.telecom.Call
import android.telecom.InCallService
import android.util.Log

class CnapInCallService : InCallService() {
    private val store by lazy { Store.get(this) }
    private val handled = mutableSetOf<Call>()
    private val logged = mutableSetOf<Pair<Call, String>>()

    private val callback = object : Call.Callback() {
        override fun onDetailsChanged(call: Call, details: Call.Details) = evaluate(call)
        override fun onStateChanged(call: Call, state: Int) = evaluate(call)
    }

    override fun onBind(intent: Intent?): IBinder? {
        store.markBound(System.currentTimeMillis())
        Log.i(TAG, "bound by telecom")
        Protection.ensureRunning(this)
        return super.onBind(intent)
    }

    override fun onCallAdded(call: Call) {
        call.registerCallback(callback)
        evaluate(call)
    }

    override fun onCallRemoved(call: Call) {
        call.unregisterCallback(callback)
        handled.remove(call)
        logged.removeAll { it.first == call }
    }

    private fun evaluate(call: Call) {
        val details = call.details ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && details.callDirection != Call.Details.DIRECTION_INCOMING) return
        if (stateOf(call, details) != Call.STATE_RINGING) return
        if (call in handled) return

        val now = System.currentTimeMillis()
        val number = details.handle?.schemeSpecificPart.orEmpty()
        val label = CnapRules.extractLabel(details.callerDisplayName, details.callerDisplayNamePresentation)
        val decision = CallHandler.decide(this, number, label, isEmergency(details), now)

        if (decision.verdict.blocks) {
            handled.add(call)
            val createdAt = creationTime(details)
            val cleanup = CallHandler.prepareBlock(this, number, createdAt ?: now, exactStart = createdAt != null)
            reject(call)
            CallHandler.afterBlock(this, number, label, cleanup)
        }
        if (label != null && logged.add(call to label)) CallHandler.record(this, number, label, decision, now)
    }

    private fun creationTime(details: Call.Details): Long? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) details.creationTimeMillis.takeIf { it > 0 } else null

    @Suppress("DEPRECATION")
    private fun stateOf(call: Call, details: Call.Details): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) details.state else call.state

    private fun reject(call: Call) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) call.reject(Call.REJECT_REASON_DECLINED)
        else call.reject(false, null)
    }

    private fun isEmergency(details: Call.Details): Boolean =
        details.hasProperty(Call.Details.PROPERTY_EMERGENCY_CALLBACK_MODE) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                details.hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL))

    companion object {
        const val TAG = "CnapBlocker"
    }
}
