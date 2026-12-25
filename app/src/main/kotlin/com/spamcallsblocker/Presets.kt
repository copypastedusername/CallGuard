package com.spamcallsblocker

import androidx.annotation.StringRes

data class PresetGroup(
    val id: String,
    @StringRes val region: Int,
    @StringRes val title: Int,
    val names: List<String>,
)

enum class SetupRegion { RUSSIA, KAZAKHSTAN, BOTH }

enum class ProtectionPreset { BALANCED, RELAXED, STRICT }

object Presets {
    val groups = listOf(
        PresetGroup(
            id = "banks",
            region = R.string.region_ru,
            title = R.string.group_banks,
            names = listOf(
                "Сбербанк", "СберБанк", "Сбер", "Т-Банк", "ТБанк", "Тинькофф", "ВТБ", "Альфа-Банк", "Альфа Банк",
                "Газпромбанк", "Совкомбанк", "Россельхозбанк", "Райффайзен", "Почта Банк", "Озон Банк", "Ozon Bank",
                "МТС Банк", "ОТП Банк", "Промсвязьбанк", "ПСБ", "Банк ДОМ.РФ", "Уралсиб", "Ак Барс",
            ),
        ),
        PresetGroup(
            id = "operators",
            region = R.string.region_ru,
            title = R.string.group_operators,
            names = listOf(
                "Т2", "Tele2", "Т2 Мобайл", "МТС", "МегаФон", "Билайн", "ВымпелКом", "Ростелеком", "Yota", "Таттелеком",
            ),
        ),
        PresetGroup(
            id = "delivery",
            region = R.string.region_ru,
            title = R.string.group_delivery,
            names = listOf(
                "СДЭК", "CDEK", "OZON", "Озон", "Wildberries", "Вайлдберриз", "Яндекс", "Yandex", "Почта России",
                "Boxberry", "Боксберри", "5Post", "Самокат", "Купер", "Деловые Линии", "ПЭК",
            ),
        ),
        PresetGroup(
            id = "government",
            region = R.string.region_ru,
            title = R.string.group_government,
            names = listOf(
                "Госуслуги", "МФЦ", "Мои документы", "ФНС", "Социальный фонд", "СФР", "МВД", "ЕМИАС", "Минздрав",
            ),
        ),
        PresetGroup(
            id = "banks_kz",
            region = R.string.region_kz,
            title = R.string.group_banks,
            names = listOf(
                "Kaspi", "Kaspi Bank", "Каспи", "Halyk", "Halyk Bank", "Халык Банк", "Халық Банк", "Народный банк",
                "ForteBank", "Forte", "Форте", "Alatau City Bank", "Jusan", "Jusan Bank", "Жусан",
                "Банк ЦентрКредит", "БЦК", "BCC", "Bereke Bank", "Bereke", "Береке",
                "Freedom Bank", "Freedom", "Фридом", "Евразийский банк", "Eurasian Bank",
                "Отбасы банк", "Otbasy Bank", "Home Credit", "Хоум Кредит",
                "Bank RBK", "RBK", "Нурбанк", "Nurbank", "Алтын Банк", "Altyn Bank", "Шинхан", "Shinhan",
            ),
        ),
        PresetGroup(
            id = "operators_kz",
            region = R.string.region_kz,
            title = R.string.group_operators,
            names = listOf(
                "Kcell", "Кселл", "activ", "Актив", "Beeline", "Билайн", "Tele2", "Теле2",
                "Altel", "Алтел", "IZI", "Казахтелеком", "Қазақтелеком", "Kazakhtelecom",
                "Alma+", "Алма ТВ", "Транстелеком", "TTC",
            ),
        ),
        PresetGroup(
            id = "delivery_kz",
            region = R.string.region_kz,
            title = R.string.group_delivery,
            names = listOf(
                "Казпочта", "Қазпошта", "Kazpost", "Qazpost", "Kaspi Магазин", "Kaspi Доставка", "Kaspi Postomat", "Яндекс", "Yandex",
                "Wolt", "Glovo", "Chocofood", "Magnum", "Магнум", "Arbuz", "Арбуз", "Flip",
                "Ozon", "Озон", "Wildberries", "Вайлдберриз", "CDEK", "СДЭК",
                "InDrive", "Airba", "Технодом", "Technodom", "Sulpak", "Сулпак", "Mechta", "Мечта",
            ),
        ),
        PresetGroup(
            id = "government_kz",
            region = R.string.region_kz,
            title = R.string.group_government,
            names = listOf(
                "eGov", "1414", "ЦОН", "ХҚКО", "Правительство для граждан", "Азаматтарға арналған үкімет",
                "Damumed", "Дамумед", "КГД", "МКК", "МВД", "ІІМ", "Минздрав", "ДСМ",
                "ЕНПФ", "БЖЗҚ", "ФСМС", "ӘМСҚ", "Поликлиника", "Емхана",
            ),
        ),
    )

