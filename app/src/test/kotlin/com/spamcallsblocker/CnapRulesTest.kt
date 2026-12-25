package com.spamcallsblocker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CnapRulesTest {
    private val config = RuleConfig()
    private val now = 1_700_000_000_000L

    @Test
    fun allowsContactsAndUnmarkedCalls() {
        assertEquals(Verdict.ALLOW_CONTACT, CnapRules.decide(CallInput("Какой-то спам", "+79991112233", isContact = true), config, now).verdict)
        assertEquals(Verdict.ALLOW_NO_LABEL, CnapRules.decide(CallInput(null, "+79991112233"), config, now).verdict)
        assertEquals(Verdict.ALLOW_EMERGENCY, CnapRules.decide(CallInput("112", "112", isEmergency = true), config, now).verdict)
    }

    @Test
    fun blocksUnknownMarkedCalls() {
        assertEquals(Verdict.BLOCK_LABEL, CnapRules.decide(CallInput("ТОО Магазин Майра", "+77011234567"), config, now).verdict)
        assertEquals(Verdict.BLOCK_LABEL, CnapRules.decide(CallInput("ООО Рога и Копыта", "+79991234567"), config, now).verdict)
    }

    @Test
    fun forceBlockWordsBeatAllowedOrganisations() {
        assertEquals(Verdict.BLOCK_FORCED_WORD, CnapRules.decide(CallInput("Т-Банк: реклама", "+78005557778"), config, now).verdict)
        assertEquals(Verdict.BLOCK_FORCED_WORD, CnapRules.decide(CallInput("Kaspi Bank: жарнама", "+77272585989"), config, now).verdict)
    }

    @Test
    fun matchesRussianAndKazakhPresets() {
        assertEquals(Verdict.ALLOW_LISTED, CnapRules.decide(CallInput("СберБанк", "+79001234567"), config, now).verdict)
        assertEquals(Verdict.ALLOW_LISTED, CnapRules.decide(CallInput("Халық Банк", "+77272590777"), config, now).verdict)
        assertEquals(Verdict.ALLOW_LISTED, CnapRules.decide(CallInput("Alatau City Bank", "+77272441111"), config, now).verdict)
        assertEquals(Verdict.ALLOW_LISTED, CnapRules.decide(CallInput("Қазпошта", "+77172611699"), config, now).verdict)
        assertEquals(Verdict.ALLOW_LISTED, CnapRules.decide(CallInput("Qazpost", "+77172611699"), config, now).verdict)
    }

    @Test
    fun handlesKazakhTransliterationAndHomoglyphs() {
        assertTrue(CnapRules.matches("Қазақтелеком", "Казактелеком"))
        assertTrue(CnapRules.matches("Халық Банк", "Халык Банк"))
        assertTrue(CnapRules.matches("Qazpost", "Kazpost"))
        assertTrue(CnapRules.matches("Cбер", "Сбер"))
        assertTrue(CnapRules.matches("Емхана №5", "емхана"))
        assertFalse(CnapRules.matches("ТМ", "Т2"))
    }

    @Test
    fun extractsValidLabelsOnly() {
        assertEquals("Kaspi", CnapRules.extractLabel("  Kaspi  ", CnapRules.PRESENTATION_ALLOWED))
        assertNull(CnapRules.extractLabel("+7 701 123 45 67", CnapRules.PRESENTATION_ALLOWED))
        assertNull(CnapRules.extractLabel("Kaspi", 2))
    }

    @Test
    fun normalizesRussianAndKazakhPhoneNumbers() {
        assertEquals("9991234567", CnapRules.digitsKey("+7 (999) 123-45-67"))
        assertEquals("7011234567", CnapRules.digitsKey("8 701 123 45 67"))
        assertEquals("7011234567", CnapRules.digitsKey("+7 701 123-45-67"))
    }

    @Test
    fun presetIdsAreUnique() {
        val ids = Presets.groups.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun shortTransliteratedPatternsStayWholeWord() {
        assertTrue(CnapRules.matches("ЦОН №1", "ЦОН"))
        assertFalse(CnapRules.matches("Рецон Групп", "ЦОН"))
    }

    @Test
    fun disablingKzBanksBlocksKaspiBankEvenWithKzDeliveryOn() {
        val onlyDelivery = RuleConfig(enabledPresets = setOf("delivery_kz"))
        assertEquals(Verdict.BLOCK_LABEL, CnapRules.decide(CallInput("Kaspi Bank", "+77272585981"), onlyDelivery, now).verdict)
        assertEquals(Verdict.ALLOW_LISTED, CnapRules.decide(CallInput("Kaspi Доставка", "+77272585981"), onlyDelivery, now).verdict)
    }

    @Test
    fun quickSetupAppliesRegionAndProtectionPresetsWhileKeepingCustomLists() {
        val base = RuleConfig(
            enabled = false,
            pausedUntil = 123L,
            allowNames = listOf("Мой курьер"),
            allowNumbers = listOf("+79001112233"),
            forceBlockWords = listOf("реклам", "жарнама", "займ"),
        )

        val ruBalanced = Presets.applyQuickSetup(base, SetupRegion.RUSSIA, ProtectionPreset.BALANCED)
        assertTrue(ruBalanced.enabled)
        assertEquals(0L, ruBalanced.pausedUntil)
        assertEquals(setOf("banks", "operators", "delivery", "government"), ruBalanced.enabledPresets)
        assertTrue(ruBalanced.blockUnmarkedPlaceholder)
        assertFalse(ruBalanced.allowRepeatCallers)
        assertFalse(ruBalanced.allowCalledNumbers)
        assertTrue(ruBalanced.cleanCallLog)
        assertEquals(base.allowNames, ruBalanced.allowNames)
        assertEquals(base.allowNumbers, ruBalanced.allowNumbers)
        assertEquals(base.forceBlockWords, ruBalanced.forceBlockWords)
        assertEquals(Verdict.ALLOW_LISTED, CnapRules.decide(CallInput("Сбербанк", "+79001234567"), ruBalanced, now).verdict)
        assertEquals(Verdict.BLOCK_LABEL, CnapRules.decide(CallInput("Kaspi Bank", "+77272585980"), ruBalanced, now).verdict)

        val kzRelaxed = Presets.applyQuickSetup(base, SetupRegion.KAZAKHSTAN, ProtectionPreset.RELAXED)
        assertEquals(setOf("banks_kz", "operators_kz", "delivery_kz", "government_kz"), kzRelaxed.enabledPresets)
        assertFalse(kzRelaxed.blockUnmarkedPlaceholder)
        assertTrue(kzRelaxed.allowRepeatCallers)
        assertTrue(kzRelaxed.allowCalledNumbers)
        assertEquals(Verdict.ALLOW_LISTED, CnapRules.decide(CallInput("Kaspi Bank", "+77272585980"), kzRelaxed, now).verdict)
        assertEquals(Verdict.BLOCK_LABEL, CnapRules.decide(CallInput("Сбербанк", "+79001234567"), kzRelaxed, now).verdict)

        val strict = Presets.applyQuickSetup(base, SetupRegion.BOTH, ProtectionPreset.STRICT)
        assertTrue(strict.enabledPresets.isEmpty())
        assertTrue(strict.blockUnmarkedPlaceholder)
        assertFalse(strict.allowRepeatCallers)
        assertFalse(strict.allowCalledNumbers)
        assertEquals(Verdict.BLOCK_LABEL, CnapRules.decide(CallInput("Сбербанк", "+79001234567"), strict, now).verdict)
        assertEquals(Verdict.ALLOW_CONTACT, CnapRules.decide(CallInput("Сбербанк", "+79001234567", isContact = true), strict, now).verdict)
        assertEquals(Verdict.ALLOW_NO_LABEL, CnapRules.decide(CallInput(null, "+79001234567"), strict, now).verdict)

        val bothBalanced = Presets.applyQuickSetup(base, SetupRegion.BOTH, ProtectionPreset.BALANCED)
        assertEquals(Presets.defaultEnabled, bothBalanced.enabledPresets)
    }

    @Test
    fun tightensKazakhShortBrandSubstringsAgainstFalseAllows() {
        assertEquals(Verdict.ALLOW_LISTED, CnapRules.decide(CallInput("activ", "+77012110000"), config, now).verdict)
        assertEquals(Verdict.ALLOW_LISTED, CnapRules.decide(CallInput("activ.kz", "+77012110000"), config, now).verdict)
        assertEquals(Verdict.ALLOW_LISTED, CnapRules.decide(CallInput("Kcell / activ", "+77012110000"), config, now).verdict)
        assertEquals(Verdict.BLOCK_LABEL, CnapRules.decide(CallInput("Active Credit", "+77012110001"), config, now).verdict)
        assertEquals(Verdict.BLOCK_LABEL, CnapRules.decide(CallInput("Interactive Group", "+77012110002"), config, now).verdict)
        assertEquals(Verdict.BLOCK_LABEL, CnapRules.decide(CallInput("Activation", "+77012110003"), config, now).verdict)

        assertEquals(Verdict.ALLOW_LISTED, CnapRules.decide(CallInput("Актив", "+77012110004"), config, now).verdict)
        assertEquals(Verdict.BLOCK_LABEL, CnapRules.decide(CallInput("Актив Финанс", "+77012110005"), config, now).verdict)
        assertEquals(Verdict.BLOCK_LABEL, CnapRules.decide(CallInput("Актив Деньги", "+77012110006"), config, now).verdict)
        assertEquals(Verdict.BLOCK_LABEL, CnapRules.decide(CallInput("ТОО Актив", "+77012110007"), config, now).verdict)
        assertEquals(Verdict.BLOCK_LABEL, CnapRules.decide(CallInput("Реактив", "+77012110008"), config, now).verdict)

        assertEquals(Verdict.BLOCK_FORCED_WORD, CnapRules.decide(CallInput("activ: реклама", "+77012110009"), config, now).verdict)
        assertEquals(Verdict.BLOCK_FORCED_WORD, CnapRules.decide(CallInput("activ: жарнама", "+77012110010"), config, now).verdict)
        assertEquals(Verdict.BLOCK_FORCED_WORD, CnapRules.decide(CallInput("Актив: жарнама", "+77012110011"), config, now).verdict)

        assertEquals(Verdict.ALLOW_LISTED, CnapRules.decide(CallInput("Flip", "+77272000001"), config, now).verdict)
        assertEquals(Verdict.ALLOW_LISTED, CnapRules.decide(CallInput("Flip.kz", "+77272000002"), config, now).verdict)
        assertEquals(Verdict.BLOCK_LABEL, CnapRules.decide(CallInput("Backflip", "+77272000003"), config, now).verdict)
    }

    @Test
    fun selectsInitialRegionByLanguageOnFirstRunAndByConfigOnRerun() {
        val defaultConfig = RuleConfig()
        assertEquals(SetupRegion.RUSSIA, Presets.initialRegion(defaultConfig, Lang.RUSSIAN, isFirstRun = true))
        assertEquals(SetupRegion.KAZAKHSTAN, Presets.initialRegion(defaultConfig, Lang.KAZAKH, isFirstRun = true))
        assertEquals(SetupRegion.BOTH, Presets.initialRegion(defaultConfig, Lang.ENGLISH, isFirstRun = true))

        assertEquals(SetupRegion.BOTH, Presets.initialRegion(defaultConfig, Lang.RUSSIAN, isFirstRun = false))
        assertEquals(SetupRegion.RUSSIA, Presets.initialRegion(RuleConfig(enabledPresets = Presets.regionIds(SetupRegion.RUSSIA)), Lang.KAZAKH, isFirstRun = false))
        assertEquals(SetupRegion.KAZAKHSTAN, Presets.initialRegion(RuleConfig(enabledPresets = Presets.regionIds(SetupRegion.KAZAKHSTAN)), Lang.RUSSIAN, isFirstRun = false))
        assertEquals(SetupRegion.KAZAKHSTAN, Presets.initialRegion(RuleConfig(enabledPresets = emptySet()), Lang.KAZAKH, isFirstRun = false))
    }
}
