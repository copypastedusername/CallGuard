package com.spamcallsblocker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    private fun release(tag: String, sha256: String = "aaa") =
        Release(tag = tag, apkUrl = "https://example.com/CallGuard.apk", sha256 = sha256, size = 100)

    @Test
    fun comparesNumericVersions() {
        assertEquals(0, Updater.compareVersions("v1.0", "1.0"))
        assertEquals(0, Updater.compareVersions("V1.0.0", "1.0"))
        assertEquals(-1, Updater.compareVersions("v1.0", "1.0.1"))
        assertEquals(1, Updater.compareVersions("v1.0.1", "1.0"))
        assertEquals(-1, Updater.compareVersions("v1.2", "1.10"))
        assertEquals(1, Updater.compareVersions("v2.0", "1.9.9"))
        assertEquals(-1, Updater.compareVersions("v1.0.0-beta", "1.0.1"))
        assertNull(Updater.compareVersions("nightly", "1.0"))
        assertNull(Updater.compareVersions("v1.0", ""))
    }

    @Test
    fun blocksDowngradeWhenReleaseIsOlder() {
        assertFalse(Updater.isUpdateAvailable(release("v1.0", sha256 = "old"), "1.0.1", "new"))
        assertFalse(Updater.isUpdateAvailable(release("v1.2", sha256 = "old"), "1.10", "new"))
    }

    @Test
    fun offersUpdateWhenReleaseIsNewer() {
        assertTrue(Updater.isUpdateAvailable(release("v1.0.1", sha256 = "new"), "1.0", "old"))
        assertTrue(Updater.isUpdateAvailable(release("v1.10", sha256 = "new"), "1.2", "old"))
    }

    @Test
    fun comparesHashWhenVersionMatchesOrCannotBeParsed() {
        assertFalse(Updater.isUpdateAvailable(release("v1.0", sha256 = "abc"), "1.0", "ABC"))
        assertTrue(Updater.isUpdateAvailable(release("v1.0", sha256 = "def"), "1.0", "abc"))
        assertFalse(Updater.isUpdateAvailable(release("v1.0.0", sha256 = "abc"), "1.0", "abc"))
        assertTrue(Updater.isUpdateAvailable(release("v1.0.0", sha256 = "def"), "1.0", "abc"))
        assertFalse(Updater.isUpdateAvailable(release("nightly", sha256 = "abc"), "1.0", "abc"))
        assertTrue(Updater.isUpdateAvailable(release("nightly", sha256 = "def"), "1.0", "abc"))
        assertTrue(Updater.isUpdateAvailable(release("v1.0", sha256 = "def"), null, "abc"))
    }
}
