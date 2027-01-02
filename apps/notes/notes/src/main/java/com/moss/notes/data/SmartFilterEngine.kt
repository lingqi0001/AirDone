package com.moss.notes.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Pure, deterministic Smart Folder filtering, note sorting, nested folder tree building,
 * and UTF-16 search highlight engine (mirroring `quince_core::search`).
 */
object SmartFilterEngine {

    /**
     * Evaluates all 9 [SmartFilterConfig] conditions (tags, createdDate, editedDate,
     * checklist, attachment, folder, quickNote, pinned, locked) under [FilterMatchMode.ALL]
     * or [FilterMatchMode.ANY].
     */
    fun evaluate(
        notes: List<NoteItemModel>,
        filter: SmartFilterConfig,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<NoteItemModel> {
        if (!filter.hasActiveFilter) return emptyList()
        val today = Instant.ofEpochSecond(nowEpochSec).atZone(zone).toLocalDate()

        fun matchesDate(
            epochSec: Long,
            opt: DateFilterOption,
            start: Long?,
            end: Long?,
            relDays: Int,
        ): Boolean {
            if (opt == DateFilterOption.OFF) return true
            if (epochSec <= 0L) return false
            val date = Instant.ofEpochSecond(epochSec).atZone(zone).toLocalDate()
            return when (opt) {
                DateFilterOption.OFF -> true
                DateFilterOption.TODAY -> date == today
                DateFilterOption.YESTERDAY -> date == today.minusDays(1)
                DateFilterOption.LAST_7_DAYS -> !date.isBefore(today.minusDays(6)) && !date.isAfter(today)
                DateFilterOption.LAST_30_DAYS -> !date.isBefore(today.minusDays(29)) && !date.isAfter(today)
                DateFilterOption.RELATIVE_RANGE -> {
                    val days = relDays.toLong().coerceAtLeast(1)
                    !date.isBefore(today.minusDays(days - 1)) && !date.isAfter(today)
                }
                DateFilterOption.SPECIFIC_RANGE -> {
                    val s = start?.let { Instant.ofEpochSecond(it).atZone(zone).toLocalDate() } ?: LocalDate.MIN
                    val e = end?.let { Instant.ofEpochSecond(it).atZone(zone).toLocalDate() } ?: LocalDate.MAX
                    val minDate = if (s.isAfter(e)) e else s
                    val maxDate = if (s.isAfter(e)) s else e
                    !date.isBefore(minDate) && !date.isAfter(maxDate)
                }
                DateFilterOption.ON_DATE -> start?.let {
                    date == Instant.ofEpochSecond(it).atZone(zone).toLocalDate()
                } ?: true
                DateFilterOption.BEFORE_DATE -> start?.let {
                    date.isBefore(Instant.ofEpochSecond(it).atZone(zone).toLocalDate())
                } ?: true
                DateFilterOption.AFTER_DATE -> start?.let {
                    date.isAfter(Instant.ofEpochSecond(it).atZone(zone).toLocalDate())
                } ?: true
            }
        }

        val normalizedSelectedTags = filter.selectedTags.map { normalizeTag(it) }.filter { it.isNotEmpty() }.toSet()
        val normalizedExcludedTags = filter.excludedTags.map { normalizeTag(it) }.filter { it.isNotEmpty() }.toSet()
        val tagMode = filter.effectiveTagFilterMode

        return notes.filter { note ->
            val checks = mutableListOf<Boolean>()

            // 1. Tags (5 modes matching Todo-reminders: Off, AnyTag, AnySelectedTags, AllSelectedTags, NoTags)
            if (tagMode != TagsFilterOption.OFF) {
                val noteTags = note.tags.map { normalizeTag(it) }.filter { it.isNotEmpty() }.toSet()
                val excludedOk = normalizedExcludedTags.none { it in noteTags }
                checks += when (tagMode) {
                    TagsFilterOption.OFF -> true
                    TagsFilterOption.ANY_TAG -> noteTags.isNotEmpty()
                    TagsFilterOption.ANY_SELECTED_TAGS -> {
                        val incOk = normalizedSelectedTags.isEmpty() || normalizedSelectedTags.any { it in noteTags }
                        incOk && excludedOk
                    }
                    TagsFilterOption.ALL_SELECTED_TAGS -> {
                        val incOk = normalizedSelectedTags.isEmpty() || normalizedSelectedTags.all { it in noteTags }
                        incOk && excludedOk
                    }
                    TagsFilterOption.NO_TAGS -> noteTags.isEmpty()
                }
            }

            // 2. Created Date
            if (filter.createdDate != DateFilterOption.OFF) {
                checks += matchesDate(
                    note.createdAt,
                    filter.createdDate,
                    filter.createdDateStartEpochSec,
                    filter.createdDateEndEpochSec,
                    filter.createdRelativeDays,
                )
            }

            // 3. Edited Date
            if (filter.editedDate != DateFilterOption.OFF) {
                checks += matchesDate(
                    note.modifiedAt,
                    filter.editedDate,
                    filter.editedDateStartEpochSec,
                    filter.editedDateEndEpochSec,
                    filter.editedRelativeDays,
                )
            }

            // 4. Checklist
            when (filter.checklist) {
                ChecklistFilterOption.OFF -> {}
                ChecklistFilterOption.ANY -> checks += note.hasChecklist
                ChecklistFilterOption.UNCHECKED -> checks += note.hasUncheckedChecklist
                ChecklistFilterOption.CHECKED -> checks += note.hasCheckedChecklist
                ChecklistFilterOption.NONE -> checks += !note.hasChecklist
            }

            // 5. Attachments
            when (filter.attachment) {
                AttachmentFilterOption.OFF -> {}
                AttachmentFilterOption.ANY -> checks += note.attachments.isNotEmpty()
                AttachmentFilterOption.PHOTOS_VIDEOS -> checks += note.attachments.any { it.kind == "image" || it.kind == "video" }
                AttachmentFilterOption.SCANS -> checks += note.attachments.any { it.kind == "scan" }
                AttachmentFilterOption.DRAWINGS -> checks += note.attachments.any { it.kind == "drawing" }
                AttachmentFilterOption.MAPS -> checks += note.attachments.any { it.kind == "map" }
                AttachmentFilterOption.WEBSITES -> checks += note.attachments.any { it.kind == "website" || it.kind == "link" }
                AttachmentFilterOption.AUDIO -> checks += note.attachments.any { it.kind == "audio" }
                AttachmentFilterOption.DOCUMENTS -> checks += note.attachments.any { it.kind == "document" || it.kind == "file" }
                AttachmentFilterOption.NONE -> checks += note.attachments.isEmpty()
            }

            // 6. Folders (multi-select include / exclude)
            when (filter.folder) {
                FolderFilterOption.OFF -> {}
                FolderFilterOption.INCLUDE_SELECTED -> {
                    checks += (filter.selectedFolderGuids.isEmpty() || note.folderGuid in filter.selectedFolderGuids)
                }
                FolderFilterOption.EXCLUDE_SELECTED -> {
                    checks += (note.folderGuid !in filter.selectedFolderGuids)
                }
            }

            // 7. Quick Notes
            when (filter.quickNote) {
                ToggleFilterOption.OFF -> {}
                ToggleFilterOption.INCLUDE -> checks += note.isQuickNote
                ToggleFilterOption.EXCLUDE -> checks += !note.isQuickNote
            }

            // 8. Pinned Notes
            when (filter.pinned) {
                ToggleFilterOption.OFF -> {}
                ToggleFilterOption.INCLUDE -> checks += note.pinned
                ToggleFilterOption.EXCLUDE -> checks += !note.pinned
            }

            // 9. Locked Notes
            when (filter.locked) {
                ToggleFilterOption.OFF -> {}
                ToggleFilterOption.INCLUDE -> checks += note.locked
                ToggleFilterOption.EXCLUDE -> checks += !note.locked
            }

            if (checks.isEmpty()) true
            else if (filter.matchMode == FilterMatchMode.ALL) checks.all { it }
            else checks.any { it }
        }
    }

    /** Sorts notes with pinned notes always hoisted to the top. */
    fun sortNotes(
        notes: List<NoteItemModel>,
        sortBy: NoteSortBy,
        newestFirst: Boolean,
    ): List<NoteItemModel> {
        val baseComparator = when (sortBy) {
            NoteSortBy.DEFAULT_MODIFIED, NoteSortBy.MODIFIED -> compareBy<NoteItemModel> { it.modifiedAt }
            NoteSortBy.CREATED -> compareBy<NoteItemModel> { it.createdAt }
            NoteSortBy.TITLE -> compareBy<NoteItemModel> { it.title.lowercase() }
        }
        val ordered = if (newestFirst) baseComparator.reversed() else baseComparator
        return notes.sortedWith(
            compareByDescending<NoteItemModel> { it.pinned }
                .then(ordered)
                .thenBy { it.guid },
        )
    }

    /**
     * Builds a nested folder tree from flat [folders] using [NoteFolderModel.parentGuid].
     * Guards against cycles and orphaned parent references by promoting roots safely.
     */
    fun buildFolderTree(folders: List<NoteFolderModel>): List<FolderTreeNode> {
        val byGuid = folders.associateBy { it.guid }
        val childrenByParent = mutableMapOf<String?, MutableList<NoteFolderModel>>()
        for (folder in folders) {
            val validParent = folder.parentGuid?.takeIf { it != folder.guid && it in byGuid }
            childrenByParent.getOrPut(validParent) { mutableListOf() }.add(folder)
        }

        val visited = mutableSetOf<String>()
        fun buildNode(folder: NoteFolderModel, depth: Int): FolderTreeNode {
            visited += folder.guid
            val kids = childrenByParent[folder.guid].orEmpty()
                .filterNot { it.guid in visited }
                .map { buildNode(it, depth + 1) }
            return FolderTreeNode(folder = folder, depth = depth, children = kids)
        }

        val roots = childrenByParent[null].orEmpty().map { buildNode(it, 0) }.toMutableList()
        // Any remaining cycle members are promoted to root so no folder is ever lost.
        for (folder in folders) {
            if (folder.guid !in visited) {
                roots += buildNode(folder, 0)
            }
        }
        return roots
    }

    /** Checks whether setting [folderGuid]'s parent to [candidateParentGuid] would create a cycle. */
    fun wouldCreateFolderCycle(
        folders: List<NoteFolderModel>,
        folderGuid: String,
        candidateParentGuid: String?,
    ): Boolean {
        if (candidateParentGuid == null) return false
        if (candidateParentGuid == folderGuid) return true
        val byGuid = folders.associateBy { it.guid }
        var cur: String? = candidateParentGuid
        val seen = mutableSetOf(folderGuid)
        while (cur != null) {
            if (!seen.add(cur)) return true
            cur = byGuid[cur]?.parentGuid
        }
        return false
    }

    /**
     * Multi-token search with UTF-16 highlight offsets for both title and body,
     * mirroring `quince_core::search` token matching.
     */
    fun searchWithHighlights(
        notes: List<NoteItemModel>,
        query: String,
        extraBoostedGuids: Set<String> = emptySet(),
    ): List<NoteSearchHit> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return notes.sortedByDescending { it.modifiedAt }.map { NoteSearchHit(note = it) }
        }
        val tokens = trimmed.lowercase()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .distinct()

