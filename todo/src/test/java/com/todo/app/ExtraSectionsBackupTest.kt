package com.todo.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ExtraSectionsBackupTest {

    private val prefs = listOf(
        PrefsGroup("todo_skin", listOf(PrefEntry("skin", "string", "Frosted"))),
        PrefsGroup(
            "todo_home_cards",
            listOf(
                PrefEntry("pinned", "set", JSONArray(listOf("a", "b")).toString()),
                PrefEntry("showHidden", "bool", "true"),
            ),
        ),
    )

    private fun snapshot() = AppSnapshot(
        smartListPreferences = UserListStore.defaultSmartListPreferences(),
        todaySectionOrder = TodayTimeBucket.entries.map { it.name },
        preferences = prefs,
    )

    private fun encode(data: AppSnapshot, media: Boolean) = BackupCodec.encode(
        sourceId = "src",
        exportedAt = Instant.parse("2026-11-29T00:00:00Z"),
        data = data,
        includeMedia = media,
    )

    @Test
    fun roundTripKeepsWhitelistedPreferences() {
        val decoded = BackupCodec.decode(encode(snapshot(), media = false), expectMediaIncluded = false).data
        assertEquals(prefs.sortedBy { it.name }, decoded.preferences.sortedBy { it.name })
    }

    @Test
    fun oldBackupWithoutNewSectionsIsMarkedAsNotIncluding() {
        val json = JSONObject(encode(snapshot(), media = false))
        val data = json.getJSONObject("data")
        data.remove("preferences")
        val backup = BackupCodec.decode(json.toString(), expectMediaIncluded = false)
        assertEquals(false, backup.includesPreferences)
    }

    @Test
    fun crafted_fileCannotRestoreNonWhitelistedPreferences() {
        val json = JSONObject(encode(snapshot(), media = false))
        val groups = json.getJSONObject("data").getJSONArray("preferences")
        groups.put(
            JSONObject().put("name", "todo_account_session").put(
                "entries",
                JSONArray().put(JSONObject().put("key", "token").put("type", "string").put("value", "x")),
            ),
        )
        groups.put(
            JSONObject().put("name", "todo_app_settings").put(
                "entries",
                JSONArray().put(JSONObject().put("key", "backup_source_id").put("type", "string").put("value", "x")),
            ),
        )
        groups.put(
            JSONObject().put("name", "todo_user_lists").put(
                "entries",
                JSONArray().put(JSONObject().put("key", "user_lists_payload").put("type", "string").put("value", "[]")),
            ),
        )
        val decoded = BackupCodec.decode(json.toString(), expectMediaIncluded = false).data.preferences
        assertTrue(decoded.none { it.name == "todo_account_session" || it.name == "todo_app_settings" })
        assertTrue(decoded.single { it.name == "todo_user_lists" }.entries.isEmpty())
    }

    @Test
    fun malformedPreferenceValueIsRejected() {
        val json = JSONObject(encode(snapshot(), media = false))
        val entry = json.getJSONObject("data").getJSONArray("preferences").getJSONObject(0)
            .getJSONArray("entries").getJSONObject(0)
        entry.put("type", "int").put("value", "not-a-number")
        assertThrows(BackupException::class.java) { BackupCodec.decode(json.toString(), expectMediaIncluded = false) }
    }

    @Test
    fun preferenceMergeIsPerKey() {
        val base = listOf(PrefsGroup("todo_skin", listOf(PrefEntry("skin", "string", "Liquid"))))
        val local = listOf(PrefsGroup("todo_skin", listOf(PrefEntry("skin", "string", "Frosted"))))
        val remote = listOf(
            PrefsGroup(
                "todo_skin",
                listOf(PrefEntry("skin", "string", "Liquid"), PrefEntry("last_glass", "string", "Liquid")),
            ),
        )
        val merged = CloudSyncMerge.mergePreferences(base, local, remote, remoteIsNewer = true)
        val entries = merged.single { it.name == "todo_skin" }.entries.associateBy { it.key }
        assertEquals("Frosted", entries.getValue("skin").value)
        assertEquals("Liquid", entries.getValue("last_glass").value)
    }

    @Test
    fun manualMergeKeepsCurrentPreferenceValues() {
        val current = listOf(PrefsGroup("todo_skin", listOf(PrefEntry("skin", "string", "Pixel"))))
        val imported = listOf(
            PrefsGroup(
                "todo_skin",
                listOf(PrefEntry("skin", "string", "Liquid"), PrefEntry("last_glass", "string", "Frosted")),
            ),
        )
        val merged = PreferencesBackup.mergeKeepCurrent(current, imported).single().entries.associateBy { it.key }
        assertEquals("Pixel", merged.getValue("skin").value)
        assertEquals("Frosted", merged.getValue("last_glass").value)
    }
}
