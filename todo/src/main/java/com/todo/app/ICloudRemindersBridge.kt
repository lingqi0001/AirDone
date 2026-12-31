package com.todo.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import uniffi.quince_mobile.Account
import uniffi.quince_mobile.AccountInterface
import uniffi.quince_mobile.EngineException
import uniffi.quince_mobile.RDeletedItem
import uniffi.quince_mobile.RDetail
import uniffi.quince_mobile.RGroup
import uniffi.quince_mobile.RItem
import uniffi.quince_mobile.RList
import uniffi.quince_mobile.RSection
import uniffi.quince_mobile.RSmartList
import uniffi.quince_mobile.RView
import uniffi.quince_mobile.SecretStore
import uniffi.quince_mobile.SignIn
import uniffi.quince_mobile.start as startQuinceEngine
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal enum class ICloudSyncMode(val key: String) {
    Bidirectional("bidirectional"),
    DownloadOnly("download"),
    UploadOnly("upload");

    val allowsUpload: Boolean get() = this != DownloadOnly

    companion object {
        fun of(raw: String?): ICloudSyncMode =
            entries.firstOrNull { it.key == raw } ?: Bidirectional
    }
}

// A failed native read must abort the pass before any snapshot or receipt is committed.
// A successful empty result, on the other hand, reflects an intentional remote removal.
internal fun AccountInterface.requiredReminderDetails(): Map<String, RDetail> =
    reminderDetailsAll().associateBy { it.guid }

internal enum class ICloudMergeStrategy {
    MergeWithLocal,
    ReplaceFromICloud,
}

internal data class ICloudAccount(
    val email: String,
    val accountTag: String? = null,
)

internal data class ICloudListSummary(
    val id: String,
    val name: String,
    val colorArgb: Int,
    val count: Int,
)

internal data class ICloudPreviewSummary(
    val listCount: Int,
    val reminderCount: Int,
    val lists: List<ICloudListSummary> = emptyList(),
)

internal sealed interface ICloudSyncStatus {
    data object Idle : ICloudSyncStatus
    data object Pending : ICloudSyncStatus
    data class Syncing(val done: Int = 0, val total: Int = 0, val cleaning: Boolean = false) : ICloudSyncStatus
    data object AdpBlocked : ICloudSyncStatus
    data class Error(val message: String) : ICloudSyncStatus
}

internal sealed interface ICloudAuthResult {
    data class NeedsTwoFactor(val sessionHandle: String) : ICloudAuthResult
    data class Authenticated(val account: ICloudAccount, val preview: ICloudPreviewSummary) : ICloudAuthResult
    data object AdpBlocked : ICloudAuthResult
    data class Failed(val message: String) : ICloudAuthResult
}

internal data class ICloudSyncResult(
    val listCount: Int,
    val reminderCount: Int,
    val waiting: Int,
    val refused: List<String>,
    val paused: Boolean,
    val lists: List<RList>,
    val openItems: List<RItem>,
    val completedItems: List<RItem>,
    val detailsByGuid: Map<String, RDetail> = emptyMap(),
    val imagePathsByAttachmentGuid: Map<String, String> = emptyMap(),
    val sectionsByListGuid: Map<String, List<RSection>> = emptyMap(),
    val groups: List<RGroup> = emptyList(),
    val urgentGuids: Set<String> = emptySet(),
    val unknownUrgentGuids: Set<String> = emptySet(),
    val deletedItems: List<RDeletedItem> = emptyList(),
    val sidebarRaw: String = "{}",
    val smartLists: List<RSmartList> = emptyList(),
    val unsentRaw: List<String> = emptyList(),
)

internal fun RDeletedItem.toLocalDeletedReminder(
    existingLocal: DeletedReminder? = null,
    detailsByGuid: Map<String, RDetail> = emptyMap(),
    imagePathsByAttachmentGuid: Map<String, String> = emptyMap(),
    urgentGuids: Set<String> = emptySet(),
    subtasks: List<ReminderSubtask> = emptyList(),
): DeletedReminder {
    val dueMs = dueAt?.times(1000L)
    val completedMs = completedAt?.takeIf { it > 0L }?.times(1000L)
    val deletedMs = deletedAt * 1000L
    val localRem = existingLocal?.reminder
    val detail = detailsByGuid[guid]
    val imagePaths = detail?.images.orEmpty().mapNotNull { imagePathsByAttachmentGuid[it] }
    val locKind = detail?.locationKind
    val isVehicle = locKind == "Vehicle"
    val locTitle = detail?.locationTitle.orEmpty()
    val hasLoc = isVehicle || locTitle.isNotBlank() || detail?.locationLat != null || detail?.locationLng != null
    val resolvedLocPreset = when {
        detail == null -> localRem?.locationPreset ?: ReminderLocationPreset.None
        !hasLoc -> ReminderLocationPreset.None
        isVehicle && detail.locationEvent == 2L -> ReminderLocationPreset.GettingOut
        isVehicle -> ReminderLocationPreset.GettingIn
        else -> ReminderLocationPreset.Custom
    }
    val msgHandle = detail?.messagingHandle.orEmpty()
    val reminder = ListReminder(
        id = "$ICLOUD_ID_PREFIX$guid",
        title = title,
        createdAt = createdAtMs?.takeIf { it > 0L } ?: localRem?.createdAt ?: deletedMs,
        notes = notes.orEmpty(),
        sectionId = detail?.sectionGuid?.takeIf { it.isNotBlank() }?.let { "$ICLOUD_ID_PREFIX$it" },
        priority = ICloudPriorityMapper.appleToChrono(priority.toInt()),
        flagged = flagged,
        dueAt = dueMs,
        dateEnabled = dueMs != null,
        timeEnabled = dueMs != null && !allDay,
        timeZoneId = detail?.timeZone?.takeIf { it.isNotBlank() } ?: localRem?.timeZoneId,
        urgent = guid in urgentGuids || (localRem?.urgent == true && detail == null),
        completed = completedAt != null,
        completedAt = completedMs,
        url = detail?.url ?: localRem?.url.orEmpty(),
        tags = if (detail != null) detail.tags else localRem?.tags.orEmpty(),
        imageUris = if (detail != null && imagePaths.isNotEmpty()) imagePaths else localRem?.imageUris.orEmpty(),
        repeatRule = if (detail != null) mapAppleRepeatRule(detail) else localRem?.repeatRule,
        earlyReminderMinutes = if (detail != null) detail.earlyAlertMinutes?.toInt() else localRem?.earlyReminderMinutes,
        locationEnabled = if (detail != null) hasLoc else localRem?.locationEnabled ?: false,
        locationPreset = resolvedLocPreset,
        locationName = if (detail != null) (if (isVehicle) "" else locTitle) else localRem?.locationName.orEmpty(),
        locationTrigger = if (detail != null) {
            if (detail.locationProximity == "leaving") LocationTriggerType.Leaving else LocationTriggerType.Arriving
        } else localRem?.locationTrigger ?: LocationTriggerType.Arriving,
        locationLatitude = if (detail != null) detail.locationLat else localRem?.locationLatitude,
        locationLongitude = if (detail != null) detail.locationLng else localRem?.locationLongitude,
        whenMessagingEnabled = if (detail != null) msgHandle.isNotBlank() else localRem?.whenMessagingEnabled ?: false,
        messagingContactName = if (detail != null) msgHandle else localRem?.messagingContactName.orEmpty(),
        subtasks = if (subtasks.isNotEmpty()) subtasks else localRem?.subtasks.orEmpty(),
    )
    return DeletedReminder(
        reminder = reminder,
        deletedAt = deletedMs,
        originalListId = listGuid.takeIf { it.isNotBlank() }?.let { "$ICLOUD_ID_PREFIX$it" }
            ?: existingLocal?.originalListId,
    )
}

internal data class PurgeProgress(val processed: Int, val total: Int)

internal suspend fun purgeInBatches(
    cloudIds: List<String>,
    send: suspend (List<String>) -> List<String>,
    onBatch: (Set<String>, PurgeProgress) -> Unit,
) {
    var processed = 0
    for (batch in cloudIds.chunked(32)) {
        val guids = batch.map { it.removePrefix(ICLOUD_ID_PREFIX) }
        val confirmed = send(guids).toSet()
        val ids = guids.filter { it in confirmed }.mapTo(mutableSetOf()) { ICLOUD_ID_PREFIX + it }
        processed += batch.size
        onBatch(ids, PurgeProgress(processed, cloudIds.size))
    }
}

internal fun mergeICloudRecentlyDeleted(
    localDeleted: List<DeletedReminder>,
    remoteDeleted: List<RDeletedItem>,
    pendingExcludedIds: Set<String> = emptySet(),
    now: Long = System.currentTimeMillis(),
    detailsByGuid: Map<String, RDetail> = emptyMap(),
    imagePathsByAttachmentGuid: Map<String, String> = emptyMap(),
    urgentGuids: Set<String> = emptySet(),
): List<DeletedReminder> {
    val localNonICloud = localDeleted.filterNot { it.reminder.id.startsWith(ICLOUD_ID_PREFIX) }
    val existingById = localDeleted.associateBy { it.reminder.id }
    val cutoff = now - RecentlyDeletedStore.RETENTION_MILLIS
    val deletedGuids = remoteDeleted.mapTo(mutableSetOf()) { it.guid }
    val childrenByParent = remoteDeleted
        .filter { !it.parentGuid.isNullOrBlank() && it.parentGuid in deletedGuids }
        .groupBy { it.parentGuid!! }
    // Keep top-level deleted items (with their deleted children nested) AND orphaned deleted
    // subtasks whose parent is still live or missing so nothing disappears silently.
    val visibleRoots = remoteDeleted.filter {
        it.parentGuid.isNullOrBlank() || it.parentGuid !in deletedGuids
    }
    val remoteMapped = visibleRoots
        .asSequence()
        .map { item ->
            val id = "$ICLOUD_ID_PREFIX${item.guid}"
            val existing = existingById[id]
            val existingSubs = existing?.reminder?.subtasks?.associateBy { it.id }.orEmpty()
            val nestedSubs = childrenByParent[item.guid].orEmpty().map { child ->
                val childId = "$ICLOUD_ID_PREFIX${child.guid}"
                val childLocal = existingSubs[childId]?.details?.let {
                    DeletedReminder(it, child.deletedAt * 1000L, existing?.originalListId)
                }
                val mappedChild = child.toLocalDeletedReminder(
                    existingLocal = childLocal,
                    detailsByGuid = detailsByGuid,
                    imagePathsByAttachmentGuid = imagePathsByAttachmentGuid,
                    urgentGuids = urgentGuids,
                ).reminder
                ReminderSubtask(
                    id = childId,
                    title = mappedChild.title,
                    completed = mappedChild.completed,
                    details = mappedChild,
                )
            }
            item.toLocalDeletedReminder(
                existingLocal = existing,
                detailsByGuid = detailsByGuid,
                imagePathsByAttachmentGuid = imagePathsByAttachmentGuid,
                urgentGuids = urgentGuids,
                subtasks = nestedSubs,
            )
        }
        .filter { it.reminder.id !in pendingExcludedIds && it.deletedAt >= cutoff }
        .toList()
    return (remoteMapped + localNonICloud)
        .filter { it.deletedAt >= cutoff }
        .distinctBy { it.reminder.id }
        .sortedByDescending { it.deletedAt }
}

internal data class PartialRemoteMerge(
    val newBase: List<UserList>,
    val newAfter: List<UserList>,
    val newOldPins: List<String>,
    val newPins: List<String>,
    val newOldSmartPrefs: List<SmartListPreference> = emptyList(),
    val newSmartPrefs: List<SmartListPreference> = emptyList(),
)

internal fun isPermanentCloudRefusal(message: String?): Boolean {
    if (message.isNullOrBlank()) return false
    return message.contains("CloudKit refused the change:") ||
        message.contains("invalid attempt to update record from type", ignoreCase = true) ||
        message.contains("Only standard or grocery lists can change list type", ignoreCase = true)
}

internal fun parseUnsentIds(unsentRaw: List<String>): Set<String> =
    unsentRaw.mapNotNullTo(mutableSetOf()) { raw ->
        runCatching {
            JSONObject(raw).optString("id").takeIf { it.isNotBlank() }?.let { id ->
                if (id.startsWith(ICLOUD_ID_PREFIX)) id else "$ICLOUD_ID_PREFIX$id"
            }
        }.getOrNull()
    }

/**
 * Merges non-conflicting remote changes from Apple while keeping failed, waiting, refused,
 * or receipt-mapped local entities and their original baselines intact for retry.
 */
