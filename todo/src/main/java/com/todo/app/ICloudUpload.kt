package com.todo.app

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import uniffi.quince_mobile.Account
import uniffi.quince_mobile.REdit
import java.io.File
import java.util.UUID

internal enum class CloudField {
    List, Group, Smart, Name, Icon, Color, Type, Section, Order, Pin, New, Edit, Done, Delete,
    Tag, Link, Repeat, Early, Location, Message, Urgent, Image, RemoveImage, Recover, Purge, Confirm
}

internal data class UploadStep(
    val phase: Int,
    val id: String,
    val field: CloudField,
    val row: ICloudPendingRow,
    val key: String,
    val value: String,
    val apply: () -> Unit,
)

// A journal batch can outlive several user edits. Compare with the last acknowledged
// values, including when the user changed a field back to the original journal value.
@Serializable
internal data class CloudEditSnapshot(
    val title: String,
    val notes: String,
    val flagged: Boolean,
    val priority: Int,
    val dueAt: Long?,
    val dateEnabled: Boolean,
    val timeEnabled: Boolean,
    val timeZoneId: String?,
    val parent: String?,
    val listId: String,
) {
    fun encode(): String = Json.encodeToString(serializer(), this)

    companion object {
        fun of(entry: ICloudRemindersController.FlatEntry): CloudEditSnapshot = with(entry.reminder) {
            CloudEditSnapshot(title, notes, flagged, priority, dueAt, dateEnabled, timeEnabled, timeZoneId,
                entry.parentLocalId ?: entry.parentGuid?.let { ICLOUD_ID_PREFIX + it }, entry.listId)
        }

        fun baseline(
            old: ICloudRemindersController.FlatEntry?,
            current: ICloudRemindersController.FlatEntry,
            editReceipt: String?,
            createdTitle: String?,
        ): CloudEditSnapshot {
            // Older app versions used a non-reversible list string for the Edit receipt.
            if (editReceipt?.startsWith("{") == true) {
                runCatching { Json.decodeFromString(serializer(), editReceipt) }.getOrNull()?.let { return it }
            }
            if (old != null) return of(old)
            // Creation already sets the due date, but not rich fields or parent placement.
            return of(current).copy(title = createdTitle ?: current.reminder.title,
                notes = "", flagged = false, priority = 0, timeZoneId = null, parent = null)
        }
    }
}

internal fun openOrderIds(reminders: List<ListReminder>): List<String> = buildList {
    for (r in reminders) {
        if (!r.completed) {
            add(r.id)
            for (s in r.subtasks) {
                if (!s.completed) add(s.id)
            }
        }
    }
}

internal fun <T> reordered(before: List<T>, after: List<T>): Boolean {
    val common = before.toSet().intersect(after.toSet())
    return before.filter { it in common } != after.filter { it in common }
}

internal fun <T> insertedBeforeExisting(before: List<T>, after: List<T>): Boolean {
    if (before.isEmpty()) return false
    val prior = before.toSet()
    val firstNew = after.indexOfFirst { it !in prior }
    return firstNew in 0 until after.lastIndex && after.drop(firstNew + 1).any { it in prior }
}

/** Only an exact cache hit or an upload receipt for this reminder identifies a deletion.
 * Throwing here leaves the step unacknowledged in the journal. Never guess by list position.
 */
internal fun removeCloudImage(
    candidates: List<String>,
    receipt: String?,
    missing: () -> String,
    remove: (String) -> Unit,
) {
    val matches = candidates.distinct()
    val id = when (matches.size) {
        0 -> receipt
        1 -> matches.single()
        else -> null
    }
    check(id != null && id.startsWith("Attachment/") && id.substringAfter('/').isNotBlank(), missing)
    remove(id)
}

