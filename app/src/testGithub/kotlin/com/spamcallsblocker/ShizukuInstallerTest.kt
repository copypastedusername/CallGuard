package com.spamcallsblocker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ShizukuInstallerTest {
    @Test
    fun parsesReleaseWithNullDigest() {
        val json = """
            {
              "tag_name": "v13.6.0",
              "assets": [
                {
                  "name": "shizuku-v13.6.0.r1086.2650830c-release.apk",
                  "size": 2571773,
                  "digest": null,
                  "browser_download_url": "https://github.com/RikkaApps/Shizuku/releases/download/v13.6.0/shizuku-v13.6.0.r1086.2650830c-release.apk"
                }
              ]
            }
        """.trimIndent()
        val release = ShizukuInstaller.parseRelease(json)
        assertNotNull(release)
        assertEquals("v13.6.0", release!!.tag)
        assertNull(release.sha256)
        assertEquals(2571773L, release.size)
    }

    @Test
    fun extractsLowercaseSha256WhenPresent() {
        val json = """
            {
              "tag_name": "v13.6.0",
              "assets": [
                {
                  "name": "shizuku-v13.6.0-release.apk",
                  "size": 1234,
                  "digest": "sha256:ABCDEF0123",
                  "browser_download_url": "https://github.com/RikkaApps/Shizuku/releases/download/v13.6.0/shizuku-v13.6.0-release.apk"
                }
              ]
            }
        """.trimIndent()
        val release = ShizukuInstaller.parseRelease(json)
        assertEquals("abcdef0123", release?.sha256)
    }

    @Test
    fun prefersReleaseApkOverDebugAndNonApk() {
        val json = """
            {
              "tag_name": "v13.7.0",
              "assets": [
                {
                  "name": "checksums.txt",
                  "size": 100,
                  "browser_download_url": "https://github.com/RikkaApps/Shizuku/releases/download/v13.7.0/checksums.txt"
                },
                {
                  "name": "shizuku-debug.apk",
                  "size": 200,
                  "browser_download_url": "https://github.com/RikkaApps/Shizuku/releases/download/v13.7.0/shizuku-debug.apk"
                },
                {
                  "name": "shizuku-release.apk",
                  "size": 300,
                  "browser_download_url": "https://github.com/RikkaApps/Shizuku/releases/download/v13.7.0/shizuku-release.apk"
                }
              ]
            }
        """.trimIndent()
        val release = ShizukuInstaller.parseRelease(json)
        assertEquals("https://github.com/RikkaApps/Shizuku/releases/download/v13.7.0/shizuku-release.apk", release?.apkUrl)
    }

    @Test
    fun rejectsUntrustedHostUrl() {
        val json = """
            {
              "tag_name": "v13.6.0",
              "assets": [
                {
                  "name": "shizuku-release.apk",
                  "size": 2571773,
                  "browser_download_url": "https://evil.example.com/shizuku-release.apk"
                }
              ]
            }
        """.trimIndent()
        assertNull(ShizukuInstaller.parseRelease(json))
    }
}