internal fun mergeRemoteWhileUploadPending(
    change: CloudChangeSet,
    remoteLists: List<RList>,
    openItems: List<RItem>,
    completedItems: List<RItem>,
    strategy: ICloudMergeStrategy,
    detailsByGuid: Map<String, RDetail> = emptyMap(),
    imagePathsByAttachmentGuid: Map<String, String> = emptyMap(),
    sectionsByListGuid: Map<String, List<RSection>> = emptyMap(),
    groups: List<RGroup> = emptyList(),
    urgentGuids: Set<String> = emptySet(),
    unknownUrgentGuids: Set<String> = emptySet(),
    sidebar: ICloudSidebar? = null,
    unconfirmedSteps: List<Pair<String, CloudField>> = emptyList(),
    unsentIds: Set<String> = emptySet(),
    receiptMappedLocalToGuid: Map<String, String> = emptyMap(),
    uploadedPinIds: Set<String> = emptySet(),
    hintAliases: Map<String, String> = emptyMap(),
): PartialRemoteMerge {
    val allLocalLists = change.before + change.after
    val knownListIds = allLocalLists.mapTo(mutableSetOf()) { it.id }
    val sectionToListId = buildMap {
        for (l in allLocalLists) for (s in l.sections) put(s.id, l.id)
    }
    val listMetaFields = setOf(
        CloudField.List, CloudField.Group, CloudField.Smart, CloudField.Name,
        CloudField.Color, CloudField.Icon, CloudField.Type, CloudField.Section, CloudField.Delete,
    )
    val protectedListMetaIds = mutableSetOf<String>()
    val protectedListOrderIds = mutableSetOf<String>()
    val protectedReminderIds = mutableSetOf<String>()
    var protectPins = false
    var protectSidebarOrder = false

    fun protectId(id: String, field: CloudField? = null) {
        when {
            id == "sidebar" -> protectSidebarOrder = true
            field == CloudField.Pin -> protectPins = true
            id.startsWith("${ICLOUD_ID_PREFIX}SmartList/") && field == CloudField.Type -> Unit
            id in knownListIds -> {
                when (field) {
                    CloudField.Order -> {
                        protectedListOrderIds += id
                        protectedListMetaIds += id
                    }
                    null -> {
                        protectedListMetaIds += id
                        protectSidebarOrder = true
                    }
                    else -> if (field in listMetaFields) {
                        protectedListMetaIds += id
                        if (field in setOf(CloudField.List, CloudField.Group, CloudField.Smart, CloudField.Delete)) {
                            protectSidebarOrder = true
                        }
                    }
                }
            }
            id in sectionToListId -> protectedListMetaIds += sectionToListId.getValue(id)
            else -> protectedReminderIds += id
        }
    }

    for ((id, field) in unconfirmedSteps) protectId(id, field)
    for (id in unsentIds) protectId(id, null)
    for (localId in receiptMappedLocalToGuid.keys) protectId(localId, null)

    val beforeByListId = change.before.associateBy { it.id }
    val afterByListId = change.after.associateBy { it.id }
    val protectedRemoteGuids = receiptMappedLocalToGuid.values.toSet()

    // Index top-level and subtask items by id so moved/edited/deleted items stay consistent.
    val beforeTopById = mutableMapOf<String, Pair<String, ListReminder>>()
    val beforeSubById = mutableMapOf<String, Triple<String, String, ReminderSubtask>>()
    for (l in change.before) {
        for (r in l.reminders) {
            beforeTopById[r.id] = l.id to r
            for (s in r.subtasks) beforeSubById[s.id] = Triple(l.id, r.id, s)
        }
    }
    val afterTopById = mutableMapOf<String, Pair<String, ListReminder>>()
    val afterSubById = mutableMapOf<String, Triple<String, String, ReminderSubtask>>()
    for (l in change.after) {
        for (r in l.reminders) {
            afterTopById[r.id] = l.id to r
            for (s in r.subtasks) afterSubById[s.id] = Triple(l.id, r.id, s)
        }
    }

    // Protect any non-iCloud local reminders/subtasks (and any item whose parent/child is protected locally).
    for (id in (beforeTopById.keys + afterTopById.keys + beforeSubById.keys + afterSubById.keys)) {
        if (!id.startsWith(ICLOUD_ID_PREFIX)) protectedReminderIds += id
    }
    // If a protected reminder changed list, ensure it does not remain duplicated in the source list.
    val filteredRemoteLists = remoteLists.filterNot { it.guid in protectedRemoteGuids }
    val filteredGroups = groups.filterNot { it.guid in protectedRemoteGuids }
    val filteredOpen = openItems.filterNot {
        it.guid in protectedRemoteGuids || it.listGuid in protectedRemoteGuids || it.parentGuid in protectedRemoteGuids
    }
    val filteredCompleted = completedItems.filterNot {
        it.guid in protectedRemoteGuids || it.listGuid in protectedRemoteGuids || it.parentGuid in protectedRemoteGuids
    }
    val filteredSidebar = sidebar?.withoutSmart(protectedRemoteGuids)

    val mergedRaw = mergeICloudIntoLocalLists(
        localLists = change.after,
        remoteLists = filteredRemoteLists,
        openItems = filteredOpen,
        completedItems = filteredCompleted,
        strategy = strategy,
        detailsByGuid = detailsByGuid,
        imagePathsByAttachmentGuid = imagePathsByAttachmentGuid,
        sectionsByListGuid = sectionsByListGuid,
        groups = filteredGroups,
        urgentGuids = urgentGuids,
        unknownUrgentGuids = unknownUrgentGuids,
        sidebar = filteredSidebar,
    )

    fun protectSubtasksForAfter(parentId: String, remoteSubs: List<ReminderSubtask>, afterSubs: List<ReminderSubtask>): List<ReminderSubtask> {
        val afterById = afterSubs.associateBy { it.id }
        val out = mutableListOf<ReminderSubtask>()
        val seen = mutableSetOf<String>()
        for (sub in remoteSubs) {
            if (sub.id in protectedReminderIds) {
                val localEntry = afterSubById[sub.id]
                if (localEntry != null && localEntry.second == parentId) {
                    out += localEntry.third
                    seen += sub.id
                }
            } else {
                out += sub
                seen += sub.id
            }
        }
        for (localSub in afterSubs) {
            if (localSub.id !in seen && (localSub.id in protectedReminderIds || !localSub.id.startsWith(ICLOUD_ID_PREFIX))) {
                out += localSub
                seen += localSub.id
            }
        }
        return out
    }

    fun protectSubtasksForBase(parentId: String, mergedAfterSubs: List<ReminderSubtask>, beforeSubs: List<ReminderSubtask>): List<ReminderSubtask> {
        val beforeById = beforeSubs.associateBy { it.id }
        val out = mutableListOf<ReminderSubtask>()
        val seen = mutableSetOf<String>()
        for (sub in mergedAfterSubs) {
            if (sub.id in protectedReminderIds) {
                val baseEntry = beforeById[sub.id]
                if (baseEntry != null) {
                    out += baseEntry
                    seen += sub.id
                }
            } else {
                out += sub
                seen += sub.id
            }
        }
        for (baseSub in beforeSubs) {
            if (baseSub.id !in seen && baseSub.id in protectedReminderIds && beforeSubById[baseSub.id]?.second == parentId) {
                out += baseSub
                seen += baseSub.id
            }
        }
        return out
    }

    val mergedByListId = mergedRaw.associateBy { it.id }
    val newAfterList = mutableListOf<UserList>()
    val seenAfterListIds = mutableSetOf<String>()
    val rescuedFromSmartLists = mutableListOf<ListReminder>()

    fun buildAfterList(listId: String): UserList? {
        val remoteList = mergedByListId[listId]
        val localAfter = afterByListId[listId]
        val localBefore = beforeByListId[listId]
        val isMetaProtected = listId in protectedListMetaIds
        // Deleted locally and deletion failed/pending: do not resurrect.
        if (localAfter == null) {
            return if (isMetaProtected) null else remoteList
        }
        // Self-heal any SmartList/ record that was previously downgraded to Standard/Groceries
        // on an older app build: restore its SmartList metadata and rescue stray reminders.
        if (listId.startsWith("${ICLOUD_ID_PREFIX}SmartList/") && localAfter.listType != UserListType.SmartList) {
            rescuedFromSmartLists += localAfter.reminders.map { it.copy(sectionId = null) }
            return (remoteList ?: localBefore ?: localAfter).copy(
                listType = UserListType.SmartList,
                smartFilters = remoteList?.smartFilters ?: localBefore?.smartFilters ?: SmartListFiltersState(),
                reminders = emptyList(),
                sections = emptyList(),
                count = 0,
            )
        }
        val base = when {
            remoteList == null -> localAfter
            isMetaProtected -> localAfter
            else -> remoteList
        }
        if (base.isGroup || base.listType == UserListType.SmartList) return base
        val localRemById = localAfter.reminders.associateBy { it.id }
        val remoteReminders = remoteList?.reminders ?: localAfter.reminders
        val outReminders = mutableListOf<ListReminder>()
        val seenRemIds = mutableSetOf<String>()
        for (rem in remoteReminders) {
            if (rem.id in protectedReminderIds) {
                val localEntry = afterTopById[rem.id]
                if (localEntry != null && localEntry.first == listId) {
                    outReminders += localEntry.second
                    seenRemIds += rem.id
                }
            } else {
                val fixedSubs = protectSubtasksForAfter(rem.id, rem.subtasks, localRemById[rem.id]?.subtasks.orEmpty())
                outReminders += rem.copy(subtasks = fixedSubs)
                seenRemIds += rem.id
            }
        }
        for (localRem in localAfter.reminders) {
            if (localRem.id !in seenRemIds && (localRem.id in protectedReminderIds || !localRem.id.startsWith(ICLOUD_ID_PREFIX))) {
                outReminders += localRem
                seenRemIds += localRem.id
            }
        }
        val orderedReminders = if (listId in protectedListOrderIds) {
            val rank = localAfter.reminders.mapIndexed { idx, r -> r.id to idx }.toMap()
            outReminders.sortedBy { rank[it.id] ?: Int.MAX_VALUE }
        } else {
            outReminders
        }
        return base.copy(
            reminders = orderedReminders,
            count = orderedReminders.count { !it.completed },
        )
    }

    val orderedAfterIds = if (protectSidebarOrder) {
        (change.after.map { it.id } + mergedRaw.map { it.id }).distinct()
    } else {
        (mergedRaw.map { it.id } + change.after.map { it.id }).distinct()
    }
    for (id in orderedAfterIds) {
        if (id in seenAfterListIds) continue
        val built = buildAfterList(id) ?: continue
        newAfterList += built
        seenAfterListIds += id
    }
    if (rescuedFromSmartLists.isNotEmpty()) {
        val targetIdx = newAfterList.indexOfFirst { !it.isGroup && it.listType != UserListType.SmartList && it.id.startsWith(ICLOUD_ID_PREFIX) }
            .takeIf { it >= 0 }
            ?: newAfterList.indexOfFirst { !it.isGroup && it.listType != UserListType.SmartList }
        if (targetIdx >= 0) {
            val existingIds = newAfterList.flatMapTo(mutableSetOf()) { l -> l.reminders.map { it.id } }
            val toInsert = rescuedFromSmartLists.distinctBy { it.id }.filter { it.id !in existingIds }
            if (toInsert.isNotEmpty()) {
                val target = newAfterList[targetIdx]
                val combined = target.reminders + toInsert
                newAfterList[targetIdx] = target.copy(reminders = combined, count = combined.count { !it.completed })
            }
        }
    }

    // Build matching baseline: non-protected entities mirror newAfterList so the next upload pass
    // sees zero diff on pulled remote changes; protected entities retain their original baseline.
    val newAfterByListId = newAfterList.associateBy { it.id }
    // A pending sidebar reorder must remain a diff when uploads resume.
    val orderedBaseIds = if (protectSidebarOrder) {
        (change.before.map { it.id } + newAfterList.map { it.id }).distinct()
    } else {
        (newAfterList.map { it.id } + change.before.map { it.id }).distinct()
    }
    val newBaseList = mutableListOf<UserList>()
    for (listId in orderedBaseIds) {
        val afterList = newAfterByListId[listId]
        val localBefore = beforeByListId[listId]
        val isMetaProtected = listId in protectedListMetaIds
        if (afterList == null) {
            // Keep pending/failed deleted list in baseline so delete retry continues.
            if (isMetaProtected && localBefore != null) newBaseList += localBefore
            continue
        }
        if (localBefore == null && isMetaProtected) {
            // Pending/failed newly created list stays absent from baseline (old == null).
            continue
        }
        val baseShell = if (isMetaProtected && localBefore != null) localBefore else afterList
        if (baseShell.isGroup || baseShell.listType == UserListType.SmartList) {
            newBaseList += baseShell
            continue
        }
        val beforeRemById = localBefore?.reminders?.associateBy { it.id }.orEmpty()
        val outBaseReminders = mutableListOf<ListReminder>()
        val seenBaseIds = mutableSetOf<String>()
        for (rem in afterList.reminders) {
            if (rem.id in protectedReminderIds) {
                val baseEntry = beforeTopById[rem.id]
                if (baseEntry != null && baseEntry.first == listId) {
                    outBaseReminders += baseEntry.second
                    seenBaseIds += rem.id
                }
            } else {
                val fixedSubs = protectSubtasksForBase(rem.id, rem.subtasks, beforeRemById[rem.id]?.subtasks.orEmpty())
                outBaseReminders += rem.copy(subtasks = fixedSubs)
                seenBaseIds += rem.id
            }
        }
        for (baseRem in localBefore?.reminders.orEmpty()) {
            if (baseRem.id !in seenBaseIds && baseRem.id in protectedReminderIds) {
                outBaseReminders += baseRem
                seenBaseIds += baseRem.id
            }
        }
        val orderedBaseReminders = if (listId in protectedListOrderIds && localBefore != null) {
            val rank = localBefore.reminders.mapIndexed { idx, r -> r.id to idx }.toMap()
            outBaseReminders.sortedBy { rank[it.id] ?: Int.MAX_VALUE }
        } else {
            outBaseReminders
        }
        newBaseList += baseShell.copy(
            reminders = orderedBaseReminders,
            count = orderedBaseReminders.count { !it.completed },
        )
    }

    val (newOldPins, newPins) = if (protectPins) {
        change.oldPins to change.pins
    } else {
        val validIds = newAfterList.filterNot { it.isGroup }.mapTo(mutableSetOf()) { it.id }
        val mergedPins = mergeICloudPins(change.pins, sidebar?.pins, validIds, strategy, uploadedPinIds)
        mergedPins to mergedPins
    }
    val (newOldSmartPrefs, newSmartPrefs) = if (protectPins) {
        change.oldSmartPrefs to change.smartPrefs
    } else {
        val validIds = newAfterList.filterNot { it.isGroup }.mapTo(mutableSetOf()) { it.id }
        val mergedSmart = mergeICloudSmartPrefs(change.smartPrefs, sidebar, validIds, uploadedPinIds, hintAliases)
        mergedSmart to mergedSmart
    }

    return PartialRemoteMerge(
        newBase = newBaseList,
        newAfter = newAfterList,
        newOldPins = newOldPins,
        newPins = newPins,
        newOldSmartPrefs = newOldSmartPrefs,
        newSmartPrefs = newSmartPrefs,
    )
}

internal fun mergeICloudSmartPrefs(
    localPrefs: List<SmartListPreference>,
    sidebar: ICloudSidebar?,
    validListIds: Set<String>,
    uploadedPinIds: Set<String> = emptySet(),
    hintAliases: Map<String, String> = emptyMap(),
): List<SmartListPreference> {
    if (sidebar == null) return localPrefs
    val remotePinGuids = sidebar.allPinGuids
    val remoteHintOrder = sidebar.pinnedHintOrder
    if (remotePinGuids == null && remoteHintOrder.isEmpty()) return localPrefs

    val guidToPrefId = buildMap<String, String> {
        for ((kind, guid) in sidebar.builtInGuids) {
            put(guid, kind)
        }
        for (id in validListIds) {
            if (id.startsWith(ICLOUD_ID_PREFIX)) {
                put(id.removePrefix(ICLOUD_ID_PREFIX), "pinned:$id")
            }
        }
    }
    val activeHintAliases = if (remoteHintOrder.isNotEmpty()) hintAliases else emptyMap()
    val uuidToPrefId = buildMap<String, String> {
        for ((kind, uuid) in activeHintAliases) put(uuid.uppercase(), kind)
        for ((guid, prefId) in guidToPrefId) put(guid.substringAfter('/').uppercase(), prefId)
    }
    if (uuidToPrefId.isEmpty()) return localPrefs
    val prefIdToUuid = uuidToPrefId.entries.associate { (u, p) -> p to u }
    val remotePinnedUuidSet = remotePinGuids.orEmpty().mapTo(mutableSetOf()) { it.substringAfter('/').uppercase() }
    val materializedUuidSet = buildSet {
        for ((_, guid) in sidebar.builtInGuids) add(guid.substringAfter('/').uppercase())
        for (id in validListIds) if (id.startsWith(ICLOUD_ID_PREFIX)) add(id.removePrefix(ICLOUD_ID_PREFIX).substringAfter('/').uppercase())
    }
    val uploadedUuidSet = uploadedPinIds.mapTo(mutableSetOf()) {
        it.removePrefix(ICLOUD_ID_PREFIX).substringAfter('/').uppercase()
    }
    val localVisibleById = localPrefs.associate { it.id to it.isVisible }

    fun isPrefVisible(prefId: String, uuid: String): Boolean = when {
        uuid in uploadedUuidSet -> localVisibleById[prefId] ?: false
        uuid in materializedUuidSet -> uuid in remotePinnedUuidSet
        else -> localVisibleById[prefId] ?: true
    }

    val desiredVisibleOrder = if (remoteHintOrder.isNotEmpty()) {
        val localUploadedVisible = localPrefs
            .filter { it.isVisible && it.id in prefIdToUuid && prefIdToUuid.getValue(it.id) in uploadedUuidSet }
            .map { it.id }
        val remoteOrder = remoteHintOrder.mapNotNull { uuid ->
            val prefId = uuidToPrefId[uuid] ?: return@mapNotNull null
            if (isPrefVisible(prefId, uuid)) prefId else null
        }
        val extraPinned = remotePinGuids.orEmpty().mapNotNull { guid ->
            val uuid = guid.substringAfter('/').uppercase()
            val prefId = uuidToPrefId[uuid] ?: return@mapNotNull null
            if (isPrefVisible(prefId, uuid)) prefId else null
        }
        if ("pinned_order" in uploadedPinIds) {
            (localPrefs.filter { it.isVisible && it.id in prefIdToUuid }.map { it.id } + extraPinned).distinct()
        } else {
            (localUploadedVisible + remoteOrder + extraPinned).distinct()
        }
    } else {
        val localVisibleManaged = localPrefs
            .filter { it.isVisible && it.id in prefIdToUuid && prefIdToUuid.getValue(it.id) in uploadedUuidSet }
            .map { it.id }
        val remoteUnchanged = remotePinGuids.orEmpty().mapNotNull { guid ->
            val uuid = guid.substringAfter('/').uppercase()
            if (uuid in uploadedUuidSet) null else uuidToPrefId[uuid]
        }
        (localVisibleManaged + remoteUnchanged).distinct()
    }
    val desiredVisibleSet = desiredVisibleOrder.toSet()

    val out = mutableListOf<SmartListPreference>()
    var nextVisibleIdx = 0
    val seenHiddenBuiltIn = mutableSetOf<String>()
    for (pref in localPrefs) {
        if (pref.id !in prefIdToUuid) {
            out += pref
        } else if (pref.isVisible) {
            if (nextVisibleIdx < desiredVisibleOrder.size) {
                out += SmartListPreference(desiredVisibleOrder[nextVisibleIdx++], true)
            }
        } else if (!pref.id.startsWith("pinned:") && pref.id !in desiredVisibleSet) {
            if (seenHiddenBuiltIn.add(pref.id)) out += SmartListPreference(pref.id, false)
        }
    }
    while (nextVisibleIdx < desiredVisibleOrder.size) {
        out += SmartListPreference(desiredVisibleOrder[nextVisibleIdx++], true)
    }
    for (kind in (sidebar.builtInGuids.keys + activeHintAliases.keys)) {
        if (kind !in desiredVisibleSet && seenHiddenBuiltIn.add(kind)) {
            out += SmartListPreference(kind, false)
        }
    }
    return out
}

