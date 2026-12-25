package com.spamcallsblocker.ui

import android.provider.Settings
import com.spamcallsblocker.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupTest {
    @Test
    fun selectsSetupGuideUrlByAppLanguage() {
        assertEquals(
            "https://github.com/copypastedusername/CallGuard/blob/main/docs/setup-guide/README.md",
            Setup.setupGuideUrlForLang(Lang.RUSSIAN),
        )
        assertEquals(
            "https://github.com/copypastedusername/CallGuard/blob/main/docs/setup-guide/README.kk.md",
            Setup.setupGuideUrlForLang(Lang.KAZAKH),
        )
        assertEquals(
            "https://github.com/copypastedusername/CallGuard/blob/main/docs/setup-guide/README.en.md",
            Setup.setupGuideUrlForLang(Lang.ENGLISH),
        )
    }

    @Test
    fun detectsOemFamilies() {
        assertEquals(OemFamily.COLOR_OS, Setup.oemFamily("realme", "realme"))
        assertEquals(OemFamily.COLOR_OS, Setup.oemFamily("OPPO", "OPPO"))
        assertEquals(OemFamily.COLOR_OS, Setup.oemFamily("OnePlus", "OnePlus"))
        assertEquals(OemFamily.MIUI, Setup.oemFamily("Xiaomi", "Redmi"))
        assertEquals(OemFamily.MIUI, Setup.oemFamily("Xiaomi", "POCO"))
        assertEquals(OemFamily.MIUI, Setup.oemFamily("unknown", "redmi"))
        assertEquals(OemFamily.HUAWEI, Setup.oemFamily("HUAWEI", "HUAWEI"))
        assertEquals(OemFamily.HUAWEI, Setup.oemFamily("HONOR", "HONOR"))
        assertEquals(OemFamily.VIVO, Setup.oemFamily("vivo", "vivo"))
        assertEquals(OemFamily.VIVO, Setup.oemFamily("vivo", "iQOO"))
        assertEquals(OemFamily.OTHER_RESTRICTIVE, Setup.oemFamily("TECNO", "TECNO"))
        assertEquals(OemFamily.STANDARD, Setup.oemFamily("Google", "google"))
        assertEquals(OemFamily.STANDARD, Setup.oemFamily("samsung", "samsung"))
    }

    @Test
    fun mapsAutoLaunchComponentsForOemFamilies() {
        OemFamily.entries.forEach { family ->
            val components = Setup.autoLaunchComponents(family)
            if (family == OemFamily.STANDARD) {
                assertTrue(components.isEmpty())
            } else {
                assertTrue("Expected components for $family", components.isNotEmpty())
                components.forEach { (pkg, cls) ->
                    assertTrue(pkg.isNotBlank() && cls.isNotBlank())
                }
            }
        }
        val colorOs = Setup.autoLaunchComponents(OemFamily.COLOR_OS)
        assertEquals(
            "com.oplus.battery" to "com.oplus.startupapp.view.StartupAppListActivity",
            colorOs.first(),
        )
        assertFalse(colorOs.any { it.second.contains("PowerControlActivity") })
        assertFalse(colorOs.any { it.second.contains("PowerUsageModelActivity") })
    }

    @Test
    fun mapsAutoLaunchFallbackActionsByOemFamily() {
        assertEquals(
            listOf(Settings.ACTION_SETTINGS),
            Setup.autoLaunchFallbackActions(OemFamily.COLOR_OS),
        )
        assertEquals(
            Settings.ACTION_APPLICATION_SETTINGS,
            Setup.autoLaunchFallbackActions(OemFamily.MIUI).first(),
        )
        assertEquals(
            Settings.ACTION_APPLICATION_SETTINGS,
            Setup.autoLaunchFallbackActions(OemFamily.HUAWEI).first(),
        )
    }

    @Test
    fun resolvesAutoLaunchState() {
        assertEquals(
            AutoLaunchState.PENDING,
            Setup.resolveAutoLaunchState(bootWorked = null, bootTime = 1000L, confirmedAt = 0L),
        )
        assertEquals(
            AutoLaunchState.CONFIRMED_MANUALLY,
            Setup.resolveAutoLaunchState(bootWorked = null, bootTime = 1000L, confirmedAt = 2000L),
        )
        assertEquals(
            AutoLaunchState.VERIFIED_BY_BOOT,
            Setup.resolveAutoLaunchState(bootWorked = true, bootTime = 3000L, confirmedAt = 2000L),
        )
        assertEquals(
            AutoLaunchState.VERIFIED_BY_BOOT,
            Setup.resolveAutoLaunchState(bootWorked = true, bootTime = 3000L, confirmedAt = 0L),
        )
        assertEquals(
            AutoLaunchState.FAILED_AFTER_REBOOT,
            Setup.resolveAutoLaunchState(bootWorked = false, bootTime = 1000L, confirmedAt = 0L),
        )
        assertEquals(
            AutoLaunchState.CONFIRMED_MANUALLY,
            Setup.resolveAutoLaunchState(bootWorked = false, bootTime = 1000L, confirmedAt = 2000L),
        )
        assertEquals(
            AutoLaunchState.FAILED_AFTER_REBOOT,
            Setup.resolveAutoLaunchState(bootWorked = false, bootTime = 3000L, confirmedAt = 2000L),
        )
    }
}
