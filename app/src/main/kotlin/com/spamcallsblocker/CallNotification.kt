package com.spamcallsblocker

import java.net.URLDecoder

data class CallNote(val number: String, val label: String?, val isContact: Boolean)

/** The label is the title. The people list has a contact link, a tel: link, or nothing for hidden numbers. */
object CallNotification {
    val CALL_UI_PACKAGES = setOf(
        "com.android.incallui",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.incallui",
        "com.android.server.telecom",
    )

    val DECLINE_RESOURCE_NAMES = listOf(
        "incoming_call_notification_reject",
        "notification_action_dismiss",
        "notification_action_decline",
        "notification_action_reject",
    )

    private val DECLINE_WORDS = listOf("отклон", "сброс", "қабылдамау", "бас тарту", "decline", "reject", "dismiss")

    fun read(title: CharSequence?, people: List<String>): CallNote {
        val number = people.firstOrNull { it.startsWith("tel:") }?.let(::decodeTel).orEmpty()
        val isContact = people.any { it.startsWith("content:") }
        if (isContact || number.isEmpty()) return CallNote(number, null, isContact)
        return CallNote(number, CnapRules.extractLabel(title?.toString(), CnapRules.PRESENTATION_ALLOWED), false)
    }

    /** The phone app's own Decline text first, then common words; -1 if none. */
    fun declineIndex(actionTitles: List<String>, phoneAppLabels: Collection<String>): Int {
        val exact = actionTitles.indexOfFirst { title -> phoneAppLabels.any { it.equals(title, ignoreCase = true) } }
        if (exact >= 0) return exact
        return actionTitles.indexOfFirst { title -> DECLINE_WORDS.any { title.lowercase().contains(it) } }
    }

    private fun decodeTel(uri: String): String =
        runCatching { URLDecoder.decode(uri.removePrefix("tel:").replace("+", "%2B"), "UTF-8") }.getOrDefault("").trim()
}