internal fun mergeICloudPins(
    localPins: List<String>,
    remotePins: List<String>?,
    validListIds: Set<String>,
    strategy: ICloudMergeStrategy,
    uploadedPinIds: Set<String> = emptySet(),
): List<String> {
    if (remotePins == null) return localPins.filter { it in validListIds }.distinct()
    val filteredRemote = remotePins.filter { it in validListIds }
    if (uploadedPinIds.isEmpty()) {
        return when (strategy) {
            ICloudMergeStrategy.ReplaceFromICloud -> filteredRemote.distinct()
            ICloudMergeStrategy.MergeWithLocal -> {
                val localNonICloud = localPins.filter { !it.startsWith(ICLOUD_ID_PREFIX) && it in validListIds }
                (localNonICloud + filteredRemote).distinct()
            }
        }
    }
    val filteredLocal = localPins.filter { it in validListIds }
    val remoteUnchanged = filteredRemote.filter { it !in uploadedPinIds }
    return when (strategy) {
        ICloudMergeStrategy.ReplaceFromICloud ->
            (filteredLocal.filter { it in uploadedPinIds } + remoteUnchanged).distinct()
        ICloudMergeStrategy.MergeWithLocal ->
            (filteredLocal.filter { !it.startsWith(ICLOUD_ID_PREFIX) || it in uploadedPinIds } + remoteUnchanged).distinct()
    }
}

/**
 * Android Keystore AES-GCM secret store implementing Skykeep's `uniffi.quince_mobile.SecretStore`.
 * Values are sealed under a hardware-backed key in `noBackupFilesDir`, bound with AAD so an entry
 * moved to another slot fails to decrypt, and written atomically via `.part` rename.
 */
internal class ICloudKeystoreSecretStore(context: Context) : SecretStore {
    private val dir = File(context.applicationContext.noBackupFilesDir, "icloud_secrets").apply { mkdirs() }
    private val lock = Any()

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    private fun file(service: String, name: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest("$service\u0000$name".toByteArray())
        return File(dir, Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP))
    }

    override fun get(service: String, name: String): String? = synchronized(lock) {
        val f = file(service, name)
        if (!f.exists()) return null
        val bytes = f.readBytes()
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_LEN))
        cipher.updateAAD("$service\u0000$name".toByteArray())
        String(cipher.doFinal(bytes, IV_LEN, bytes.size - IV_LEN), Charsets.UTF_8)
    }

    override fun set(service: String, name: String, value: String) = synchronized(lock) {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD("$service\u0000$name".toByteArray())
        val sealed = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val f = file(service, name)
        val tmp = File(dir, "${f.name}.part")
        tmp.writeBytes(sealed)
        if (!tmp.renameTo(f)) throw EngineException.Failed("Could not save secret.")
    }

    override fun delete(service: String, name: String) = synchronized(lock) {
        file(service, name).delete()
        Unit
    }

    fun clearAll() = synchronized(lock) {
        dir.listFiles()?.forEach { it.delete() }
        Unit
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "chrono_icloud_reminders_key_v1"
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val IV_LEN = 12
    }
}

/** Lossless priority mapping between Apple Reminders (0/1/5/9) and Chrono (0/1/2/3). */
internal object ICloudPriorityMapper {
    fun appleToChrono(applePriority: Int): Int = when (applePriority) {
        in 1..4 -> 3 // High
        5 -> 2 // Medium
        in 6..9 -> 1 // Low
        else -> 0 // None
    }

    fun chronoToApple(chronoPriority: Int): Int = when (chronoPriority) {
        3 -> 1 // High
        2 -> 5 // Medium
        1 -> 9 // Low
        else -> 0 // None
    }
}

internal const val ICLOUD_ID_PREFIX = "icloud:"

internal fun parseAppleHexColor(hex: String?, index: Int): Color {
    val raw = hex?.trim()?.removePrefix("#")
    if (!raw.isNullOrEmpty() && (raw.length == 6 || raw.length == 8)) {
        val parsed = raw.toLongOrNull(16)
        if (parsed != null) {
            val argb = if (raw.length == 6) (0xFF000000L or parsed) else parsed
            return Color(argb.toInt())
        }
    }
    return defaultICloudPreviewColor(index)
}

internal fun mapAppleRepeatRule(detail: RDetail?): ReminderRepeatRule? {
    val freq = detail?.repeatFrequency?.toInt() ?: return null
    val interval = (detail.repeatInterval ?: 1L).toInt().coerceAtLeast(1)
    val days = detail.repeatDays.map { it.toInt() }.toSet() // Apple: 1 Sun .. 7 Sat
    val endEpochDay = detail.repeatEndAt?.let { sec ->
        runCatching {
            java.time.Instant.ofEpochSecond(sec).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()
        }.getOrNull()
    }
    val endType = if (endEpochDay != null) RepeatEndType.OnDate else RepeatEndType.Never
    val customFreq = when (freq) {
        4 -> CustomRepeatFrequency.Hourly
        0 -> CustomRepeatFrequency.Daily
        1 -> CustomRepeatFrequency.Weekly
        2 -> CustomRepeatFrequency.Monthly
        3 -> CustomRepeatFrequency.Yearly
        else -> return null
    }
    val preset = when {
        freq == 4 && interval == 1 && days.isEmpty() -> RepeatPreset.Hourly
        freq == 0 && interval == 1 && days.isEmpty() -> RepeatPreset.Daily
        freq == 1 && interval == 1 && days == setOf(2, 3, 4, 5, 6) -> RepeatPreset.Weekdays
        freq == 1 && interval == 1 && days == setOf(1, 7) -> RepeatPreset.Weekends
        freq == 1 && interval == 1 && days.isEmpty() -> RepeatPreset.Weekly
        freq == 1 && interval == 2 && days.isEmpty() -> RepeatPreset.Biweekly
        freq == 2 && interval == 1 && days.isEmpty() -> RepeatPreset.Monthly
        freq == 2 && interval == 3 && days.isEmpty() -> RepeatPreset.Every3Months
        freq == 2 && interval == 6 && days.isEmpty() -> RepeatPreset.Every6Months
        freq == 3 && interval == 1 && days.isEmpty() -> RepeatPreset.Yearly
        else -> RepeatPreset.Custom
    }
    // Convert Apple weekday (1=Sun..7=Sat) to Java DayOfWeek value (1=Mon..7=Sun) for Chrono's weekdays set.
    val chronoWeekdays = days.map { appleDay -> if (appleDay == 1) 7 else appleDay - 1 }.toSet()
    val base = ReminderRepeatRule(
        preset = preset,
        frequency = customFreq,
        interval = interval,
        weekdays = chronoWeekdays,
        endType = endType,
        endDateEpochDay = endEpochDay,
    )
    val pattern = detail.repeatPattern?.takeIf { it.isNotBlank() }
    return if (pattern != null) {
        runCatching { base.withApplePattern(pattern) }.getOrDefault(base)
    } else {
        base
    }
}

internal fun RItem.toLocalReminder(
    children: List<RItem> = emptyList(),
    detailsByGuid: Map<String, RDetail> = emptyMap(),
    imagePathsByAttachmentGuid: Map<String, String> = emptyMap(),
    urgentGuids: Set<String> = emptySet(),
    unknownUrgentGuids: Set<String> = emptySet(),
    existingLocal: ListReminder? = null,
): ListReminder {
    val dueMs = dueAt?.let { it * 1000L }
    val completedMs = completedAt?.let { it * 1000L }
    val detail = detailsByGuid[guid]
    val imagePaths = detail?.images.orEmpty().mapNotNull { imagePathsByAttachmentGuid[it] }
    val resolvedSectionId = (sectionGuid ?: detail?.sectionGuid)?.takeIf { it.isNotBlank() }?.let { "$ICLOUD_ID_PREFIX$it" }
    val locKind = detail?.locationKind
    val isVehicle = locKind == "Vehicle"
    val locTitle = detail?.locationTitle.orEmpty()
    val hasLoc = isVehicle || locTitle.isNotBlank() || detail?.locationLat != null || detail?.locationLng != null
    val resolvedLocPreset = when {
        !hasLoc -> ReminderLocationPreset.None
        isVehicle && detail.locationEvent == 2L -> ReminderLocationPreset.GettingOut
        isVehicle -> ReminderLocationPreset.GettingIn
        else -> ReminderLocationPreset.Custom
    }
    val msgHandle = detail?.messagingHandle.orEmpty()
    val remoteRepeat = mapAppleRepeatRule(detail)
    // Only preserve legacy local custom pattern when the remote engine did not supply repeatPattern.
    val localRepeat = existingLocal?.repeatRule
    val hasRichLocalCustom = detail?.repeatPattern.isNullOrBlank() &&
        localRepeat != null &&
        localRepeat.preset == RepeatPreset.Custom && (
            localRepeat.monthDays.isNotEmpty() ||
                localRepeat.yearMonths.isNotEmpty() ||
                localRepeat.yearDays.isNotEmpty() ||
                localRepeat.patternMode == RepeatPatternMode.OnThe
            )
    val resolvedRepeat = if (remoteRepeat != null && hasRichLocalCustom &&
        remoteRepeat.frequency == localRepeat!!.frequency &&
        remoteRepeat.interval == localRepeat.interval
    ) {
        localRepeat.copy(endType = remoteRepeat.endType, endDateEpochDay = remoteRepeat.endDateEpochDay)
    } else {
        remoteRepeat
    }
    return ListReminder(
        id = "$ICLOUD_ID_PREFIX$guid",
        title = title,
        // RItem has no creation date. A new timestamp on every poll invalidates
        // the entire snapshot, triggering another save and alarm reschedule.
        createdAt = createdAtMs?.takeIf { it > 0L } ?: existingLocal?.createdAt ?: System.currentTimeMillis(),
        notes = notes.orEmpty(),
        sectionId = resolvedSectionId,
        priority = ICloudPriorityMapper.appleToChrono(priority.toInt()),
        flagged = flagged,
        dueAt = dueMs,
        dateEnabled = dueMs != null,
        timeEnabled = dueMs != null && !allDay,
        timeZoneId = detail?.timeZone?.takeIf { it.isNotBlank() },
        urgent = guid in urgentGuids || (guid in unknownUrgentGuids && existingLocal?.urgent == true),
        completed = completedAt != null,
        completedAt = completedMs,
        url = detail?.url.orEmpty(),
        tags = detail?.tags.orEmpty(),
        imageUris = imagePaths,
        repeatRule = resolvedRepeat,
        earlyReminderMinutes = detail?.earlyAlertMinutes?.toInt(),
        locationEnabled = hasLoc,
        locationPreset = resolvedLocPreset,
        locationName = if (isVehicle) "" else locTitle,
        locationTrigger = if (detail?.locationProximity == "leaving") LocationTriggerType.Leaving else LocationTriggerType.Arriving,
        locationLatitude = detail?.locationLat,
        locationLongitude = detail?.locationLng,
        whenMessagingEnabled = msgHandle.isNotBlank(),
        messagingContactName = msgHandle,
        subtasks = children.map { child ->
            val existingChild = existingLocal?.subtasks?.firstOrNull { it.id == "$ICLOUD_ID_PREFIX${child.guid}" }?.details
            ReminderSubtask(
                id = "$ICLOUD_ID_PREFIX${child.guid}",
                title = child.title,
                completed = child.completedAt != null,
                details = child.toLocalReminder(
                    detailsByGuid = detailsByGuid,
                    imagePathsByAttachmentGuid = imagePathsByAttachmentGuid,
                    urgentGuids = urgentGuids,
                    unknownUrgentGuids = unknownUrgentGuids,
                    existingLocal = existingChild,
                ),
            )
        },
    )
}

internal fun chronoRepeatToApple(rule: ReminderRepeatRule?): Quad? {
    if (rule == null || !rule.isActive) return null
    val (freq, interval, days) = when (rule.preset) {
        RepeatPreset.Hourly -> Triple(4L, 1L, emptyList<Long>())
        RepeatPreset.Daily -> Triple(0L, 1L, emptyList())
        RepeatPreset.Weekdays -> Triple(1L, 1L, listOf(2L, 3L, 4L, 5L, 6L))
        RepeatPreset.Weekends -> Triple(1L, 1L, listOf(1L, 7L))
        RepeatPreset.Weekly -> Triple(1L, 1L, emptyList())
        RepeatPreset.Biweekly -> Triple(1L, 2L, emptyList())
        RepeatPreset.Monthly -> Triple(2L, 1L, emptyList())
        RepeatPreset.Every3Months -> Triple(2L, 3L, emptyList())
        RepeatPreset.Every6Months -> Triple(2L, 6L, emptyList())
        RepeatPreset.Yearly -> Triple(3L, 1L, emptyList())
        RepeatPreset.Custom -> {
            val f = when (rule.frequency) {
                CustomRepeatFrequency.Hourly -> 4L
                CustomRepeatFrequency.Daily -> 0L
                CustomRepeatFrequency.Weekly -> 1L
                CustomRepeatFrequency.Monthly -> 2L
                CustomRepeatFrequency.Yearly -> 3L
            }
            // Convert Java DayOfWeek (1=Mon..7=Sun) -> Apple (1=Sun..7=Sat)
            val d = rule.weekdays.map { if (it == 7) 1L else (it + 1).toLong() }.sorted()
            Triple(f, rule.interval.coerceAtLeast(1).toLong(), d)
        }
        RepeatPreset.Never -> return null
    }
    val endAtSec = if (rule.endType == RepeatEndType.OnDate) {
        rule.endDateEpochDay?.let {
            java.time.LocalDate.ofEpochDay(it)
                .atTime(23, 59, 59)
                .atZone(java.time.ZoneId.systemDefault())
                .toEpochSecond()
        }
    } else null
    return Quad(freq, interval, endAtSec, days)
}

internal data class Quad(val freq: Long, val interval: Long, val endAt: Long?, val days: List<Long>)

private fun appleSortingToChrono(sorting: String?): Pair<String, Boolean>? {
    if (sorting.isNullOrBlank()) return null
    if (sorting == "manual") return "manual" to true
    val parts = sorting.split("_")
    val key = parts.getOrNull(0) ?: return null
    val asc = parts.getOrNull(1) != "desc"
    val chronoKey = when (key) {
        "displayDate", "dueDate" -> "due"
        "creationDate" -> "created"
        "priority" -> "priority"
        "title" -> "title"
        else -> return null
    }
    return chronoKey to asc
}

internal fun chronoSortingToApple(sort: String, ascending: Boolean): String {
    val dir = if (ascending) "asc" else "desc"
    return when (sort) {
        "due" -> "displayDate_$dir"
        "created" -> "creationDate_$dir"
        "priority" -> "priority_$dir"
        "title" -> "title_$dir"
        else -> "manual"
    }
}

