package com.moss.notes.data

import kotlinx.serialization.Serializable

const val TRASH_FOLDER_GUID = "TrashFolder-CloudKit"
const val DEFAULT_ICLOUD_FOLDER_GUID = "DefaultFolder-CloudKit"
const val ICLOUD_ALL_FOLDER_GUID = "__icloud_all__"
const val CALL_RECORDINGS_FOLDER_GUID = "__call_recordings__"
const val LOCAL_ALL_FOLDER_GUID = "__local_all__"
const val LOCAL_DEFAULT_FOLDER_GUID = "__local_notes__"
const val LOCAL_RECOVERED_FOLDER_GUID = "__local_recovered__"
const val SHARED_SUGGESTION_GUID = "__smart_shared__"

@Serializable
enum class NoteAccountType {
    CALL_RECORDINGS,
    ICLOUD,
    LOCAL,
}

@Serializable
enum class FilterMatchMode(val label: String) {
    ALL("全部"),
    ANY("任一"),
}

@Serializable
enum class TagsFilterOption(val label: String) {
    OFF("关"),
    ANY_TAG("任意标签"),
    ANY_SELECTED_TAGS("任意所选标签"),
    ALL_SELECTED_TAGS("所有所选标签"),
    NO_TAGS("无标签"),
}

@Serializable
enum class DateFilterOption(val label: String) {
    OFF("关"),
    TODAY("今天"),
    YESTERDAY("昨天"),
    LAST_7_DAYS("最近7天"),
    LAST_30_DAYS("最近30天"),
    RELATIVE_RANGE("相对范围"),
    SPECIFIC_RANGE("指定范围"),
    ON_DATE("当日"),
    BEFORE_DATE("早于日期"),
    AFTER_DATE("晚于日期");

    val isCustom: Boolean
        get() = this in setOf(RELATIVE_RANGE, SPECIFIC_RANGE, ON_DATE, BEFORE_DATE, AFTER_DATE)
}

@Serializable
enum class ChecklistFilterOption(val label: String) {
    OFF("关"),
    ANY("任意"),
    UNCHECKED("未勾选"),
    CHECKED("已勾选"),
    NONE("无核对清单"),
}

@Serializable
enum class AttachmentFilterOption(val label: String) {
    OFF("关"),
    ANY("任意"),
    PHOTOS_VIDEOS("照片与视频"),
    SCANS("扫描件"),
    DRAWINGS("涂鸦"),
    MAPS("地图"),
    WEBSITES("网站"),
    AUDIO("音频"),
    DOCUMENTS("文稿"),
    NONE("无附件"),
}

@Serializable
enum class FolderFilterOption(val label: String) {
    OFF("关"),
    INCLUDE_SELECTED("包含所选文件夹"),
    EXCLUDE_SELECTED("不包含所选文件夹"),
}

@Serializable
enum class ToggleFilterOption(val label: String) {
    OFF("关"),
    INCLUDE("包含"),
    EXCLUDE("不包含"),
}

@Serializable
data class SmartFilterConfig(
    val matchMode: FilterMatchMode = FilterMatchMode.ALL,
    val tagFilterOn: Boolean = false,
    val tagFilterMode: TagsFilterOption = TagsFilterOption.OFF,
    val selectedTags: List<String> = emptyList(),
    val excludedTags: List<String> = emptyList(),
    val createdDate: DateFilterOption = DateFilterOption.OFF,
    val createdDateStartEpochSec: Long? = null,
    val createdDateEndEpochSec: Long? = null,
    val createdRelativeDays: Int = 7,
    val editedDate: DateFilterOption = DateFilterOption.OFF,
    val editedDateStartEpochSec: Long? = null,
    val editedDateEndEpochSec: Long? = null,
    val editedRelativeDays: Int = 7,
    val checklist: ChecklistFilterOption = ChecklistFilterOption.OFF,
    val attachment: AttachmentFilterOption = AttachmentFilterOption.OFF,
    val folder: FolderFilterOption = FolderFilterOption.OFF,
    val selectedFolderGuids: List<String> = emptyList(),
    val quickNote: ToggleFilterOption = ToggleFilterOption.OFF,
    val pinned: ToggleFilterOption = ToggleFilterOption.OFF,
    val locked: ToggleFilterOption = ToggleFilterOption.OFF,
) {
    /** Resolves legacy `tagFilterOn` configs alongside the full 5-option [TagsFilterOption]. */
    val effectiveTagFilterMode: TagsFilterOption
        get() = when {
            tagFilterMode != TagsFilterOption.OFF -> tagFilterMode
            tagFilterOn && selectedTags.isNotEmpty() -> TagsFilterOption.ANY_SELECTED_TAGS
            tagFilterOn -> TagsFilterOption.ANY_TAG
            selectedTags.isNotEmpty() || excludedTags.isNotEmpty() -> TagsFilterOption.ANY_SELECTED_TAGS
            else -> TagsFilterOption.OFF
        }

    val hasActiveFilter: Boolean
        get() = effectiveTagFilterMode != TagsFilterOption.OFF ||
            createdDate != DateFilterOption.OFF ||
            editedDate != DateFilterOption.OFF ||
            checklist != ChecklistFilterOption.OFF ||
            attachment != AttachmentFilterOption.OFF ||
            folder != FolderFilterOption.OFF ||
            quickNote != ToggleFilterOption.OFF ||
            pinned != ToggleFilterOption.OFF ||
            locked != ToggleFilterOption.OFF
}

