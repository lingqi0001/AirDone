package com.todo.app

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioEditableText
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioSheetToolbarButton
import io.github.neoruaa.glasmio.ui.GlasmioSheetTopToolbar
import io.github.neoruaa.glasmio.ui.LocalGlasmioSheetContentPadding
import io.github.neoruaa.glasmio.ui.glasmioGroupedListBackground
import io.github.neoruaa.glasmio.ui.glasmioGroupedListSeparator
import io.github.neoruaa.glasmio.ui.rememberGlasmioSheetState
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

internal const val MAX_REMINDER_WEB_LINKS = 200
internal const val MAX_WEB_LINK_ICON_LEN = 24_000

internal data class ReminderWebLink(
    val url: String,
    val title: String = "",
    val icon: String = "",
    val stateJson: String? = null,
) {
    fun parsedState(): ReminderWebLinkState? = stateJson?.let(::parseReminderWebLinkState)
}

internal data class ReminderWebLinkState(
    val at: Long?,
    val isProtected: Boolean,
    val features: List<String>,
    val items: List<LinkStateMetric>,
)

internal data class LinkStateMetric(
    val id: String,
    val label: String?,
    val value: String,
)

private val STATE_PRIORITY = listOf("scroll", "video", "audio", "horizontal", "form", "zoom", "player")

internal fun normalizeWebUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null
    val hasExplicitScheme = Regex("^[a-z][a-z\\d+.-]*://", RegexOption.IGNORE_CASE).containsMatchIn(trimmed)
    val candidate = if (hasExplicitScheme) trimmed else "https://$trimmed"
    return runCatching {
        val uri = URI(candidate)
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "http" && scheme != "https") return null
        if (!uri.userInfo.isNullOrEmpty()) return null
        val host = uri.host ?: return null
        if (!hasExplicitScheme && !host.contains('.') && host != "localhost" && !host.startsWith("[")) {
            return null
        }
        val normalized = uri.toString()
        if (normalized.length > BACKUP_MAX_URL) return null
        normalized
    }.getOrNull()
}

internal fun resolveWebLinks(url: String, webLinks: List<ReminderWebLink>): List<ReminderWebLink> {
    val result = mutableListOf<ReminderWebLink>()
    val seen = HashSet<String>()
    fun consider(candidate: ReminderWebLink) {
        val norm = normalizeWebUrl(candidate.url) ?: return
        if (!seen.add(norm)) return
        result += candidate.copy(
            url = norm,
            title = candidate.title.take(BACKUP_MAX_TITLE),
            icon = candidate.icon.take(MAX_WEB_LINK_ICON_LEN),
        )
    }
    if (url.isNotBlank()) {
        val matching = webLinks.firstOrNull { normalizeWebUrl(it.url) == normalizeWebUrl(url) }
        consider(matching ?: ReminderWebLink(url = url))
    }
    webLinks.forEach(::consider)
    return result
}

internal fun webLinksMatchQuery(reminder: ListReminder, query: String): Boolean {
    if (query.isBlank()) return true
    if (reminder.url.contains(query, ignoreCase = true)) return true
    return reminder.webLinks.any { link ->
        link.url.contains(query, ignoreCase = true) || link.title.contains(query, ignoreCase = true)
    }
}

internal fun readWebLinks(array: JSONArray?): List<ReminderWebLink> {
    if (array == null) return emptyList()
    val out = mutableListOf<ReminderWebLink>()
    val seen = HashSet<String>()
    val limit = minOf(array.length(), MAX_REMINDER_WEB_LINKS)
    for (i in 0 until limit) {
        val obj = array.optJSONObject(i) ?: continue
        val norm = normalizeWebUrl(obj.optString("url")) ?: continue
        if (!seen.add(norm)) continue
        val title = obj.optString("title").take(BACKUP_MAX_TITLE)
        val icon = obj.optString("icon").take(MAX_WEB_LINK_ICON_LEN)
        val state = obj.optJSONObject("state")?.toString()
        out += ReminderWebLink(url = norm, title = title, icon = icon, stateJson = state)
    }
    return out
}