    val defaultEnabled: Set<String> = groups.map { it.id }.toSet()

    const val UNMARKED_PLACEHOLDER = "Звонок без маркировки"

    /** Names that must match the entire normalized label (to avoid matching unrelated companies like "Актив Финанс"). */
    val exactOnlyNames: Set<String> = setOf("актив")

    /** Longer names that must still match as whole words (e.g. "activ" must not match "Interactive" or "Active Credit"). */
    val wholeWordNames: Set<String> = setOf("activ", "flip")

    val suggestedBlockWords = listOf(
        "реклам", "опрос", "работа", "персонал", "кредит", "займ", "недвижимость", "маркетинг",
        "жарнама", "сауалнама", "несие", "жұмыс", "жылжымайтын",
    )

    fun regionIds(region: SetupRegion): Set<String> = when (region) {
        SetupRegion.RUSSIA -> groups.filter { it.region == R.string.region_ru }.map { it.id }.toSet()
        SetupRegion.KAZAKHSTAN -> groups.filter { it.region == R.string.region_kz }.map { it.id }.toSet()
        SetupRegion.BOTH -> defaultEnabled
    }

    fun applyQuickSetup(current: RuleConfig, region: SetupRegion, preset: ProtectionPreset): RuleConfig = when (preset) {
        ProtectionPreset.BALANCED -> current.copy(
            enabled = true,
            pausedUntil = 0L,
            enabledPresets = regionIds(region),
            blockUnmarkedPlaceholder = true,
            allowRepeatCallers = false,
            allowCalledNumbers = false,
            cleanCallLog = true,
        )
        ProtectionPreset.RELAXED -> current.copy(
            enabled = true,
            pausedUntil = 0L,
            enabledPresets = regionIds(region),
            blockUnmarkedPlaceholder = false,
            allowRepeatCallers = true,
            allowCalledNumbers = true,
            cleanCallLog = true,
        )
        ProtectionPreset.STRICT -> current.copy(
            enabled = true,
            pausedUntil = 0L,
            enabledPresets = emptySet(),
            blockUnmarkedPlaceholder = true,
            allowRepeatCallers = false,
            allowCalledNumbers = false,
            cleanCallLog = true,
        )
    }

    fun defaultRegionForLanguage(langTag: String): SetupRegion = when (langTag) {
        Lang.KAZAKH -> SetupRegion.KAZAKHSTAN
        Lang.RUSSIAN -> SetupRegion.RUSSIA
        else -> SetupRegion.BOTH
    }

    fun initialRegion(config: RuleConfig, langTag: String, isFirstRun: Boolean): SetupRegion {
        if (isFirstRun) return defaultRegionForLanguage(langTag)
        val ru = regionIds(SetupRegion.RUSSIA)
        val kz = regionIds(SetupRegion.KAZAKHSTAN)
        return when (config.enabledPresets) {
            ru -> SetupRegion.RUSSIA
            kz -> SetupRegion.KAZAKHSTAN
            defaultEnabled -> SetupRegion.BOTH
            else -> defaultRegionForLanguage(langTag)
        }
    }
}