internal fun mergeICloudIntoLocalLists(
    localLists: List<UserList>,
    remoteLists: List<RList>,
    openItems: List<RItem>,
    completedItems: List<RItem>,
    strategy: ICloudMergeStrategy,
    replacedLocalListIds: Set<String> = emptySet(),
    promotedMetaByGuid: Map<String, UserList> = emptyMap(),
    detailsByGuid: Map<String, RDetail> = emptyMap(),
    imagePathsByAttachmentGuid: Map<String, String> = emptyMap(),
    sectionsByListGuid: Map<String, List<RSection>> = emptyMap(),
    groups: List<RGroup> = emptyList(),
    urgentGuids: Set<String> = emptySet(),
    unknownUrgentGuids: Set<String> = emptySet(),
    sidebar: ICloudSidebar? = null,
): List<UserList> {
    val allItems = (openItems + completedItems).distinctBy { it.guid }
    val childrenByParent = allItems
        .filter { !it.parentGuid.isNullOrBlank() }
        .groupBy { it.parentGuid!! }
    val topByList = allItems
        .filter { it.parentGuid.isNullOrBlank() }
        .groupBy { it.listGuid }

    val smartGuids = sidebar?.smart.orEmpty()
        .filter { it.kind == "custom" }
        .mapTo(mutableSetOf()) { it.guid }
    val realRemoteLists = remoteLists.filterNot { it.guid in smartGuids || it.guid.startsWith("SmartList/") }
    val straySmartReminders = buildList {
        for (item in allItems) {
            if (item.parentGuid.isNullOrBlank() && (item.listGuid in smartGuids || item.listGuid.startsWith("SmartList/"))) {
                add(
                    item.toLocalReminder(
                        children = childrenByParent[item.guid].orEmpty(),
                        detailsByGuid = detailsByGuid,
                        imagePathsByAttachmentGuid = imagePathsByAttachmentGuid,
                        urgentGuids = urgentGuids,
                        unknownUrgentGuids = unknownUrgentGuids,
                    ).copy(sectionId = null),
                )
            }
        }
    }

    val syncedUserLists = realRemoteLists.mapIndexed { idx, rList ->
        val listId = "$ICLOUD_ID_PREFIX${rList.guid}"
        val existing = localLists.firstOrNull { it.id == listId } ?: promotedMetaByGuid[rList.guid]
        val existingCollapsed = existing?.sections?.associate { it.id to it.collapsed }.orEmpty()
        val remoteSections = sectionsByListGuid[rList.guid]
        val mergedSections = if (remoteSections != null) {
            remoteSections.map { sec ->
                val secId = "$ICLOUD_ID_PREFIX${sec.guid}"
                ListSection(
                    id = secId,
                    title = sec.title,
                    collapsed = existingCollapsed[secId] ?: false,
                )
            }
        } else {
            existing?.sections ?: emptyList()
        }
        val existingByRemId = existing?.reminders?.associateBy { it.id }.orEmpty()
        val reminders = topByList[rList.guid].orEmpty().map { top ->
            top.toLocalReminder(
                children = childrenByParent[top.guid].orEmpty(),
                detailsByGuid = detailsByGuid,
                imagePathsByAttachmentGuid = imagePathsByAttachmentGuid,
                urgentGuids = urgentGuids,
                unknownUrgentGuids = unknownUrgentGuids,
                existingLocal = existingByRemId["$ICLOUD_ID_PREFIX${top.guid}"],
            )
        }
        val color = parseAppleHexColor(rList.colour, idx)
        val remoteSort = appleSortingToChrono(rList.sorting)
        val remoteIcon = appleEmblemToChronoIcon(rList.emblem)
        val resolvedListType = when {
            sidebar?.grocery != null -> if (sidebar.grocery.optBoolean(rList.guid)) UserListType.Groceries else UserListType.Standard
            else -> existing?.listType ?: UserListType.Standard
        }
        val resolvedIcon = remoteIcon
            ?: existing?.icon
            ?: if (resolvedListType == UserListType.Groceries) GROCERIES_LIST_ICON else STANDARD_LIST_ICON
        val resolvedGroupId = rList.groupGuid?.takeIf { it.isNotBlank() }?.let { "$ICLOUD_ID_PREFIX$it" }
        UserList(
            id = listId,
            name = rList.title,
            color = color,
            icon = resolvedIcon,
            count = reminders.count { !it.completed },
            reminders = reminders,
            sections = mergedSections,
            columns = existing?.columns ?: false,
            showCompleted = existing?.showCompleted ?: false,
            othersCollapsed = existing?.othersCollapsed ?: false,
            sort = remoteSort?.first ?: existing?.sort ?: "manual",
            ascending = remoteSort?.second ?: existing?.ascending ?: true,
            isGroup = false,
            parentGroupId = resolvedGroupId,
            listType = resolvedListType,
            isShared = rList.isShared,
            sharedCount = rList.sharedCount?.toInt(),
            sharedPublic = rList.sharedPublic,
        )
    }
    val syncedGroups = groups.map { g ->
        val groupId = "$ICLOUD_ID_PREFIX${g.guid}"
        val existing = localLists.firstOrNull { it.id == groupId }
        UserList(
            id = groupId,
            name = g.title,
            color = existing?.color ?: STANDARD_LIST_COLOR,
            icon = existing?.icon ?: "folder.fill",
            isGroup = true,
            count = 0,
        )
    }
    val syncedSmartLists = sidebar?.smart.orEmpty()
        .filter { it.kind == "custom" }
        .mapIndexed { idx, s ->
            val smartId = "$ICLOUD_ID_PREFIX${s.guid}"
            val existing = localLists.firstOrNull { it.id == smartId }
            val filters = runCatching { decodeAppleFilter(s.filter) }
                .getOrElse { existing?.smartFilters ?: SmartListFiltersState() }
            val remoteSort = appleSortingToChrono(s.sorting)
            UserList(
                id = smartId,
                name = s.title?.takeIf { it.isNotBlank() } ?: existing?.name ?: "Smart List",
                color = parseAppleHexColor(s.colour, idx),
                icon = appleEmblemToChronoIcon(s.emblem) ?: existing?.icon ?: SMART_LIST_ICON,
                count = 0,
                sort = remoteSort?.first ?: existing?.sort ?: "manual",
                ascending = remoteSort?.second ?: existing?.ascending ?: true,
                isGroup = false,
                listType = UserListType.SmartList,
                smartFilters = filters,
            )
        }
    val rescuedUserLists = if (straySmartReminders.isNotEmpty() && syncedUserLists.isNotEmpty()) {
        val existingIds = syncedUserLists.flatMapTo(mutableSetOf()) { l -> l.reminders.map { it.id } }
        val toAdd = straySmartReminders.distinctBy { it.id }.filter { it.id !in existingIds }
        if (toAdd.isEmpty()) syncedUserLists else syncedUserLists.mapIndexed { idx, list ->
            if (idx != 0) list else {
                val combined = list.reminders + toAdd
                list.copy(reminders = combined, count = combined.count { !it.completed })
            }
        }
    } else {
        syncedUserLists
    }
    val combinedSynced = (syncedGroups + rescuedUserLists + syncedSmartLists).distinctBy { it.id }
    val allSynced = sidebar?.sort(combinedSynced) ?: combinedSynced

    return when (strategy) {
        ICloudMergeStrategy.ReplaceFromICloud -> allSynced
        ICloudMergeStrategy.MergeWithLocal -> {
            val nonICloud = localLists.filterNot {
                it.id.startsWith(ICLOUD_ID_PREFIX) || it.id in replacedLocalListIds
            }
            nonICloud + allSynced
        }
    }
}

private val APPLE_LIST_COLOURS: List<Triple<String, IntArray, Unit>> = listOf(
    Triple("red", intArrayOf(255, 59, 48), Unit),
    Triple("orange", intArrayOf(255, 149, 0), Unit),
    Triple("yellow", intArrayOf(255, 204, 0), Unit),
    Triple("green", intArrayOf(52, 199, 89), Unit),
    Triple("lightBlue", intArrayOf(81, 170, 242), Unit),
    Triple("blue", intArrayOf(0, 122, 255), Unit),
    Triple("indigo", intArrayOf(88, 86, 214), Unit),
    Triple("pink", intArrayOf(234, 66, 106), Unit),
    Triple("purple", intArrayOf(192, 119, 219), Unit),
    Triple("brown", intArrayOf(162, 132, 94), Unit),
    Triple("gray", intArrayOf(91, 103, 112), Unit),
    Triple("rose", intArrayOf(217, 166, 159), Unit),
)

internal fun nearestAppleListColorName(color: Color): String {
    val r = (color.red * 255f).toInt()
    val g = (color.green * 255f).toInt()
    val b = (color.blue * 255f).toInt()
    return APPLE_LIST_COLOURS.minBy { (_, rgb, _) ->
        val dr = r - rgb[0]
        val dg = g - rgb[1]
        val db = b - rgb[2]
        dr * dr + dg * dg + db * db
    }.first
}

internal fun isICloudStagingActive(
    activated: Boolean,
    enabled: Boolean,
    lastSyncedAt: Long,
): Boolean = activated || enabled || lastSyncedAt > 0L

internal fun resolveICloudStageOwner(
    suppressed: Boolean,
    accountEmail: String?,
    activated: Boolean,
    enabled: Boolean,
    lastSyncedAt: Long,
): String? {
    if (suppressed || !isICloudStagingActive(activated, enabled, lastSyncedAt)) return null
    return accountEmail?.takeIf { it.isNotBlank() }
}

/** Real controller backed directly by Skykeep's `quince-mobile` Rust engine via UniFFI. */
internal object ICloudRemindersController {
    private const val PREFS = "icloud_reminders_prefs"
    private const val KEY_EMAIL = "email"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_ACTIVATED = "initial_sync_confirmed"
    private const val KEY_MODE = "mode"
    private const val KEY_LAST_SYNC = "last_sync_at"
    private const val KEY_LIST_COUNT = "list_count"
    private const val KEY_REMINDER_COUNT = "reminder_count"
    private const val KEY_HINT_ALIASES = "pinned_hint_aliases"
    private val RETRY_DELAYS_MS = longArrayOf(5_000L, 15_000L, 45_000L, 120_000L)

    fun loadHintAliases(context: Context): Map<String, String> {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_HINT_ALIASES, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            obj.keys().asSequence()
                .mapNotNull { k ->
                    obj.optString(k).trim().takeIf { it.isNotBlank() }?.let { k to it.uppercase() }
                }
                .toMap()
        }.getOrDefault(emptyMap())
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val engineStarted = AtomicBoolean(false)
    private val suppressSaveDepth = ThreadLocal.withInitial { 0 }
    private var engineAccount: Account? = null
    private var secretStore: ICloudKeystoreSecretStore? = null
    private var initialized = false
    @Volatile
    private var initialSyncConfirmed = false
    private var onListsUpdated: ((List<UserList>) -> Unit)? = null
    private var currentListsProvider: (() -> List<UserList>)? = null
    private var onPinsUpdated: ((List<String>) -> Unit)? = null
    private var currentPinsProvider: (() -> List<String>)? = null
    private var onSmartPrefsUpdated: ((List<SmartListPreference>) -> Unit)? = null
    private var currentSmartPrefsProvider: (() -> List<SmartListPreference>)? = null
    private var onRecentlyDeletedUpdated: ((List<DeletedReminder>) -> Unit)? = null
    private var currentRecentlyDeletedProvider: (() -> List<DeletedReminder>)? = null
    private val pendingRecentlyDeletedMutations = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private var pendingInitialStrategy: ICloudMergeStrategy? = null
    private var pendingSyncJob: kotlinx.coroutines.Job? = null
    private var retryJob: kotlinx.coroutines.Job? = null
    private var retryAttempt = 0
    private val syncRunner = ICloudSyncRunner(scope)
    private var dirtyWhileSyncing = false

    var account by mutableStateOf<ICloudAccount?>(null)
        private set
    var enabled by mutableStateOf(false)
        private set
    var syncMode by mutableStateOf(ICloudSyncMode.Bidirectional)
        private set
    var lastSyncedAt by mutableLongStateOf(0L)
        private set
    var listCount by mutableIntStateOf(0)
        private set
    var reminderCount by mutableIntStateOf(0)
        private set
    var hasPendingChanges by mutableStateOf(false)
        private set
    var status by mutableStateOf<ICloudSyncStatus>(ICloudSyncStatus.Idle)
        private set
    var currentStepLabel by mutableStateOf<String?>(null)
        private set
    var pendingRows by mutableStateOf<List<ICloudPendingRow>>(emptyList())
        private set
    var authDownloading by mutableStateOf(false)
        private set
    var pendingPreview by mutableStateOf<ICloudPreviewSummary?>(null)
        private set
    var purgeProgress by mutableStateOf<PurgeProgress?>(null)
        private set

    fun runWithoutSyncTrigger(block: () -> Unit) {
        val previous = suppressSaveDepth.get() ?: 0
        suppressSaveDepth.set(previous + 1)
        try { block() } finally { suppressSaveDepth.set(previous) }
    }

    /**
     * Returns the active Apple ID when local saves should be staged in [ICloudJournal].
     * Once initial sync has been confirmed, edits stay journaled even when sync is paused
     * or in Download Only mode so they auto-upload as soon as uploading resumes.
     */
    fun uploadOwner(context: Context): String? {
        val suppressed = (suppressSaveDepth.get() ?: 0) > 0
        if (initialized) {
            return resolveICloudStageOwner(
                suppressed = suppressed,
                accountEmail = account?.email,
                activated = initialSyncConfirmed,
                enabled = enabled,
                lastSyncedAt = lastSyncedAt,
            )
        }
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return resolveICloudStageOwner(
            suppressed = suppressed,
            accountEmail = p.getString(KEY_EMAIL, null),
            activated = p.getBoolean(KEY_ACTIVATED, false),
            enabled = p.getBoolean(KEY_ENABLED, false),
            lastSyncedAt = p.getLong(KEY_LAST_SYNC, 0L),
        )
    }

    fun storageFailure(context: Context) {
        val msg = context.applicationContext.getString(R.string.icloud_storage_failed)
        scope.launch { status = ICloudSyncStatus.Error(msg) }
    }

    fun pinsChanged(context: Context) {
        if ((suppressSaveDepth.get() ?: 0) > 0) return
        scope.launch { queueLocalSave(context.applicationContext) }
    }

    /** Called on every local list/reminder save; schedules an immediate debounced upload. */
    fun onLocalListsSaved(context: Context, @Suppress("UNUSED_PARAMETER") latestLists: List<UserList>) {
        if ((suppressSaveDepth.get() ?: 0) > 0) return
        scope.launch { queueLocalSave(context.applicationContext) }
    }

    private fun queueLocalSave(context: Context) {
        val app = context.applicationContext
        if (!initialized) initialize(app)
        resolveICloudStageOwner(
            suppressed = false,
            accountEmail = account?.email,
            activated = initialSyncConfirmed,
            enabled = enabled,
            lastSyncedAt = lastSyncedAt,
        ) ?: return
        hasPendingChanges = true
        if (!enabled || !syncMode.allowsUpload) {
            if (status is ICloudSyncStatus.Idle) {
                status = ICloudSyncStatus.Pending
            }
            return
        }
        retryAttempt = 0
        cancelRetry()
        if (syncRunner.busy) {
            dirtyWhileSyncing = true
            android.util.Log.d("ICloudSync", "save queued while syncing (dirtyWhileSyncing=true)")
            return
        }
        status = ICloudSyncStatus.Pending
        pendingSyncJob?.cancel()
        pendingSyncJob = scope.launch {
            delay(150L)
            syncNow(app, silent = true)
        }
    }

    fun bindLists(provider: () -> List<UserList>, updater: (List<UserList>) -> Unit) {
        currentListsProvider = provider
        onListsUpdated = updater
    }

    fun unbindLists() {
        currentListsProvider = null
        onListsUpdated = null
        currentRecentlyDeletedProvider = null
        onRecentlyDeletedUpdated = null
    }

    fun bindPinnedLists(provider: () -> List<String>, updater: (List<String>) -> Unit) {
        currentPinsProvider = provider
        onPinsUpdated = updater
    }

    fun unbindPinnedLists() {
        currentPinsProvider = null
        onPinsUpdated = null
    }

    fun bindSmartListPrefs(
        provider: () -> List<SmartListPreference>,
        updater: (List<SmartListPreference>) -> Unit,
    ) {
        currentSmartPrefsProvider = provider
        onSmartPrefsUpdated = updater
    }

    fun unbindSmartListPrefs() {
        currentSmartPrefsProvider = null
        onSmartPrefsUpdated = null
    }

    fun bindRecentlyDeleted(
        provider: () -> List<DeletedReminder>,
        updater: (List<DeletedReminder>) -> Unit,
    ) {
        currentRecentlyDeletedProvider = provider
        onRecentlyDeletedUpdated = updater
    }

    private fun pendingExcludedTrashIds(context: Context, owner: String?): Set<String> {
        val inFlight = synchronized(pendingRecentlyDeletedMutations) { pendingRecentlyDeletedMutations.toSet() }
        val queued = ICloudTrashJournal.pendingIds(context, owner)
        return inFlight + queued
    }

    private fun applyRemoteRecentlyDeleted(
        context: Context,
        remoteDeleted: List<RDeletedItem>,
        detailsByGuid: Map<String, RDetail> = emptyMap(),
        imagePathsByAttachmentGuid: Map<String, String> = emptyMap(),
        urgentGuids: Set<String> = emptySet(),
    ): Boolean {
        val excluded = pendingExcludedTrashIds(context, account?.email)
        val current = currentRecentlyDeletedProvider?.invoke() ?: RecentlyDeletedStore.load(context)
        val merged = mergeICloudRecentlyDeleted(
            current,
            remoteDeleted,
            pendingExcludedIds = excluded,
            detailsByGuid = detailsByGuid,
            imagePathsByAttachmentGuid = imagePathsByAttachmentGuid,
            urgentGuids = urgentGuids,
        )
        if (merged == current) return false
        val updater = onRecentlyDeletedUpdated
        if (updater != null) {
            updater(merged)
        } else {
            RecentlyDeletedStore.save(context, merged)
        }
        return true
    }

    fun initialize(context: Context) {
        val app = context.applicationContext
        if (!initialized) {
            initialized = true
            val p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            p.getString(KEY_EMAIL, null)?.takeIf { it.isNotBlank() }?.let {
                account = ICloudAccount(it)
            }
            enabled = p.getBoolean(KEY_ENABLED, false)
            syncMode = ICloudSyncMode.of(p.getString(KEY_MODE, null))
            lastSyncedAt = p.getLong(KEY_LAST_SYNC, 0L)
            initialSyncConfirmed = isICloudStagingActive(
                activated = p.getBoolean(KEY_ACTIVATED, false),
                enabled = enabled,
                lastSyncedAt = lastSyncedAt,
            )
            listCount = p.getInt(KEY_LIST_COUNT, 0)
            reminderCount = p.getInt(KEY_REMINDER_COUNT, 0)
            val owner = account?.email
            hasPendingChanges = ICloudJournal.has(app, owner) || ICloudTrashJournal.has(app, owner)
            if (hasPendingChanges && status is ICloudSyncStatus.Idle) {
                status = ICloudSyncStatus.Pending
            }
        }
        ensureEngine(app)
    }