@Serializable
enum class GroupByDateMode(val label: String) {
    DEFAULT_ON("默认（开）"),
    ON("开"),
    OFF("关"),
}

@Serializable
enum class NoteSortBy(val label: String, val menuLabel: String) {
    DEFAULT_MODIFIED("编辑日期", "默认（编辑日期）"),
    MODIFIED("编辑日期", "编辑日期"),
    CREATED("创建日期", "创建日期"),
    TITLE("标题", "标题"),
}

@Serializable
enum class NoteViewMode {
    LIST,
    GALLERY,
}

@Serializable
enum class MathResultsMode(val label: String) {
    INSERT("插入结果"),
    SUGGEST("建议结果"),
    OFF("关闭"),
}

@Serializable
enum class AttachmentViewSize(val label: String) {
    SMALL("全部设为小尺寸"),
    LARGE("全部设为大尺寸"),
}

@Serializable
enum class AttachmentCardSize(val label: String) {
    SMALL("小"),
    MEDIUM("中"),
    LARGE("大"),
}

@Serializable
enum class PaperStyle(val label: String) {
    NONE("无"),
    LINES_NARROW("窄横线"),
    LINES("横线"),
    LINES_WIDE("宽横线"),
    GRID_SMALL("小网格"),
    GRID("网格"),
    GRID_LARGE("大网格"),
}

@Serializable
data class NoteFolderModel(
    val guid: String,
    val title: String,
    val account: NoteAccountType,
    val parentGuid: String? = null,
    val count: Int = 0,
    val isTrash: Boolean = false,
    val isDefault: Boolean = false,
    val isVirtualAll: Boolean = false,
    val isCallRecordings: Boolean = false,
    val isRecovered: Boolean = false,
    val isSmart: Boolean = false,
    val smartFilter: SmartFilterConfig? = null,
    val isShared: Boolean = false,
    val sharedBy: String? = null,
    val sharedCount: Int? = null,
    val isPublicShare: Boolean = false,
) {
    /** System/default folders are dimmed in Edit mode just like IMG_5088.PNG. */
    val isLockedPositionInEdit: Boolean
        get() = isDefault || isVirtualAll || isTrash
}

@Serializable
data class NoteSpanModel(
    val start: Int,
    val length: Int,
    /** 0=title, 1=heading, 2=subheading, 4=monospaced, 100=bullet, 101=dash, 102=number, 103=checklist */
    val style: Int? = null,
    val indent: Int = 0,
    val checked: Boolean? = null,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strike: Boolean = false,
    val link: String? = null,
    val attachment: String? = null,
    val quote: Boolean = false,
    /** 1=purple, 2=pink, 3=orange, 4=mint, 5=blue */
    val emphasis: Int? = null,
)

@Serializable
data class DrawingPointModel(
    val x: Float,
    val y: Float,
)

@Serializable
data class DrawingStrokeModel(
    val points: List<DrawingPointModel>,
    val colorArgb: Int,
    val strokeWidthPx: Float = 8f,
    val isEraser: Boolean = false,
)

@Serializable
data class NoteAttachmentModel(
    val id: String,
    /** image, drawing, table, audio, document, scan, map, website, file */
    val kind: String,
    val name: String,
    val uti: String = "",
    val sizeBytes: Long? = null,
    val title: String? = null,
    val url: String? = null,
    val localPath: String? = null,
    val tableRows: List<List<String>>? = null,
    val durationSeconds: Int? = null,
    val transcript: String? = null,
    val recordedAtEpochSec: Long? = null,
    val drawingStrokes: List<DrawingStrokeModel>? = null,
    val drawingWidthPx: Int? = null,
    val drawingHeightPx: Int? = null,
    val extraSpaceAboveDp: Int = 0,
    val extraSpaceBelowDp: Int = 0,
)

