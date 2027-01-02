package com.moss.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

class NotesAppUpdaterTest {
    private val validSha = "a".repeat(64)

    @Test
    fun manifestAndMetadataUrlsStayIsolatedFromReminders() {
        val manifest = NotesAppUpdater.manifestUrl(BuildConfig.UPDATE_REPO)
        assertTrue(manifest.endsWith("/main/update-notes.json"))
        assertFalse(manifest.endsWith("/main/update.json"))

        val releasesApi = NotesAppUpdater.releasesApiUrl(BuildConfig.UPDATE_REPO)
        assertTrue(NotesAppUpdater.isAllowedMetadataUrl(releasesApi))
        assertFalse(NotesAppUpdater.isAllowedUpdateUrl(releasesApi))
        assertFalse(NotesAppUpdater.isAllowedMetadataUrl("https://api.github.com/repos/lingqi0001/AirDone/releases/latest"))
        assertFalse(NotesAppUpdater.isAllowedMetadataUrl("https://api.github.com/repos/someone/other/releases?per_page=20"))
        assertFalse(NotesAppUpdater.isAllowedMetadataUrl(releasesApi.replace("https:", "http:")))
    }

    @Test
    fun parseUpdateManifestAcceptsNotesOnlyAndRejectsRemindersOrBadInputs() {
        val raw = """
            {
              "versionCode": 2,
              "versionName": "0.1.1",
              "tag": "notes-v0.1.1",
              "apkUrl": "https://github.com/lingqi0001/AirDone/releases/download/notes-v0.1.1/notes-0.1.1-2.apk",
              "sha256": "${validSha.uppercase()}",
              "sizeBytes": 84803217,
              "notes": "Table fixes",
              "notesByLocale": {
                "en": "English notes",
                "zh-Hans": "简体更新说明",
                "zh-Hant": "繁體更新說明",
                "ja": "日本語メモ"
              }
            }
        """.trimIndent()
        val parsed = NotesAppUpdater.parseUpdateManifest(raw)
        assertNotNull(parsed)
        assertEquals(2, parsed!!.versionCode)
        assertEquals("0.1.1", parsed.versionName)
        assertEquals("notes-v0.1.1", parsed.tag)
        assertEquals(validSha, parsed.sha256)
        assertEquals("English notes", parsed.notesForLocale(Locale.US))
        assertEquals("简体更新说明", parsed.notesForLocale(Locale.SIMPLIFIED_CHINESE))
        assertEquals("繁體更新說明", parsed.notesForLocale(Locale.TRADITIONAL_CHINESE))
        assertEquals("日本語メモ", parsed.notesForLocale(Locale.JAPANESE))
        assertEquals("English notes", parsed.notesForLocale(Locale.FRENCH))

        // Reject Reminders tag, Reminders APK name, bad sha256, or untrusted host
        assertNull(NotesAppUpdater.parseUpdateManifest(raw.replace("notes-v0.1.1", "v0.1.2")))
        assertNull(NotesAppUpdater.parseUpdateManifest(raw.replace("notes-0.1.1-2.apk", "chrono-reminders-0.1.2-10011.apk")))
        assertNull(NotesAppUpdater.parseUpdateManifest(raw.replace(validSha.uppercase(), "bad-hash")))
        assertNull(NotesAppUpdater.parseUpdateManifest(raw.replace("https://github.com", "https://evil.example")))
    }

