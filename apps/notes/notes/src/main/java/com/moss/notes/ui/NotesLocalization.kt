package com.moss.notes.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.moss.notes.R
import com.moss.notes.data.AttachmentCardSize
import com.moss.notes.data.AttachmentFilterOption
import com.moss.notes.data.AttachmentViewSize
import com.moss.notes.data.CALL_RECORDINGS_FOLDER_GUID
import com.moss.notes.data.ChecklistFilterOption
import com.moss.notes.data.DEFAULT_ICLOUD_FOLDER_GUID
import com.moss.notes.data.DateFilterOption
import com.moss.notes.data.FilterMatchMode
import com.moss.notes.data.FolderFilterOption
import com.moss.notes.data.GroupByDateMode
import com.moss.notes.data.ICLOUD_ALL_FOLDER_GUID
import com.moss.notes.data.LOCAL_ALL_FOLDER_GUID
import com.moss.notes.data.LOCAL_DEFAULT_FOLDER_GUID
import com.moss.notes.data.LOCAL_RECOVERED_FOLDER_GUID
import com.moss.notes.data.MathResultsMode
import com.moss.notes.data.NoteFolderModel
import com.moss.notes.data.NoteSortBy
import com.moss.notes.data.PaperStyle
import com.moss.notes.data.SHARED_SUGGESTION_GUID
import com.moss.notes.data.SearchSuggestion
import com.moss.notes.data.TRASH_FOLDER_GUID
import com.moss.notes.data.TagsFilterOption
import com.moss.notes.data.ToggleFilterOption

/**
 * Resolves system folder titles to the active app/system locale regardless of whether the
 * stored/synced folder title is English or Chinese.
 */
fun NoteFolderModel.localizedTitle(context: Context): String {
    when {
        isCallRecordings || guid == CALL_RECORDINGS_FOLDER_GUID ->
            return context.getString(R.string.folder_call_recordings)
        isTrash || guid == TRASH_FOLDER_GUID ->
            return context.getString(R.string.folder_recently_deleted)
        isRecovered || guid == LOCAL_RECOVERED_FOLDER_GUID ->
            return context.getString(R.string.folder_recovered_notes)
        guid == ICLOUD_ALL_FOLDER_GUID ->
            return context.getString(R.string.folder_all_icloud)
        guid == LOCAL_ALL_FOLDER_GUID ->
            return context.getString(R.string.folder_all_on_my_iphone)
        guid == SHARED_SUGGESTION_GUID ->
            return context.getString(R.string.folder_shared_notes)
        isDefault || guid == DEFAULT_ICLOUD_FOLDER_GUID || guid == LOCAL_DEFAULT_FOLDER_GUID ->
            return context.getString(R.string.folder_notes)
    }
    return when (title.trim()) {
        "Notes", "备忘录", "備忘錄" -> context.getString(R.string.folder_notes)
        "Recently Deleted", "最近删除", "最近刪除" -> context.getString(R.string.folder_recently_deleted)
        "Call Recordings", "通话录音", "通話錄音" -> context.getString(R.string.folder_call_recordings)
        "All iCloud", "iCloud全部备忘录", "所有 iCloud" -> context.getString(R.string.folder_all_icloud)
        "All on My iPhone", "我的 iPhone 全部备忘录" -> context.getString(R.string.folder_all_on_my_iphone)
        "On My iPhone", "我的 iPhone" -> context.getString(R.string.folder_on_my_iphone)
        "Recovered Notes", "已恢复备忘录", "已復原的備忘錄" -> context.getString(R.string.folder_recovered_notes)
        "Quick Notes", "快速备忘录", "快速備忘錄" -> context.getString(R.string.folder_quick_notes)
        "Shared", "共享" -> context.getString(R.string.folder_shared)
        "Shared Notes", "共享备忘录", "共享的备忘录" -> context.getString(R.string.folder_shared_notes)
        else -> title
    }
}

@Composable
fun NoteFolderModel.localizedTitle(): String = localizedTitle(LocalContext.current)

@Composable
fun FilterMatchMode.localizedLabel(): String = when (this) {
    FilterMatchMode.ALL -> stringResource(R.string.filter_match_all)
    FilterMatchMode.ANY -> stringResource(R.string.filter_match_any)
}

@Composable
fun TagsFilterOption.localizedLabel(): String = when (this) {
    TagsFilterOption.OFF -> stringResource(R.string.filter_off)
    TagsFilterOption.ANY_TAG -> stringResource(R.string.filter_any_tag)
    TagsFilterOption.ANY_SELECTED_TAGS -> stringResource(R.string.filter_any_selected_tags)
    TagsFilterOption.ALL_SELECTED_TAGS -> stringResource(R.string.filter_all_selected_tags)
    TagsFilterOption.NO_TAGS -> stringResource(R.string.filter_no_tags)
}

@Composable
fun DateFilterOption.localizedLabel(): String = when (this) {
    DateFilterOption.OFF -> stringResource(R.string.filter_off)
    DateFilterOption.TODAY -> stringResource(R.string.date_today)
    DateFilterOption.YESTERDAY -> stringResource(R.string.date_yesterday)
    DateFilterOption.LAST_7_DAYS -> stringResource(R.string.date_previous_7_days)
    DateFilterOption.LAST_30_DAYS -> stringResource(R.string.date_previous_30_days)
    DateFilterOption.RELATIVE_RANGE -> stringResource(R.string.filter_relative_range)
    DateFilterOption.SPECIFIC_RANGE -> stringResource(R.string.filter_specific_range)
    DateFilterOption.ON_DATE -> stringResource(R.string.filter_on_date)
    DateFilterOption.BEFORE_DATE -> stringResource(R.string.filter_before_date)
    DateFilterOption.AFTER_DATE -> stringResource(R.string.filter_after_date)
}

