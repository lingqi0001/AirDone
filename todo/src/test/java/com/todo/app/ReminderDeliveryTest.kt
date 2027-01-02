package com.todo.app

import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class ReminderDeliveryTest {
    private val due = Instant.parse("2030-02-01T10:00:00Z").toEpochMilli()
    private val item = ListReminder(id = "one", title = "Review", dueAt = due, timeEnabled = true, timeZoneId = "UTC")

    @Test fun alarmClockModeIsExplicitAndLimitedToTimedAlerts() {
        assertFalse(useAlarmClock(item, false))
        assertTrue(useAlarmClock(item, true))
        assertTrue(useAlarmClock(item.copy(urgent = true), false))
        assertFalse(useAlarmClock(item.copy(timeEnabled = false), true))
        assertFalse(useAlarmClock(item.copy(completed = true), true))
        assertFalse(useAlarmClock(item.copy(dateEnabled = false), true))
        assertFalse(item.ringsAsAlarm)
    }

    @Test fun recoveryOnlyCoversDueAndStillValidStandardNotifications() {
        assertFalse(shouldRecover(item, due, due - 1))
        assertTrue(shouldRecover(item, due, due))
        assertTrue(shouldRecover(item, due, due + MAX_RECOVERY_AGE))
        assertFalse(shouldRecover(item, due, due + MAX_RECOVERY_AGE + 1))
        for (invalid in listOf(item.copy(completed = true), item.copy(dueAt = due + 1),
            item.copy(dateEnabled = false), item.copy(urgent = true), item.copy(dueAt = null))) {
            assertFalse(shouldRecover(invalid, due, due + 1))
        }
    }

    @Test fun repeatingReminderRequiresAnActualScheduledOccurrence() {
        val repeating = item.copy(repeatRule = ReminderRepeatRule(preset = RepeatPreset.Daily))
        val next = due + 86_400_000L
        assertTrue(shouldRecover(repeating, next, next + 5000))
        assertFalse(shouldRecover(repeating, next + 1, next + 5000))
        assertFalse(shouldRecover(completeReminder(repeating, due), due, due + 5000))
    }

    @Test fun syncKeepsUnrelatedAlarmsAndMatchesChildByRowId() {
        val list = UserList("work", "Work", Color.Blue, "list.bullet", reminders = listOf(item))
        val child = ReminderSubtask(id = "child", title = "Step", details = item.copy(id = "detail"))
        val parent = item.copy(subtasks = listOf(child))
        val old = alarmEntries(listOf(list))
        val current = alarmEntries(listOf(list.copy(reminders = listOf(parent))))
        assertEquals(old[item.id], current[item.id])
        assertEquals("child", current["child"]!!.second.id)
        assertEquals("Step", current["child"]!!.second.title)
        assertTrue(alarmEntries(listOf(list.copy(reminders = listOf(parent.copy(completed = true))))).isEmpty())
    }

    @Test fun guideOnlyFollowsNewOrChangedTimesAndIsShownOnce() {
        assertTrue(needsBackgroundGuide(item, null, shown = false))
        assertTrue(needsBackgroundGuide(item, item.copy(timeEnabled = false), shown = false))
        assertTrue(needsBackgroundGuide(item, item.copy(dueAt = due - 1), shown = false))
        assertFalse(needsBackgroundGuide(item, item.copy(title = "Old title"), shown = false))
        assertFalse(needsBackgroundGuide(item, null, shown = true))
        assertFalse(needsBackgroundGuide(item.copy(urgent = true), null, shown = true))
        for (invalid in listOf(item.copy(dateEnabled = false), item.copy(timeEnabled = false),
            item.copy(dueAt = null), item.copy(completed = true))) {
            assertFalse(needsBackgroundGuide(invalid, null, shown = false))
        }
    }

    @Test fun guideWaitsForNotificationAccessAndRequiresRelevantDeviceOrRestriction() {
        val xiaomi = backgroundGuide("Xiaomi", "Redmi")
        assertTrue(shouldOfferBackgroundGuide(xiaomi, false, true, true))
        assertTrue(shouldOfferBackgroundGuide(R.string.delivery_samsung, false, true, true))
        assertFalse(shouldOfferBackgroundGuide(xiaomi, true, false, true))
        assertFalse(shouldOfferBackgroundGuide(xiaomi, true, true, false))
        assertFalse(shouldOfferBackgroundGuide(R.string.delivery_other, false, true, true))
        assertTrue(shouldOfferBackgroundGuide(R.string.delivery_other, true, true, true))
    }

    @Test fun deviceGuidanceUsesManufacturerOrBrand() {
        assertEquals(R.string.delivery_xiaomi, backgroundGuide("Xiaomi", "Redmi"))
        assertEquals(R.string.delivery_xiaomi, backgroundGuide("unknown", "POCO"))
        assertEquals(R.string.delivery_samsung, backgroundGuide("SAMSUNG", "Galaxy"))
        assertEquals(R.string.delivery_huawei, backgroundGuide("HONOR", "HONOR"))
        assertEquals(R.string.delivery_oppo, backgroundGuide("OnePlus", "OnePlus"))
        assertEquals(R.string.delivery_vivo, backgroundGuide("vivo", "iQOO"))
        assertEquals(R.string.delivery_other, backgroundGuide("Google", "Pixel"))
    }
}
