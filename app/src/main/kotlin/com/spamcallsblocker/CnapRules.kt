package com.spamcallsblocker

import androidx.annotation.StringRes

data class RuleConfig(
    val enabled: Boolean = true,
    val pausedUntil: Long = 0L,
    val enabledPresets: Set<String> = Presets.defaultEnabled,
    val allowNames: List<String> = emptyList(),
    val allowNumbers: List<String> = emptyList(),
    val forceBlockWords: List<String> = listOf("реклам", "жарнама"),
    val blockUnmarkedPlaceholder: Boolean = true,
    val allowRepeatCallers: Boolean = false,
    val allowCalledNumbers: Boolean = false,
    val cleanCallLog: Boolean = true,
    val blockOnPhone: Boolean = false,
) {
    fun allAllowNames(): List<String> =
        allowNames + Presets.groups.filter { it.id in enabledPresets }.flatMap { it.names }
}

data class CallInput(
    val label: String?,
    val number: String,
    val isContact: Boolean = false,
    val isEmergency: Boolean = false,
    val isRepeatCaller: Boolean = false,
    val wasCalledByUser: Boolean = false,
)

enum class Verdict(val blocks: Boolean, @StringRes val label: Int) {
    ALLOW_DISABLED(false, R.string.verdict_disabled),
    ALLOW_PAUSED(false, R.string.verdict_paused),
    ALLOW_EMERGENCY(false, R.string.verdict_emergency),
    ALLOW_CONTACT(false, R.string.verdict_contact),
    ALLOW_NUMBER(false, R.string.verdict_number),
    ALLOW_NO_LABEL(false, R.string.verdict_no_label),
    ALLOW_LISTED(false, R.string.verdict_listed),
    ALLOW_CALLED_BEFORE(false, R.string.verdict_called_before),
    ALLOW_REPEAT(false, R.string.verdict_repeat),
    ALLOW_UNMARKED(false, R.string.verdict_unmarked),
    BLOCK_FORCED_WORD(true, R.string.verdict_forced_word),
    BLOCK_UNMARKED(true, R.string.verdict_unmarked),
    BLOCK_LABEL(true, R.string.verdict_label),
    BLOCK_PHONE_LIST(true, R.string.verdict_phone_list),
}

data class Decision(val verdict: Verdict, val matched: String? = null)

object CnapRules {
    const val PRESENTATION_ALLOWED = 1
    private const val SHORT_PATTERN_LENGTH = 3
    private const val NUMBER_DIGITS = 10

    private val translit = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ё' to "e", 'ж' to "zh",
        'з' to "z", 'и' to "i", 'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o",
        'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts",
        'ч' to "ch", 'ш' to "sh", 'щ' to "shch", 'ъ' to "", 'ы' to "y", 'ь' to "", 'э' to "e", 'ю' to "yu",
        'я' to "ya", 'x' to "ks", 'w' to "v", 'j' to "y", 'q' to "k",
        'ә' to "a", 'ғ' to "g", 'қ' to "k", 'ң' to "n", 'ө' to "o", 'ұ' to "u", 'ү' to "u", 'һ' to "h", 'і' to "i",
    )
    private val homoglyphs = mapOf(
        'a' to 'а', 'b' to 'в', 'c' to 'с', 'e' to 'е', 'h' to 'н', 'k' to 'к', 'm' to 'м',
        'o' to 'о', 'p' to 'р', 't' to 'т', 'x' to 'х', 'y' to 'у', 'i' to 'і', 'ё' to 'е',
    )
    private val separators = Regex("[\\s\\-_.,:;\"'«»()]+")

    private fun clean(text: String): String = text.lowercase().replace(separators, " ").trim()

    fun transliterate(text: String): String =
        clean(text).map { translit[it] ?: it.toString() }.joinToString("")

    fun homoglyphFold(text: String): String =
        clean(text).map { homoglyphs[it] ?: it }.joinToString("")

    fun extractLabel(displayName: String?, presentation: Int): String? {
        if (presentation != PRESENTATION_ALLOWED) return null
        val label = displayName?.trim().orEmpty()
        if (label.none { it.isLetter() }) return null
        return label
    }

    fun isUnmarkedPlaceholder(label: String): Boolean =
        transliterate(label) == transliterate(Presets.UNMARKED_PLACEHOLDER)

    fun digitsKey(number: String): String = number.filter { it.isDigit() }.takeLast(NUMBER_DIGITS)

    fun matches(label: String, pattern: String): Boolean {
        val normalized = clean(pattern)
        if (normalized.isEmpty()) return false
        if (normalized in Presets.exactOnlyNames) {
            return transliterate(label) == transliterate(pattern) ||
                homoglyphFold(label) == homoglyphFold(pattern)
        }
        val wholeWord = normalized.length <= SHORT_PATTERN_LENGTH || normalized in Presets.wholeWordNames
        return contains(transliterate(label), transliterate(pattern), wholeWord) ||
            contains(homoglyphFold(label), homoglyphFold(pattern), wholeWord)
    }

    private fun contains(text: String, pattern: String, wholeWord: Boolean): Boolean {
        if (pattern.isEmpty()) return false
        if (!wholeWord) return text.contains(pattern)
        var index = text.indexOf(pattern)
        while (index >= 0) {
            val before = text.getOrNull(index - 1)
            val after = text.getOrNull(index + pattern.length)
            if ((before == null || !before.isLetterOrDigit()) && (after == null || !after.isLetterOrDigit())) return true
            index = text.indexOf(pattern, index + 1)
        }
        return false
    }

    fun decide(input: CallInput, config: RuleConfig, now: Long): Decision {
        if (!config.enabled) return Decision(Verdict.ALLOW_DISABLED)
        if (config.pausedUntil > now) return Decision(Verdict.ALLOW_PAUSED)
        if (input.isEmergency) return Decision(Verdict.ALLOW_EMERGENCY)
        if (input.isContact) return Decision(Verdict.ALLOW_CONTACT)
        val key = digitsKey(input.number)
        if (key.isNotEmpty() && config.allowNumbers.any { digitsKey(it) == key }) return Decision(Verdict.ALLOW_NUMBER)
        val label = input.label ?: return Decision(Verdict.ALLOW_NO_LABEL)

        config.forceBlockWords.firstOrNull { matches(label, it) }?.let { return Decision(Verdict.BLOCK_FORCED_WORD, it) }
        config.allAllowNames().firstOrNull { matches(label, it) }?.let { return Decision(Verdict.ALLOW_LISTED, it) }
        if (config.allowCalledNumbers && input.wasCalledByUser) return Decision(Verdict.ALLOW_CALLED_BEFORE)
        if (config.allowRepeatCallers && input.isRepeatCaller) return Decision(Verdict.ALLOW_REPEAT)
        if (isUnmarkedPlaceholder(label)) {
            return Decision(if (config.blockUnmarkedPlaceholder) Verdict.BLOCK_UNMARKED else Verdict.ALLOW_UNMARKED)
        }
        return Decision(Verdict.BLOCK_LABEL)
    }

    fun parseLines(text: String): List<String> =
        text.lines().map { it.trim() }.filter { it.isNotEmpty() }
}
