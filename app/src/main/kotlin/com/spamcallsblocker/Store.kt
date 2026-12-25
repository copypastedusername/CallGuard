package com.spamcallsblocker

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class LogEntry(
    val time: Long,
    val number: String,
    val label: String,
    val verdict: Verdict,
    val matched: String?,
)

data class PhoneBlocked(val number: String, val label: String)

class Store private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(readConfig())
    val config: StateFlow<RuleConfig> = _config.asStateFlow()

    private val _logs = MutableStateFlow(readLogs())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    private val _lastBound = MutableStateFlow(prefs.getLong(KEY_LAST_BOUND, 0L))
    val lastBound: StateFlow<Long> = _lastBound.asStateFlow()

    fun getMark(key: String): Long = prefs.getLong(key, 0L)

    fun setMark(key: String, value: Long) {
        prefs.edit { putLong(key, value) }
    }

    fun needsOnboarding(): Boolean {
        if (getMark(MARK_ONBOARDING_DONE) > 0L) return false
        if (
            prefs.contains(KEY_PRESETS) ||
            prefs.contains(KEY_ENABLED) ||
            prefs.contains(KEY_LAST_BOUND) ||
            prefs.contains(KEY_LOG)
        ) {
            return false
        }
        return true
    }

    fun markOnboardingDone() = setMark(MARK_ONBOARDING_DONE, System.currentTimeMillis())

    @Synchronized
    fun update(transform: (RuleConfig) -> RuleConfig) {
        val previous = _config.value
        val next = transform(previous)
        writeConfig(next)
        _config.value = next
        if (
            next.allowNumbers != previous.allowNumbers ||
            next.allowNames != previous.allowNames ||
            next.enabledPresets != previous.enabledPresets ||
            next.blockUnmarkedPlaceholder != previous.blockUnmarkedPlaceholder
        ) {
            PhoneBlockList.removeAllowed(appContext, next)
        }
    }

    fun markBound(time: Long) {
        prefs.edit { putLong(KEY_LAST_BOUND, time) }
        _lastBound.value = time
    }

    @Synchronized
    fun addLog(entry: LogEntry) {
        val next = (listOf(entry) + _logs.value).take(MAX_LOG)
        prefs.edit { putString(KEY_LOG, JSONArray(next.map { it.toJson() }).toString()) }
        _logs.value = next
    }

    @Synchronized
    fun clearLogs() {
        prefs.edit { remove(KEY_LOG) }
        _logs.value = emptyList()
    }

    fun wasRecentlyBlocked(number: String, now: Long): Boolean {
        val key = CnapRules.digitsKey(number)
        if (key.isEmpty()) return false
        return _logs.value.any {
            it.verdict.blocks && now - it.time < REPEAT_WINDOW_MS && CnapRules.digitsKey(it.number) == key
        }
    }

    @Synchronized
    fun phoneBlocked(): Map<String, PhoneBlocked> = runCatching {
        val json = JSONObject(prefs.getString(KEY_PHONE_BLOCKED, "{}") ?: "{}")
        json.keys().asSequence().associateWith { key ->
            val item = json.getJSONObject(key)
            PhoneBlocked(item.getString("number"), item.getString("label"))
        }
    }.getOrDefault(emptyMap())

    @Synchronized
    fun addPhoneBlocked(number: String, label: String) = writePhoneBlocked(phoneBlocked() + (CnapRules.digitsKey(number) to PhoneBlocked(number, label)))

    @Synchronized
    fun removePhoneBlocked(number: String) = writePhoneBlocked(phoneBlocked() - CnapRules.digitsKey(number))

    private fun writePhoneBlocked(items: Map<String, PhoneBlocked>) {
        val json = JSONObject()
        items.forEach { (key, item) -> json.put(key, JSONObject().put("number", item.number).put("label", item.label)) }
        prefs.edit { putString(KEY_PHONE_BLOCKED, json.toString()) }
    }

    fun blockedSince(since: Long): Int = _logs.value.count { it.verdict.blocks && it.time >= since }

    private fun readConfig(): RuleConfig {
        val defaults = RuleConfig()
        var forceWords = readList(KEY_FORCE, defaults.forceBlockWords)
        if (prefs.contains(KEY_FORCE) && getMark(MARK_MIGRATED_KZ_BLOCK_WORD) == 0L) {
            if (forceWords.none { it.equals("жарнама", ignoreCase = true) }) {
                forceWords = forceWords + "жарнама"
                prefs.edit { putString(KEY_FORCE, JSONArray(forceWords).toString()) }
            }
            setMark(MARK_MIGRATED_KZ_BLOCK_WORD, System.currentTimeMillis())
        }
        return RuleConfig(
            enabled = prefs.getBoolean(KEY_ENABLED, defaults.enabled),
            pausedUntil = prefs.getLong(KEY_PAUSED_UNTIL, 0L),
            enabledPresets = prefs.getStringSet(KEY_PRESETS, null)?.toSet() ?: defaults.enabledPresets,
            allowNames = readList(KEY_ALLOW, defaults.allowNames),
            allowNumbers = readList(KEY_NUMBERS, defaults.allowNumbers),
            forceBlockWords = forceWords,
            blockUnmarkedPlaceholder = prefs.getBoolean(KEY_BLOCK_UNMARKED, defaults.blockUnmarkedPlaceholder),
            allowRepeatCallers = prefs.getBoolean(KEY_REPEAT, defaults.allowRepeatCallers),
            allowCalledNumbers = prefs.getBoolean(KEY_CALLED, defaults.allowCalledNumbers),
            cleanCallLog = prefs.getBoolean(KEY_CLEAN_CALL_LOG, defaults.cleanCallLog),
            blockOnPhone = prefs.getBoolean(KEY_BLOCK_ON_PHONE, defaults.blockOnPhone),
        )
    }

    private fun writeConfig(config: RuleConfig) {
        prefs.edit {
            putBoolean(KEY_ENABLED, config.enabled)
            .putLong(KEY_PAUSED_UNTIL, config.pausedUntil)
            .putStringSet(KEY_PRESETS, config.enabledPresets)
            .putString(KEY_ALLOW, JSONArray(config.allowNames).toString())
            .putString(KEY_NUMBERS, JSONArray(config.allowNumbers).toString())
            .putString(KEY_FORCE, JSONArray(config.forceBlockWords).toString())
            .putBoolean(KEY_BLOCK_UNMARKED, config.blockUnmarkedPlaceholder)
            .putBoolean(KEY_REPEAT, config.allowRepeatCallers)
            .putBoolean(KEY_CALLED, config.allowCalledNumbers)
            .putBoolean(KEY_CLEAN_CALL_LOG, config.cleanCallLog)
            .putBoolean(KEY_BLOCK_ON_PHONE, config.blockOnPhone)
        }
    }

    private fun readList(key: String, default: List<String>): List<String> {
        val raw = prefs.getString(key, null) ?: return default
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { array.getString(it) }
        }.getOrElse { CnapRules.parseLines(raw) }
    }

    private fun readLogs(): List<LogEntry> = runCatching {
        val array = JSONArray(prefs.getString(KEY_LOG, "[]"))
        (0 until array.length()).mapNotNull { array.getJSONObject(it).toEntry() }
    }.getOrDefault(emptyList())

    private fun LogEntry.toJson() = JSONObject()
        .put("time", time)
        .put("number", number)
        .put("label", label)
        .put("verdict", verdict.name)
        .put("matched", matched ?: "")

    private fun JSONObject.toEntry(): LogEntry? = runCatching {
        LogEntry(
            time = getLong("time"),
            number = getString("number"),
            label = getString("label"),
            verdict = Verdict.valueOf(getString("verdict")),
            matched = optString("matched").ifEmpty { null },
        )
    }.getOrNull()

    companion object {
        private const val KEY_ENABLED = "enabled"
        private const val KEY_PAUSED_UNTIL = "paused_until"
        private const val KEY_PRESETS = "presets"
        private const val KEY_ALLOW = "allow"
        private const val KEY_NUMBERS = "allow_numbers"
        private const val KEY_FORCE = "force"
        private const val KEY_BLOCK_UNMARKED = "block_unmarked"
        private const val KEY_REPEAT = "allow_repeat"
        private const val KEY_CALLED = "allow_called"
        private const val KEY_CLEAN_CALL_LOG = "clean_call_log"
        private const val KEY_BLOCK_ON_PHONE = "block_on_phone"
        private const val KEY_PHONE_BLOCKED = "phone_blocked"
        private const val KEY_LOG = "log"
        private const val KEY_LAST_BOUND = "last_bound"
        const val MARK_BOOT_RECEIVED = "boot_received"
        const val MARK_AUTO_LAUNCH_OPENED = "auto_launch_opened"
        const val MARK_AUTO_LAUNCH_CONFIRMED = "auto_launch_confirmed"
        const val MARK_RECENTS_LOCKED = "recents_locked"
        const val MARK_SYSTEM_APP_PENDING = "system_app_pending"
        const val MARK_PHONE_BLOCK_SEEN = "phone_block_seen"
        const val MARK_ONBOARDING_DONE = "onboarding_done"
        private const val MARK_MIGRATED_KZ_BLOCK_WORD = "migrated_kz_block_word"
        private const val MAX_LOG = 500
        private const val REPEAT_WINDOW_MS = 5 * 60 * 1000L

        @Volatile
        private var instance: Store? = null

        fun get(context: Context): Store =
            instance ?: synchronized(this) { instance ?: Store(context).also { instance = it } }
    }
}