internal fun writeWebLinks(links: List<ReminderWebLink>): JSONArray = JSONArray().apply {
    links.take(MAX_REMINDER_WEB_LINKS).forEach { link ->
        val norm = normalizeWebUrl(link.url) ?: return@forEach
        put(
            JSONObject().apply {
                put("url", norm)
                if (link.title.isNotEmpty()) put("title", link.title.take(BACKUP_MAX_TITLE))
                if (link.icon.isNotEmpty()) put("icon", link.icon.take(MAX_WEB_LINK_ICON_LEN))
                link.stateJson?.let { raw ->
                    runCatching { JSONObject(raw) }.getOrNull()?.let { put("state", it) }
                }
            },
        )
    }
}

internal const val WEB_LINKS_PREF_GROUP = "todo_web_links"
private const val WEB_LINKS_CHUNK_LIMIT = 900_000

internal fun stripReminderWebLinks(reminder: ListReminder): ListReminder = reminder.copy(
    webLinks = emptyList(),
    subtasks = reminder.subtasks.map { sub ->
        sub.copy(details = sub.details?.let(::stripReminderWebLinks))
    },
)

private fun collectReminderWebLinks(
    reminder: ListReminder,
    keyPrefix: String,
    out: MutableMap<String, List<ReminderWebLink>>,
) {
    if (reminder.webLinks.isNotEmpty()) {
        out["$keyPrefix${reminder.id}"] = reminder.webLinks
    }
    reminder.subtasks.forEach { sub ->
        val details = sub.details ?: return@forEach
        if (details.webLinks.isNotEmpty()) {
            out["${keyPrefix}sub:${sub.id}"] = details.webLinks
        }
    }
}

internal fun encodeWebLinksPrefGroup(snapshot: AppSnapshot): PrefsGroup {
    val byKey = linkedMapOf<String, List<ReminderWebLink>>()
    snapshot.lists.forEach { list ->
        list.reminders.forEach { collectReminderWebLinks(it, "", byKey) }
    }
    snapshot.recentlyDeleted.forEach { collectReminderWebLinks(it.reminder, "", byKey) }
    snapshot.templates.forEach { tpl ->
        val prefix = "tpl:${tpl.id}:"
        tpl.reminders.forEach { collectReminderWebLinks(it, prefix, byKey) }
    }

    val entries = mutableListOf(PrefEntry(key = "v", type = "string", value = "1"))
    if (byKey.isEmpty()) return PrefsGroup(WEB_LINKS_PREF_GROUP, entries)

    var chunkIndex = 0
    var chunkObj = JSONObject()
    var chunkSize = 2
    for (key in byKey.keys.sorted()) {
        val arr = writeWebLinks(byKey.getValue(key))
        if (arr.length() == 0) continue
        val approxEntryLen = key.length + arr.toString().length + 6
        if (chunkObj.length() > 0 && chunkSize + approxEntryLen > WEB_LINKS_CHUNK_LIMIT) {
            entries += PrefEntry(key = "links_$chunkIndex", type = "string", value = chunkObj.toString())
            chunkIndex++
            chunkObj = JSONObject()
            chunkSize = 2
        }
        chunkObj.put(key, arr)
        chunkSize += approxEntryLen
    }
    if (chunkObj.length() > 0) {
        entries += PrefEntry(key = "links_$chunkIndex", type = "string", value = chunkObj.toString())
    }
    return PrefsGroup(WEB_LINKS_PREF_GROUP, entries)
}

internal fun parseWebLinksPrefEntries(entries: List<PrefEntry>): Map<String, List<ReminderWebLink>> {
    val out = linkedMapOf<String, List<ReminderWebLink>>()
    entries.forEach { entry ->
        if (entry.key == "v" || entry.type != "string") return@forEach
        val obj = runCatching { JSONObject(entry.value) }.getOrNull() ?: return@forEach
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val parsed = readWebLinks(obj.optJSONArray(k))
            if (parsed.isNotEmpty()) out[k] = parsed
        }
    }
    return out
}

