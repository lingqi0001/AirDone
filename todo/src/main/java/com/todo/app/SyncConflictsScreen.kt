package com.todo.app

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// Sync Conflicts page (A version): one sheet holding a small navigation stack, like the iOS NavigationStack —
// overview → Compare in Detail, overview → Handled Automatically. Port of ITD SyncConflictsView.swift.

@Composable
internal fun SyncConflictsEntry(onOpen: (String) -> Unit) {
    val context = LocalContext.current
    remember { SyncConflictStore.init(context) }
    GlasmioGroupedList {
        GlasmioListRow(
            title = stringResource(R.string.sync_conflicts_show_records),
            systemName = "clock.arrow.circlepath",
            showTopSeparator = false,
            onClick = { onOpen("sync/lan/records") },
        )
    }
}

@Composable
internal fun SyncConflictPage(route: String, background: Color) {
    AboutPageShell(stringResource(syncPageTitle(route)), background) {
        item {
            Column(Modifier.fillMaxWidth()) {
                HandledAutomatically()
            }
        }
    }
}

@Composable
private fun deviceLabel(side: SyncSide, peer: String): String {
    val noun = stringResource(
        if (LocalConfiguration.current.smallestScreenWidthDp >= 600) R.string.sync_c_noun_tablet else R.string.sync_c_noun_phone,
    )
    return if (side == SyncSide.Remote) peer else stringResource(R.string.sync_conflicts_this, noun)
}

@Composable
private fun PageIntro(title: String?, body: String) {
    val colors = GlasmioTheme.colors
    Column(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp)) {
        if (title != null) {
            if (reminderPixelOn()) SecondaryPageHeading(title, colors.content, fontSize = 22.sp)
            else Text(title, color = colors.content, fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp)
            Spacer(Modifier.height(6.dp))
        }
        Text(body, color = colors.secondaryContent, fontSize = 15.sp, lineHeight = 20.sp)
    }
}

@Composable
private fun ErrorAlert(message: String?, onDismiss: () -> Unit) {
    GlasmioAlertDialog(
        visible = message != null,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.sync_conflicts_cant_apply),
        message = message.orEmpty(),
        messageColor = GlasmioTheme.colors.secondaryContent,
        buttons = listOf(GlasmioAlertButtonSpec(stringResource(R.string.sync_c_ok), onDismiss, GlasmioAlertButtonRole.Cancel)),
    )
}

@Composable
private fun sectionTitle(s: AutoSection): String = stringResource(
    when (s) {
        AutoSection.Reminders -> R.string.sync_c_reminders
        AutoSection.Lists -> R.string.sync_c_lists
        AutoSection.Templates -> R.string.dp_templates
        AutoSection.Settings -> R.string.dp_settings_and_appearance
    },
)

