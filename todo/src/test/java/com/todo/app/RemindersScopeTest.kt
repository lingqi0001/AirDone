package com.todo.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class RemindersScopeTest {
    @Test
    fun oldDigestsAndPendingChangesCannotDeleteOtherAppsData() {
        val state = IncrementalSyncState()
        val other = listOf("event:e", "calendar:c", "countdown:d", "course:s", "timer_shortcut:t",
            "singleton_prefs:course_meta", "singleton_prefs:pref_group:todo_timer")
        for (key in other + "reminder:r") state.digests[key] = "old"
        state.outbox["event:e"] = PendingSyncChange("event", "e", "delete", 1, 1, null, "")
        val snapshot = AppSnapshot(preferences = listOf(PrefsGroup("todo_timer", emptyList())))
        IncrementalSyncEngine.diffIntoOutbox(snapshot, state, nowMs = 2)
        assertTrue(other.none { it in state.outbox })
        assertEquals("delete", state.outbox.getValue("reminder:r").op)
        assertEquals(setOf("reminders", "settings", "media"), SyncContentCategory.entries.map { it.id }.toSet())
    }

    @Test
    fun fullEditionSectionsStayWithTheirOwnerOnly() {
        val snapshot = AppSnapshot(
            smartListPreferences = UserListStore.defaultSmartListPreferences(),
            todaySectionOrder = TodayTimeBucket.entries.map { it.name },
        )
        val wire = BackupCodec.encode("phone", Instant.EPOCH, snapshot, includeMedia = false)
        val peer = JSONObject(wire)
        val data = peer.getJSONObject("data")
        data.put("events", JSONArray().put("peer-only"))
        data.put("tagCatalog", JSONArray().put("old"))
        data.getJSONArray("preferences").put(JSONObject().put("name", "todo_timer").put("entries", JSONArray()))
        val result = JSONObject(BackupCodec.retainingPeerSections(wire, peer.toString())).getJSONObject("data")
        assertEquals("peer-only", result.getJSONArray("events").getString(0))
        assertEquals(0, result.getJSONArray("tagCatalog").length())
        assertEquals(2, result.getJSONArray("preferences").length())
        val local = BackupCodec.decode(peer.toString()).data
        val next = BackupCodec.encode("phone", Instant.EPOCH, local, includeMedia = false)
        assertFalse(next.contains("peer-only"))
        assertFalse(next.contains("todo_timer"))
    }
}