internal fun applyWebLinksSidecar(
    snapshot: AppSnapshot,
    byKey: Map<String, List<ReminderWebLink>>,
): AppSnapshot {
    if (byKey.isEmpty()) return snapshot
    fun hydrateReminder(reminder: ListReminder, keyPrefix: String): ListReminder {
        val links = byKey["$keyPrefix${reminder.id}"] ?: byKey[reminder.id] ?: reminder.webLinks
        val subtasks = reminder.subtasks.map { sub ->
            val details = sub.details ?: return@map sub
            val subLinks = byKey["${keyPrefix}sub:${sub.id}"] ?: byKey["sub:${sub.id}"] ?: details.webLinks
            sub.copy(details = details.copy(webLinks = subLinks))
        }
        return reminder.copy(webLinks = links, subtasks = subtasks)
    }
    return snapshot.copy(
        lists = snapshot.lists.map { list ->
            list.copy(reminders = list.reminders.map { hydrateReminder(it, "") })
        },
        templates = snapshot.templates.map { tpl ->
            val prefix = "tpl:${tpl.id}:"
            tpl.copy(reminders = tpl.reminders.map { hydrateReminder(it, prefix) })
        },
        recentlyDeleted = snapshot.recentlyDeleted.map { item ->
            item.copy(reminder = hydrateReminder(item.reminder, ""))
        },
    )
}

internal fun preserveMissingWebLinks(snapshot: AppSnapshot, local: AppSnapshot): AppSnapshot {
    val localByKey = linkedMapOf<String, ListReminder>()
    fun indexReminder(reminder: ListReminder, keyPrefix: String) {
        localByKey["$keyPrefix${reminder.id}"] = reminder
        reminder.subtasks.forEach { sub ->
            val details = sub.details ?: return@forEach
            localByKey["${keyPrefix}sub:${sub.id}"] = details
        }
    }
    local.lists.forEach { it.reminders.forEach { r -> indexReminder(r, "") } }
    local.recentlyDeleted.forEach { indexReminder(it.reminder, "") }
    local.templates.forEach { tpl ->
        val prefix = "tpl:${tpl.id}:"
        tpl.reminders.forEach { indexReminder(it, prefix) }
    }
    if (localByKey.isEmpty()) return snapshot

    fun mergeLinks(remote: ListReminder, mine: ListReminder?): List<ReminderWebLink> {
        if (remote.webLinks.isNotEmpty() || mine == null || mine.webLinks.isEmpty()) return remote.webLinks
        val normRemote = normalizeWebUrl(remote.url)
        val normLocal = normalizeWebUrl(mine.url) ?: mine.webLinks.firstOrNull()?.url?.let(::normalizeWebUrl)
        return when {
            normRemote == normLocal -> mine.webLinks
            normRemote != null -> {
                val tail = mine.webLinks.drop(1).filter { normalizeWebUrl(it.url) != normRemote }
                resolveWebLinks(normRemote, listOf(ReminderWebLink(url = normRemote)) + tail)
            }
            mine.webLinks.size > 1 -> mine.webLinks.drop(1)
            else -> emptyList()
        }
    }

    fun restoreReminder(reminder: ListReminder, keyPrefix: String): ListReminder {
        val mine = localByKey["$keyPrefix${reminder.id}"] ?: localByKey[reminder.id]
        val restoredLinks = mergeLinks(reminder, mine)
        val restoredSubtasks = reminder.subtasks.map { sub ->
            val details = sub.details ?: return@map sub
            val subMine = localByKey["${keyPrefix}sub:${sub.id}"] ?: localByKey["sub:${sub.id}"]
            sub.copy(details = details.copy(webLinks = mergeLinks(details, subMine)))
        }
        return reminder.copy(webLinks = restoredLinks, subtasks = restoredSubtasks)
    }

    return snapshot.copy(
        lists = snapshot.lists.map { list ->
            list.copy(reminders = list.reminders.map { restoreReminder(it, "") })
        },
        templates = snapshot.templates.map { tpl ->
            val prefix = "tpl:${tpl.id}:"
            tpl.copy(reminders = tpl.reminders.map { restoreReminder(it, prefix) })
        },
        recentlyDeleted = snapshot.recentlyDeleted.map { item ->
            item.copy(reminder = restoreReminder(item.reminder, ""))
        },
    )
}