    private fun ensureEngine(context: Context): Result<Account> = runCatching {
        val store = secretStore ?: ICloudKeystoreSecretStore(context).also { secretStore = it }
        if (engineStarted.compareAndSet(false, true)) {
            startQuinceEngine(store)
        }
        engineAccount ?: run {
            val stateDir = File(context.noBackupFilesDir, "skykeep_engine").apply { mkdirs() }
            Account(stateDir.absolutePath).also { engineAccount = it }
        }
    }

    private fun engineMessage(t: Throwable): String =
        (t as? EngineException.Failed)?.reason ?: t.message ?: "iCloud engine error"

    private fun cancelRetry() {
        retryJob?.cancel()
        retryJob = null
    }

    private fun scheduleAutoRetry(context: Context) {
        val app = context.applicationContext
        val owner = account?.email ?: return
        if (!enabled || !syncMode.allowsUpload || status is ICloudSyncStatus.AdpBlocked) return
        val hasWork = hasPendingChanges ||
            ICloudJournal.has(app, owner) ||
            ICloudTrashJournal.has(app, owner) ||
            pendingRows.isNotEmpty()
        if (!hasWork) return
        val delayMs = RETRY_DELAYS_MS[retryAttempt.coerceAtMost(RETRY_DELAYS_MS.lastIndex)]
        retryAttempt = (retryAttempt + 1).coerceAtMost(RETRY_DELAYS_MS.size)
        retryJob?.cancel()
        retryJob = scope.launch {
            delay(delayMs)
            if (enabled && account?.email == owner && !syncRunner.busy) {
                syncNow(app, silent = true)
            }
        }
    }

    private fun cancelSync() {
        syncRunner.cancel()
        engineAccount?.cancelRemindersPass()
    }