@Serializable
data class NoteItemModel(
    val guid: String,
    val folderGuid: String? = null,
    val account: NoteAccountType = NoteAccountType.LOCAL,
    val title: String = "新建备忘录",
    val snippet: String? = null,
    val body: String = "",
    val spans: List<NoteSpanModel> = emptyList(),
    val attachments: List<NoteAttachmentModel> = emptyList(),
    val pinned: Boolean = false,
    val locked: Boolean = false,
    val isQuickNote: Boolean = false,
    val isShared: Boolean = false,
    val sharedBy: String? = null,
    val sharedCount: Int? = null,
    val isPublicShare: Boolean = false,
    val editable: Boolean = true,
    val createdAt: Long = 0L,
    val modifiedAt: Long = 0L,
) {
    val tags: List<String>
        get() = Regex("#[\\p{L}\\p{N}_-]+").findAll(body).map { it.value }.distinct().toList()

    val hasChecklist: Boolean
        get() = spans.any { it.style == 103 || it.checked != null }

    val hasUncheckedChecklist: Boolean
        get() = spans.any { it.checked == false }

    val hasCheckedChecklist: Boolean
        get() = spans.any { it.checked == true }
}

@Serializable
data class SearchSuggestion(
    val id: String,
    val title: String,
    val iconName: String,
)

val DefaultSearchSuggestions = listOf(
    SearchSuggestion("shared", "共享的备忘录", "person.2.fill"),
    SearchSuggestion("locked", "已锁定备忘录", "lock.fill"),
    SearchSuggestion("checklist", "含核对清单的备忘录", "checklist"),
    SearchSuggestion("tags", "含标签的备忘录", "number"),
    SearchSuggestion("drawings", "含涂鸦的备忘录", "pencil.tip.crop.circle"),
    SearchSuggestion("scans", "含扫描文稿的备忘录", "doc.viewfinder"),
    SearchSuggestion("attachments", "含附件的备忘录", "paperclip"),
)

@Serializable
data class FolderDisplayPrefs(
    val sortBy: NoteSortBy = NoteSortBy.DEFAULT_MODIFIED,
    val newestFirst: Boolean = true,
    val viewMode: NoteViewMode = NoteViewMode.LIST,
    val groupByDate: GroupByDateMode = GroupByDateMode.DEFAULT_ON,
)

@Serializable
data class NotesPreferences(
    val showCallRecordingsInOtherFolders: Boolean = true,
    val callRecordingsGroupByDate: GroupByDateMode = GroupByDateMode.DEFAULT_ON,
    val icloudExpanded: Boolean = true,
    val localExpanded: Boolean = true,
    val customFolderOrder: List<String> = emptyList(),
    val folderPrefs: Map<String, FolderDisplayPrefs> = emptyMap(),
    val recentNoteGuids: List<String> = emptyList(),
    val mathResultsMode: MathResultsMode = MathResultsMode.SUGGEST,
    val attachmentViewSize: AttachmentViewSize = AttachmentViewSize.LARGE,
    val attachmentSizeOverrides: Map<String, AttachmentCardSize> = emptyMap(),
    val attachmentNameOverrides: Map<String, String> = emptyMap(),
    val paperStyle: PaperStyle = PaperStyle.NONE,
    val lastHighlightColor: Int = 1, // 1 = purple (matches IMG_5109.PNG)
)

/** Smart-folder conversion tag matching Apple Notes behavior (e.g. IMG_5092.PNG). */
fun conversionTagForFolder(folder: NoteFolderModel): String {
    if (folder.isRecovered || folder.title == "已恢复备忘录") return "#Recovered-Notes"
    val clean = folder.title.trim().replace(Regex("\\s+"), "-")
    return "#${clean.ifEmpty { "Notes" }}"
}

/** UTF-16 half-open `[start, end)` highlight offset range used by search hits. */
@Serializable
data class TextRangeOffset(
    val start: Int,
    val end: Int,
)

/** Search result with matched UTF-16 highlight offsets in title and body. */
data class NoteSearchHit(
    val note: NoteItemModel,
    val titleRanges: List<TextRangeOffset> = emptyList(),
    val bodyRanges: List<TextRangeOffset> = emptyList(),
    val score: Int = 0,
)

/** Hierarchical folder node built from [NoteFolderModel.parentGuid]. */
data class FolderTreeNode(
    val folder: NoteFolderModel,
    val depth: Int,
    val children: List<FolderTreeNode> = emptyList(),
)

@Serializable
enum class OutboxItemStatus {
    PENDING,
    REFUSED,
}

/** Represents a pending or server-refused offline mutation from the Skykeep outbox. */
@Serializable
data class OutboxChangeItem(
    val id: String,
    val kind: String,
    val targetGuid: String,
    val description: String,
    val status: OutboxItemStatus,
    val errorMessage: String? = null,
    val createdAtEpochSec: Long = System.currentTimeMillis() / 1000L,
)

/** High-level unlock state mapped from Skykeep `NUnlock`. */
sealed interface NoteUnlockState {
    data class Locked(val hint: String?) : NoteUnlockState
    data object Unlocked : NoteUnlockState
    data class WrongPassword(val hint: String?) : NoteUnlockState
    data object Unsupported : NoteUnlockState
    data class Failed(val message: String) : NoteUnlockState
}

/** Snapshot of Advanced Data Protection (ADP) web-access standing. */
data class DataAccessStatusSnapshot(
    val isPaused: Boolean,
    val needsApproval: Boolean,
    val message: String?,
)