@Composable
fun ChecklistFilterOption.localizedLabel(): String = when (this) {
    ChecklistFilterOption.OFF -> stringResource(R.string.filter_off)
    ChecklistFilterOption.ANY -> stringResource(R.string.filter_match_any)
    ChecklistFilterOption.UNCHECKED -> stringResource(R.string.filter_unchecked)
    ChecklistFilterOption.CHECKED -> stringResource(R.string.filter_checked)
    ChecklistFilterOption.NONE -> stringResource(R.string.filter_no_checklists)
}

@Composable
fun AttachmentFilterOption.localizedLabel(): String = when (this) {
    AttachmentFilterOption.OFF -> stringResource(R.string.filter_off)
    AttachmentFilterOption.ANY -> stringResource(R.string.filter_match_any)
    AttachmentFilterOption.PHOTOS_VIDEOS -> stringResource(R.string.attach_photos_videos)
    AttachmentFilterOption.SCANS -> stringResource(R.string.attach_scans)
    AttachmentFilterOption.DRAWINGS -> stringResource(R.string.attach_drawings)
    AttachmentFilterOption.MAPS -> stringResource(R.string.attach_maps)
    AttachmentFilterOption.WEBSITES -> stringResource(R.string.attach_websites)
    AttachmentFilterOption.AUDIO -> stringResource(R.string.attach_audio)
    AttachmentFilterOption.DOCUMENTS -> stringResource(R.string.attach_documents)
    AttachmentFilterOption.NONE -> stringResource(R.string.attach_no_attachments)
}

@Composable
fun FolderFilterOption.localizedLabel(): String = when (this) {
    FolderFilterOption.OFF -> stringResource(R.string.filter_off)
    FolderFilterOption.INCLUDE_SELECTED -> stringResource(R.string.filter_include_selected)
    FolderFilterOption.EXCLUDE_SELECTED -> stringResource(R.string.filter_exclude_selected)
}

@Composable
fun ToggleFilterOption.localizedLabel(): String = when (this) {
    ToggleFilterOption.OFF -> stringResource(R.string.filter_off)
    ToggleFilterOption.INCLUDE -> stringResource(R.string.filter_include)
    ToggleFilterOption.EXCLUDE -> stringResource(R.string.filter_exclude)
}

@Composable
fun GroupByDateMode.localizedLabel(): String = when (this) {
    GroupByDateMode.DEFAULT_ON -> stringResource(R.string.filter_default_on)
    GroupByDateMode.ON -> stringResource(R.string.filter_on)
    GroupByDateMode.OFF -> stringResource(R.string.filter_off)
}

@Composable
fun NoteSortBy.localizedLabel(): String = when (this) {
    NoteSortBy.DEFAULT_MODIFIED, NoteSortBy.MODIFIED -> stringResource(R.string.sort_date_edited)
    NoteSortBy.CREATED -> stringResource(R.string.sort_date_created)
    NoteSortBy.TITLE -> stringResource(R.string.sort_title)
}

@Composable
fun NoteSortBy.localizedMenuLabel(): String = when (this) {
    NoteSortBy.DEFAULT_MODIFIED -> stringResource(R.string.sort_default_edited)
    NoteSortBy.MODIFIED -> stringResource(R.string.sort_date_edited)
    NoteSortBy.CREATED -> stringResource(R.string.sort_date_created)
    NoteSortBy.TITLE -> stringResource(R.string.sort_title)
}

@Composable
fun MathResultsMode.localizedLabel(): String = when (this) {
    MathResultsMode.INSERT -> stringResource(R.string.settings_math_insert)
    MathResultsMode.SUGGEST -> stringResource(R.string.settings_math_suggest)
    MathResultsMode.OFF -> stringResource(R.string.settings_math_off)
}

@Composable
fun AttachmentViewSize.localizedLabel(): String = when (this) {
    AttachmentViewSize.SMALL -> stringResource(R.string.attach_view_all_small)
    AttachmentViewSize.LARGE -> stringResource(R.string.attach_view_all_large)
}

@Composable
fun AttachmentCardSize.localizedLabel(): String = when (this) {
    AttachmentCardSize.SMALL -> stringResource(R.string.attach_size_small)
    AttachmentCardSize.MEDIUM -> stringResource(R.string.attach_size_medium)
    AttachmentCardSize.LARGE -> stringResource(R.string.attach_size_large)
}

@Composable
fun PaperStyle.localizedLabel(): String = when (this) {
    PaperStyle.NONE -> stringResource(R.string.action_none)
    PaperStyle.LINES_NARROW -> stringResource(R.string.paper_lines_narrow)
    PaperStyle.LINES -> stringResource(R.string.paper_lines)
    PaperStyle.LINES_WIDE -> stringResource(R.string.paper_lines_wide)
    PaperStyle.GRID_SMALL -> stringResource(R.string.paper_grid_small)
    PaperStyle.GRID -> stringResource(R.string.paper_grid)
    PaperStyle.GRID_LARGE -> stringResource(R.string.paper_grid_large)
}

@Composable
fun SearchSuggestion.localizedTitle(): String = when (id) {
    "shared" -> stringResource(R.string.search_sugg_shared)
    "locked" -> stringResource(R.string.search_sugg_locked)
    "checklist" -> stringResource(R.string.search_sugg_checklist)
    "tags" -> stringResource(R.string.search_sugg_tags)
    "drawings" -> stringResource(R.string.search_sugg_drawings)
    "scans" -> stringResource(R.string.search_sugg_scans)
    "attachments" -> stringResource(R.string.search_sugg_attachments)
    else -> title
}
