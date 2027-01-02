package com.todo.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

class AppUpdaterTest {
    private val validSha = "a".repeat(64)

    @Test
    fun releasesEndpointIsAllowedForMetadataOnly() {
        val endpoint = AppUpdater.latestReleaseApiUrl(BuildConfig.UPDATE_REPO)
        assertTrue(AppUpdater.isAllowedMetadataUrl(endpoint))
        assertFalse(AppUpdater.isAllowedUpdateUrl(endpoint))
        assertFalse(AppUpdater.isAllowedMetadataUrl(AppUpdater.latestReleaseApiUrl("someone/other")))
        assertFalse(AppUpdater.isAllowedMetadataUrl(endpoint.replace("https:", "http:")))
    }

    @Test
    fun allowedUpdateUrlsRequireHttpsAndTrustedGitHubHosts() {
        assertTrue(AppUpdater.isAllowedUpdateUrl("https://github.com/lingqi0001/AirDone/releases/download/v1.0.6/app.apk"))
        assertTrue(AppUpdater.isAllowedUpdateUrl("https://release-assets.githubusercontent.com/github-production-release-asset/123/456"))
        assertTrue(AppUpdater.isAllowedUpdateUrl("https://objects.githubusercontent.com/github-production-release-asset/123/456"))
        assertTrue(AppUpdater.isAllowedUpdateUrl("https://raw.githubusercontent.com/lingqi0001/AirDone/main/update.json"))

        assertFalse(AppUpdater.isAllowedUpdateUrl("http://github.com/lingqi0001/repo/releases/download/v1/app.apk"))
        assertFalse(AppUpdater.isAllowedUpdateUrl("https://evil.example.com/app.apk"))
        assertFalse(AppUpdater.isAllowedUpdateUrl("https://github.com.evil.example/app.apk"))
        assertFalse(AppUpdater.isAllowedUpdateUrl("https://user:pass@github.com/a/b"))
        assertFalse(AppUpdater.isAllowedUpdateUrl("file:///sdcard/app.apk"))
    }

    @Test
    fun parseUpdateManifestValidatesFieldsAndRejectsBadInputs() {
        val raw = """
            {
              "versionCode": 10005,
              "versionName": "1.0.7",
              "tag": "v1.0.7",
              "apkUrl": "https://github.com/lingqi0001/AirDone/releases/download/v1.0.7/chrono-reminders-1.0.7-10005.apk",
              "sha256": "${validSha.uppercase()}",
              "sizeBytes": 38900000,
              "notes": "Bug fixes"
            }
        """.trimIndent()
        val parsed = AppUpdater.parseUpdateManifest(raw)
        assertNotNull(parsed)
        assertEquals(10005, parsed!!.versionCode)
        assertEquals("1.0.7", parsed.versionName)
        assertEquals(validSha, parsed.sha256)
        assertEquals(38900000L, parsed.sizeBytes)
        assertEquals("Bug fixes", parsed.notes)

        assertNull(AppUpdater.parseUpdateManifest(raw.replace(validSha.uppercase(), "not-a-hash")))
        assertNull(AppUpdater.parseUpdateManifest(raw.replace("https://github.com", "https://evil.example")))
    }

    @Test
    fun parseGitHubReleaseFallbackExtractsApkDigestAndVersionCode() {
        val apiRaw = """
            {
              "tag_name": "v1.0.8",
              "body": "Performance improvements",
              "published_at": "2026-12-30T22:00:00Z",
              "assets": [
                {
                  "name": "README.txt",
                  "browser_download_url": "https://github.com/lingqi0001/AirDone/releases/download/v1.0.8/README.txt",
                  "size": 100
                },
                {
                  "name": "notes-0.1.0-1.apk",
                  "browser_download_url": "https://github.com/lingqi0001/AirDone/releases/download/notes-v0.1.0/notes-0.1.0-1.apk",
                  "size": 11111111,
                  "digest": "sha256:${"b".repeat(64)}"
                },
                {
                  "name": "reminders-wear-20001.apk",
                  "browser_download_url": "https://github.com/lingqi0001/AirDone/releases/download/v1.0.8/reminders-wear-20001.apk",
                  "size": 22222222,
                  "digest": "sha256:${"c".repeat(64)}"
                },
                {
                  "name": "chrono-reminders-1.0.8-10006.apk",
                  "browser_download_url": "https://github.com/lingqi0001/AirDone/releases/download/v1.0.8/chrono-reminders-1.0.8-10006.apk",
                  "size": 39123456,
                  "digest": "sha256:$validSha"
                }
              ]
            }
        """.trimIndent()
        val info = AppUpdater.parseGitHubReleaseFallback(apiRaw)
        assertNotNull(info)
        assertEquals(10006, info!!.versionCode)
        assertEquals("1.0.8", info.versionName)
        assertEquals(validSha, info.sha256)
        assertEquals(39123456L, info.sizeBytes)
    }