        return notes.mapNotNull { note ->
            val titleRanges = findTokenRangesUtf16(note.title, tokens)
            val bodyRanges = findTokenRangesUtf16(note.body, tokens)
            val hay = "${note.title}\n${note.body}\n${note.snippet.orEmpty()}".lowercase()
            val allTokensPresent = tokens.all { hay.contains(it) }
            val boosted = note.guid in extraBoostedGuids

            if (!allTokensPresent && !boosted) {
                null
            } else {
                val score = (titleRanges.size * 10) + bodyRanges.size + (if (boosted) 5 else 0)
                NoteSearchHit(
                    note = note,
                    titleRanges = titleRanges,
                    bodyRanges = bodyRanges,
                    score = score,
                )
            }
        }.sortedWith(
            compareByDescending<NoteSearchHit> { it.score }
                .thenByDescending { it.note.modifiedAt },
        )
    }

    /** Finds non-overlapping merged UTF-16 `[start, end)` match ranges for [tokens] in [text]. */
    fun findTokenRangesUtf16(text: String, tokens: List<String>): List<TextRangeOffset> {
        if (text.isEmpty() || tokens.isEmpty()) return emptyList()
        val lower = text.lowercase()
        val raw = mutableListOf<TextRangeOffset>()
        for (token in tokens) {
            if (token.isEmpty()) continue
            var from = 0
            while (from < lower.length) {
                val idx = lower.indexOf(token, from)
                if (idx < 0) break
                raw += TextRangeOffset(idx, idx + token.length)
                from = idx + token.length
            }
        }
        if (raw.isEmpty()) return emptyList()
        raw.sortWith(compareBy<TextRangeOffset> { it.start }.thenBy { it.end })
        val merged = mutableListOf(raw.first())
        for (i in 1 until raw.size) {
            val prev = merged.last()
            val cur = raw[i]
            if (cur.start <= prev.end) {
                merged[merged.lastIndex] = TextRangeOffset(prev.start, maxOf(prev.end, cur.end))
            } else {
                merged += cur
            }
        }
        return merged
    }

    private fun normalizeTag(raw: String): String {
        val t = raw.trim().lowercase()
        return if (t.startsWith("#")) t else "#$t"
    }
}