    @Test
    fun parseGitHubReleasesFallbackFiltersStrictlyToHighestNotesRelease() {
        val apiRaw = """
            [
              {
                "tag_name": "v0.1.2",
                "draft": false,
                "prerelease": false,
                "body": "versionCode: 10011",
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
                "tag_name": "notes-v0.2.0",
                "draft": false,
                "prerelease": true,
                "body": "versionCode: 99",
                "assets": [
                  {
                    "name": "notes-0.2.0-99.apk",
                    "browser_download_url": "https://github.com/lingqi0001/AirDone/releases/download/notes-v0.2.0/notes-0.2.0-99.apk",
                    "size": 85000000,
                    "digest": "sha256:${"c".repeat(64)}"
                  }
                ]
              },
              {
                "tag_name": "notes-v0.1.0",
                "draft": false,
                "prerelease": false,
                "body": "versionCode: 1",
                "assets": [
                  {
                    "name": "notes-0.1.0-1.apk",
                    "browser_download_url": "https://github.com/lingqi0001/AirDone/releases/download/notes-v0.1.0/notes-0.1.0-1.apk",
                    "size": 84803217,
                    "digest": "sha256:${"d".repeat(64)}"
                  }
                ]
              },
              {
                "tag_name": "notes-v0.1.1",
                "draft": false,
                "prerelease": false,
                "body": "<!-- lang:en -->\nBug fixes\n<!-- lang:zh-Hans -->\n修复问题\nversionCode: 2",
                "assets": [
                  {
                    "name": "notes-0.1.1-2.apk",
                    "browser_download_url": "https://github.com/lingqi0001/AirDone/releases/download/notes-v0.1.1/notes-0.1.1-2.apk",
                    "size": 84900000,
                    "digest": "sha256:$validSha"
                  }
                ]
              }
            ]
        """.trimIndent()
        val info = NotesAppUpdater.parseGitHubReleasesFallback(apiRaw)
        assertNotNull(info)
        assertEquals(2, info!!.versionCode)
        assertEquals("0.1.1", info.versionName)
        assertEquals("notes-v0.1.1", info.tag)
        assertEquals(validSha, info.sha256)
        assertEquals("Bug fixes", info.notesForLocale(Locale.US))
        assertEquals("修复问题", info.notesForLocale(Locale.SIMPLIFIED_CHINESE))
    }

    @Test
    fun versionComparisonCooldownAndSha256Work() {
        val info = NotesUpdateInfo(
            versionCode = 2,
            versionName = "0.1.1",
            tag = "notes-v0.1.1",
            apkUrl = "https://github.com/lingqi0001/AirDone/releases/download/notes-v0.1.1/notes-0.1.1-2.apk",
            sha256 = validSha,
            sizeBytes = 1000L,
            notes = "",
        )
        assertTrue(NotesAppUpdater.isNewerUpdate(info, currentVersionCode = 1, ignoredVersionCode = 0, respectIgnored = true))
        assertFalse(NotesAppUpdater.isNewerUpdate(info, currentVersionCode = 2, ignoredVersionCode = 0, respectIgnored = true))
        assertFalse(NotesAppUpdater.isNewerUpdate(info, currentVersionCode = 1, ignoredVersionCode = 2, respectIgnored = true))
        assertTrue(NotesAppUpdater.isNewerUpdate(info, currentVersionCode = 1, ignoredVersionCode = 2, respectIgnored = false))

        assertFalse(NotesAppUpdater.shouldAutoCheck(autoEnabled = false, lastCheckMs = 0L, nowMs = 1_000_000L))
        assertTrue(NotesAppUpdater.shouldAutoCheck(autoEnabled = true, lastCheckMs = 0L, nowMs = 1_000_000L))
        assertFalse(NotesAppUpdater.shouldAutoCheck(autoEnabled = true, lastCheckMs = 1_000L, nowMs = 1_000L + NotesAppUpdater.AUTO_CHECK_COOLDOWN_MS - 1))
        assertTrue(NotesAppUpdater.shouldAutoCheck(autoEnabled = true, lastCheckMs = 1_000L, nowMs = 1_000L + NotesAppUpdater.AUTO_CHECK_COOLDOWN_MS))

        val tmp = File.createTempFile("notes_updater_test", ".bin")
        try {
            tmp.writeBytes("hello".toByteArray())
            assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824", NotesAppUpdater.sha256Hex(tmp))
        } finally {
            tmp.delete()
        }
    }
}