/** Upload-only mode keeps the original filename, even after a batch is acknowledged. */
internal class ICloudImageIndex(context: Context, private val account: String) {
    private val store = context.applicationContext.getSharedPreferences("icloud_image_ids", Context.MODE_PRIVATE)
    private fun key(owner: String, path: String) = org.json.JSONArray(listOf(account, owner, path)).toString()
    fun lookup(owner: String, path: String): String? = store.getString(key(owner, path), null)
    fun remember(owner: String, path: String, attachment: String) {
        check(store.edit().putString(key(owner, path), attachment).commit())
    }
    fun forget(owner: String, path: String) {
        store.edit().remove(key(owner, path)).apply()
    }
}

internal fun homePinSequence(
    pins: List<String>,
    smartPrefs: List<SmartListPreference>,
    builtInSmartGuids: Map<String, String>,
    validListIds: Set<String>,
): List<String> = buildList {
    val seen = mutableSetOf<String>()
    fun addListId(id: String) {
        if (id in validListIds && seen.add(id)) add(id)
    }
    for (pref in smartPrefs) {
        if (!pref.isVisible) continue
        if (pref.id.startsWith("pinned:")) {
            addListId(pref.id.removePrefix("pinned:"))
        } else {
            val guid = builtInSmartGuids[pref.id] ?: continue
            val icloudId = ICLOUD_ID_PREFIX + guid
            if (seen.add(icloudId)) add(icloudId)
        }
    }
    for (pinId in pins) addListId(pinId)
}

internal fun computePinnedHintOrder(
    oldSmartPrefs: List<SmartListPreference>,
    newSmartPrefs: List<SmartListPreference>,
    oldPins: List<String>,
    newPins: List<String>,
    builtInSmartGuids: Map<String, String>,
    hintAliases: Map<String, String>,
    existingHintOrder: List<String>,
    validListIds: Set<String>,
): List<String> {
    val kindToUuid = buildMap {
        for ((kind, uuid) in hintAliases) put(kind, uuid.uppercase())
        for ((kind, guid) in builtInSmartGuids) put(kind, guid.substringAfter('/').uppercase())
    }
    fun listUuid(id: String): String? =
        id.takeIf { it.startsWith(ICLOUD_ID_PREFIX) && it in validListIds }
            ?.removePrefix(ICLOUD_ID_PREFIX)
            ?.substringAfter('/')
            ?.uppercase()

    val oldVisibleListUuids = buildSet {
        for (p in oldSmartPrefs) if (p.isVisible && p.id.startsWith("pinned:")) listUuid(p.id.removePrefix("pinned:"))?.let(::add)
        for (id in oldPins) listUuid(id)?.let(::add)
    }
    val newVisibleListUuids = buildSet {
        for (p in newSmartPrefs) if (p.isVisible && p.id.startsWith("pinned:")) listUuid(p.id.removePrefix("pinned:"))?.let(::add)
        for (id in newPins) listUuid(id)?.let(::add)
    }
    val removedListUuids = oldVisibleListUuids - newVisibleListUuids
    val allKnownUuids = buildSet {
        addAll(kindToUuid.values)
        for (id in validListIds) listUuid(id)?.let(::add)
    }

    val out = mutableListOf<String>()
    val seen = mutableSetOf<String>()
    fun append(uuid: String?) {
        if (!uuid.isNullOrBlank() && seen.add(uuid)) out += uuid
    }
    for (pref in newSmartPrefs) {
        if (!pref.isVisible) continue
        if (pref.id.startsWith("pinned:")) {
            append(listUuid(pref.id.removePrefix("pinned:")))
        } else {
            append(kindToUuid[pref.id])
        }
    }
    for (pinId in newPins) append(listUuid(pinId))
    val hiddenBuiltIns = mutableListOf<String>()
    val unmappedTail = mutableListOf<String>()
    // Keep hidden built-in SmartLists (e.g. Assigned) right after the visible built-ins and
    // keep any unmapped UUIDs at the tail so we never drop Apple's internal entries.
    for (uuid in existingHintOrder.map { it.uppercase() }) {
        if (uuid in removedListUuids || uuid in seen) continue
        if (uuid in kindToUuid.values) {
            if (seen.add(uuid)) hiddenBuiltIns += uuid
        } else if (uuid !in allKnownUuids) {
            if (seen.add(uuid)) unmappedTail += uuid
        }
    }
    val builtInUuids = kindToUuid.values.toSet()
    var insertAt = out.size
    while (insertAt > 0 && out[insertAt - 1] !in builtInUuids) insertAt--
    out.addAll(insertAt, hiddenBuiltIns)
    out.addAll(unmappedTail)
    return out
}