    @Test
    fun versionComparisonCooldownAndChecksumBehaveAsExpected() {
        val info = AppUpdateInfo(
            versionCode = 10005,
            versionName = "1.0.7",
            tag = "v1.0.7",
            apkUrl = "https://github.com/lingqi0001/AirDone/releases/download/v1.0.7/a.apk",
            sha256 = validSha,
            sizeBytes = 1000L,
            notes = "",
        )
        assertTrue(AppUpdater.isNewerUpdate(info, currentVersionCode = 10004, ignoredVersionCode = 0, respectIgnored = true))
        assertFalse(AppUpdater.isNewerUpdate(info, currentVersionCode = 10005, ignoredVersionCode = 0, respectIgnored = true))
        assertFalse(AppUpdater.isNewerUpdate(info, currentVersionCode = 10004, ignoredVersionCode = 10005, respectIgnored = true))
        assertTrue(AppUpdater.isNewerUpdate(info, currentVersionCode = 10004, ignoredVersionCode = 10005, respectIgnored = false))

        assertFalse(AppUpdater.shouldAutoCheck(autoEnabled = false, lastCheckMs = 0L, nowMs = 1_000_000L))
        assertTrue(AppUpdater.shouldAutoCheck(autoEnabled = true, lastCheckMs = 0L, nowMs = 1_000_000L))
        assertFalse(AppUpdater.shouldAutoCheck(autoEnabled = true, lastCheckMs = 1_000L, nowMs = 1_000L + AppUpdater.AUTO_CHECK_COOLDOWN_MS - 1))
        assertTrue(AppUpdater.shouldAutoCheck(autoEnabled = true, lastCheckMs = 1_000L, nowMs = 1_000L + AppUpdater.AUTO_CHECK_COOLDOWN_MS))

        val tmp = File.createTempFile("app_updater_test", ".bin")
        try {
            tmp.writeBytes("hello".toByteArray())
            assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824", AppUpdater.sha256Hex(tmp))
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun localizedReleaseNotesMatchExactScriptAndFallback() {
        val raw = """
            {
              "versionCode": 10005,
              "versionName": "1.0.7",
              "tag": "v1.0.7",
              "apkUrl": "https://github.com/lingqi0001/AirDone/releases/download/v1.0.7/chrono-reminders-1.0.7-10005.apk",
              "sha256": "$validSha",
              "sizeBytes": 38900000,
              "notes": "Fallback notes",
              "notesByLocale": {
                "en": "English release notes",
                "zh-Hans": "简体中文更新内容",
                "zh-Hant": "繁體中文更新內容",
                "ja": "日本語のリリースノート"
              }
            }
        """.trimIndent()
        val info = AppUpdater.parseUpdateManifest(raw)!!
        assertEquals("English release notes", info.notesForLocale(Locale.US))
        assertEquals("简体中文更新内容", info.notesForLocale(Locale.SIMPLIFIED_CHINESE))
        assertEquals("繁體中文更新內容", info.notesForLocale(Locale.TRADITIONAL_CHINESE))
        assertEquals("日本語のリリースノート", info.notesForLocale(Locale.JAPANESE))
        assertEquals("English release notes", info.notesForLocale(Locale.FRENCH))

        val body = """
            <!-- lang:en -->
            EN text
            <!-- lang:zh-Hans -->
            ZH text
        """.trimIndent()
        val parsedBody = AppUpdater.parseReleaseBodyLocales(body)
        assertEquals("EN text", parsedBody["en"])
        assertEquals("ZH text", parsedBody["zh-Hans"])
    }

    @Test
    fun notesPromoInstallerParsesNotesOnlyAndSkipsRemindersOrPrereleases() {
        val manifestRaw = """
            {
              "versionCode": 2,
              "versionName": "0.1.1",
              "tag": "notes-v0.1.1",
              "apkUrl": "https://github.com/lingqi0001/AirDone/releases/download/notes-v0.1.1/notes-0.1.1-2.apk",
              "sha256": "$validSha",
              "sizeBytes": 84803217,
              "notes": "Notes update"
            }
        """.trimIndent()
        val parsed = NotesPromoInstaller.parseNotesManifest(manifestRaw)
        assertNotNull(parsed)
        assertEquals(2, parsed!!.versionCode)
        assertEquals("notes-v0.1.1", parsed.tag)
        assertNull(NotesPromoInstaller.parseNotesManifest(manifestRaw.replace("notes-v0.1.1", "v0.1.2")))
        assertNull(NotesPromoInstaller.parseNotesManifest(manifestRaw.replace("notes-0.1.1-2.apk", "chrono-reminders-0.1.2-10011.apk")))

        val apiRaw = """
            [
              {
                "tag_name": "v0.1.2",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {
                    "name": "chrono-reminders-0.1.2-10011.apk",
                    "browser_download_url": "https://github.com/lingqi0001/AirDone/releases/download/v0.1.2/chrono-reminders-0.1.2-10011.apk",
                    "size": 38636592,
                    "digest": "sha256:${"b".repeat(64)}"
                  }
                ]
              },
              {
                "tag_name": "notes-v0.1.0",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {
                    "name": "notes-0.1.0-1.apk",
                    "browser_download_url": "https://github.com/lingqi0001/AirDone/releases/download/notes-v0.1.0/notes-0.1.0-1.apk",
                    "size": 84803217,
                    "digest": "sha256:${"c".repeat(64)}"
                  }
                ]
              },
              {
                "tag_name": "notes-v0.1.1",
                "draft": false,
                "prerelease": false,
                "body": "Notes 0.1.1\nversionCode: 2\nSHA-256: `abc`",
                "assets": [
                  {
                    "name": "notes-0.1.1-2.apk",
                    "browser_download_url": "https://github.com/lingqi0001/AirDone/releases/download/notes-v0.1.1/notes-0.1.1-2.apk",
                    "size": 84803217,
                    "digest": "sha256:$validSha"
                  }
                ]
              }
            ]
        """.trimIndent()
        val fromApi = NotesPromoInstaller.parseNotesReleasesFallback(apiRaw)
        assertNotNull(fromApi)
        assertEquals(2, fromApi!!.versionCode)
        assertEquals("notes-v0.1.1", fromApi.tag)
        assertEquals("Notes 0.1.1", fromApi.notes)
    }
}