@Composable
private fun HandledAutomatically() {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val scope = rememberCoroutineScope()
    val resolved = SyncConflictStore.resolved
    var open by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val sections = AutoSection.entries.filter { s -> resolved.any { it.section == s } }

    PageIntro(null, stringResource(R.string.sync_conflicts_auto_footer))
    if (resolved.isEmpty()) {
        GlasmioGroupedList {
            Text(
                stringResource(R.string.sync_conflicts_auto_empty),
                color = colors.secondaryContent, fontSize = 15.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 22.dp),
            )
        }
    }
    sections.forEach { section ->
        SecondaryPageSectionTitle(sectionTitle(section))
        GlasmioGroupedList {
            resolved.filter { it.section == section }.forEachIndexed { n, item ->
                val expanded = open == item.id
                GlasmioListRow(
                    title = item.title.ifEmpty { stringResource(R.string.sync_c_untitled) },
                    subtitle = AutoResolvedText.fields(context, item) + " · " + AutoResolvedText.status(context, item),
                    showTopSeparator = n > 0,
                    onClick = { open = if (expanded) null else item.id },
                    trailing = {
                        val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
                        SfIcon("chevron.forward", null, tint = colors.tertiaryContent, size = 13.dp, mirrored = true,
                            modifier = Modifier.rotate(if (expanded) (if (isRtl) -90f else 90f) else 0f))
                    },
                )
                if (expanded) {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp, top = 2.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (side in listOf(SyncSide.Local, SyncSide.Remote)) {
                                val selected = item.chosen == side
                                val shape = RoundedCornerShape(16.dp)
                                Column(
                                    Modifier.weight(1f).calendarChip(colors.content.copy(alpha = 0.04f), shape)
                                        .calendarBorder(2.dp, if (selected) colors.content else Color.Transparent, shape)
                                        .clickable {
                                            if (item.chosen == side) return@clickable
                                            scope.launch {
                                                runCatching {
                                                    LanSyncManager.commitLocalEdit(context) { SyncConflictResolver.revert(item, side, it) }
                                                    SyncConflictStore.setChosen(side, item.id)
                                                }.onFailure { error = it.message ?: it.javaClass.simpleName }
                                            }
                                        }
                                        .padding(12.dp),
                                ) {
                                    Text(deviceLabel(side, item.peerName), color = colors.content, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        AutoResolvedText.value(context, SyncJsonText.obj(if (side == SyncSide.Remote) item.remote else item.local), item.fieldKeys),
                                        color = colors.content, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                                    )
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        if (reminderPixelOn()) PixelSelectionMark(selected, colors.content, colors.secondaryContent.copy(alpha = 0.6f), 20.dp)
                                        else SfIcon(
                                            if (selected) "checkmark.circle.fill" else "circle", null,
                                            tint = if (selected) colors.content else colors.secondaryContent.copy(alpha = 0.6f),
                                            size = 20.dp,
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(AutoResolvedText.hint(context, item), color = colors.secondaryContent, fontSize = 13.sp)
                    }
                }
            }
        }
    }
    if (resolved.isNotEmpty()) GlasmioGroupedTableFooter(stringResource(R.string.sync_conflicts_auto_records))
    ErrorAlert(error) { error = null }
}

internal object AutoResolvedText {
    private val labels: List<Pair<List<String>, Int>> = listOf(
        listOf("title") to R.string.sync_c_title, listOf("name") to R.string.sync_c_name,
        listOf("notes", "description") to R.string.sync_c_notes,
        listOf("dueAt", "dateEnabled", "timeEnabled", "timeZoneId") to R.string.sync_c_due,
        listOf("completed") to R.string.sync_c_completed, listOf("priority") to R.string.sync_c_priority,
        listOf("flagged", "urgent") to R.string.sync_c_flag, listOf("tags") to R.string.sync_c_tags,
        listOf("subtasks") to R.string.sync_c_subtasks, listOf("url", "webLinks") to R.string.sync_c_links,
        listOf("repeatRule", "skipDates") to R.string.sync_c_repeat,
        listOf("earlyReminderMinutes", "alertMinutes", "extraAlertMinutes") to R.string.sync_c_alert,
        listOf("locationEnabled", "locationPreset", "locationName", "locationTrigger", "locationLatitude", "locationLongitude") to R.string.sync_c_location,
        listOf("sectionId") to R.string.sync_c_section, listOf("imageUris", "imagePath") to R.string.sync_c_images,
        listOf("pinned") to R.string.sync_c_pinned, listOf("icon", "color", "colorArgb") to R.string.sync_c_appearance,
        listOf("deleted", "deletedAt") to R.string.sync_c_deleted_or_edited,
        listOf("reminders") to R.string.dp_reminders,
        listOf("isVisible") to R.string.dp_display,
    )

    fun label(c: Context, key: String): String {
        val leaf = key.substringAfterLast('.')
        return c.getString(labels.firstOrNull { leaf in it.first }?.second ?: R.string.sync_c_other)
    }

    fun fields(c: Context, item: AutoResolvedConflict): String =
        android.icu.text.ListFormatter.getInstance().format(item.fieldKeys.map { label(c, it) }.distinct())

    fun status(c: Context, item: AutoResolvedConflict): String {
        val fromThis = item.chosen != SyncSide.Remote
        return if (item.chosen == item.kept) {
            if (fromThis) c.getString(R.string.sync_conflicts_kept_here) else c.getString(R.string.sync_conflicts_kept_on, item.peerName)
        } else {
            if (fromThis) c.getString(R.string.sync_conflicts_switched_here) else c.getString(R.string.sync_conflicts_switched_on, item.peerName)
        }
    }

    fun hint(c: Context, item: AutoResolvedConflict): String {
        val keptVersion = if (item.kept == SyncSide.Local) item.local else item.remote
        return if (item.fieldKeys == listOf("deleted") && keptVersion != null) c.getString(R.string.sync_conflicts_hint_deleted)
        else c.getString(R.string.sync_conflicts_hint)
    }

    private val dateKeys = setOf("dueAt", "startAt", "endAt", "completedAt", "startedAt", "endedAt", "deletedAt")

    /** A short reading of the first conflicting field on one side. */
    fun value(c: Context, item: JSONObject?, keys: List<String>): String {
        if (item == null) return c.getString(R.string.sync_c_deleted)
        val key = keys.firstOrNull()
        if (key == null || key == "deleted") return c.getString(R.string.sync_c_edited)
        val leaf = key.substringAfterLast('.')
        if ((leaf == "startAt" || leaf == "endAt") && item.has("startAt") && !item.isNull("startAt") && item.has("endAt") && !item.isNull("endAt")) {
            val allDay = item.optBoolean("allDay")
            return date(item.optLong("startAt"), allDay) + " – " + date(item.optLong("endAt"), allDay)
        }
        return when (val v = SyncConflictDetector.value(item, key)) {
            null -> c.getString(R.string.sync_c_none)
            is Boolean -> if (leaf == "completed") c.getString(if (v) R.string.sync_c_completed else R.string.sync_c_not_completed)
                else c.getString(if (v) R.string.sync_c_on else R.string.sync_c_off)
            is Int, is Long -> {
                val n = (v as Number).toLong()
                when {
                    leaf in dateKeys -> date(n, item.optBoolean("timeEnabled", true).not())
                    leaf == "startEpochDay" -> date(n * 86_400_000L + 43_200_000L, true)
                    leaf == "color" || leaf == "colorArgb" -> c.getString(R.string.sync_c_changed)
                    else -> n.toString()
                }
            }
            is Number -> v.toString()
            is String -> {
                val t = v.trim()
                when { t.isEmpty() -> c.getString(R.string.sync_c_none); t.length > 80 -> t.take(80) + "…"; else -> t }
            }
            is JSONArray -> {
                if (v.length() == 0) c.getString(R.string.sync_c_none)
                else {
                    val strings = (0 until v.length()).mapNotNull { v.opt(it) as? String }
                    if (strings.size == v.length()) strings.joinToString(", ") else c.getString(R.string.sync_c_items, v.length())
                }
            }
            is JSONObject -> {
                // A setting: only switches read well as they are stored.
                if (v.optString("type") == "bool" && v.has("value") && !v.isNull("value")) {
                    c.getString(if (v.optString("value") == "true") R.string.sync_c_on else R.string.sync_c_off)
                } else {
                    c.getString(R.string.sync_c_changed)
                }
            }
            else -> c.getString(R.string.sync_c_changed)
        }
    }

    private fun date(millis: Long, allDay: Boolean): String {
        val t = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        return t.format(if (allDay) DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) else DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))
    }
}