/** 0 creates containers, 1 fills the native outbox, 2 writes dependent details after delivery. */
internal class ICloudUpload(
    private val context: Context,
    private val acc: Account,
    val batch: CloudChangeSet,
    val receipts: ICloudReceipts,
    private val imageIndex: ICloudImageIndex,
    private val builtInSmartGuids: Map<String, String> = emptyMap(),
    private val hintAliases: Map<String, String> = emptyMap(),
    private val hasPinnedHint: Boolean = false,
    private val existingHintOrder: List<String> = emptyList(),
) {
    val steps = mutableListOf<UploadStep>()
    private val labels = context.resources.getStringArray(R.array.icloud_change_fields)
    private val bridge = ICloudRemindersController

    private fun add(phase: Int, title: String, id: String, field: CloudField, value: Any?,
                    suffix: String = "", apply: () -> Unit) {
        val key = "ok/$id/$field/$suffix"
        val encoded = value.toString()
        if (receipts.get(key) != encoded) {
            steps.add(UploadStep(phase, id, field, ICloudPendingRow(title, labels[field.ordinal]), key, encoded, apply))
        }
    }

    private fun guid(id: String) = receipts.resolve(id)
    private fun name(id: String, kind: String) = receipts.get("name/$id") ?: "$kind/${UUID.randomUUID().toString().uppercase()}"
        .also { receipts.put("name/$id", it) }

    fun plan() {
        val before = batch.before.associateBy { it.id }
        val candidates = batch.after.filter { !it.id.startsWith(ICLOUD_ID_PREFIX) && it.id !in before }.toSet()
        // Existing local lists present in baseline are never silently promoted; newly created lists are uploaded.
        val lists = batch.after.filter { it.id.startsWith(ICLOUD_ID_PREFIX) || it in candidates }
        val now = lists.associateBy { it.id }
        val previous = before.filterKeys { it.startsWith(ICLOUD_ID_PREFIX) }
        for (l in lists.sortedBy { if (it.isGroup) 0 else if (it.listType == UserListType.SmartList) 2 else 1 }) {
            val old = previous[l.id]
            val id = l.id
            val title = l.name
            val emblem = chronoIconToAppleEmblem(l.icon)
            val color = nearestAppleListColorName(l.color)
            if (l.isGroup) {
                if (old?.name != title) add(0,title,id,CloudField.Group,title) {
                    val g = if (old == null) name(id,"List") else guid(id)
                    acc.reminderGroupSave(g,title)
                    receipts.put("id/$id",g)
                }
                continue
            }
            val isSmartRecord = old?.listType == UserListType.SmartList ||
                id.startsWith("${ICLOUD_ID_PREFIX}SmartList/") ||
                receipts.get("id/$id")?.startsWith("SmartList/") == true
            if (isSmartRecord && l.listType != UserListType.SmartList) {
                continue
            }
            if (l.listType == UserListType.SmartList) {
                val sorting = chronoSortingToApple(l.sort, l.ascending)
                val sortChanged = (old != null && (old.sort != l.sort || old.ascending != l.ascending)) ||
                    (old == null && (l.sort != "manual" || !l.ascending))
                if (old == null || old.smartFilters != l.smartFilters || old.name != title || old.color != l.color || old.icon != l.icon || sortChanged) {
                    add(0,title,id,CloudField.Smart,listOf(title,color,emblem,l.smartFilters,sorting)) {
                        val g = if (old == null) name(id,"SmartList") else guid(id)
                        val original = acc.reminderSmartLists().find { it.guid == g }
                        val filter = original?.filter?.takeIf { old?.smartFilters == l.smartFilters }
                            ?: (l.smartFilters ?: SmartListFiltersState()).appleFilter { refId ->
                                if (refId.startsWith(ICLOUD_ID_PREFIX)) refId.removePrefix(ICLOUD_ID_PREFIX) else receipts.get("id/$refId")
                            }
                        val saved = acc.reminderSmartListSave(
                            g,
                            title,
                            filter,
                            color,
                            emblem ?: original?.emblem,
                            sorting.takeIf { sortChanged },
                        )
                        receipts.put("id/$id",saved)
                    }
                }
                continue
            }
            if (old == null && receipts.get("id/$id") == null) add(0,title,id,CloudField.List,title) {
                val created = acc.reminderListCreateFast(title,color,emblem,l.listType == UserListType.Groceries)
                check(created.isNotBlank())
                receipts.put("id/$id",created)
                receipts.put("ok/$id/${CloudField.Name}/",title)
                receipts.put("ok/$id/${CloudField.Color}/",color)
                receipts.put("ok/$id/${CloudField.Icon}/",emblem.toString())
            }
            if (old != null || receipts.get("id/$id") != null) {
                if (old?.name != title) add(0,title,id,CloudField.Name,title) { acc.reminderListRename(guid(id),title) }
                if (old?.color != l.color) add(0,title,id,CloudField.Color,color) { acc.reminderListColour(guid(id),color) }
                if (old?.icon != l.icon && emblem != null) add(0,title,id,CloudField.Icon,emblem) { acc.reminderListEmblem(guid(id),emblem) }
            }
            if (old != null && old.listType != l.listType && !isSmartRecord && l.listType != UserListType.SmartList) add(0,title,id,CloudField.Type,l.listType) {
                acc.reminderListGrocery(guid(id),l.listType == UserListType.Groceries)
            }
            if (old?.parentGroupId != l.parentGroupId) add(0,title,id,CloudField.Group,l.parentGroupId) {
                acc.reminderPlacement(guid(id),l.parentGroupId?.let(::guid),null)
            }
            if ((old != null && (old.sort != l.sort || old.ascending != l.ascending)) ||
                (old == null && (l.sort != "manual" || !l.ascending))
            ) {
                val sorting = chronoSortingToApple(l.sort,l.ascending)
                add(0,title,id,CloudField.Order,sorting,"sort") { acc.reminderListSort(guid(id),sorting) }
            }
            val oldOrdered = openOrderIds(old?.reminders.orEmpty())
            val ordered = openOrderIds(l.reminders)
            if (l.sort == "manual" && (reordered(oldOrdered, ordered) || insertedBeforeExisting(oldOrdered, ordered) || (old == null && ordered.size >= 2))) {
                add(2,title,id,CloudField.Order,ordered) { acc.reminderListOrder(guid(id),ordered.map(::guid)) }
            }
            val prior = old?.sections.orEmpty().associateBy { it.id }
            for (section in l.sections) {
                val sid = section.id
                if (prior[sid]?.title != section.title) add(0,section.title,sid,CloudField.Section,section.title) {
                    if (sid.startsWith(ICLOUD_ID_PREFIX) || receipts.get("id/$sid") != null) acc.reminderSectionRename(guid(sid),section.title)
                    else receipts.put("id/$sid",acc.reminderSectionCreate(guid(id),section.title).guid)
                }
            }
            for ((sid,section) in prior) if (l.sections.none { it.id == sid } && sid.startsWith(ICLOUD_ID_PREFIX)) {
                add(0,section.title,sid,CloudField.Delete,true) { acc.reminderSectionDelete(guid(id),guid(sid)) }
            }
            val order = l.sections.map { it.id }
            if (order.isNotEmpty() && (reordered(prior.keys.toList(), order) || insertedBeforeExisting(prior.keys.toList(), order))) {
                add(0,title,id,CloudField.Section,order) {
                    acc.reminderSectionsOrder(guid(id), order.map(::guid))
                }
            }
        }

        val oldItems = bridge.flattenICloudLists(previous)
        val newItems = bridge.flattenICloudLists(now)
        for ((id,entry) in oldItems) {
            if (id !in newItems && entry.listId in now && id.startsWith(ICLOUD_ID_PREFIX)) {
                add(1,entry.reminder.title,id,CloudField.Delete,true) { acc.reminderDelete(guid(id)) }
            }
        }
        // Pass 1a: emit all reminder creations before any edit/reparent step so newly created parents
        // always have receipts ready before subtasks reference them via parentLocalId.
        for ((id,e) in newItems) {
            val old = oldItems[id]
            val r = e.reminder
            val title = r.title
            if (old == null && id.startsWith(ICLOUD_ID_PREFIX)) continue // recovered by the separate trash journal
            if (e.listId.startsWith("${ICLOUD_ID_PREFIX}SmartList/")) continue
            if (old == null && receipts.get("id/$id") == null) add(1,title,id,CloudField.New,title) {
                receipts.put("id/$id",acc.reminderCreate(guid(e.listId),title,r.dueAt?.takeIf { r.dateEnabled }?.div(1000L),!r.timeEnabled))
            }
        }
        // Pass 1b: edits, completion toggles, section moves, and rich details.
        for ((id,e) in newItems) {
            val old = oldItems[id]
            val r = e.reminder
            val title = r.title
            if (old == null && id.startsWith(ICLOUD_ID_PREFIX)) continue // recovered by the separate trash journal
            if (e.listId.startsWith("${ICLOUD_ID_PREFIX}SmartList/")) continue
            val prev = CloudEditSnapshot.baseline(old, e, receipts.get("ok/$id/${CloudField.Edit}/"),
                if (old == null) receipts.get("ok/$id/${CloudField.New}/") else null)
            val next = CloudEditSnapshot.of(e)
            val parent = next.parent
            val dateChanged = prev.dueAt != r.dueAt || prev.timeEnabled != r.timeEnabled || prev.dateEnabled != r.dateEnabled
            val tzChanged = r.dateEnabled && r.timeEnabled && prev.timeZoneId != r.timeZoneId
            val sendDue = (dateChanged || tzChanged) && r.dateEnabled && r.dueAt != null
            val moved = prev.listId != e.listId
            val parentChanged = prev.parent != parent
            val changed = moved || parentChanged || dateChanged || tzChanged || prev.title != title || prev.notes != r.notes ||
                prev.flagged != r.flagged || prev.priority != r.priority
            if (changed) add(1,title,id,CloudField.Edit,next.encode()) {
                acc.reminderEdit(guid(id),REdit(
                    title = title.takeIf { prev.title != title },
                    notes = r.notes.takeIf { prev.notes != r.notes && it.isNotEmpty() },
                    clearNotes = prev.notes != r.notes && r.notes.isEmpty(),
                    dueAt = r.dueAt?.takeIf { sendDue }?.div(1000L),
                    allDay = (!r.timeEnabled).takeIf { sendDue },
                    clearDue = dateChanged && (!r.dateEnabled || r.dueAt == null),
                    timeZone = r.timeZoneId?.takeIf { tzChanged && it.isNotBlank() },
                    clearTimeZone = tzChanged && r.timeZoneId.isNullOrBlank(),
                    flagged = r.flagged.takeIf { it != prev.flagged },
                    priority = ICloudPriorityMapper.chronoToApple(r.priority).toLong().takeIf { prev.priority != r.priority },
                    listGuid = if (moved) guid(e.listId) else null,
                    parentGuid = parent?.takeIf { parentChanged }?.let(::guid),
                    clearParent = parentChanged && parent == null,
                ))
            }
            val original = old?.reminder ?: ListReminder(id=id,title=title,createdAt=0)
            val wasDone = receipts.get("ok/$id/${CloudField.Done}/")?.toBooleanStrictOrNull() ?: original.completed
            if (wasDone != r.completed) add(1,title,id,CloudField.Done,r.completed) { acc.reminderTick(guid(id),r.completed) }
            if (parent == null && original.sectionId != r.sectionId) add(2,title,id,CloudField.Section,r.sectionId) {
                acc.reminderSectionMove(guid(e.listId),guid(id),r.sectionId?.let(::guid))
            }
            details(original,r)
        }
        for ((id,l) in previous) if (id !in now) {
            add(if (l.isGroup) 2 else 1,l.name,id,CloudField.Delete,true) {
                when {
                    l.isGroup -> acc.reminderGroupSave(guid(id),null)
                    l.listType == UserListType.SmartList -> acc.reminderSmartListDelete(guid(id))
                    else -> acc.reminderListDelete(guid(id))
                }
            }
        }
        val pins = homePinSequence(batch.pins, batch.smartPrefs, builtInSmartGuids, now.keys)
        val oldPins = homePinSequence(batch.oldPins, batch.oldSmartPrefs, builtInSmartGuids, now.keys)
        if (pins != oldPins) {
            val builtInLabels = builtInSmartGuids.entries.associate { (kind, g) -> (ICLOUD_ID_PREFIX + g) to kind }
            val base = System.currentTimeMillis() - pins.size * 1000L
            for (id in (oldPins + pins).distinct()) {
                val index = pins.indexOf(id)
                val label = now[id]?.name ?: builtInLabels[id] ?: id.substringAfter('/')
                add(2, label, id, CloudField.Pin, index) {
                    acc.reminderPlacement(guid(id), null, if (index < 0) 0L else base + index * 1000L)
                }
            }
        }
        val smartPrefsChanged = batch.smartPrefs != batch.oldSmartPrefs || pins != oldPins
        if (hasPinnedHint && smartPrefsChanged) {
            val nextHintOrder = computePinnedHintOrder(
                oldSmartPrefs = batch.oldSmartPrefs,
                newSmartPrefs = batch.smartPrefs,
                oldPins = batch.oldPins,
                newPins = batch.pins,
                builtInSmartGuids = builtInSmartGuids,
                hintAliases = hintAliases,
                existingHintOrder = existingHintOrder,
                validListIds = now.keys,
            )
            if (nextHintOrder.isNotEmpty() && nextHintOrder != existingHintOrder.map { it.uppercase() }) {
                add(2, "Smart Lists", "pinned_order", CloudField.Order, nextHintOrder, "pinned_order") {
                    acc.reminderPinnedOrder(nextHintOrder)
                }
            }
        }
        val order = lists.map { it.id }.filter { it in previous }.distinct()
        if (order.size >= 2 && reordered(previous.keys.toList(),order)) {
            add(2,"My Lists","sidebar",CloudField.Order,order) {
                acc.reminderSidebarOrder(order.map { guid(it).substringAfter('/') })
            }
        }
        steps.sortBy { it.phase }
    }

    private fun details(prev: ListReminder, r: ListReminder) {
        val id = r.id
        val title = r.title
        fun tags(item: ListReminder) = item.tags.map { it.trim().removePrefix("#") }.filter { it.isNotBlank() }.toSet()
        val oldTags = tags(prev)
        val newTags = tags(r)
        for (tag in oldTags - newTags) add(2,title,id,CloudField.Tag,false,tag) { acc.reminderTagRemove(guid(id),tag) }
        for (tag in newTags - oldTags) add(2,title,id,CloudField.Tag,true,tag) { acc.reminderTagAdd(guid(id),tag) }
        if (prev.url.trim() != r.url.trim()) add(2,title,id,CloudField.Link,r.url.trim()) { acc.reminderUrlSet(guid(id),r.url.trim().ifBlank { null }) }
        if (prev.urgent != r.urgent) add(2,title,id,CloudField.Urgent,r.urgent) { acc.reminderUrgentSet(guid(id),r.urgent) }
        if (prev.repeatRule != r.repeatRule) add(2,title,id,CloudField.Repeat,r.repeatRule) {
            val m = chronoRepeatToApple(r.repeatRule)
            acc.reminderRepeatSet(guid(id),m?.freq,m?.interval ?: 1L,m?.endAt,m?.days.orEmpty(),r.repeatRule?.applePattern())
        }
        if (prev.earlyReminderMinutes != r.earlyReminderMinutes) add(2,title,id,CloudField.Early,r.earlyReminderMinutes) {
            acc.reminderEarlyAlertSet(guid(id),r.earlyReminderMinutes?.toLong())
        }
        fun place(x: ListReminder) = listOf(x.locationEnabled,x.locationName,x.locationPreset,x.locationLatitude,x.locationLongitude,x.locationTrigger)
        if (place(prev) != place(r)) add(2,title,id,CloudField.Location,place(r)) {
            val mode = when {
                !r.locationEnabled -> null
                r.locationPreset == ReminderLocationPreset.GettingIn -> "vehicle_in"
                r.locationPreset == ReminderLocationPreset.GettingOut -> "vehicle_out"
                else -> "location"
            }
            val coords = if (mode != "location") null else if (r.locationLatitude != null && r.locationLongitude != null)
                r.locationLatitude to r.locationLongitude else checkNotNull(bridge.geocodeLocation(context,r.locationName)) { "Missing coordinates" }
            acc.reminderPlaceSet(guid(id),mode,r.locationName.ifBlank { null },r.locationTrigger == LocationTriggerType.Leaving,coords?.first,coords?.second)
        }
        if (prev.whenMessagingEnabled != r.whenMessagingEnabled || prev.messagingContactName != r.messagingContactName) {
            val handle = r.messagingContactName.trim().takeIf { r.whenMessagingEnabled && it.isNotBlank() }
            add(2,title,id,CloudField.Message,handle) { acc.reminderMessagingSet(guid(id),handle) }
        }
        val oldImages = prev.imageUris.toSet()
        val newImages = r.imageUris.toSet()
        for (path in oldImages - newImages) {
            add(2,title,id,CloudField.RemoveImage,path,path) {
                val owner = guid(id)
                val matches = acc.reminderDetail(owner).images.filter {
                    bridge.attachmentCacheFile(context, it).absolutePath == path
                }
                val receiptKey = "image/$id/$path"
                val receipt = receipts.get(receiptKey) ?: imageIndex.lookup(owner, path)
                removeCloudImage(matches, receipt, { context.getString(R.string.icloud_image_id_missing) }) { attachment ->
                    // Keep the identifier even if the unlink succeeded but the second request failed.
                    receipts.put(receiptKey, attachment)
                    acc.reminderImageRemove(owner, attachment)
                    imageIndex.forget(owner, path)
                }
            }
        }
        for (path in newImages - oldImages) {
            add(2,title,id,CloudField.Image,path,path) {
                check(File(path).length() > 0L) { "Missing image" }
                val meta = bridge.readImageMeta(path)
                val owner = guid(id)
                val receiptKey = "image/$id/$path"
                val attachment = receipts.get(receiptKey) ?: acc.reminderImageUpload(
                    owner, path, meta.uploadFileName, meta.uti, meta.width.toLong(), meta.height.toLong(),
                ).also { receipts.put(receiptKey, it) }
                imageIndex.remember(owner, path, attachment)
                runCatching { File(path).copyTo(bridge.attachmentCacheFile(context,attachment),overwrite=true) }
            }
        }
    }
}