    fun setEnabled(context: Context, value: Boolean) {
        enabled = value
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, value).apply()
        if (value && account != null) {
            ICloudSyncJobService.schedule(context)
        } else {
            pendingSyncJob?.cancel()
            pendingSyncJob = null
            cancelRetry()
            cancelSync()
            dirtyWhileSyncing = false
            currentStepLabel = null
            if (status is ICloudSyncStatus.Syncing) {
                status = ICloudSyncStatus.Idle
            }
            ICloudSyncJobService.cancel(context)
            android.util.Log.i("ICloudSync", "sync stopped immediately (enabled=false)")
        }
    }

    fun setSyncMode(context: Context, mode: ICloudSyncMode) {
        if (mode == syncMode) return
        syncMode = mode
        pendingSyncJob?.cancel()
        cancelRetry()
        cancelSync()
        currentStepLabel = null
        status = if (hasPendingChanges) ICloudSyncStatus.Pending else ICloudSyncStatus.Idle
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_MODE, mode.key).apply()
    }

    private fun buildPreview(acc: Account): ICloudPreviewSummary {
        val lists = acc.reminderLists()
        val counts = acc.reminderCounts()
        val summaries = lists.mapIndexed { idx, l ->
            ICloudListSummary(
                id = l.guid,
                name = l.title,
                colorArgb = l.colour?.let { runCatching { android.graphics.Color.parseColor(it) }.getOrNull() }
                    ?: when (idx % 6) {
                        0 -> 0xFFD07252.toInt()
                        1 -> 0xFFFF9500.toInt()
                        2 -> 0xFF34C759.toInt()
                        3 -> 0xFF5856D6.toInt()
                        4 -> 0xFF30B0C7.toInt()
                        else -> 0xFF8E8E93.toInt()
                    },
                count = l.open.toInt(),
            )
        }
        return ICloudPreviewSummary(
            listCount = lists.size,
            reminderCount = counts.all.toInt(),
            lists = summaries,
        )
    }

    suspend fun beginSignIn(context: Context, email: String, password: String): ICloudAuthResult =
        withContext(Dispatchers.IO) {
            val acc = ensureEngine(context.applicationContext).getOrElse {
                return@withContext ICloudAuthResult.Failed(engineMessage(it))
            }
            runCatching {
                when (acc.signIn(email.trim(), password)) {
                    SignIn.NEEDS_CODE -> ICloudAuthResult.NeedsTwoFactor("active")
                    SignIn.COMPLETE -> {
                        withContext(Dispatchers.Main) { authDownloading = true }
                        val synced = try { acc.remindersSync(allowUpload = false) } finally {
                            withContext(Dispatchers.Main) { authDownloading = false }
                        }
                        if (synced.paused) {
                            status = ICloudSyncStatus.AdpBlocked
                            return@runCatching ICloudAuthResult.AdpBlocked
                        }
                        val preview = buildPreview(acc)
                        val info = ICloudAccount(acc.appleId() ?: email.trim(), acc.accountTag())
                        pendingPreview = preview
                        saveAccount(context, info)
                        ICloudAuthResult.Authenticated(info, preview)
                    }
                }
            }.getOrElse { ICloudAuthResult.Failed(engineMessage(it)) }
        }

    suspend fun submitTwoFactor(context: Context, code: String): ICloudAuthResult =
        withContext(Dispatchers.IO) {
            val acc = ensureEngine(context.applicationContext).getOrElse {
                return@withContext ICloudAuthResult.Failed(engineMessage(it))
            }
            runCatching {
                acc.submitCode(code.trim())
                withContext(Dispatchers.Main) { authDownloading = true }
                val synced = try { acc.remindersSync(allowUpload = false) } finally {
                    withContext(Dispatchers.Main) { authDownloading = false }
                }
                if (synced.paused) {
                    status = ICloudSyncStatus.AdpBlocked
                    return@runCatching ICloudAuthResult.AdpBlocked
                }
                val preview = buildPreview(acc)
                val info = ICloudAccount(acc.appleId() ?: account?.email.orEmpty(), acc.accountTag())
                pendingPreview = preview
                saveAccount(context, info)
                ICloudAuthResult.Authenticated(info, preview)
            }.getOrElse { ICloudAuthResult.Failed(engineMessage(it)) }
        }

    suspend fun resendTwoFactor(context: Context): Result<Unit> =
        withContext(Dispatchers.IO) {
            val acc = ensureEngine(context.applicationContext).getOrElse { return@withContext Result.failure(it) }
            runCatching { acc.resendToDevices() }
        }

    fun confirmInitialSync(context: Context, strategy: ICloudMergeStrategy) {
        initialSyncConfirmed = true
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ACTIVATED, true).apply()
        setEnabled(context, true)
        pendingPreview = null
        if (currentListsProvider == null) {
            pendingInitialStrategy = strategy
        } else {
            syncNow(context, strategy)
        }
    }

    fun startPendingInitialSync(context: Context) {
        val strategy = pendingInitialStrategy ?: return
        pendingInitialStrategy = null
        syncNow(context, strategy)
    }

    internal fun attachmentCacheFile(context: Context, attachmentGuid: String): File {
        val dir = File(context.applicationContext.filesDir, "icloud_attachments").apply { mkdirs() }
        val digest = MessageDigest.getInstance("SHA-256").digest(attachmentGuid.toByteArray())
        val name = Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        return File(dir, "$name.img")
    }

    private suspend fun loadDetailsAndImages(
        context: Context,
        acc: Account,
        lists: List<RList>,
    ): Triple<Map<String, RDetail>, Map<String, String>, Map<String, List<RSection>>> {
        val detailsByGuid = acc.requiredReminderDetails()
        val imagePaths = mutableMapOf<String, String>()
        // Keep large or unavailable attachments from holding up reminder updates.
        // Later passes resume from the files already cached.
        val imageDeadline = android.os.SystemClock.elapsedRealtime() + 10_000L
        for (d in detailsByGuid.values) {
            currentCoroutineContext().ensureActive()
            for (attGuid in d.images) {
                currentCoroutineContext().ensureActive()
                val target = attachmentCacheFile(context, attGuid)
                if (target.isFile && target.length() > 0L) {
                    imagePaths[attGuid] = target.absolutePath
                } else if (android.os.SystemClock.elapsedRealtime() < imageDeadline) {
                    val ok = runCatching { acc.reminderAttachmentFile(attGuid, target.absolutePath) }
                        .onFailure { android.util.Log.e("ICloudSync", "download attachment $attGuid failed: $it") }
                        .getOrDefault(false)
                    if (ok && target.isFile && target.length() > 0L) {
                        imagePaths[attGuid] = target.absolutePath
                    }
                }
            }
        }
        val sectionsByList = mutableMapOf<String, List<RSection>>()
        for (l in lists) {
            currentCoroutineContext().ensureActive()
            sectionsByList[l.guid] = acc.reminderSections(l.guid)
        }
        return Triple(detailsByGuid, imagePaths, sectionsByList)
    }

    internal data class FlatEntry(
        val listId: String,
        val parentGuid: String?, // null for top-level, parent's bare guid for subtask
        val parentLocalId: String?, // used when a brand-new subtask is created under a brand-new parent
        val reminder: ListReminder,
    )

    internal fun flattenICloudLists(lists: Map<String, UserList>): Map<String, FlatEntry> {
        val out = LinkedHashMap<String, FlatEntry>()
        for ((listId, list) in lists) {
            for (r in list.reminders) {
                out[r.id] = FlatEntry(listId = listId, parentGuid = null, parentLocalId = null, reminder = r)
                val parentGuid = if (r.id.startsWith(ICLOUD_ID_PREFIX)) r.id.removePrefix(ICLOUD_ID_PREFIX) else null
                for (sub in r.subtasks) {
                    val subReminder = (sub.details ?: ListReminder(
                        id = sub.id,
                        title = sub.title,
                        completed = sub.completed,
                    )).copy(
                        id = sub.id,
                        title = sub.title,
                        completed = sub.completed,
                    )
                    out[sub.id] = FlatEntry(
                        listId = listId,
                        parentGuid = parentGuid,
                        parentLocalId = if (parentGuid == null) r.id else null,
                        reminder = subReminder,
                    )
                }
            }
        }
        return out
    }

    @Suppress("DEPRECATION")
    internal fun geocodeLocation(context: Context, name: String): Pair<Double, Double>? {
        val cleaned = name.replace(Regex("\\s+"), " ").trim()
        if (cleaned.isEmpty()) return null
        val fromPlatform = runCatching {
            android.location.Geocoder(context.applicationContext)
                .getFromLocationName(cleaned, 1)
                ?.firstOrNull()
                ?.let { it.latitude to it.longitude }
        }.getOrNull()
        if (fromPlatform != null) return fromPlatform
        val fromPhoton = runCatching {
            val ranked = placeChoices(emptyList(), searchPhotonBlocking(cleaned), query = cleaned)
            ranked.firstOrNull()?.let { it.latitude to it.longitude }
        }.getOrNull()
        if (fromPhoton != null) return fromPhoton
        return runCatching {
            val encoded = java.net.URLEncoder.encode(cleaned, "UTF-8")
            val url = java.net.URL("https://nominatim.openstreetmap.org/search?format=json&limit=1&q=$encoded")
            val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", "ChronoReminders/1.0 (Android)")
            }
            try {
                if (conn.responseCode != 200) return@runCatching null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = org.json.JSONArray(body)
                if (arr.length() == 0) return@runCatching null
                val first = arr.getJSONObject(0)
                val lat = first.optString("lat").toDoubleOrNull() ?: return@runCatching null
                val lon = first.optString("lon").toDoubleOrNull() ?: return@runCatching null
                lat to lon
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    internal data class ImageMeta(
        val width: Int,
        val height: Int,
        val uti: String,
        val ext: String,
        val uploadFileName: String,
    )

    internal fun readImageMeta(path: String): ImageMeta {
        val file = File(path)
        val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(path, opts)
        val w = opts.outWidth.coerceAtLeast(1)
        val h = opts.outHeight.coerceAtLeast(1)
        val header = ByteArray(16)
        val read = runCatching {
            file.inputStream().use { it.read(header) }
        }.getOrDefault(0)
        val mime = opts.outMimeType?.lowercase().orEmpty()
        val (uti, ext) = when {
            read >= 8 &&
                header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
                header[2] == 0x4E.toByte() && header[3] == 0x47.toByte() -> "public.png" to "png"
            read >= 3 &&
                header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() &&
                header[2] == 0xFF.toByte() -> "public.jpeg" to "jpg"
            read >= 12 &&
                String(header, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                String(header, 8, 4, Charsets.US_ASCII) == "WEBP" -> "org.webmproject.webp" to "webp"
            read >= 6 &&
                String(header, 0, 4, Charsets.US_ASCII) == "GIF8" -> "com.compuserve.gif" to "gif"
            read >= 12 &&
                String(header, 4, 4, Charsets.US_ASCII) == "ftyp" -> "public.heic" to "heic"
            mime == "image/png" -> "public.png" to "png"
            mime == "image/webp" -> "org.webmproject.webp" to "webp"
            mime == "image/heic" || mime == "image/heif" -> "public.heic" to "heic"
            mime == "image/gif" -> "com.compuserve.gif" to "gif"
            else -> "public.jpeg" to "jpg"
        }
        val base = file.nameWithoutExtension.ifBlank { "image" }
        return ImageMeta(w, h, uti, ext, "$base.$ext")
    }

    private fun parseRustUnsentRows(
        context: Context,
        unsentRaw: List<String>,
        lists: List<RList>,
        groups: List<RGroup>,
        smartLists: List<RSmartList>,
        open: List<RItem>,
        completed: List<RItem>,
        deleted: List<RDeletedItem>,
    ): List<ICloudPendingRow> {
        if (unsentRaw.isEmpty()) return emptyList()
        val labels = context.resources.getStringArray(R.array.icloud_change_fields)
        val titles = buildMap {
            lists.forEach { put(it.guid, it.title) }
            groups.forEach { put(it.guid, it.title) }
            smartLists.forEach { s -> s.title?.let { put(s.guid, it) } }
            open.forEach { put(it.guid, it.title) }
            completed.forEach { put(it.guid, it.title) }
            deleted.forEach { put(it.guid, it.title) }
        }
        return unsentRaw.mapNotNull { raw ->
            runCatching {
                val o = JSONObject(raw)
                val id = o.optString("id")
                val kind = o.optString("kind")
                val field = when {
                    kind.contains("delete", true) -> labels[CloudField.Delete.ordinal]
                    kind.contains("create", true) || kind.contains("add", true) -> labels[CloudField.New.ordinal]
                    kind.contains("tick", true) || kind.contains("complete", true) -> labels[CloudField.Done.ordinal]
                    kind.contains("list", true) -> labels[CloudField.List.ordinal]
                    else -> labels[CloudField.Edit.ordinal]
                }
                ICloudPendingRow(
                    title = titles[id]?.takeIf { it.isNotBlank() } ?: id.substringAfter('/'),
                    field = field,
                    error = o.optString("error").takeIf { it.isNotBlank() },
                    retry = if (o.has("retry") && !o.isNull("retry")) o.optLong("retry") else null,
                )
            }.getOrNull()
        }
    }

    private fun trashActionRows(context: Context, actions: List<PendingTrashAction>): List<ICloudPendingRow> {
        if (actions.isEmpty()) return emptyList()
        val labels = context.resources.getStringArray(R.array.icloud_change_fields)
        return actions.map { action ->
            val field = labels[if (action.kind == TrashActionKind.Recover) CloudField.Recover.ordinal else CloudField.Purge.ordinal]
            ICloudPendingRow(
                title = action.title.ifBlank { action.id.removePrefix(ICLOUD_ID_PREFIX).substringAfter('/') },
                field = field,
                error = action.error,
            )
        }
    }

    private data class SyncPassOutcome(
        val result: ICloudSyncResult,
        val change: CloudChangeSet?,
        val receipts: ICloudReceipts?,
        val failedRows: List<ICloudPendingRow>,
        val unconfirmedSteps: List<Pair<String, CloudField>>,
        val firstUploadError: String?,
        val remainingTrash: List<PendingTrashAction>,
        val uploadedPinIds: Set<String> = emptySet(),
    ) {
        val uploadsConfirmed get() = firstUploadError == null && unconfirmedSteps.isEmpty() &&
            result.waiting == 0 && result.refused.isEmpty() && result.unsentRaw.isEmpty()
    }

    private suspend fun executeSyncPass(
        app: Context,
        acc: Account,
        owner: String?,
        allowUpload: Boolean,
        publishProgress: Boolean,
    ): SyncPassOutcome {
        val labels = app.resources.getStringArray(R.array.icloud_change_fields)
        fun checkSession() {
            if (!enabled || account?.email != owner || allowUpload != syncMode.allowsUpload) {
                throw kotlinx.coroutines.CancellationException("iCloud account or mode changed")
            }
        }
        checkSession()
        // In Download Only, plan without executing. The partial merge uses these IDs
        // to protect unsent edits while still downloading unrelated changes.
        val change = owner?.let { ICloudJournal.read(app, it) }
        val receipts = change?.let { ICloudReceipts(app, it.token) }
        val builtInSmartGuids = runCatching {
            acc.reminderSmartLists().filter { it.kind != "custom" }.associate { it.kind to it.guid }
        }.getOrDefault(emptyMap())
        val preSidebar = runCatching { ICloudSidebar(acc.reminderSidebar(), acc.reminderSmartLists()) }.getOrNull()
        val hintAliases = loadHintAliases(app)
        val upload = if (change != null && receipts != null) {
            ICloudUpload(
                app,
                acc,
                change,
                receipts,
                ICloudImageIndex(app, checkNotNull(owner)),
                builtInSmartGuids = builtInSmartGuids,
                hintAliases = hintAliases,
                hasPinnedHint = preSidebar?.hasPinnedHint == true,
                existingHintOrder = preSidebar?.pinnedHintOrder.orEmpty(),
            ).apply { plan() }
        } else null
        val trashActions = if (allowUpload && owner != null) ICloudTrashJournal.list(app, owner) else emptyList()

        val scheduled = if (allowUpload) upload?.steps.orEmpty() else emptyList()
        val phase01 = scheduled.filter { it.phase <= 1 }
        val phase2 = scheduled.filter { it.phase >= 2 }
        val totalSteps = phase01.size + phase2.size + trashActions.size
        var doneSteps = 0
        val failedRows = mutableListOf<ICloudPendingRow>()
        if (!allowUpload) upload?.steps?.mapTo(failedRows) { it.row }
        var firstUploadError: String? = null
        val uploadedPinIds = mutableSetOf<String>()

        suspend fun reportStep(stepLabel: String?) {
            if (!publishProgress) return
            val d = doneSteps
            val t = totalSteps
            withContext(Dispatchers.Main.immediate) {
                if (enabled) {
                    status = ICloudSyncStatus.Syncing(d, t)
                    currentStepLabel = stepLabel
                }
            }
        }

        suspend fun runUploadSteps(steps: List<UploadStep>): Int {
            var succeeded = 0
            for (step in steps) {
                currentCoroutineContext().ensureActive()
                if (!enabled) throw kotlinx.coroutines.CancellationException("sync disabled")
                reportStep("${step.row.field} · ${step.row.title}")
                checkSession()
                val res = runCatching {
                    step.apply()
                    receipts!!.put(step.key, step.value)
                }
                doneSteps += 1
                res.onSuccess {
                    succeeded += 1
                    if (step.field == CloudField.Pin || step.id == "pinned_order") {
                        uploadedPinIds += receipts!!.mapped(step.id)
                    }
                }.onFailure { err ->
                    if (err is kotlinx.coroutines.CancellationException) throw err
                    val msg = engineMessage(err)
                    android.util.Log.e("ICloudSync", "upload step failed (${step.row.field} ${step.row.title}): $msg")
                    if (firstUploadError == null) firstUploadError = msg
                    failedRows += step.row.copy(error = msg)
                }
                reportStep(null)
            }
            return succeeded
        }

        if (publishProgress && upload != null) {
            val planned = upload.steps.map { it.row } + trashActionRows(app, trashActions)
            withContext(Dispatchers.Main.immediate) {
                if (planned.isNotEmpty()) pendingRows = planned
            }
        }
        runUploadSteps(phase01)

        reportStep(app.getString(R.string.icloud_status_syncing))
        currentCoroutineContext().ensureActive()
        checkSession()
        var summary = acc.remindersSync(allowUpload)
        currentCoroutineContext().ensureActive()

        if (!summary.paused) {
            val phase2Succeeded = runUploadSteps(phase2)
            var trashMutated = false
            if (owner != null && trashActions.isNotEmpty()) {
                val recovers = trashActions.filter { it.kind == TrashActionKind.Recover }
                for (action in recovers) {
                    currentCoroutineContext().ensureActive()
                    if (!enabled) throw kotlinx.coroutines.CancellationException("sync disabled")
                    val field = labels[CloudField.Recover.ordinal]
                    val title = action.title.ifBlank { action.id.removePrefix(ICLOUD_ID_PREFIX).substringAfter('/') }
                    reportStep("$field · $title")
                    val targetGuid = action.targetListId?.let { tid ->
                        when {
                            tid.startsWith(ICLOUD_ID_PREFIX) -> tid.removePrefix(ICLOUD_ID_PREFIX)
                            receipts != null -> receipts.get("id/$tid")
                            else -> null
                        }
                    }
                    val res = runCatching {
                        checkSession()
                        acc.reminderRecover(action.id.removePrefix(ICLOUD_ID_PREFIX), targetGuid)
                    }
                    doneSteps += 1
                    res.onSuccess {
                        ICloudTrashJournal.remove(app, owner, setOf(action.id))
                        trashMutated = true
                    }.onFailure { err ->
                        if (err is kotlinx.coroutines.CancellationException) throw err
                        val msg = engineMessage(err)
                        android.util.Log.e("ICloudSync", "trash recover retry failed (${action.id}): $msg")
                        ICloudTrashJournal.markError(app, owner, setOf(action.id), msg)
                        if (firstUploadError == null) firstUploadError = msg
                    }
                }
                val purges = trashActions.filter { it.kind == TrashActionKind.Purge }
                for (batch in purges.chunked(32)) {
                    currentCoroutineContext().ensureActive()
                    if (!enabled) throw kotlinx.coroutines.CancellationException("sync disabled")
                    val field = labels[CloudField.Purge.ordinal]
                    reportStep("$field · ${batch.size}")
                    val guids = batch.map { it.id.removePrefix(ICLOUD_ID_PREFIX) }
                    checkSession()
                    val res = runCatching { acc.reminderPurgeBatch(guids) }
                    doneSteps += batch.size
                    res.onSuccess { confirmed ->
                        val confirmedSet = confirmed.toSet()
                        val confirmedIds = guids.filter { it in confirmedSet }.mapTo(mutableSetOf()) { ICLOUD_ID_PREFIX + it }
                        val unconfirmedIds = batch.map { it.id }.filterNot { it in confirmedIds }.toSet()
                        if (confirmedIds.isNotEmpty()) {
                            ICloudTrashJournal.remove(app, owner, confirmedIds)
                            withContext(Dispatchers.Main.immediate) { removeConfirmed(app, confirmedIds) }
                        }
                        if (unconfirmedIds.isNotEmpty()) {
                            val msg = app.getString(R.string.icloud_purge_incomplete, unconfirmedIds.size)
                            ICloudTrashJournal.markError(app, owner, unconfirmedIds, msg)
                            if (firstUploadError == null) firstUploadError = msg
                        }
                    }.onFailure { err ->
                        if (err is kotlinx.coroutines.CancellationException) throw err
                        val msg = engineMessage(err)
                        android.util.Log.e("ICloudSync", "trash purge retry failed: $msg")
                        ICloudTrashJournal.markError(app, owner, batch.mapTo(mutableSetOf()) { it.id }, msg)
                        if (firstUploadError == null) firstUploadError = msg
                    }
                }
            }
            if ((phase2Succeeded > 0 || trashMutated) && enabled) {
                reportStep(app.getString(R.string.icloud_status_syncing))
                currentCoroutineContext().ensureActive()
                checkSession()
                summary = acc.remindersSync(allowUpload)
                currentCoroutineContext().ensureActive()
            }
        }

        val lists = acc.reminderLists()
        if (!enabled) throw kotlinx.coroutines.CancellationException("sync disabled")
        checkSession()
        val groups = acc.reminderGroups()
        val urgent = acc.reminderUrgentStates()
        val urgentGuids = urgent.enabled.toSet()
        val unknownUrgentGuids = urgent.unknown.toSet()
        val sidebarRaw = acc.reminderSidebar()
        val smartLists = acc.reminderSmartLists()
        val unsentRaw = acc.reminderUnsent()
        val open = lists.flatMap { l ->
            currentCoroutineContext().ensureActive()
            acc.reminders(RView.List(l.guid, completed = false))
        }
        val completed = acc.reminders(RView.Completed)
        val deletedItems = acc.remindersRecentlyDeleted()
        val (detailsByGuid, imagePaths, sectionsByList) = loadDetailsAndImages(app, acc, lists)
        checkSession()
        val remainingTrash = ICloudTrashJournal.list(app, owner)
        val unconfirmedSteps = if (upload != null && receipts != null) {
            upload.steps.filter { receipts.get(it.key) != it.value }.map { it.id to it.field }
        } else emptyList()

        val result = ICloudSyncResult(
            listCount = summary.lists.toInt(),
            reminderCount = summary.reminders.toInt(),
            waiting = summary.waiting.toInt(),
            refused = summary.refused,
            paused = summary.paused,
            lists = lists,
            openItems = open,
            completedItems = completed,
            detailsByGuid = detailsByGuid,
            imagePathsByAttachmentGuid = imagePaths,
            sectionsByListGuid = sectionsByList,
            groups = groups,
            urgentGuids = urgentGuids,
            unknownUrgentGuids = unknownUrgentGuids,
            deletedItems = deletedItems,
            sidebarRaw = sidebarRaw,
            smartLists = smartLists,
            unsentRaw = unsentRaw,
        )
        return SyncPassOutcome(
            result = result,
            change = change,
            receipts = receipts,
            failedRows = failedRows,
            unconfirmedSteps = unconfirmedSteps,
            firstUploadError = firstUploadError,
            remainingTrash = remainingTrash,
            uploadedPinIds = uploadedPinIds,
        )
    }

    private fun startSync(context: Context, work: suspend () -> Unit) {
        dirtyWhileSyncing = false
        syncRunner.start(
            onError = {
                currentStepLabel = null
                status = ICloudSyncStatus.Error(engineMessage(it))
                scheduleAutoRetry(context)
            },
            onFinish = {
                currentStepLabel = null
                if (status is ICloudSyncStatus.Syncing) status = ICloudSyncStatus.Idle
                if (dirtyWhileSyncing && enabled && status !is ICloudSyncStatus.Error && status !is ICloudSyncStatus.AdpBlocked) {
                    dirtyWhileSyncing = false
                    syncNow(context, silent = true)
                }
            },
            work = work,
        )
    }

    fun isSyncBusy(): Boolean = syncRunner.busy

    fun retryRefused(context: Context, id: Long) {
        val app = context.applicationContext
        if (!enabled || account == null || !syncMode.allowsUpload) return
        retryAttempt = 0
        cancelRetry()
        scope.launch {
            withContext(Dispatchers.IO) {
                if (!enabled || !syncMode.allowsUpload) return@withContext
                runCatching { ensureEngine(app).getOrThrow().reminderRetryRefused(id) }
                    .onFailure { android.util.Log.e("ICloudSync", "reminderRetryRefused($id) failed: $it") }
            }
            syncNow(app, silent = false)
        }
    }

    fun syncNow(
        context: Context,
        strategy: ICloudMergeStrategy? = ICloudMergeStrategy.MergeWithLocal,
        silent: Boolean = false,
    ) {
        val app = context.applicationContext
        if (!initialized) initialize(app)
        if (!enabled || account == null) return
        if (syncRunner.busy) {
            if (!silent && status !is ICloudSyncStatus.Syncing) status = ICloudSyncStatus.Syncing()
            return
        }
        pendingSyncJob?.cancel()
        pendingSyncJob = null
        cancelRetry()
        if (!silent) {
            retryAttempt = 0
            status = ICloudSyncStatus.Syncing()
        }
        val owner = account?.email
        val allowUpload = syncMode.allowsUpload
        val mergeStrategy = strategy ?: ICloudMergeStrategy.MergeWithLocal

        startSync(app) {
            val revision = UserListStore.changes.current()
            val startedMode = syncMode
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val acc = ensureEngine(app).getOrThrow()
                    executeSyncPass(
                        app = app,
                        acc = acc,
                        owner = owner,
                        allowUpload = allowUpload,
                        publishProgress = !silent || ICloudJournal.has(app, owner) || ICloudTrashJournal.has(app, owner),
                    )
                }
            }
            outcome.onSuccess { pass ->
                if (!enabled || account?.email != owner || startedMode != syncMode) return@onSuccess
                // A pending asynchronous save may not yet have a journal token. Never replace it
                // with an older cloud snapshot, including when the old upload was acknowledged.
                if (!UserListStore.changes.isCurrent(revision)) {
                    dirtyWhileSyncing = true
                    status = ICloudSyncStatus.Pending
                    return@onSuccess
                }
                val payload = pass.result
                val sidebar = runCatching { ICloudSidebar(payload.sidebarRaw, payload.smartLists) }.getOrNull()
                val rustRows = parseRustUnsentRows(
                    app,
                    payload.unsentRaw,
                    payload.lists,
                    payload.groups,
                    payload.smartLists,
                    payload.openItems,
                    payload.completedItems,
                    payload.deletedItems,
                )
                val trashRows = trashActionRows(app, pass.remainingTrash)
                val combinedPending = pass.failedRows + trashRows + rustRows
                pendingRows = combinedPending
                currentStepLabel = null

                if (payload.paused) {
                    status = ICloudSyncStatus.AdpBlocked
                    return@onSuccess
                }

                val allUploadedCleanly = allowUpload && pass.uploadsConfirmed

                if (pass.change != null && pass.receipts != null) {
                    if (allUploadedCleanly) {
                        val remappedLists = pass.receipts.remap(pass.change.after)
                        val remappedPins = pass.change.pins.map { pass.receipts.mapped(it) }
                        val finalLists = if (syncMode != ICloudSyncMode.UploadOnly) {
                            mergeICloudIntoLocalLists(
                                localLists = remappedLists,
                                remoteLists = payload.lists,
                                openItems = payload.openItems,
                                completedItems = payload.completedItems,
                                strategy = mergeStrategy,
                                detailsByGuid = payload.detailsByGuid,
                                imagePathsByAttachmentGuid = payload.imagePathsByAttachmentGuid,
                                sectionsByListGuid = payload.sectionsByListGuid,
                                groups = payload.groups,
                                urgentGuids = payload.urgentGuids,
                                unknownUrgentGuids = payload.unknownUrgentGuids,
                                sidebar = sidebar,
                            )
                        } else {
                            remappedLists
                        }
                        val validIds = finalLists.filterNot { it.isGroup }.mapTo(mutableSetOf()) { it.id }
                        val finalPins = if (syncMode != ICloudSyncMode.UploadOnly) {
                            mergeICloudPins(remappedPins, sidebar?.pins, validIds, mergeStrategy, pass.uploadedPinIds)
                        } else {
                            remappedPins.filter { it in validIds }.distinct()
                        }
                        val finalSmartPrefs = if (syncMode != ICloudSyncMode.UploadOnly) {
                            mergeICloudSmartPrefs(pass.change.smartPrefs, sidebar, validIds, pass.uploadedPinIds, loadHintAliases(app))
                        } else {
                            pass.change.smartPrefs
                        }
                        val encoded = withContext(Dispatchers.Default) { UserListStore.encodeLists(finalLists) }
                        if (!enabled || account?.email != owner || startedMode != syncMode) return@onSuccess
                        val committed = ICloudJournal.finish(app, pass.change, encoded, revision, finalPins, finalSmartPrefs)
                        if (!committed) {
                            dirtyWhileSyncing = true
                            hasPendingChanges = true
                            status = ICloudSyncStatus.Pending
                            return@onSuccess
                        }
                        val currentLists = currentListsProvider?.invoke()
                        if (currentLists == null || finalLists != currentLists) {
                            runWithoutSyncTrigger { onListsUpdated?.invoke(finalLists) }
                            runCatching { ReminderAlarmScheduler.scheduleAll(app, finalLists) }
                        }
                        val currentPins = currentPinsProvider?.invoke()
                        if (currentPins == null || finalPins != currentPins) {
                            runWithoutSyncTrigger { onPinsUpdated?.invoke(finalPins) }
                        }
                        val currentSmartPrefs = currentSmartPrefsProvider?.invoke()
                        if (currentSmartPrefs == null || finalSmartPrefs != currentSmartPrefs) {
                            runWithoutSyncTrigger { onSmartPrefsUpdated?.invoke(finalSmartPrefs) }
                        }
                    } else if (syncMode != ICloudSyncMode.UploadOnly) {
                        // Upload was incomplete: pull non-conflicting remote changes while keeping
                        // unconfirmed/failed/refused local items and their baselines intact for retry.
                        val partial = mergeRemoteWhileUploadPending(
                            change = pass.change,
                            remoteLists = payload.lists,
                            openItems = payload.openItems,
                            completedItems = payload.completedItems,
                            strategy = mergeStrategy,
                            detailsByGuid = payload.detailsByGuid,
                            imagePathsByAttachmentGuid = payload.imagePathsByAttachmentGuid,
                            sectionsByListGuid = payload.sectionsByListGuid,
                            groups = payload.groups,
                            urgentGuids = payload.urgentGuids,
                            unknownUrgentGuids = payload.unknownUrgentGuids,
                            sidebar = sidebar,
                            unconfirmedSteps = pass.unconfirmedSteps,
                            unsentIds = parseUnsentIds(payload.unsentRaw),
                            receiptMappedLocalToGuid = pass.receipts.mappedIds(),
                            uploadedPinIds = pass.uploadedPinIds,
                            hintAliases = loadHintAliases(app),
                        )
                        val (basePayload, afterPayload) = withContext(Dispatchers.Default) {
                            UserListStore.encodeLists(partial.newBase) to UserListStore.encodeLists(partial.newAfter)
                        }
                        if (!enabled || account?.email != owner || startedMode != syncMode) return@onSuccess
                        val advanced = ICloudJournal.advance(
                            app, pass.change, basePayload, afterPayload, revision,
                            partial.newOldPins,
                            partial.newPins,
                            partial.newOldSmartPrefs,
                            partial.newSmartPrefs,
                        )
                        if (!advanced) {
                            dirtyWhileSyncing = true
                            hasPendingChanges = true
                            status = ICloudSyncStatus.Pending
                            return@onSuccess
                        }
                        pruneConvergedReceipts(pass.receipts, partial)
                        val currentLists = currentListsProvider?.invoke()
                        if (currentLists == null || partial.newAfter != currentLists) {
                            runWithoutSyncTrigger { onListsUpdated?.invoke(partial.newAfter) }
                            runCatching { ReminderAlarmScheduler.scheduleAll(app, partial.newAfter) }
                        }
                        val currentPins = currentPinsProvider?.invoke()
                        if (currentPins == null || partial.newPins != currentPins) {
                            runWithoutSyncTrigger { onPinsUpdated?.invoke(partial.newPins) }
                        }
                        val currentSmartPrefs = currentSmartPrefsProvider?.invoke()
                        if (currentSmartPrefs == null || partial.newSmartPrefs != currentSmartPrefs) {
                            runWithoutSyncTrigger { onSmartPrefsUpdated?.invoke(partial.newSmartPrefs) }
                        }
                    }
                } else {
                    if (dirtyWhileSyncing || ICloudJournal.has(app, owner)) {
                        dirtyWhileSyncing = true
                        hasPendingChanges = true
                        status = ICloudSyncStatus.Pending
                        return@onSuccess
                    }
                    if (syncMode != ICloudSyncMode.UploadOnly) {
                        val current = currentListsProvider?.invoke() ?: UserListStore.load(app)
                        val merged = mergeICloudIntoLocalLists(
                            localLists = current,
                            remoteLists = payload.lists,
                            openItems = payload.openItems,
                            completedItems = payload.completedItems,
                            strategy = mergeStrategy,
                            detailsByGuid = payload.detailsByGuid,
                            imagePathsByAttachmentGuid = payload.imagePathsByAttachmentGuid,
                            sectionsByListGuid = payload.sectionsByListGuid,
                            groups = payload.groups,
                            urgentGuids = payload.urgentGuids,
                            unknownUrgentGuids = payload.unknownUrgentGuids,
                            sidebar = sidebar,
                        )
                        if (merged != current) {
                            runWithoutSyncTrigger {
                                UserListStore.save(app, merged)
                                onListsUpdated?.invoke(merged)
                            }
                            runCatching { ReminderAlarmScheduler.scheduleAll(app, merged) }
                        }
                        val validIds = merged.filterNot { it.isGroup }.mapTo(mutableSetOf()) { it.id }
                        val currentPins = currentPinsProvider?.invoke() ?: UserListStore.loadPinnedListIds(app)
                        val mergedPins = mergeICloudPins(currentPins, sidebar?.pins, validIds, mergeStrategy)
                        if (mergedPins != currentPins) {
                            runWithoutSyncTrigger {
                                onPinsUpdated?.invoke(mergedPins) ?: UserListStore.savePinnedListIdsNow(app, mergedPins)
                            }
                        }
                        val currentSmartPrefs = currentSmartPrefsProvider?.invoke() ?: UserListStore.loadSmartListPreferences(app)
                        val mergedSmartPrefs = mergeICloudSmartPrefs(currentSmartPrefs, sidebar, validIds, hintAliases = loadHintAliases(app))
                        if (mergedSmartPrefs != currentSmartPrefs) {
                            runWithoutSyncTrigger {
                                onSmartPrefsUpdated?.invoke(mergedSmartPrefs) ?: UserListStore.saveSmartListPreferencesNow(app, mergedSmartPrefs)
                            }
                        }
                    }
                }

                if (syncMode != ICloudSyncMode.UploadOnly) {
                    applyRemoteRecentlyDeleted(
                        app,
                        payload.deletedItems,
                        payload.detailsByGuid,
                        payload.imagePathsByAttachmentGuid,
                        payload.urgentGuids,
                    )
                }

                val now = System.currentTimeMillis()
                lastSyncedAt = now
                listCount = payload.listCount
                reminderCount = payload.reminderCount
                val stillPending = combinedPending.isNotEmpty() || payload.waiting > 0 || payload.unsentRaw.isNotEmpty() ||
                    ICloudJournal.has(app, owner) ||
                    ICloudTrashJournal.has(app, owner)
                hasPendingChanges = stillPending

                status = when {
                    pass.firstUploadError != null -> {
                        if (!isPermanentCloudRefusal(pass.firstUploadError)) {
                            scheduleAutoRetry(app)
                        }
                        ICloudSyncStatus.Error(pass.firstUploadError)
                    }
                    payload.refused.isNotEmpty() -> {
                        ICloudSyncStatus.Error(payload.refused.first())
                    }
                    stillPending -> {
                        scheduleAutoRetry(app)
                        ICloudSyncStatus.Pending
                    }
                    else -> {
                        retryAttempt = 0
                        cancelRetry()
                        ICloudSyncStatus.Idle
                    }
                }
                app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putLong(KEY_LAST_SYNC, now)
                    .putInt(KEY_LIST_COUNT, payload.listCount)
                    .putInt(KEY_REMINDER_COUNT, payload.reminderCount)
                    .apply()
            }.onFailure { err ->
                currentStepLabel = null
                android.util.Log.e("ICloudSync", "syncNow failed: $err")
                if (err is kotlinx.coroutines.CancellationException || !enabled) {
                    if (status is ICloudSyncStatus.Syncing) status = ICloudSyncStatus.Idle
                    return@onFailure
                }
                val stillPending = ICloudJournal.has(app, owner) || ICloudTrashJournal.has(app, owner)
                if (stillPending) hasPendingChanges = true
                if (!silent || status is ICloudSyncStatus.Syncing || stillPending) {
                    status = ICloudSyncStatus.Error(engineMessage(err))
                }
                if (stillPending) scheduleAutoRetry(app)
            }
        }
    }

    /**
     * Recover soft-deleted iCloud reminders (`Deleted = 0`), optionally moving them to `targetListId`.
     * Persists into [ICloudTrashJournal] first so offline recoveries survive process death and auto-retry.
     */
    private fun refreshTrashPendingRows(app: Context, owner: String) {
        val labels = app.resources.getStringArray(R.array.icloud_change_fields)
        val trashFields = setOf(labels[CloudField.Recover.ordinal], labels[CloudField.Purge.ordinal])
        val kept = pendingRows.filterNot { it.field in trashFields }
        pendingRows = kept + trashActionRows(app, ICloudTrashJournal.list(app, owner))
    }

    fun recoverFromRecentlyDeleted(context: Context, reminderIds: Set<String>, targetListId: String?) {
        val app = context.applicationContext
        scope.launch {
            if (!initialized) initialize(app)
            val owner = resolveICloudStageOwner(
                suppressed = false,
                accountEmail = account?.email,
                activated = initialSyncConfirmed,
                enabled = enabled,
                lastSyncedAt = lastSyncedAt,
            ) ?: return@launch
            val icloudIds = reminderIds.filter { it.startsWith(ICLOUD_ID_PREFIX) }
            if (icloudIds.isEmpty()) return@launch

            val existingDeleted = currentRecentlyDeletedProvider?.invoke() ?: RecentlyDeletedStore.load(app)
            val titlesById = existingDeleted.associate { it.reminder.id to it.reminder.title }
            ICloudTrashJournal.enqueueRecover(app, owner, icloudIds, targetListId, titlesById)
            hasPendingChanges = true
            refreshTrashPendingRows(app, owner)
            if (!enabled || !syncMode.allowsUpload) {
                if (status is ICloudSyncStatus.Idle) status = ICloudSyncStatus.Pending
                return@launch
            }
            if (syncRunner.busy) {
                dirtyWhileSyncing = true
                return@launch
            }
            status = ICloudSyncStatus.Pending
            syncNow(app, silent = true)
        }
    }

    private fun removeConfirmed(context: Context, ids: Set<String>) {
        if (ids.isEmpty()) return
        val current = currentRecentlyDeletedProvider?.invoke() ?: RecentlyDeletedStore.load(context)
        val kept = current.filterNot { it.reminder.id in ids }
        if (kept.size != current.size) {
            onRecentlyDeletedUpdated?.invoke(kept) ?: RecentlyDeletedStore.save(context, kept)
        }
    }

    fun purgeFromRecentlyDeleted(context: Context, reminderIds: Set<String>) {
        val app = context.applicationContext
        if (!initialized) initialize(app)
        val (cloud, local) = reminderIds.partition { it.startsWith(ICLOUD_ID_PREFIX) }
        removeConfirmed(app, local.toSet())
        if (cloud.isEmpty()) return
        val owner = account
        if (owner == null || !enabled || syncMode == ICloudSyncMode.DownloadOnly) {
            Toast.makeText(app, R.string.icloud_purge_read_only, Toast.LENGTH_LONG).show()
            return
        }
        if (purgeProgress != null) {
            Toast.makeText(app, R.string.icloud_purge_busy, Toast.LENGTH_SHORT).show()
            return
        }
        val existingDeleted = currentRecentlyDeletedProvider?.invoke() ?: RecentlyDeletedStore.load(app)
        val titlesById = existingDeleted.associate { it.reminder.id to it.reminder.title }
        val confirmedIds = mutableSetOf<String>()
        purgeProgress = PurgeProgress(0, cloud.size)
        pendingRecentlyDeletedMutations.addAll(cloud)
        scope.launch {
            var lastError: String? = null
            try {
                syncRunner.runExclusive {
                    val acc = withContext(Dispatchers.IO) { ensureEngine(app).getOrThrow() }
                    purgeInBatches(
                        cloud,
                        send = { guids ->
                            check(account === owner && enabled && syncMode != ICloudSyncMode.DownloadOnly)
                            withContext(Dispatchers.IO) { acc.reminderPurgeBatch(guids) }
                        },
                        onBatch = { ids, progress ->
                            if (account === owner) {
                                removeConfirmed(app, ids)
                                confirmedIds.addAll(ids)
                                purgeProgress = progress
                            }
                        },
                    )
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                lastError = engineMessage(error)
                android.util.Log.e("ICloudSync", "Purge stopped after ${confirmedIds.size}/${cloud.size}", error)
            } finally {
                pendingRecentlyDeletedMutations.removeAll(cloud.toSet())
                purgeProgress = null
                val unconfirmed = cloud.filterNot { it in confirmedIds }
                if (unconfirmed.isNotEmpty() && account === owner) {
                    ICloudTrashJournal.enqueuePurge(app, owner.email, unconfirmed, titlesById)
                    if (lastError != null) {
                        ICloudTrashJournal.markError(app, owner.email, unconfirmed.toSet(), lastError)
                    }
                    hasPendingChanges = true
                    refreshTrashPendingRows(app, owner.email)
                    scheduleAutoRetry(app)
                    val message = app.getString(R.string.icloud_purge_incomplete, unconfirmed.size)
                    Toast.makeText(app, message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun publishCommittedLists(
        lists: List<UserList>, pins: List<String>, smart: List<SmartListPreference>,
    ) {
        runWithoutSyncTrigger {
            if (currentListsProvider?.invoke() != lists) onListsUpdated?.invoke(lists)
            if (currentPinsProvider?.invoke() != pins) onPinsUpdated?.invoke(pins)
            if (currentSmartPrefsProvider?.invoke() != smart) onSmartPrefsUpdated?.invoke(smart)
        }
    }

    /** Headless sync used by [ICloudSyncJobService] when the app is in the background or killed. */
    suspend fun syncInBackground(context: Context) {
        syncRunner.runIfFree { runBackgroundSync(context) }
    }

    private suspend fun runBackgroundSync(context: Context) = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        if (!initialized) initialize(app)
        val owner = account?.email ?: return@withContext
        if (!enabled || status is ICloudSyncStatus.Syncing) return@withContext
        val acc = ensureEngine(app).getOrNull() ?: return@withContext
        val revision = UserListStore.changes.current()
        val startedMode = syncMode
        val allowUpload = startedMode.allowsUpload
        fun currentPass() = enabled && account?.email == owner && startedMode == syncMode &&
            UserListStore.changes.isCurrent(revision)
        val pass = runCatching {
            executeSyncPass(app = app, acc = acc, owner = owner, allowUpload = allowUpload, publishProgress = false)
        }.onFailure {
            android.util.Log.e("ICloudSync", "background sync failed: $it")
        }.getOrNull() ?: return@withContext
        val payload = pass.result
        if (payload.paused) return@withContext
        currentCoroutineContext().ensureActive()
        if (!currentPass()) return@withContext

        val sidebar = runCatching { ICloudSidebar(payload.sidebarRaw, payload.smartLists) }.getOrNull()
        val allUploadedCleanly = allowUpload && pass.uploadsConfirmed

        if (pass.change != null && pass.receipts != null) {
            if (allUploadedCleanly) {
                val remappedLists = pass.receipts.remap(pass.change.after)
                val remappedPins = pass.change.pins.map { pass.receipts.mapped(it) }
                val finalLists = if (syncMode != ICloudSyncMode.UploadOnly) {
                    mergeICloudIntoLocalLists(
                        localLists = remappedLists,
                        remoteLists = payload.lists,
                        openItems = payload.openItems,
                        completedItems = payload.completedItems,
                        strategy = ICloudMergeStrategy.MergeWithLocal,
                        detailsByGuid = payload.detailsByGuid,
                        imagePathsByAttachmentGuid = payload.imagePathsByAttachmentGuid,
                        sectionsByListGuid = payload.sectionsByListGuid,
                        groups = payload.groups,
                        urgentGuids = payload.urgentGuids,
                        unknownUrgentGuids = payload.unknownUrgentGuids,
                        sidebar = sidebar,
                    )
                } else {
                    remappedLists
                }
                val validIds = finalLists.filterNot { it.isGroup }.mapTo(mutableSetOf()) { it.id }
                val finalPins = if (syncMode != ICloudSyncMode.UploadOnly) {
                    mergeICloudPins(remappedPins, sidebar?.pins, validIds, ICloudMergeStrategy.MergeWithLocal, pass.uploadedPinIds)
                } else {
                    remappedPins.filter { it in validIds }.distinct()
                }
                val finalSmartPrefs = if (syncMode != ICloudSyncMode.UploadOnly) {
                    mergeICloudSmartPrefs(pass.change.smartPrefs, sidebar, validIds, pass.uploadedPinIds, loadHintAliases(app))
                } else {
                    pass.change.smartPrefs
                }
                val encoded = UserListStore.encodeLists(finalLists)
                val committed = withContext(Dispatchers.Main.immediate) {
                    if (!currentPass() || !ICloudJournal.finish(app, pass.change, encoded, revision, finalPins, finalSmartPrefs)) {
                        false
                    } else {
                        publishCommittedLists(finalLists, finalPins, finalSmartPrefs)
                        true
                    }
                }
                if (!committed) return@withContext
                runCatching { ReminderAlarmScheduler.scheduleAll(app, finalLists) }
            } else if (syncMode != ICloudSyncMode.UploadOnly) {
                val partial = mergeRemoteWhileUploadPending(
                    change = pass.change,
                    remoteLists = payload.lists,
                    openItems = payload.openItems,
                    completedItems = payload.completedItems,
                    strategy = ICloudMergeStrategy.MergeWithLocal,
                    detailsByGuid = payload.detailsByGuid,
                    imagePathsByAttachmentGuid = payload.imagePathsByAttachmentGuid,
                    sectionsByListGuid = payload.sectionsByListGuid,
                    groups = payload.groups,
                    urgentGuids = payload.urgentGuids,
                    unknownUrgentGuids = payload.unknownUrgentGuids,
                    sidebar = sidebar,
                    unconfirmedSteps = pass.unconfirmedSteps,
                    unsentIds = parseUnsentIds(payload.unsentRaw),
                    receiptMappedLocalToGuid = pass.receipts.mappedIds(),
                    uploadedPinIds = pass.uploadedPinIds,
                    hintAliases = loadHintAliases(app),
                )
                val basePayload = UserListStore.encodeLists(partial.newBase)
                val afterPayload = UserListStore.encodeLists(partial.newAfter)
                val committed = withContext(Dispatchers.Main.immediate) {
                    if (!currentPass() || !ICloudJournal.advance(
                            app, pass.change, basePayload, afterPayload, revision,
                            partial.newOldPins, partial.newPins, partial.newOldSmartPrefs, partial.newSmartPrefs,
                        )
                    ) false else {
                        publishCommittedLists(partial.newAfter, partial.newPins, partial.newSmartPrefs)
                        true
                    }
                }
                if (!committed) return@withContext
                pruneConvergedReceipts(pass.receipts, partial)
                runCatching { ReminderAlarmScheduler.scheduleAll(app, partial.newAfter) }
            }
        } else if (syncMode != ICloudSyncMode.UploadOnly && !ICloudJournal.has(app, owner)) {
            val current = UserListStore.load(app)
            val merged = mergeICloudIntoLocalLists(
                localLists = current,
                remoteLists = payload.lists,
                openItems = payload.openItems,
                completedItems = payload.completedItems,
                strategy = ICloudMergeStrategy.MergeWithLocal,
                detailsByGuid = payload.detailsByGuid,
                imagePathsByAttachmentGuid = payload.imagePathsByAttachmentGuid,
                sectionsByListGuid = payload.sectionsByListGuid,
                groups = payload.groups,
                urgentGuids = payload.urgentGuids,
                unknownUrgentGuids = payload.unknownUrgentGuids,
                sidebar = sidebar,
            )
            val validIds = merged.filterNot { it.isGroup }.mapTo(mutableSetOf()) { it.id }
            val currentPins = UserListStore.loadPinnedListIds(app)
            val mergedPins = mergeICloudPins(currentPins, sidebar?.pins, validIds, ICloudMergeStrategy.MergeWithLocal)
            val currentSmartPrefs = UserListStore.loadSmartListPreferences(app)
            val mergedSmartPrefs = mergeICloudSmartPrefs(currentSmartPrefs, sidebar, validIds, hintAliases = loadHintAliases(app))
            if (merged != current || mergedPins != currentPins || mergedSmartPrefs != currentSmartPrefs) {
                val encoded = UserListStore.encodeLists(merged)
                val applied = withContext(Dispatchers.Main.immediate) {
                    if (!currentPass() || ICloudJournal.has(app, owner)) false
                    else if (!UserListStore.commitDownload(app, revision, encoded, mergedPins, mergedSmartPrefs)) {
                        storageFailure(app)
                        false
                    } else {
                        publishCommittedLists(merged, mergedPins, mergedSmartPrefs)
                        true
                    }
                }
                if (!applied) return@withContext
                if (merged != current) runCatching { ReminderAlarmScheduler.scheduleAll(app, merged) }
            }
        }

        if (syncMode != ICloudSyncMode.UploadOnly) {
            withContext(Dispatchers.Main.immediate) {
                if (enabled && account?.email == owner && syncMode == startedMode) {
                    applyRemoteRecentlyDeleted(app, payload.deletedItems, payload.detailsByGuid,
                        payload.imagePathsByAttachmentGuid, payload.urgentGuids)
                }
            }
        }
        if (!enabled || account?.email != owner || syncMode != startedMode) return@withContext
        val now = System.currentTimeMillis()
        val stillPending = payload.unsentRaw.isNotEmpty() || payload.waiting > 0 ||
            ICloudJournal.has(app, owner) || ICloudTrashJournal.has(app, owner)
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_SYNC, now)
            .putInt(KEY_LIST_COUNT, payload.listCount)
            .putInt(KEY_REMINDER_COUNT, payload.reminderCount)
            .apply()
        withContext(Dispatchers.Main.immediate) {
            lastSyncedAt = now
            listCount = payload.listCount
            reminderCount = payload.reminderCount
            hasPendingChanges = stillPending
        }
        android.util.Log.i("ICloudSync", "background sync done: lists=${payload.listCount} open=${payload.reminderCount}")
    }

    data class DuplicateReport(
        val listGuids: List<String>,
        val reminderCount: Int,
    )

    private fun pruneConvergedReceipts(receipts: ICloudReceipts, partial: PartialRemoteMerge) {
        val pinsConverged = partial.newOldPins == partial.newPins && partial.newOldSmartPrefs == partial.newSmartPrefs
        val baseByList = partial.newBase.associateBy { it.id }
        val afterByList = partial.newAfter.associateBy { it.id }
        val convergedOrderListIds = buildSet {
            for ((id, a) in afterByList) {
                val b = baseByList[id] ?: continue
                if (b.sort == a.sort && b.ascending == a.ascending && openOrderIds(b.reminders) == openOrderIds(a.reminders)) {
                    add(id)
                }
            }
        }
        val baseItems = flattenICloudLists(baseByList)
        val afterItems = flattenICloudLists(afterByList)
        val convergedItemIds = afterItems.keys.filterTo(mutableSetOf()) { id ->
            val b = baseItems[id]
            val a = afterItems[id]
            b != null && a != null && b.listId == a.listId && b.parentGuid == a.parentGuid && b.parentLocalId == a.parentLocalId &&
                b.reminder == a.reminder
        }
        val fieldRegex = Regex("/(${CloudField.entries.joinToString("|") { it.name }})/")
        receipts.clearFieldReceipts { key ->
            val body = key.removePrefix("ok/")
            val match = fieldRegex.find(body) ?: return@clearFieldReceipts false
            val id = body.substring(0, match.range.first)
            val fieldName = match.groupValues[1]
            when {
                fieldName == CloudField.Pin.name -> pinsConverged
                fieldName == CloudField.Order.name && id == "pinned_order" -> pinsConverged
                fieldName == CloudField.Type.name && id.startsWith("${ICLOUD_ID_PREFIX}SmartList/") -> true
                fieldName == CloudField.Order.name && id in convergedOrderListIds -> true
                fieldName != CloudField.New.name && id in convergedItemIds -> true
                else -> false
            }
        }
    }

    private fun richDetailScore(list: UserList): Int {
        var score = list.sections.size * 10
        for (r in list.reminders) {
            if (r.tags.isNotEmpty()) score += 5
            if (r.url.isNotBlank()) score += 5
            if (r.imageUris.isNotEmpty()) score += 10
            if (r.locationEnabled) score += 8
            if (r.whenMessagingEnabled) score += 8
            if (r.repeatRule?.isActive == true) score += 4
            if (r.earlyReminderMinutes != null) score += 4
            if (r.sectionId != null) score += 2
        }
        return score
    }

    private fun titleSetOverlap(a: UserList, b: UserList): Double {
        val sa = a.reminders.map { it.title.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        val sb = b.reminders.map { it.title.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        if (sa.isEmpty() && sb.isEmpty()) return 1.0
        if (sa.isEmpty() || sb.isEmpty()) return 0.0
        val inter = sa.intersect(sb).size.toDouble()
        val union = sa.union(sb).size.toDouble()
        return if (union == 0.0) 1.0 else inter / union
    }

    data class LocalMigrationReport(
        val listCount: Int,
        val reminderCount: Int,
        val localIds: List<String>,
    )

    fun scanLocalListsToMigrate(): LocalMigrationReport {
        val lists = currentListsProvider?.invoke().orEmpty()
        val local = lists.filterNot { it.id.startsWith(ICLOUD_ID_PREFIX) }
        val nonGroupCount = local.count { !it.isGroup }
        val remCount = local.sumOf { list -> list.reminders.sumOf { 1 + it.subtasks.size } }
        return LocalMigrationReport(nonGroupCount, remCount, local.map { it.id })
    }

    fun migrateLocalListsToICloud(
        context: Context,
        report: LocalMigrationReport,
        onComplete: (queuedCount: Int, error: String?) -> Unit,
    ) {
        val app = context.applicationContext
        val owner = account?.email
        if (!enabled || !syncMode.allowsUpload || owner == null) {
            onComplete(0, app.getString(R.string.icloud_purge_read_only))
            return
        }
        if (syncRunner.busy) {
            onComplete(0, app.getString(R.string.icloud_status_syncing))
            return
        }
        if (report.localIds.isEmpty()) {
            onComplete(0, null)
            return
        }
        val queued = ICloudJournal.enqueueLocalMigration(app, owner, report.localIds.toSet())
        if (queued <= 0) {
            onComplete(0, app.getString(R.string.icloud_migrate_empty_message))
            return
        }
        hasPendingChanges = true
        retryAttempt = 0
        cancelRetry()
        syncNow(app, silent = false)
        onComplete(queued, null)
    }

    fun scanDuplicateLists(): DuplicateReport {
        val lists = currentListsProvider?.invoke().orEmpty()
        val icloudLists = lists.filter { it.id.startsWith(ICLOUD_ID_PREFIX) && !it.isGroup && it.listType != UserListType.SmartList }
        val dupGuids = mutableListOf<String>()
        var dupRems = 0
        for ((_, group) in icloudLists.groupBy { it.name.trim() }) {
            if (group.size <= 1) continue
            val ranked = group.sortedWith(
                compareByDescending<UserList> { richDetailScore(it) }
                    .thenByDescending { it.reminders.size }
                    .thenBy { it.id },
            )
            val kept = mutableListOf<UserList>()
            for (candidate in ranked) {
                val matchesKept = kept.any { k -> titleSetOverlap(k, candidate) >= 0.7 }
                if (matchesKept) {
                    dupGuids.add(candidate.id.removePrefix(ICLOUD_ID_PREFIX))
                    dupRems += candidate.reminders.size
                } else {
                    kept.add(candidate)
                }
            }
        }
        return DuplicateReport(dupGuids, dupRems)
    }

    fun cleanDuplicateLists(
        context: Context,
        report: DuplicateReport,
        onComplete: (listsDeleted: Int, remsDeleted: Int, error: String?) -> Unit,
    ) {
        if (!enabled || !syncMode.allowsUpload) {
            onComplete(0, 0, context.getString(R.string.icloud_purge_read_only))
            return
        }
        if (report.listGuids.isEmpty()) {
            onComplete(0, 0, null)
            return
        }
        if ((status as? ICloudSyncStatus.Syncing)?.cleaning == true) return
        pendingSyncJob?.cancel()
        pendingSyncJob = null
        cancelRetry()
        cancelSync()
        dirtyWhileSyncing = false
        val app = context.applicationContext
        val total = report.listGuids.size
        var deletedLists = 0
        var deletedRems = 0
        status = ICloudSyncStatus.Syncing(0, total, cleaning = true)
        syncRunner.start(
            onError = { err ->
                val message = engineMessage(err)
                status = ICloudSyncStatus.Error(message)
                android.util.Log.e("ICloudSync", "dedup stopped after $deletedLists/$total: $message")
                onComplete(deletedLists, deletedRems, message)
            },
            onFinish = {
                if (status is ICloudSyncStatus.Syncing) status = ICloudSyncStatus.Idle
                if (hasPendingChanges && enabled && status !is ICloudSyncStatus.Error) {
                    syncNow(app, silent = true)
                }
            },
        ) {
            val confirmed = report.listGuids.toSet()
            check(confirmed.size == total && scanDuplicateLists() == report) {
                context.getString(R.string.icloud_dedup_changed)
            }
            var checked = 0
            var incomplete = false
            for (chunk in report.listGuids.chunked(20)) {
                check(!dirtyWhileSyncing) { context.getString(R.string.icloud_dedup_changed) }
                val counts = withContext(Dispatchers.IO) {
                    check(enabled && syncMode.allowsUpload) { app.getString(R.string.icloud_purge_read_only) }
                    ensureEngine(app).getOrThrow().reminderListDeleteBatch(chunk)
                }
                val confirmedChunk = counts.confirmedGuids.filter { it in chunk }.distinct()
                deletedLists += confirmedChunk.size
                deletedRems += counts.confirmedReminders.toInt()
                incomplete = incomplete || confirmedChunk.size != chunk.size
                applyCleanedLists(app, confirmedChunk)
                checked += chunk.size
                status = ICloudSyncStatus.Syncing(checked, total, cleaning = true)
            }
            val error = if (incomplete) context.getString(R.string.icloud_dedup_unconfirmed) else null
            status = if (error != null) ICloudSyncStatus.Error(error)
            else if (hasPendingChanges) ICloudSyncStatus.Pending else ICloudSyncStatus.Idle
            onComplete(deletedLists, deletedRems, error)
        }
    }

    private fun applyCleanedLists(app: Context, guids: List<String>) {
        val ids = guids.mapTo(mutableSetOf()) { "$ICLOUD_ID_PREFIX$it" }
        val existing = currentListsProvider?.invoke() ?: return
        val (removed, filtered) = existing.partition { it.id in ids }
        scope.launch(Dispatchers.IO) {
            runCatching { ReminderAlarmScheduler.cancelAll(app, removed) }
                .onFailure { android.util.Log.e("ICloudSync", "dedup alarm cancellation failed", it) }
        }
        runWithoutSyncTrigger {
            UserListStore.save(app, filtered)
            onListsUpdated?.invoke(filtered)
        }
        val synced = filtered.filter { it.id.startsWith(ICLOUD_ID_PREFIX) && !it.isGroup && it.listType != UserListType.SmartList }
        listCount = synced.size
        reminderCount = synced.sumOf { l -> l.reminders.count { !it.completed } }
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_LIST_COUNT, listCount)
            .putInt(KEY_REMINDER_COUNT, reminderCount)
            .apply()
    }

    fun signOut(context: Context, removeLocalSynced: Boolean) {
        val app = context.applicationContext
        initialSyncConfirmed = false
        enabled = false
        pendingSyncJob?.cancel()
        pendingSyncJob = null
        cancelRetry()
        cancelSync()
        dirtyWhileSyncing = false
        currentStepLabel = null
        pendingRows = emptyList()
        retryAttempt = 0
        if (status is ICloudSyncStatus.Syncing) status = ICloudSyncStatus.Idle
        ICloudSyncJobService.cancel(app)
        ICloudJournal.discard(app)
        ICloudTrashJournal.discard(app)
        app.getSharedPreferences("icloud_image_ids", Context.MODE_PRIVATE).edit().clear().apply()
        scope.launch {
            withContext(Dispatchers.IO) {
                engineAccount?.let { acc ->
                    runCatching { if (removeLocalSynced) acc.forgetAccount() }
                    runCatching { acc.signOut() }
                }
                secretStore?.clearAll()
            }
            if (removeLocalSynced) {
                val existing = currentListsProvider?.invoke()
                if (existing != null) {
                    runWithoutSyncTrigger {
                        val remaining = existing.filterNot { it.id.startsWith(ICLOUD_ID_PREFIX) }
                        UserListStore.save(app, remaining)
                        onListsUpdated?.invoke(remaining)
                    }
                }
                val existingPins = currentPinsProvider?.invoke()
                if (existingPins != null) {
                    runWithoutSyncTrigger {
                        onPinsUpdated?.invoke(existingPins.filterNot { it.startsWith(ICLOUD_ID_PREFIX) })
                    }
                }
                val existingDeleted = currentRecentlyDeletedProvider?.invoke() ?: RecentlyDeletedStore.load(app)
                val filteredDeleted = existingDeleted.filterNot { it.reminder.id.startsWith(ICLOUD_ID_PREFIX) }
                if (filteredDeleted != existingDeleted) {
                    val updater = onRecentlyDeletedUpdated
                    if (updater != null) updater(filteredDeleted) else RecentlyDeletedStore.save(app, filteredDeleted)
                }
            }
            account = null
            enabled = false
            lastSyncedAt = 0L
            listCount = 0
            reminderCount = 0
            hasPendingChanges = false
            pendingPreview = null
            status = ICloudSyncStatus.Idle
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().clear().apply()
        }
    }

    private fun saveAccount(context: Context, acc: ICloudAccount) {
        account = acc
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_EMAIL, acc.email).apply()
    }
}

internal fun defaultICloudPreviewColor(index: Int): Color = when (index % 6) {
    0 -> Color(0xFFD07252) // ChronoClay
    1 -> Color(0xFFFF9500)
    2 -> Color(0xFF34C759)
    3 -> Color(0xFF5856D6)
    4 -> Color(0xFF30B0C7)
    else -> Color(0xFF8E8E93)
}