private fun formatStateDuration(secondsRaw: Double): String {
    val total = secondsRaw.coerceAtLeast(0.0).toLong()
    val hours = total / 3600
    val mins = (total / 60) % 60
    val secs = total % 60
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, mins, secs)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", mins, secs)
    }
}

private fun parseReminderWebLinkState(rawJson: String): ReminderWebLinkState? {
    val obj = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
    val featuresArr = obj.optJSONArray("features") ?: return null
    val rawFeatures = buildList {
        for (i in 0 until featuresArr.length()) {
            val id = featuresArr.optString(i)
            if (id.isNotBlank()) add(id)
        }
    }
    if (rawFeatures.isEmpty()) return null
    val ordered = (STATE_PRIORITY.filter { it in rawFeatures } + rawFeatures).distinct()
    val progress = obj.optJSONObject("progress")
    val labels = obj.optJSONObject("labels")
    val isZh = Locale.getDefault().language == "zh"
    val metrics = ordered.map { id ->
        val labelObj = labels?.optJSONObject(id)
        val fallbackLabel = if (isZh) labelObj?.optString("zh")?.takeIf { it.isNotBlank() } else labelObj?.optString("en")?.takeIf { it.isNotBlank() }
        val rawVal = progress?.opt(id)
        val valueText = when {
            (id == "scroll" || id == "horizontal") && rawVal is JSONObject -> {
                val pct = rawVal.optDouble("percent", Double.NaN)
                val px = rawVal.optDouble("pixels", Double.NaN)
                when {
                    !pct.isNaN() -> "${pct.roundToInt()}%"
                    !px.isNaN() -> "${px.roundToInt()} px"
                    else -> ""
                }
            }
            (id == "video" || id == "audio") && rawVal is JSONObject -> {
                val time = rawVal.optDouble("time", Double.NaN)
                val dur = rawVal.optDouble("duration", Double.NaN)
                val start = if (!time.isNaN()) formatStateDuration(time) else ""
                if (start.isNotEmpty() && !dur.isNaN()) "$start / ${formatStateDuration(dur)}" else start
            }
            rawVal is Number -> {
                val d = rawVal.toDouble()
                val text = if (d % 1.0 == 0.0) d.toLong().toString() else d.toString()
                when (id) {
                    "zoom" -> "$text%"
                    "player" -> "$text×"
                    else -> text
                }
            }
            else -> ""
        }
        LinkStateMetric(id = id, label = fallbackLabel, value = valueText)
    }
    val at = if (obj.has("at") && !obj.isNull("at")) obj.optLong("at", 0L).takeIf { it > 0L } else null
    return ReminderWebLinkState(
        at = at,
        isProtected = obj.optBoolean("protected", false),
        features = ordered,
        items = metrics,
    )
}

@Composable
private fun localizedStateFeatureLabel(id: String, fallback: String?): String {
    val resId = when (id) {
        "scroll" -> R.string.link_state_scroll
        "horizontal" -> R.string.link_state_horizontal
        "video" -> R.string.link_state_video
        "audio" -> R.string.link_state_audio
        "zoom" -> R.string.link_state_zoom
        "player" -> R.string.link_state_player
        "selection" -> R.string.link_state_selection
        "caret" -> R.string.link_state_caret
        "form" -> R.string.link_state_form
        "search" -> R.string.link_state_search
        "filters" -> R.string.link_state_filters
        "sort" -> R.string.link_state_sort
        "pagination" -> R.string.link_state_pagination
        "details" -> R.string.link_state_details
        "webTabs" -> R.string.link_state_web_tabs
        "webSidebar" -> R.string.link_state_web_sidebar
        "password" -> R.string.link_state_password
        "card" -> R.string.link_state_card
        "cvv" -> R.string.link_state_cvv
        "offline" -> R.string.link_state_offline
        "selectedText" -> R.string.link_state_selected_text
        "highlight" -> R.string.link_state_highlight
        "code" -> R.string.link_state_code
        "links" -> R.string.link_state_links
        "tables" -> R.string.link_state_tables
        "images" -> R.string.link_state_images
        "captureView" -> R.string.link_state_capture_view
        "capturePage" -> R.string.link_state_capture_page
        else -> 0
    }
    return if (resId != 0) stringResource(resId) else fallback?.takeIf { it.isNotBlank() } ?: id
}

private fun stateFeatureIconName(id: String): String = when (id) {
    "scroll" -> "line.3.horizontal"
    "horizontal" -> "arrow.left.and.right"
    "video" -> "play.circle"
    "audio" -> "headphones"
    "zoom" -> "magnifyingglass"
    "player" -> "gearshape"
    "selection" -> "text.badge.plus"
    "caret" -> "pencil"
    "form" -> "list.bullet"
    "search" -> "magnifyingglass"
    "filters" -> "line.3.horizontal.decrease"
    "sort" -> "arrow.up.arrow.down"
    "pagination" -> "doc.on.doc"
    "details" -> "chevron.down"
    "webTabs" -> "doc.on.doc"
    "webSidebar" -> "sidebar.left"
    "password" -> "key.fill"
    "card" -> "creditcard.fill"
    "cvv" -> "key.fill"
    "offline" -> "book.fill"
    "selectedText" -> "doc.fill"
    "highlight" -> "pencil"
    "code" -> "chevron.left.forwardslash.chevron.right"
    "links" -> "link"
    "tables" -> "tablecells"
    "images" -> "photo"
    "captureView", "capturePage" -> "camera"
    else -> "bookmark.fill"
}

@Composable
internal fun ReminderWebLinksPillRow(
    links: List<ReminderWebLink>,
    modifier: Modifier = Modifier,
) {
    if (links.isEmpty()) return
    val colors = LocalGlassColors.current
    val chipBg = if (colors.isDark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
    val first = links.first()
    val host = remember(first.url) { extractUrlHostLabel(first.url).ifBlank { first.url } }
    val extra = links.size - 1
    var activeSheetUrl by remember(links) { mutableStateOf<String?>(null) }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f, fill = false)
                .calendarChip(chipBg, ContinuousRoundedRectangle(12.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { activeSheetUrl = first.url }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReminderWebsiteIcon(first.url)
            Spacer(Modifier.width(6.dp))
            Text(
                text = host,
                fontSize = 14.sp,
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (extra > 0) {
            Box(
                modifier = Modifier
                    .calendarChip(chipBg, ContinuousRoundedRectangle(12.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { activeSheetUrl = first.url }
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+$extra",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.content,
                    maxLines = 1,
                )
            }
        }
    }

    LinksAndStateSheet(
        visible = activeSheetUrl != null,
        links = links,
        initialSelectedUrl = activeSheetUrl,
        editable = false,
        onDismiss = { activeSheetUrl = null },
        onLinksChange = {},
    )
}

@Composable
internal fun ReminderWebLinksEditorBlock(
    links: List<ReminderWebLink>,
    editable: Boolean,
    pendingUrl: TextFieldValue,
    onPendingUrlChange: (TextFieldValue) -> Unit,
    onLinksChange: (List<ReminderWebLink>) -> Unit,
    onOpenSheet: (String) -> Unit,
    urlFocusRequester: FocusRequester = remember { FocusRequester() },
    onPendingFocusChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val accentBlue = NewReminderPalette.accentBlue()
    val placeholderText = NewReminderPalette.placeholderText()
    val secondaryText = NewReminderPalette.secondaryText()
    val separatorColor = NewReminderPalette.separatorColor()
    val scope = rememberCoroutineScope()
    val invalidMsg = stringResource(R.string.error_invalid_url)
    val duplicateMsg = stringResource(R.string.error_duplicate_url)

    // Auto-fetch missing webpage titles for existing links
    LaunchedEffect(links) {
        links.forEach { link ->
            if (link.title.isBlank()) {
                val fetched = FaviconRepository.fetchTitle(link.url)
                if (!fetched.isNullOrBlank()) {
                    val updated = links.map {
                        if (it.url == link.url && it.title.isBlank()) it.copy(title = fetched) else it
                    }
                    if (updated != links) onLinksChange(updated)
                }
            }
        }
    }

    fun tryCommitPending(): Boolean {
        val raw = pendingUrl.text.trim()
        if (raw.isEmpty()) return true
        val norm = normalizeWebUrl(raw)
        if (norm == null) {
            Toast.makeText(context, invalidMsg, Toast.LENGTH_SHORT).show()
            return false
        }
        if (links.any { normalizeWebUrl(it.url) == norm }) {
            Toast.makeText(context, duplicateMsg, Toast.LENGTH_SHORT).show()
            return false
        }
        val added = ReminderWebLink(url = norm)
        val nextList = listOf(added)
        onLinksChange(nextList)
        onPendingUrlChange(TextFieldValue(""))
        scope.launch {
            val fetched = FaviconRepository.fetchTitle(norm)
            if (!fetched.isNullOrBlank()) {
                onLinksChange(nextList.map { if (it.url == norm && it.title.isBlank()) it.copy(title = fetched) else it })
            }
        }
        return true
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        links.forEachIndexed { index, link ->
            val state = remember(link.stateJson) { link.parsedState() }
            val savedCount = state?.features?.size ?: 0
            val hostLabel = remember(link.url) { extractUrlHostLabel(link.url).ifBlank { link.url } }
            val displayTitle = link.title.ifBlank { hostLabel }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .glasmioGroupedListSeparator(separatorColor, visible = index > 0, horizontalInset = 20.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        if (editable && pendingUrl.text.isNotBlank()) tryCommitPending()
                        onOpenSheet(link.url)
                    }
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReminderWebsiteIcon(link.url)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = displayTitle,
                    fontSize = 15.sp,
                    color = colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (savedCount > 0) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = pluralStringResource(R.plurals.links_saved_count, savedCount, savedCount),
                        fontSize = 13.sp,
                        color = secondaryText,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(6.dp))
                SfIcon(
                    systemName = "chevron.forward",
                    contentDescription = null,
                    tint = secondaryText.copy(alpha = 0.7f),
                    size = 13.dp,
                )
            }
        }

        if (editable && links.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .glasmioGroupedListSeparator(separatorColor, visible = links.isNotEmpty(), horizontalInset = 20.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { urlFocusRequester.requestFocus() }
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (pendingUrl.text.isEmpty()) {
                    Text(
                        text = stringResource(R.string.hint_add_new_url),
                        fontSize = 16.sp,
                        color = placeholderText,
                    )
                }
                GlasmioEditableText(
                    value = pendingUrl,
                    onValueChange = onPendingUrlChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(urlFocusRequester)
                        .onFocusChanged { focusState ->
                            onPendingFocusChange(focusState.isFocused)
                            if (!focusState.isFocused && pendingUrl.text.isNotBlank()) {
                                tryCommitPending()
                            }
                        },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontSize = 16.sp,
                        color = colors.content,
                    ),
                    cursorBrush = SolidColor(accentBlue),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { tryCommitPending() }),
                )
            }
        }
    }
}

@Composable
internal fun LinksAndStateSheet(
    visible: Boolean,
    links: List<ReminderWebLink>,
    initialSelectedUrl: String?,
    editable: Boolean,
    onDismiss: () -> Unit,
    onLinksChange: (List<ReminderWebLink>) -> Unit,
) {
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val blurDistPx = with(density) { 24.dp.toPx() }
    val blurProgress by remember(scrollState, blurDistPx) {
        derivedStateOf { (scrollState.value / blurDistPx).coerceIn(0f, 1f) }
    }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    GlasmioBottomSheet(
        visible = visible,
        onDismissRequest = {
            focusManager.clearFocus(force = true)
            keyboard?.hide()
            onDismiss()
        },
        sheetState = sheetState,
        title = stringResource(R.string.links_and_state_title),
        topBarBlurProgress = blurProgress,
        showGrabber = false,
        topBar = {
            GlasmioSheetTopToolbar(
                title = stringResource(R.string.links_and_state_title),
                collapseProgress = blurProgress,
                navigation = {
                    GlasmioSheetToolbarButton(
                        onClick = {
                            focusManager.clearFocus(force = true)
                            keyboard?.hide()
                            onDismiss()
                        },
                    ) {
                        SfIcon("xmark", stringResource(R.string.action_close))
                    }
                },
            )
        },
    ) {
        val safePadding = LocalGlasmioSheetContentPadding.current
        val cardShape = remember { ContinuousRoundedRectangle(22.dp) }
        val colors = LocalGlassColors.current
        val accentBlue = NewReminderPalette.accentBlue()
        val secondaryText = NewReminderPalette.secondaryText()
        val separatorColor = NewReminderPalette.separatorColor()
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val invalidMsg = stringResource(R.string.error_invalid_url)
        val duplicateMsg = stringResource(R.string.error_duplicate_url)

        var expandedUrls by remember(visible, initialSelectedUrl) {
            val target = initialSelectedUrl ?: links.firstOrNull()?.url
            mutableStateOf(if (target != null) setOf(target) else emptySet())
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .imePadding()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = safePadding.calculateTopPadding() + 8.dp,
                    bottom = safePadding.calculateBottomPadding() + 28.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            links.forEach { link ->
                val isOpen = link.url in expandedUrls
                val state = remember(link.stateJson) { link.parsedState() }
                val hostLabel = remember(link.url) { extractUrlHostLabel(link.url).ifBlank { link.url } }
                val displayTitle = link.title.ifBlank { hostLabel }
                val chevronRotation by animateFloatAsState(
                    targetValue = if (isOpen) 90f else 0f,
                    animationSpec = tween(200),
                    label = "linkCardChevron",
                )

                GlasmioGroupedList(
                    modifier = Modifier
                        .fillMaxWidth()
                        .cardClip(cardShape)
                        .glasmioGroupedListBackground(cardShape)
                        .animateContentSize(spring(dampingRatio = 0.88f, stiffness = 380f)),
                    framed = false,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                expandedUrls = if (isOpen) expandedUrls - link.url else expandedUrls + link.url
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ReminderWebsiteIcon(link.url)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayTitle,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.content,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (state != null && state.items.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                LinkStateCompactRow(items = state.items, tint = secondaryText)
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        SfIcon(
                            systemName = "chevron.forward",
                            contentDescription = null,
                            tint = secondaryText.copy(alpha = 0.7f),
                            size = 13.dp,
                            modifier = Modifier.graphicsLayer { rotationZ = chevronRotation },
                        )
                    }

                    AnimatedVisibility(
                        visible = isOpen,
                        enter = expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(140)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                        ) {
                            Text(
                                text = link.url,
                                fontSize = 14.sp,
                                color = accentBlue,
                                textDecoration = TextDecoration.Underline,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) { openReminderUrl(context, link.url) },
                            )

                            if (state != null && state.items.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                if (state.at != null) {
                                    val dateStr = remember(state.at) {
                                        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(state.at))
                                    }
                                    Text(text = dateStr, fontSize = 12.sp, color = secondaryText)
                                    Spacer(Modifier.height(6.dp))
                                }
                                if (state.isProtected) {
                                    Text(
                                        text = stringResource(R.string.label_protected_page_state),
                                        fontSize = 12.sp,
                                        color = secondaryText,
                                    )
                                    Spacer(Modifier.height(6.dp))
                                }
                                LinkStateMetricsList(items = state.items, tint = secondaryText)
                            }

                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.reminder_open_url),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = accentBlue,
                                modifier = Modifier
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) { openReminderUrl(context, link.url) }
                                    .padding(vertical = 4.dp),
                            )

                            if (editable) {
                                Spacer(Modifier.height(8.dp))
                                HorizontalDivider(thickness = 0.75.dp, color = separatorColor)
                                Spacer(Modifier.height(8.dp))

                                var editUrl by remember(link.url) {
                                    mutableStateOf(TextFieldValue(link.url, TextRange(link.url.length)))
                                }
                                fun commitEditUrl() {
                                    val raw = editUrl.text.trim()
                                    if (raw == link.url) return
                                    val norm = normalizeWebUrl(raw)
                                    if (norm == null) {
                                        Toast.makeText(context, invalidMsg, Toast.LENGTH_SHORT).show()
                                        editUrl = TextFieldValue(link.url, TextRange(link.url.length))
                                        return
                                    }
                                    if (links.any { it !== link && normalizeWebUrl(it.url) == norm }) {
                                        Toast.makeText(context, duplicateMsg, Toast.LENGTH_SHORT).show()
                                        editUrl = TextFieldValue(link.url, TextRange(link.url.length))
                                        return
                                    }
                                    val next = links.map {
                                        if (it.url == link.url) ReminderWebLink(url = norm) else it
                                    }
                                    expandedUrls = (expandedUrls - link.url) + norm
                                    onLinksChange(next)
                                    scope.launch {
                                        val fetched = FaviconRepository.fetchTitle(norm)
                                        if (!fetched.isNullOrBlank()) {
                                            onLinksChange(next.map { if (it.url == norm && it.title.isBlank()) it.copy(title = fetched) else it })
                                        }
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                ) {
                                    if (editUrl.text.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.hint_url),
                                            fontSize = 14.sp,
                                            color = secondaryText,
                                        )
                                    }
                                    GlasmioEditableText(
                                        value = editUrl,
                                        onValueChange = { editUrl = it },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged { if (!it.isFocused) commitEditUrl() },
                                        singleLine = true,
                                        textStyle = TextStyle(fontSize = 14.sp, color = secondaryText),
                                        cursorBrush = SolidColor(accentBlue),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Uri,
                                            imeAction = ImeAction.Done,
                                        ),
                                        keyboardActions = KeyboardActions(onDone = {
                                            commitEditUrl()
                                            focusManager.clearFocus()
                                            keyboard?.hide()
                                        }),
                                    )
                                }

                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.action_remove_url),
                                    fontSize = 13.sp,
                                    color = Color(0xFFFF3B30),
                                    modifier = Modifier
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) {
                                            val remaining = links.filterNot { it.url == link.url }
                                            onLinksChange(remaining)
                                            if (remaining.isEmpty()) onDismiss()
                                        }
                                        .padding(vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkStateCompactRow(items: List<LinkStateMetric>, tint: Color) {
    val detailed = items.filter { it.value.isNotEmpty() }.take(2)
    val others = items.filterNot { it in detailed }.take(4)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        detailed.forEach { item ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SfIcon(stateFeatureIconName(item.id), contentDescription = null, tint = tint, size = 12.dp)
                Text(text = item.value, fontSize = 12.sp, color = tint, maxLines = 1)
            }
        }
        if (others.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                others.forEach { item ->
                    SfIcon(stateFeatureIconName(item.id), contentDescription = null, tint = tint.copy(alpha = 0.8f), size = 12.dp)
                }
            }
        }
    }
}

@Composable
private fun LinkStateMetricsList(items: List<LinkStateMetric>, tint: Color) {
    var showMore by remember(items) { mutableStateOf(false) }
    val primary = items.take(3)
    val extra = items.drop(3)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        primary.forEach { item -> LinkStateMetricRow(item, tint) }
        if (extra.isNotEmpty()) {
            Text(
                text = stringResource(R.string.label_more_page_state),
                fontSize = 13.sp,
                color = tint,
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { showMore = !showMore }
                    .padding(vertical = 2.dp),
            )
            if (showMore) {
                extra.forEach { item -> LinkStateMetricRow(item, tint) }
            }
        }
    }
}

@Composable
private fun LinkStateMetricRow(item: LinkStateMetric, tint: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SfIcon(stateFeatureIconName(item.id), contentDescription = null, tint = tint, size = 13.dp)
        Spacer(Modifier.width(8.dp))
        Text(
            text = localizedStateFeatureLabel(item.id, item.label),
            fontSize = 13.sp,
            color = tint,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (item.value.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = item.value,
                fontSize = 13.sp,
                color = tint,
                maxLines = 1,
            )
        }
    }
}
