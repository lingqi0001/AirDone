package com.moss.notes.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.moss.notes.data.AttachmentCardSize
import com.moss.notes.editor.NoteAudioRecorder
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.draw.blur
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import android.content.ClipData
import android.content.ClipboardManager
import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import com.moss.notes.data.AttachmentViewSize
import com.moss.notes.data.MathResultsMode
import com.moss.notes.data.NoteAttachmentModel
import com.moss.notes.data.NoteItemModel
import com.moss.notes.data.NoteSpanModel
import com.moss.notes.data.PaperStyle
import com.moss.notes.data.SampleNotesFixtures
import com.moss.notes.editor.EditorSnapshot
import com.moss.notes.editor.MathDetection
import com.moss.notes.editor.MathExpressionEvaluator
import com.moss.notes.editor.NoteAttachmentFileOps
import com.moss.notes.editor.NoteAudioPlayer
import com.moss.notes.editor.NoteTableController
import com.moss.notes.editor.NoteUndoRedoStack
import com.moss.notes.editor.RichInlineMark
import com.moss.notes.editor.RichSpanEngine
import com.moss.notes.editor.RichTextVisualTransformation
import com.moss.notes.theme.NotesPalette
import com.moss.notes.theme.NotesTheme
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.GlasmioToolbarActionGroup
import io.github.neoruaa.glasmio.glass.GlasmioToolbarActionStyle
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import com.moss.notes.editor.DrawingPngExporter
import com.moss.notes.editor.DrawingStrokeData
import com.moss.notes.editor.NoteDrawingClipboard
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import io.github.neoruaa.glasmio.icons.GlasmioIconProvider
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenu
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.res.stringResource
import com.moss.notes.R
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import java.io.FileOutputStream
import java.util.UUID
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonLayout
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog

enum class DetailOverlayPreview {
    NONE,
    MORE_MENU,
    RECENT_SUBMENU,
    MATH_SUBMENU,
    ATTACHMENT_VIEW_SUBMENU,
    BOTTOM_ATTACH_MENU,
    CALL_RECORDING_MENU,
    TOOLBAR_PAGE_1,
    TOOLBAR_PAGE_2,
    TOOLBAR_PAGE_3,
    FORMAT_PANEL,
    TABLE_MENU,
    KEYBOARD_ATTACH_MENU,
    DRAWING,
    HIGHLIGHT_MENU,
    ADD_LINK,
    QUOTE_ACTIVE,
    LIST_STYLE_MENU,
}

/**
 * Modules 4 & 5: 备忘录详情、更多菜单、通话录音卡片、编辑工具栏、格式面板、表格、涂鸦、高亮、链接、列表样式.
 */
@Composable
fun NoteDetailScreen(
    note: NoteItemModel,
    recentNotes: List<NoteItemModel>,
    mathResultsMode: MathResultsMode,
    attachmentViewSize: AttachmentViewSize,
    paperStyle: PaperStyle,
    lastHighlightColor: Int,
    onBack: () -> Unit,
    onSaveBody: (String, List<NoteAttachmentModel>) -> Unit,
    onSaveRich: ((String, List<NoteSpanModel>, List<NoteAttachmentModel>) -> Unit)? = null,
    onAttachFile: ((NoteAttachmentModel, Int, (Result<Unit>) -> Unit) -> Unit)? = null,
    onRemoveAttachment: ((String) -> Unit)? = null,
    onUpdateTableCell: ((tableId: String, row: Int, col: Int, text: String) -> Unit)? = null,
    onUpdateTableCellsBatch: ((tableId: String, changes: List<Triple<Int, Int, String>>) -> Unit)? = null,
    onUpsertLocalTable: ((NoteAttachmentModel, Int?, String?) -> Unit)? = null,
    onRemoveLocalTable: ((String) -> Unit)? = null,
    onAddTableSlice: ((tableId: String, isRow: Boolean, afterIndex: Int) -> Unit)? = null,
    onDeleteTableSlice: ((tableId: String, isRow: Boolean, index: Int) -> Unit)? = null,
    onSetTableSliceFormat: ((tableId: String, isRow: Boolean, index: Int, bit: Int, on: Boolean, onRuns: (List<com.moss.notes.data.NotesRepository.TableCellFormatRun>) -> Unit) -> Unit)? = null,
    onSetTableCellFormat: ((tableId: String, row: Int, col: Int, bit: Int, on: Boolean, onRuns: (List<com.moss.notes.data.NotesRepository.TableCellFormatRun>) -> Unit) -> Unit)? = null,
    onMoveTableSlice: ((tableId: String, isRow: Boolean, fromIndex: Int, toIndex: Int) -> Unit)? = null,
    onDeleteCloudTable: ((tableId: String) -> Unit)? = null,
    onRestoreTableGrid: ((tableId: String, targetGrid: List<List<String>>) -> Unit)? = null,
    loadTableFormats: ((tableId: String) -> List<List<Int>>)? = null,
    loadTableFormatRuns: ((tableId: String) -> List<com.moss.notes.data.NotesRepository.TableCellFormatRun>)? = null,
    isTableSyncInFlight: ((tableId: String) -> Boolean)? = null,
    resolveTableId: (String) -> String = { it },
    onSetAttachmentCardSize: ((attachmentId: String, size: AttachmentCardSize) -> Unit)? = null,
    onRenameAttachment: ((attachmentId: String, newName: String) -> Unit)? = null,
    attachmentSizeOverrides: Map<String, AttachmentCardSize> = emptyMap(),
    onPin: () -> Unit,
    onLock: () -> Unit,
    onUnlockICloudNote: (suspend (String?) -> com.moss.notes.data.NoteUnlockState)? = null,
    onLockAllNow: (() -> Unit)? = null,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    onComposeNew: () -> Unit,
    onOpenNote: (NoteItemModel) -> Unit,
    onClearRecentNotes: () -> Unit,
    onSetMathResultsMode: (MathResultsMode) -> Unit,
    onSetAttachmentViewSize: (AttachmentViewSize) -> Unit,
    onSetPaperStyle: (PaperStyle) -> Unit,
    onSetHighlightColor: (Int) -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
    initialOverlay: DetailOverlayPreview = DetailOverlayPreview.NONE,
    initialEditing: Boolean = false,
    editorKey: String = note.guid,
    hasPendingLocalSave: Boolean = false,
    attachmentDragController: AttachmentDragController? = null,
    onReorderAttachments: ((List<String>) -> Unit)? = null,
) {
    val colors = GlasmioTheme.colors
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val isEditPreview = initialOverlay in setOf(
        DetailOverlayPreview.TOOLBAR_PAGE_1,
        DetailOverlayPreview.TOOLBAR_PAGE_2,
        DetailOverlayPreview.TOOLBAR_PAGE_3,
        DetailOverlayPreview.FORMAT_PANEL,
        DetailOverlayPreview.TABLE_MENU,
        DetailOverlayPreview.KEYBOARD_ATTACH_MENU,
        DetailOverlayPreview.DRAWING,
        DetailOverlayPreview.HIGHLIGHT_MENU,
        DetailOverlayPreview.ADD_LINK,
        DetailOverlayPreview.QUOTE_ACTIVE,
        DetailOverlayPreview.LIST_STYLE_MENU,
    )

    val context = LocalContext.current
    val isLiveMode = initialOverlay == DetailOverlayPreview.NONE
    val audioPlayer = remember { NoteAudioPlayer() }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { audioPlayer.stop() }
    }

    var editing by remember { mutableStateOf(initialEditing || isEditPreview) }
    var editorFocused by remember(editorKey) { mutableStateOf(false) }
    val editorFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val initial = remember(editorKey) { RichSpanEngine.initialSnapshot(note) }
    var text by remember(editorKey) { mutableStateOf(initial.text) }
    var spans by remember(editorKey) { mutableStateOf(initial.spans) }
    var hasPendingTypingMarks by remember(editorKey) { mutableStateOf(false) }
    var pendingHighlightChanged by remember(editorKey) { mutableStateOf(false) }
    var lastSyncedCursor by remember(editorKey) { mutableIntStateOf(-1) }
    var fieldValue by remember(editorKey) {
        mutableStateOf(TextFieldValue(initial.text, TextRange(initial.selectionStart, initial.selectionEnd)))
    }
    var attachments by remember(editorKey) { mutableStateOf(note.attachments) }

    val undoStack = remember(editorKey) {
        NoteUndoRedoStack().also {
            it.reset(initial.copy(attachments = note.attachments, tableFormats = emptyMap()))
        }
    }
    var canUndo by remember(editorKey) { mutableStateOf(false) }
    var mathSuggestion by remember(editorKey) { mutableStateOf<MathDetection?>(null) }
    var lastLocalEditAtMs by remember(editorKey) { mutableStateOf(0L) }
    var activeTableId by remember { mutableStateOf<String?>(null) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }

    val density = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(density).toFloat()
    val imeSafeViewport = if (imeBottomPx > 0f && rootSize.width > 0 && rootSize.height > 0) {
        Rect(
            left = 0f,
            top = 0f,
            right = rootSize.width.toFloat(),
            bottom = (rootSize.height.toFloat() - imeBottomPx).coerceAtLeast(1f),
        )
    } else {
        null
    }

    // Morphing Liquid Glass menu anchors (every button morphs into its own menu!)
    val shareMenuAnchor = rememberGlasmioMenuAnchorState()
    val moreMenuAnchor = rememberGlasmioMenuAnchorState()
    val bottomAttachAnchor = rememberGlasmioMenuAnchorState()
    val keyboardAttachAnchor = rememberGlasmioMenuAnchorState()
    val highlightAnchor = rememberGlasmioMenuAnchorState()
    val formatHighlightAnchor = rememberGlasmioMenuAnchorState()
    val listStyleAnchor = rememberGlasmioMenuAnchorState()
    val tableMenuAnchor = rememberGlasmioMenuAnchorState()
    val recordingMenuAnchor = rememberGlasmioMenuAnchorState()

    // Per-cell BIU format flags (optimistic/summary) and authoritative per-run CRDT styles.
    val tableCellFormatBits = remember(editorKey) { mutableStateMapOf<String, Int>() }
    val tableCellFormatRuns = remember(editorKey) {
        mutableStateMapOf<String, List<com.moss.notes.data.NotesRepository.TableCellFormatRun>>()
    }
    var focusedTableCell by remember(editorKey) { mutableStateOf<Triple<String, Int, Int>?>(null) }
    var tableFormatVersion by remember(editorKey) { mutableIntStateOf(0) }
    var lastTableFormatEditAtMs by remember(editorKey) { mutableStateOf(0L) }

    fun applyTableFormatRuns(tid: String, runs: List<com.moss.notes.data.NotesRepository.TableCellFormatRun>) {
        tableCellFormatRuns[tid] = runs
        val prefix = "$tid:"
        val oldKeys = tableCellFormatBits.keys.filter { it.startsWith(prefix) }
        oldKeys.forEach { tableCellFormatBits.remove(it) }
        runs.groupBy { it.row to it.col }.forEach { (rc, cellRuns) ->
            val combined = cellRuns.fold(0) { acc, r -> acc or r.bits }
            if (combined != 0) tableCellFormatBits["$tid:${rc.first}:${rc.second}"] = combined
        }
        tableFormatVersion++
    }

    fun pushUndoSnapshot(
        nextText: String = text,
        nextSpans: List<NoteSpanModel> = spans,
        nextAtts: List<NoteAttachmentModel> = attachments,
        nextFormats: Map<String, Int> = tableCellFormatBits.toMap(),
    ) {
        val selection = fieldValue.selection
        undoStack.push(
            EditorSnapshot(
                text = nextText,
                spans = nextSpans,
                selectionStart = selection.start,
                selectionEnd = selection.end,
                attachments = nextAtts,
                tableFormats = nextFormats,
            ),
        )
        canUndo = undoStack.canUndo
    }

    fun shiftFormatBitsOnAdd(tableId: String, isRow: Boolean, afterIndex: Int) {
        val tid = resolveTableId(tableId)
        val prefix = "$tid:"
        val insertAt = afterIndex + 1
        val moved = mutableMapOf<String, Int>()
        val keys = tableCellFormatBits.keys.filter { it.startsWith(prefix) }
        keys.forEach { k ->
            val v = tableCellFormatBits.remove(k) ?: 0
            val parts = k.removePrefix(prefix).split(":")
            val r = parts.getOrNull(0)?.toIntOrNull() ?: return@forEach
            val c = parts.getOrNull(1)?.toIntOrNull() ?: return@forEach
            val nr = if (isRow && r >= insertAt) r + 1 else r
            val nc = if (!isRow && c >= insertAt) c + 1 else c
            moved["$tid:$nr:$nc"] = v
        }
        tableCellFormatBits.putAll(moved)
        tableFormatVersion++
    }

    fun shiftFormatBitsOnDelete(tableId: String, isRow: Boolean, index: Int) {
        val tid = resolveTableId(tableId)
        val prefix = "$tid:"
        val moved = mutableMapOf<String, Int>()
        val keys = tableCellFormatBits.keys.filter { it.startsWith(prefix) }
        keys.forEach { k ->
            val v = tableCellFormatBits.remove(k) ?: 0
            val parts = k.removePrefix(prefix).split(":")
            val r = parts.getOrNull(0)?.toIntOrNull() ?: return@forEach
            val c = parts.getOrNull(1)?.toIntOrNull() ?: return@forEach
            if (isRow && r == index) return@forEach
            if (!isRow && c == index) return@forEach
            val nr = if (isRow && r > index) r - 1 else r
            val nc = if (!isRow && c > index) c - 1 else c
            moved["$tid:$nr:$nc"] = v
        }
        tableCellFormatBits.putAll(moved)
        tableFormatVersion++
    }

    // Hydrate persisted BIU/S per-run formatting from the Rust table CRDT cache.
    val tableIdsKey = attachments.filter { it.kind == "table" }.map { resolveTableId(it.id) }
    LaunchedEffect(editorKey, tableIdsKey, loadTableFormats, loadTableFormatRuns) {
        if (loadTableFormats == null && loadTableFormatRuns == null) return@LaunchedEffect
        if (System.currentTimeMillis() - lastTableFormatEditAtMs < 4_000L) return@LaunchedEffect
        val loadedRuns = withContext(Dispatchers.IO) {
            if (loadTableFormatRuns != null) {
                tableIdsKey.filterNot { it.startsWith("table-") }.associateWith { tid ->
                    loadTableFormatRuns(tid)
                }
            } else {
                emptyMap()
            }
        }
        if (System.currentTimeMillis() - lastTableFormatEditAtMs < 4_000L) return@LaunchedEffect
        var updatedAny = false
        if (loadTableFormatRuns != null) {
            loadedRuns.forEach { (tid, runs) ->
                if (tableCellFormatRuns[tid] != runs) {
                    applyTableFormatRuns(tid, runs)
                    updatedAny = true
                }
            }
        } else if (loadTableFormats != null) {
            val loaded = withContext(Dispatchers.IO) {
                tableIdsKey.filterNot { it.startsWith("table-") }.associateWith { tid ->
                    loadTableFormats(tid)
                }
            }
            loaded.forEach { (tid, matrix) ->
                matrix.forEachIndexed { r, row ->
                    row.forEachIndexed { c, bits ->
                        val key = "$tid:$r:$c"
                        if (bits != 0 && tableCellFormatBits[key] != bits) {
                            tableCellFormatBits[key] = bits
                            updatedAny = true
                        } else if (bits == 0 && tableCellFormatBits.containsKey(key) && tableCellFormatBits[key] != 0) {
                            tableCellFormatBits.remove(key)
                            updatedAny = true
                        }
                    }
                }
            }
        }
        if (updatedAny) tableFormatVersion++
    }

    fun commitEdit(
        nextText: String,
        nextSpans: List<NoteSpanModel>,
        nextAtts: List<NoteAttachmentModel> = attachments,
        pushUndo: Boolean = true,
    ) {
        if (pushUndo && (nextText != text || nextSpans != spans || nextAtts != attachments)) {
            pushUndoSnapshot(nextText, nextSpans, nextAtts)
        }
        text = nextText
        spans = nextSpans
        attachments = nextAtts
        lastLocalEditAtMs = System.currentTimeMillis()
        if (onSaveRich != null) {
            onSaveRich(nextText, nextSpans, nextAtts)
        } else {
            onSaveBody(nextText, nextAtts)
        }
    }

    var bold by remember { mutableStateOf(false) }
    var italic by remember { mutableStateOf(false) }
    var underline by remember { mutableStateOf(false) }
    var strike by remember { mutableStateOf(false) }
    var highlightActive by remember(editorKey) { mutableStateOf(false) }
    var highlightColor by remember { mutableIntStateOf(lastHighlightColor) }

    fun applyTextChange(nextValue: TextFieldValue) {
        val oldText = fieldValue.text
        // Preserve selection & composition changes without collapsing the user's text selection!
        if (nextValue.text == oldText) {
            if (nextValue.selection != fieldValue.selection) {
                hasPendingTypingMarks = false
                pendingHighlightChanged = false
                mathSuggestion = null
                undoStack.push(
                    EditorSnapshot(
                        text = oldText,
                        spans = spans,
                        selectionStart = nextValue.selection.start,
                        selectionEnd = nextValue.selection.end,
                        attachments = attachments,
                        tableFormats = tableCellFormatBits.toMap(),
                    ),
                )
            }
            fieldValue = nextValue
            return
        }
        var newText = nextValue.text
        var newCursor = nextValue.selection.end
        mathSuggestion = null
        var mathAutoInserted = false
        if (isLiveMode && newText.length == oldText.length + 1) {
            val mathRes = MathExpressionEvaluator.applyMathResult(newText, newCursor, mathResultsMode)
            if (mathRes != null) {
                if (mathRes.autoInserted) {
                    newText = mathRes.updatedText
                    newCursor = mathRes.updatedCursorOffset
                    mathAutoInserted = true
                } else {
                    mathSuggestion = mathRes.detection
                }
            }
        }
        var adjustedSpans = if (oldText.isEmpty() && !hasPendingTypingMarks) {
            RichSpanEngine.defaultTitleSpans(newText)
        } else {
            RichSpanEngine.adjustSpansForTextEdit(oldText, newText, spans)
        }
        // When Backspace deletes a single '\n' merging two paragraphs, keep the leading paragraph's
        // style/quote so a checklist or quote on line 2 never leaks backward onto a plain line 1.
        if (oldText.length == newText.length + 1) {
            val minLen = minOf(oldText.length, newText.length)
            var prefix = 0
            while (prefix < minLen && oldText[prefix] == newText[prefix]) prefix++
            if (prefix < oldText.length && oldText[prefix] == '\n') {
                val prevPara = RichSpanEngine.paragraphRange(oldText, (prefix - 1).coerceAtLeast(0))
                val prevParaSpan = RichSpanEngine.paragraphSpanForLine(spans, prevPara.first, prevPara.last + 1)
                val targetStyle = prevParaSpan?.style
                val targetQuote = prevParaSpan?.quote == true
                val mergedPara = RichSpanEngine.paragraphRange(newText, prefix.coerceIn(0, newText.length))
                if (mergedPara.last >= mergedPara.first) {
                    val mEnd = mergedPara.last + 1
                    adjustedSpans = RichSpanEngine.applyParagraphStyle(newText, adjustedSpans, mergedPara.first, mEnd, targetStyle)
                    val curQuote = RichSpanEngine.paragraphSpanForLine(adjustedSpans, mergedPara.first, mEnd)?.quote == true
                    if (curQuote != targetQuote) {
                        adjustedSpans = RichSpanEngine.toggleBlockQuote(newText, adjustedSpans, mergedPara.first, mEnd)
                    }
                }
            }
        }
        // If user toggled B/I/U/S at a collapsed cursor, apply pending typing marks only to newly inserted text!
        if (hasPendingTypingMarks && newText.length > oldText.length) {
            val minLen = minOf(oldText.length, newText.length)
            var prefix = 0
            while (prefix < minLen && oldText[prefix] == newText[prefix]) prefix++
            val insertedLen = newText.length - oldText.length
            adjustedSpans = RichSpanEngine.applyTypingMarks(
                textLength = newText.length,
                spans = adjustedSpans,
                insertStart = prefix,
                insertLength = insertedLen,
                bold = bold,
                italic = italic,
                underline = underline,
                strike = strike,
                emphasis = if (highlightActive) highlightColor.takeIf { it in 1..5 } ?: 1 else null,
                updateEmphasis = pendingHighlightChanged,
            )
        }
        val finalSelection = if (mathAutoInserted) {
            TextRange(newCursor.coerceIn(0, newText.length))
        } else {
            TextRange(
                nextValue.selection.start.coerceIn(0, newText.length),
                nextValue.selection.end.coerceIn(0, newText.length),
            )
        }
        val finalVal = nextValue.copy(text = newText, selection = finalSelection)
        fieldValue = finalVal
        lastSyncedCursor = finalVal.selection.min
        commitEdit(newText, adjustedSpans)
    }

    fun applyMark(mark: RichInlineMark, fallbackToggleValue: Boolean): Boolean {
        val focusedCell = focusedTableCell
        if (focusedCell != null) {
            val (tableId, r, c) = focusedCell
            val tid = resolveTableId(tableId)
            val bit = when (mark) {
                RichInlineMark.BOLD -> 1
                RichInlineMark.ITALIC -> 2
                RichInlineMark.UNDERLINE -> 4
                RichInlineMark.STRIKE -> 8
            }
            val key = "$tid:$r:$c"
            val cur = tableCellFormatBits[key] ?: (
                tableCellFormatRuns[tid].orEmpty()
                    .filter { it.row == r && it.col == c }
                    .fold(0) { acc, run -> acc or run.bits }
            )
            val turnOn = (cur and bit) == 0
            val next = if (turnOn) cur or bit else cur and bit.inv()
            tableCellFormatBits[key] = next
            val cellTextLen = attachments.firstOrNull { resolveTableId(it.id) == tid }
                ?.let { NoteTableController.normalizedGrid(it).getOrNull(r)?.getOrNull(c)?.length } ?: 0
            val otherRuns = tableCellFormatRuns[tid].orEmpty().filterNot { it.row == r && it.col == c }
            val optimisticRuns = if (cellTextLen > 0 && next != 0) {
                otherRuns + com.moss.notes.data.NotesRepository.TableCellFormatRun(r, c, 0, cellTextLen, next)
            } else {
                otherRuns
            }
            tableCellFormatRuns[tid] = optimisticRuns
            tableFormatVersion++
            lastTableFormatEditAtMs = System.currentTimeMillis()
            lastLocalEditAtMs = System.currentTimeMillis()
            pushUndoSnapshot(text, spans, attachments)
            android.util.Log.i("TableFormat", "cellToggle bit=$bit on=$turnOn tid=$tid ($r,$c) ver=$tableFormatVersion")
            onSetTableCellFormat?.invoke(tableId, r, c, bit, turnOn) { runs ->
                applyTableFormatRuns(tid, runs)
            }
            return turnOn
        }
        // Collapsed cursor: toggle pending typing mark only (never format the entire line!)
        if (fieldValue.selection.collapsed) {
            hasPendingTypingMarks = true
            return fallbackToggleValue
        }
        val (next, turnOn) = RichSpanEngine.toggleInlineMark(
            text = fieldValue.text,
            spans = spans,
            start = fieldValue.selection.min,
            end = fieldValue.selection.max,
            mark = mark,
        )
        commitEdit(fieldValue.text, next)
        return turnOn
    }

    fun applyParagraphStyle(style: Int?) {
        val para = RichSpanEngine.paragraphRange(fieldValue.text, fieldValue.selection.min)
        if (para.isEmpty() && style != null) {
            val pos = fieldValue.selection.min.coerceIn(0, fieldValue.text.length)
            val nextText = fieldValue.text.substring(0, pos) + "\u200B" + fieldValue.text.substring(pos)
            val adjusted = RichSpanEngine.adjustSpansForTextEdit(fieldValue.text, nextText, spans)
            val styled = RichSpanEngine.applyParagraphStyle(nextText, adjusted, pos, pos + 1, style)
            fieldValue = TextFieldValue(nextText, TextRange(pos + 1))
            commitEdit(nextText, styled)
            return
        }
        val next = RichSpanEngine.applyParagraphStyle(
            text = fieldValue.text,
            spans = spans,
            start = fieldValue.selection.min,
            end = fieldValue.selection.max,
            style = style,
        )
        commitEdit(fieldValue.text, next)
    }

    fun toggleQuoteAction() {
        val pos = fieldValue.selection.min.coerceIn(0, fieldValue.text.length)
        val para = RichSpanEngine.paragraphRange(fieldValue.text, pos)
        val currentlyQuoted = RichSpanEngine.paragraphSpanForLine(spans, para.first, if (para.isEmpty()) para.first else para.last + 1)?.quote == true
        if (para.isEmpty() && !currentlyQuoted && (pos >= fieldValue.text.length || fieldValue.text[pos] != '\n')) {
            val nextText = fieldValue.text.substring(0, pos) + "\u200B" + fieldValue.text.substring(pos)
            val adjusted = RichSpanEngine.adjustSpansForTextEdit(fieldValue.text, nextText, spans)
            val quoted = RichSpanEngine.toggleBlockQuote(nextText, adjusted, pos, pos + 1)
            fieldValue = TextFieldValue(nextText, TextRange(pos + 1))
            commitEdit(nextText, quoted)
            return
        }
        val next = RichSpanEngine.toggleBlockQuote(
            text = fieldValue.text,
            spans = spans,
            start = fieldValue.selection.min,
            end = fieldValue.selection.max,
        )
        commitEdit(fieldValue.text, next)
    }

    var showShareMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember {
        mutableStateOf(
            initialOverlay in setOf(
                DetailOverlayPreview.MORE_MENU,
                DetailOverlayPreview.RECENT_SUBMENU,
                DetailOverlayPreview.MATH_SUBMENU,
                DetailOverlayPreview.ATTACHMENT_VIEW_SUBMENU,
            ),
        )
    }
    var showBottomAttachMenu by remember { mutableStateOf(initialOverlay == DetailOverlayPreview.BOTTOM_ATTACH_MENU) }
    var showKeyboardAttachMenu by remember { mutableStateOf(initialOverlay == DetailOverlayPreview.KEYBOARD_ATTACH_MENU) }
    var showFormatPanel by remember { mutableStateOf(initialOverlay == DetailOverlayPreview.FORMAT_PANEL) }
    var showTableMenu by remember { mutableStateOf(initialOverlay == DetailOverlayPreview.TABLE_MENU) }
    var activeTableIsRow by remember { mutableStateOf(true) }
    var activeTableAxisIndex by remember { mutableIntStateOf(0) }
    var pendingDeleteTableSlice by remember { mutableStateOf<Triple<NoteAttachmentModel, Boolean, Int>?>(null) }
    var showDrawing by remember { mutableStateOf(initialOverlay == DetailOverlayPreview.DRAWING) }
    var showHighlightMenu by remember { mutableStateOf(initialOverlay == DetailOverlayPreview.HIGHLIGHT_MENU) }
    var showAddLink by remember { mutableStateOf(initialOverlay == DetailOverlayPreview.ADD_LINK) }
    var showListStyleMenu by remember { mutableStateOf(initialOverlay == DetailOverlayPreview.LIST_STYLE_MENU) }
    var recordingMenuId by remember {
        mutableStateOf(
            if (initialOverlay == DetailOverlayPreview.CALL_RECORDING_MENU) {
                attachments.firstOrNull { it.kind == "audio" }?.id
            } else {
                null
            },
        )
    }

    val scope = rememberCoroutineScope()
    val audioRecorder = remember(context) { NoteAudioRecorder(context) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { audioRecorder.cancel() }
    }
    var isRecordingAudio by remember { mutableStateOf(false) }
    var recordingElapsedSec by remember { mutableIntStateOf(0) }
    var uploadingAttachment by remember { mutableStateOf(false) }
    var pendingCaptureFile by remember { mutableStateOf<File?>(null) }
    var pendingCaptureKind by remember { mutableStateOf<String?>(null) }
    var pendingSaveToFilesAtt by remember { mutableStateOf<NoteAttachmentModel?>(null) }
    var activeAttachmentMenuId by remember(editorKey) { mutableStateOf<String?>(null) }
    var quickLookImage by remember(editorKey) { mutableStateOf<Pair<NoteAttachmentModel, String>?>(null) }
    var quickLookPdf by remember(editorKey) { mutableStateOf<Pair<NoteAttachmentModel, String>?>(null) }
    var quickLookVideo by remember(editorKey) { mutableStateOf<Pair<NoteAttachmentModel, String>?>(null) }
    var renamingAttachment by remember(editorKey) { mutableStateOf<NoteAttachmentModel?>(null) }
    var confirmDeleteNote by remember(editorKey) { mutableStateOf(false) }
    var pendingDeleteAttachment by remember(editorKey) { mutableStateOf<NoteAttachmentModel?>(null) }
    var pendingDeleteDrawingId by remember(editorKey) { mutableStateOf<String?>(null) }
    val attachmentMenuAnchors = remember(editorKey) { mutableStateMapOf<String, GlasmioMenuAnchorState>() }
    val isICloudNote = note.account == com.moss.notes.data.NoteAccountType.ICLOUD
    val isICloudLocked = note.locked && isICloudNote
    var sessionUnlocked by remember(editorKey) { mutableStateOf(!note.locked) }
    var icloudUnlockState by remember(editorKey) { mutableStateOf<com.moss.notes.data.NoteUnlockState?>(null) }
    var icloudPassword by remember(editorKey) { mutableStateOf("") }
    var icloudUnlocking by remember(editorKey) { mutableStateOf(false) }
    var detailInfoAlert by remember(editorKey) { mutableStateOf<Pair<String, String>?>(null) }
    var pendingAuthAction by remember(editorKey) { mutableStateOf<(() -> Unit)?>(null) }
    val deviceAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            pendingAuthAction?.invoke()
        }
        pendingAuthAction = null
    }
    // Skykeep iCloud locked note: try in-memory session password silently on entry
    LaunchedEffect(editorKey, isICloudLocked) {
        if (isICloudLocked && !sessionUnlocked && onUnlockICloudNote != null) {
            icloudUnlocking = true
            val res = onUnlockICloudNote(null)
            icloudUnlocking = false
            if (res is com.moss.notes.data.NoteUnlockState.Unlocked) {
                sessionUnlocked = true
                icloudUnlockState = res
            } else {
                icloudUnlockState = res
            }
        }
    }
    // Auto re-lock whenever app goes to background (ON_STOP)
    val detailLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(detailLifecycleOwner, note.locked, isICloudLocked) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP && note.locked && sessionUnlocked) {
                sessionUnlocked = false
                editing = false
                if (isICloudLocked) {
                    icloudUnlockState = null
                    icloudPassword = ""
                    onLockAllNow?.invoke()
                }
            }
        }
        detailLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { detailLifecycleOwner.lifecycle.removeObserver(observer) }
    }
    fun submitICloudPassword() {
        val unlockFn = onUnlockICloudNote ?: return
        if (icloudUnlocking || icloudPassword.isEmpty()) return
        scope.launch {
            icloudUnlocking = true
            val res = unlockFn(icloudPassword)
            icloudUnlocking = false
            icloudUnlockState = res
            if (res is com.moss.notes.data.NoteUnlockState.Unlocked) {
                icloudPassword = ""
                sessionUnlocked = true
                editing = false
            }
        }
    }
    fun authenticateAndRun(title: String, subtitle: String, onSuccess: () -> Unit) {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        @Suppress("DEPRECATION")
        val intent = if (km?.isDeviceSecure == true) km.createConfirmDeviceCredentialIntent(title, subtitle) else null
        if (intent != null) {
            pendingAuthAction = onSuccess
            runCatching { deviceAuthLauncher.launch(intent) }.onFailure {
                pendingAuthAction = null
                onSuccess()
            }
        } else {
            onSuccess()
        }
    }
    fun handleLockRequest() {
        val hasTags = note.tags.isNotEmpty() || Regex("#[\\p{L}\\p{N}_-]+").containsMatchIn(fieldValue.text)
        val hasUnsupported = attachments.any { it.kind in setOf("video", "audio", "document", "scan", "file") } || hasTags
        if (!note.locked && hasUnsupported) {
            detailInfoAlert = "无法锁定备忘录" to "无法锁定包含视频、音频、标签、PDF 或文件附件的备忘录或使用较新版本“备忘录”功能的备忘录。"
            return
        }
        if (isICloudNote) {
            detailInfoAlert = "无法修改锁定状态" to "iCloud 备忘录暂仅支持在 Apple 设备上修改锁定状态，本机支持密码解锁查看。"
            return
        }
        if (note.locked) {
            authenticateAndRun("解锁备忘录", "验证身份以移除备忘录锁定") {
                sessionUnlocked = true
                onLock()
            }
        } else {
            authenticateAndRun("锁定备忘录", "验证身份以锁定此备忘录") {
                sessionUnlocked = false
                editing = false
                onLock()
            }
        }
    }
    val attachmentBoundsById = remember(editorKey) { mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>() }
    var editorAreaBounds by remember(editorKey) { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }

    // Auto-pop back to NotesListScreen when hovering Back button for 450ms while dragging an attachment
    LaunchedEffect(attachmentDragController?.hoveredBackButton, attachmentDragController?.activeDrag) {
        val ctrl = attachmentDragController ?: return@LaunchedEffect
        if (ctrl.hoveredBackButton && ctrl.activeDrag != null && !ctrl.activeDrag!!.isFloatingCarry) {
            kotlinx.coroutines.delay(450L)
            if (ctrl.hoveredBackButton && ctrl.activeDrag != null) {
                ctrl.promoteToFloatingCarry()
                onBack()
            }
        }
    }

    fun updateAttachmentDragCursor(pointerWindow: Offset, draggedId: String) {
        val ctrl = attachmentDragController ?: return
        val orderedCards = attachments.filter { it.kind != "table" && it.kind != "drawing" }
        val rects = orderedCards.mapNotNull { att ->
            attachmentBoundsById[att.id]?.let { att to it }
        }.sortedBy { it.second.top }
        val edRect = editorAreaBounds
        // If pointer is in the text editor region above attachments, show a text-line-height (~24dp) animated cursor
        if (edRect != null && pointerWindow.y < (rects.firstOrNull()?.second?.top ?: Float.MAX_VALUE)) {
            val clampedY = pointerWindow.y.coerceIn(edRect.top + 8f, (edRect.bottom - 36f).coerceAtLeast(edRect.top + 8f))
            val clampedX = pointerWindow.x.coerceIn(edRect.left + 8f, (edRect.right - 8f).coerceAtLeast(edRect.left + 8f))
            ctrl.insertionCursor = AttachmentInsertionCursor(
                xPx = clampedX,
                topYPx = clampedY,
                heightPx = with(density) { 24.dp.toPx() },
                targetAttachmentIndex = 0,
                targetTextOffset = text.length,
            )
            return
        }
        if (rects.isEmpty()) {
            ctrl.insertionCursor = null
            return
        }
        // Find nearest attachment card slot and animate cursor vertically to match card height (like iOS Notes!)
        var bestIdx = rects.size
        var cursorX = rects.first().second.left
        var cursorTop = rects.first().second.top
        var cursorH = rects.first().second.height.coerceIn(with(density) { 46.dp.toPx() }, with(density) { 124.dp.toPx() })
        for ((idx, pair) in rects.withIndex()) {
            val r = pair.second
            val midY = (r.top + r.bottom) * 0.5f
            if (pointerWindow.y < midY) {
                bestIdx = idx
                val onRight = pointerWindow.x > (r.left + r.right) * 0.5f
                cursorX = if (onRight) r.right - with(density) { 4.dp.toPx() } else r.left + with(density) { 4.dp.toPx() }
                cursorTop = r.top + with(density) { 4.dp.toPx() }
                cursorH = (r.height - with(density) { 8.dp.toPx() }).coerceIn(with(density) { 42.dp.toPx() }, with(density) { 120.dp.toPx() })
                break
            } else if (idx == rects.lastIndex) {
                bestIdx = rects.size
                cursorX = r.right - with(density) { 4.dp.toPx() }
                cursorTop = r.top + with(density) { 4.dp.toPx() }
                cursorH = (r.height - with(density) { 8.dp.toPx() }).coerceIn(with(density) { 42.dp.toPx() }, with(density) { 120.dp.toPx() })
            }
        }
        ctrl.insertionCursor = AttachmentInsertionCursor(
            xPx = cursorX,
            topYPx = cursorTop,
            heightPx = cursorH,
            targetAttachmentIndex = bestIdx,
        )
    }

    fun commitAttachmentReorder(draggedId: String) {
        val ctrl = attachmentDragController ?: return
        val cursor = ctrl.insertionCursor
        if (cursor != null) {
            val current = attachments.toMutableList()
            val fromIdx = current.indexOfFirst { it.id == draggedId }
            if (fromIdx >= 0) {
                val moved = current.removeAt(fromIdx)
                val targetIdx = cursor.targetAttachmentIndex.coerceIn(0, current.size)
                current.add(targetIdx, moved)
                attachments = current
                onReorderAttachments?.invoke(current.map { it.id })
            }
        }
        ctrl.clear()
    }

    fun cardSizeFor(att: NoteAttachmentModel): AttachmentCardSize =
        attachmentSizeOverrides[att.id]
            ?: if (attachmentViewSize == AttachmentViewSize.SMALL) AttachmentCardSize.SMALL else AttachmentCardSize.LARGE

    fun dispatchImportedAttachment(imported: NoteAttachmentModel) {
        val offset = if (isLiveMode) fieldValue.selection.end.coerceIn(0, fieldValue.text.length) else text.length
        if (onAttachFile != null) {
            uploadingAttachment = true
            onAttachFile(imported, offset) { res ->
                uploadingAttachment = false
                res.onFailure { err ->
                    detailInfoAlert = "无法添加附件" to (err.message ?: context.getString(R.string.editor_err_display_attachment))
                }
            }
        } else {
            val nextAtts = attachments + imported
            commitEdit(if (isLiveMode) fieldValue.text else text, spans, nextAtts)
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val imported = NoteAttachmentFileOps.importUriToAttachment(context, uri)
            if (imported != null) dispatchImportedAttachment(imported)
        }
    }
    val pickMediaLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val imported = NoteAttachmentFileOps.importUriToAttachment(context, uri)
            if (imported != null) dispatchImportedAttachment(imported)
        }
    }
    val takePictureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = pendingCaptureFile
        val kind = pendingCaptureKind ?: "image"
        pendingCaptureFile = null
        pendingCaptureKind = null
        if (!ok || file == null || !file.exists() || file.length() == 0L) return@rememberLauncherForActivityResult
        scope.launch {
            val dir = File(context.filesDir, "attachments").apply { mkdirs() }
            val dest = File(dir, "${UUID.randomUUID()}_${file.name}")
            withContext(Dispatchers.IO) { file.copyTo(dest, overwrite = true); file.delete() }
            val imported = NoteAttachmentModel(
                id = "att-${UUID.randomUUID()}",
                kind = kind,
                name = dest.name.substringAfter('_'),
                title = dest.name.substringAfter('_'),
                uti = "public.jpeg",
                sizeBytes = dest.length(),
                localPath = dest.absolutePath,
            )
            dispatchImportedAttachment(imported)
        }
    }

    fun startCameraCapture(forcedKind: String?) {
        val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(sharedDir, "capture_${System.currentTimeMillis()}.jpg")
        pendingCaptureFile = file
        pendingCaptureKind = forcedKind
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        runCatching {
            takePictureLauncher.launch(uri)
        }.onFailure { err ->
            pendingCaptureFile = null
            detailInfoAlert = "无法使用相机" to (err.message ?: "当前设备无法打开相机。")
        }
    }

    fun startAudioRecordingFlow() {
        val res = audioRecorder.start()
        res.onSuccess {
            isRecordingAudio = true
            recordingElapsedSec = 0
        }.onFailure { err ->
            detailInfoAlert = "无法开始录音" to (err.message ?: context.getString(R.string.editor_err_load_audio))
        }
    }

    LaunchedEffect(isRecordingAudio) {
        while (isRecordingAudio) {
            recordingElapsedSec = audioRecorder.elapsedSeconds()
            delay(300L)
        }
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startCameraCapture(pendingCaptureKind)
        else pendingCaptureKind = null
    }
    val audioPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startAudioRecordingFlow()
    }
    val saveToFilesLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val destUri = result.data?.data ?: return@rememberLauncherForActivityResult
        val att = pendingSaveToFilesAtt ?: return@rememberLauncherForActivityResult
        pendingSaveToFilesAtt = null
        scope.launch {
            val srcPath = if (att.kind == "audio") {
                NoteAttachmentFileOps.ensurePlayableAudioPath(context, att).getOrNull()
            } else {
                NoteAttachmentFileOps.ensureDocumentFilePath(context, att).getOrNull()
            }
            if (srcPath != null) {
                NoteAttachmentFileOps.copyFileToDestinationUri(context, srcPath, destUri)
            }
        }
    }

    fun launchCameraWithPermission(forcedKind: String?) {
        pendingCaptureKind = forcedKind
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) startCameraCapture(forcedKind) else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    fun launchAudioWithPermission() {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) startAudioRecordingFlow() else audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    fun launchSaveToFiles(att: NoteAttachmentModel) {
        scope.launch {
            val readyPath = when (att.kind) {
                "audio" -> NoteAttachmentFileOps.ensurePlayableAudioPath(context, att).getOrNull()
                "drawing" -> NoteAttachmentFileOps.ensureDisplayableImagePath(context, att).getOrNull()
                else -> NoteAttachmentFileOps.ensureDocumentFilePath(context, att).getOrNull()
            }
            if (readyPath == null) {
                detailInfoAlert = "无法保存附件" to context.getString(R.string.editor_err_display_attachment)
                return@launch
            }
            val readyAtt = att.copy(localPath = readyPath)
            pendingSaveToFilesAtt = readyAtt
            runCatching {
                saveToFilesLauncher.launch(NoteAttachmentFileOps.createSaveToFilesIntent(readyAtt))
            }
        }
    }

    var checklistChecked by remember { mutableStateOf(false) }
    var selectedStyle by remember { mutableStateOf<Int?>(null) }
    var quoteActive by remember { mutableStateOf(initialOverlay == DetailOverlayPreview.QUOTE_ACTIVE) }
    var activeAudioId by remember { mutableStateOf<String?>(null) }
    var isPlayingAudio by remember { mutableStateOf(false) }
    var loadingAudioId by remember { mutableStateOf<String?>(null) }
    var audioErrorById by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var audioPosMs by remember { mutableIntStateOf(0) }
    var audioDurMs by remember { mutableIntStateOf(0) }
    var pendingDrawingStrokes by remember { mutableStateOf<List<DrawingStrokeData>>(emptyList()) }
    var editingDrawingInitialStrokes by remember { mutableStateOf<List<DrawingStrokeData>>(emptyList()) }
    var editingDrawingId by remember(editorKey) { mutableStateOf<String?>(null) }
    var editingDrawingBaseImagePath by remember(editorKey) { mutableStateOf<String?>(null) }
    var selectedDrawingId by remember(editorKey) { mutableStateOf<String?>(null) }
    var drawingPromptId by remember(editorKey) { mutableStateOf<String?>(null) }
    var drawingMoreMenuId by remember(editorKey) { mutableStateOf<String?>(null) }
    val drawingBoundsById = remember(editorKey) { mutableStateMapOf<String, Rect>() }
    var overlayRootBounds by remember { mutableStateOf(Rect.Zero) }
    var showDrawingColorPicker by remember(editorKey) { mutableStateOf(false) }
    var showCustomColorEditor by remember(editorKey) { mutableStateOf(false) }
    val drawingSwatchOverrideById = remember(editorKey) { mutableStateMapOf<String, Int>() }
    val drawingReloadVersionById = remember(editorKey) { mutableStateMapOf<String, Int>() }
    val drawingScaleById = remember(editorKey) { mutableStateMapOf<String, Float>() }
    val drawingMoreAnchor = rememberGlasmioMenuAnchorState()
    var pendingDrawingWidth by remember { mutableIntStateOf(1080) }
    var pendingDrawingHeight by remember { mutableIntStateOf(720) }
    val editorScrollState = rememberScrollState()
    val noteBgColor = if (colors.isDark) NotesPalette.DarkNoteCanvas else NotesPalette.NoteCanvas
    val blurDistPx = with(density) { 24.dp.toPx() }
    val scrollEdgeProgress by remember(editorScrollState, blurDistPx) {
        derivedStateOf { (editorScrollState.value / blurDistPx).coerceIn(0f, 1f) }
    }

    LaunchedEffect(activeAudioId, isPlayingAudio) {
        while (activeAudioId != null && isPlayingAudio) {
            audioPosMs = audioPlayer.currentPositionMs()
            val dur = audioPlayer.durationMs()
            if (dur > 0) audioDurMs = dur
            delay(250)
        }
    }

    fun clearEditorFocusAndHideIme() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    fun openDrawingEditor(targetId: String? = null) {
        selectedDrawingId = null
        drawingPromptId = null
        drawingMoreMenuId = null
        val target = if (targetId != null) {
            attachments.firstOrNull { it.id == targetId }
        } else {
            attachments.lastOrNull { it.kind == "drawing" }
        }
        val existingStrokes = target?.drawingStrokes?.map { s ->
            DrawingStrokeData(
                points = s.points.map { it.x to it.y },
                colorArgb = s.colorArgb,
                strokeWidthPx = s.strokeWidthPx,
                isEraser = s.isEraser,
            )
        }.orEmpty()
        editingDrawingId = target?.id
        editingDrawingBaseImagePath = if (existingStrokes.isEmpty()) target?.localPath else null
        editingDrawingInitialStrokes = existingStrokes
        pendingDrawingStrokes = existingStrokes
        pendingDrawingWidth = target?.drawingWidthPx ?: 1080
        pendingDrawingHeight = target?.drawingHeightPx ?: 720
        showDrawing = true
        editing = true
    }

    fun focusEditorForTyping(insertBlankLine: Boolean = false) {
        selectedDrawingId = null
        drawingPromptId = null
        drawingMoreMenuId = null
        if (insertBlankLine && isLiveMode) {
            val cur = fieldValue.text
            val appended = when {
                cur.isEmpty() -> "\n"
                cur.endsWith("\n") -> cur + "\n"
                else -> cur + "\n\n"
            }
            fieldValue = TextFieldValue(appended, TextRange(appended.length))
            commitEdit(appended, spans, attachments)
        }
        editing = true
        scope.launch {
            delay(40)
            runCatching { editorFocusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    fun updateDrawingSpacing(targetId: String, addAboveDp: Int = 0, addBelowDp: Int = 0) {
        val nextAtts = attachments.map { att ->
            if (att.id == targetId) {
                att.copy(
                    extraSpaceAboveDp = (att.extraSpaceAboveDp + addAboveDp).coerceAtLeast(0),
                    extraSpaceBelowDp = (att.extraSpaceBelowDp + addBelowDp).coerceAtLeast(0),
                )
            } else {
                att
            }
        }
        commitEdit(if (isLiveMode) fieldValue.text else text, spans, nextAtts)
    }

    fun moveDrawingByDrag(targetId: String, deltaDp: Int) {
        val drawingIds = attachments.filter { it.kind == "drawing" }.map { it.id }
        val idxInDrawings = drawingIds.indexOf(targetId)
        if (drawingIds.size > 1 && abs(deltaDp) >= 72) {
            val swapWithIdx = if (deltaDp < 0) (idxInDrawings - 1).coerceAtLeast(0) else (idxInDrawings + 1).coerceAtMost(drawingIds.lastIndex)
            if (swapWithIdx != idxInDrawings) {
                val otherId = drawingIds[swapWithIdx]
                val list = attachments.toMutableList()
                val a = list.indexOfFirst { it.id == targetId }
                val b = list.indexOfFirst { it.id == otherId }
                if (a >= 0 && b >= 0) {
                    val tmp = list[a]
                    list[a] = list[b]
                    list[b] = tmp
                    commitEdit(if (isLiveMode) fieldValue.text else text, spans, list)
                    return
                }
            }
        }
        updateDrawingSpacing(targetId, addAboveDp = deltaDp)
    }

    fun recolorDrawingInPlace(targetId: String, nextArgb: Int) {
        val target = attachments.firstOrNull { it.id == targetId } ?: return
        drawingSwatchOverrideById[targetId] = nextArgb
        val rawStrokes = target.drawingStrokes?.takeIf { it.isNotEmpty() }
        val bgArgb = noteBgColor.toArgb()
        if (rawStrokes != null) {
            val recolored = rawStrokes.map { s ->
                DrawingStrokeData(
                    points = s.points.map { it.x to it.y },
                    colorArgb = if (s.isEraser) s.colorArgb else nextArgb,
                    strokeWidthPx = s.strokeWidthPx,
                    isEraser = s.isEraser,
                )
            }
            scope.launch {
                val exported = DrawingPngExporter.exportStrokesToPng(
                    context = context,
                    strokes = recolored,
                    widthPx = target.drawingWidthPx ?: 1080,
                    heightPx = target.drawingHeightPx ?: 720,
                    backgroundColorArgb = bgArgb,
                    existingAttachmentId = target.id,
                    extraSpaceAboveDp = target.extraSpaceAboveDp,
                    extraSpaceBelowDp = target.extraSpaceBelowDp,
                )
                val nextAtts = attachments.map { if (it.id == target.id) exported else it }
                if (onAttachFile != null) {
                    attachments = nextAtts
                    lastLocalEditAtMs = System.currentTimeMillis()
                    if (!target.id.startsWith("drawing-")) {
                        onRemoveAttachment?.invoke(target.id)
                    }
                    dispatchImportedAttachment(exported)
                } else {
                    commitEdit(if (isLiveMode) fieldValue.text else text, spans, nextAtts)
                }
                drawingReloadVersionById[target.id] = (drawingReloadVersionById[target.id] ?: 0) + 1
            }
        } else {
            val srcPath = target.localPath ?: return
            scope.launch {
                val newPath = withContext(Dispatchers.IO) {
                    recolorDrawingBitmapFile(context, srcPath, nextArgb)
                } ?: return@launch
                val updatedAtt = target.copy(localPath = newPath)
                val nextAtts = attachments.map {
                    if (it.id == target.id) updatedAtt else it
                }
                if (onAttachFile != null) {
                    attachments = nextAtts
                    lastLocalEditAtMs = System.currentTimeMillis()
                    if (!target.id.startsWith("drawing-")) {
                        onRemoveAttachment?.invoke(target.id)
                    }
                    dispatchImportedAttachment(updatedAtt)
                } else {
                    commitEdit(if (isLiveMode) fieldValue.text else text, spans, nextAtts)
                }
                drawingReloadVersionById[target.id] = (drawingReloadVersionById[target.id] ?: 0) + 1
            }
        }
    }

    fun copyDrawing(targetId: String) {
        val target = attachments.firstOrNull { it.id == targetId } ?: return
        NoteDrawingClipboard.copy(context, target)
        selectedDrawingId = null
        drawingPromptId = null
    }

    fun cutDrawing(targetId: String) {
        val target = attachments.firstOrNull { it.id == targetId } ?: return
        NoteDrawingClipboard.copy(context, target)
        selectedDrawingId = null
        drawingPromptId = null
        drawingMoreMenuId = null
        val nextAtts = attachments.filterNot { it.id == targetId }
        if (!targetId.startsWith("drawing-")) {
            attachments = nextAtts
            lastLocalEditAtMs = System.currentTimeMillis()
            onRemoveAttachment?.invoke(targetId)
        } else {
            commitEdit(if (isLiveMode) fieldValue.text else text, spans, nextAtts)
        }
    }

    fun pasteDrawing(afterTargetId: String? = null) {
        val pasted = NoteDrawingClipboard.materializePasteCopy(context) ?: return
        val nextAtts = if (afterTargetId != null) {
            val idx = attachments.indexOfFirst { it.id == afterTargetId }
            if (idx >= 0) {
                attachments.toMutableList().apply { add(idx + 1, pasted) }
            } else {
                attachments + pasted
            }
        } else {
            attachments + pasted
        }
        selectedDrawingId = null
        drawingPromptId = null
        drawingMoreMenuId = null
        if (onAttachFile != null) {
            attachments = nextAtts
            lastLocalEditAtMs = System.currentTimeMillis()
            dispatchImportedAttachment(pasted)
        } else {
            commitEdit(if (isLiveMode) fieldValue.text else text, spans, nextAtts)
        }
    }

    fun duplicateDrawing(targetId: String) {
        val target = attachments.firstOrNull { it.id == targetId } ?: return
        val copy = target.copy(id = "drawing-${java.util.UUID.randomUUID()}")
        val idx = attachments.indexOfFirst { it.id == targetId }
        val nextAtts = attachments.toMutableList().apply { add(idx + 1, copy) }
        selectedDrawingId = null
        if (onAttachFile != null) {
            attachments = nextAtts
            lastLocalEditAtMs = System.currentTimeMillis()
            dispatchImportedAttachment(copy)
        } else {
            commitEdit(if (isLiveMode) fieldValue.text else text, spans, nextAtts)
        }
    }

    fun deleteDrawing(targetId: String) {
        selectedDrawingId = null
        drawingPromptId = null
        drawingMoreMenuId = null
        val nextAtts = attachments.filterNot { it.id == targetId }
        if (!targetId.startsWith("drawing-")) {
            attachments = nextAtts
            lastLocalEditAtMs = System.currentTimeMillis()
            onRemoveAttachment?.invoke(targetId)
        } else {
            commitEdit(if (isLiveMode) fieldValue.text else text, spans, nextAtts)
        }
    }

    fun savePendingDrawingAndClose(exitEditing: Boolean = false) {
        val targetId = editingDrawingId
        val baseImgPath = editingDrawingBaseImagePath
        val existing = targetId?.let { id -> attachments.firstOrNull { it.id == id } }
        val strokesToSave = pendingDrawingStrokes
        val w = pendingDrawingWidth.coerceAtLeast(360)
        val h = pendingDrawingHeight.coerceAtLeast(360)
        pendingDrawingStrokes = emptyList()
        editingDrawingInitialStrokes = emptyList()
        editingDrawingId = null
        editingDrawingBaseImagePath = null
        showDrawing = false
        if (exitEditing) {
            editing = false
            showFormatPanel = false
            clearEditorFocusAndHideIme()
        }
        if (strokesToSave.isNotEmpty() && isLiveMode) {
            val bgArgb = noteBgColor.toArgb()
            scope.launch {
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    val exported = DrawingPngExporter.exportStrokesToPng(
                        context = context,
                        strokes = strokesToSave,
                        widthPx = w,
                        heightPx = h,
                        backgroundColorArgb = bgArgb,
                        existingAttachmentId = targetId,
                        extraSpaceAboveDp = existing?.extraSpaceAboveDp ?: 0,
                        extraSpaceBelowDp = existing?.extraSpaceBelowDp ?: 0,
                        baseImagePath = baseImgPath,
                    )
                    val nextAtts = if (targetId != null && attachments.any { it.id == targetId }) {
                        attachments.map { if (it.id == targetId) exported else it }
                    } else {
                        attachments + exported
                    }
                    if (onAttachFile != null) {
                        attachments = nextAtts
                        lastLocalEditAtMs = System.currentTimeMillis()
                        if (targetId != null && !targetId.startsWith("drawing-")) {
                            onRemoveAttachment?.invoke(targetId)
                        }
                        dispatchImportedAttachment(exported)
                    } else {
                        commitEdit(fieldValue.text, spans, nextAtts)
                    }
                    drawingReloadVersionById[exported.id] = (drawingReloadVersionById[exported.id] ?: 0) + 1
                }
            }
        } else if (exitEditing) {
            if (isLiveMode) commitEdit(fieldValue.text, spans, attachments) else onSaveBody(text, attachments)
        }
    }

    // Only auto-focus on initial compose of a new note (never re-trigger requestFocus on tap, which pops up Android's Paste bar)
    LaunchedEffect(editorKey, initialEditing) {
        if (initialEditing && isLiveMode && !showFormatPanel && !showDrawing && attachments.none { it.kind == "audio" }) {
            delay(90)
            if (!editorFocused) {
                runCatching {
                    editorFocusRequester.requestFocus()
                    keyboardController?.show()
                }
            }
        }
    }

    // Live-apply remote iCloud updates while staying inside NoteDetailScreen,
    // without clobbering active IME composition, drawings, or in-flight local edits.
    LaunchedEffect(
        note.body,
        note.spans,
        note.attachments,
        note.modifiedAt,
        hasPendingLocalSave,
        uploadingAttachment,
        showDrawing,
        fieldValue.composition,
        isLiveMode,
    ) {
        if (!isLiveMode || hasPendingLocalSave || uploadingAttachment || showDrawing || fieldValue.composition != null) {
            return@LaunchedEffect
        }
        while (lastLocalEditAtMs > 0L) {
            val elapsed = System.currentTimeMillis() - lastLocalEditAtMs
            if (elapsed >= 4_000L) break
            delay((4_000L - elapsed).coerceAtMost(500L))
            if (hasPendingLocalSave || uploadingAttachment || showDrawing || fieldValue.composition != null) {
                return@LaunchedEffect
            }
        }
        val incoming = RichSpanEngine.initialSnapshot(note)
        val textChanged = incoming.text != fieldValue.text
        val spansChanged = incoming.spans != spans
        // Preserve already-downloaded full-res localPaths / resolved sizes for matching attachment IDs.
        val mergedAtts = note.attachments.map { remote ->
            val local = attachments.firstOrNull { it.id == remote.id }
            if (local != null) {
                val keepLocalRows = remote.kind == "table" && isTableSyncInFlight?.invoke(remote.id) == true
                remote.copy(
                    localPath = remote.localPath?.takeIf { !it.contains("_preview_") }
                        ?: local.localPath?.takeIf { !it.contains("_preview_") }
                        ?: remote.localPath
                        ?: local.localPath,
                    sizeBytes = remote.sizeBytes ?: local.sizeBytes,
                    tableRows = if (keepLocalRows) (local.tableRows ?: remote.tableRows) else (remote.tableRows ?: local.tableRows),
                )
            } else {
                remote
            }
        }.let { remoteMerged ->
            val remoteIds = remoteMerged.mapTo(HashSet()) { it.id }
            val preservedLocalTables = attachments.filter { att ->
                att.kind == "table" &&
                    att.id.startsWith("table-") &&
                    att.id !in remoteIds &&
                    resolveTableId(att.id) !in remoteIds
            }
            remoteMerged + preservedLocalTables
        }
        val attsChanged = mergedAtts != attachments
        if (!textChanged && !spansChanged && !attsChanged) {
            return@LaunchedEffect
        }
        // Avoid replacing an active local draft with an empty cloud snapshot.
        if (note.guid.startsWith("icloud-draft-")) {
            return@LaunchedEffect
        }
        val selStart = fieldValue.selection.start.coerceIn(0, incoming.text.length)
        val selEnd = fieldValue.selection.end.coerceIn(0, incoming.text.length)
        val preservedSel = TextRange(selStart, selEnd)
        text = incoming.text
        spans = incoming.spans
        attachments = mergedAtts
        if (textChanged) {
            hasPendingTypingMarks = false
            pendingHighlightChanged = false
            mathSuggestion = null
            fieldValue = TextFieldValue(incoming.text, preservedSel)
        if (textChanged && !hasPendingLocalSave) {
            pushUndoSnapshot(fieldValue.text, spans, attachments)
        }
        }
    }

    // Always clear focus & stop cursor blinking when leaving edit mode or opening blocking menus/drawers
    LaunchedEffect(editing, showDrawing, showMoreMenu, showShareMenu, showBottomAttachMenu, showAddLink) {
        if (!editing || showDrawing || showMoreMenu || showShareMenu || showBottomAttachMenu || showAddLink) {
            clearEditorFocusAndHideIme()
        }
    }

    // Keep toolbar / format panel active states synced with the active selection or cursor span.
    LaunchedEffect(fieldValue.selection, spans, isLiveMode) {
        if (!isLiveMode) return@LaunchedEffect
        val selMin = fieldValue.selection.min.coerceIn(0, fieldValue.text.length)
        val selMax = fieldValue.selection.max.coerceIn(0, fieldValue.text.length)
        val para = RichSpanEngine.paragraphRange(fieldValue.text, selMin)
        val pStart = para.first
        val pEnd = if (para.isEmpty()) pStart else para.last + 1
        val paraSpan = RichSpanEngine.paragraphSpanForLine(spans, pStart, pEnd)
        selectedStyle = paraSpan?.style
        quoteActive = paraSpan?.quote == true
        if (!fieldValue.selection.collapsed) {
            lastSyncedCursor = selMin
            hasPendingTypingMarks = false
            pendingHighlightChanged = false
            bold = RichSpanEngine.rangeHasMark(spans, selMin, selMax, RichInlineMark.BOLD)
            italic = RichSpanEngine.rangeHasMark(spans, selMin, selMax, RichInlineMark.ITALIC)
            underline = RichSpanEngine.rangeHasMark(spans, selMin, selMax, RichInlineMark.UNDERLINE)
            strike = RichSpanEngine.rangeHasMark(spans, selMin, selMax, RichInlineMark.STRIKE)
            highlightActive = RichSpanEngine.rangeHasEmphasis(spans, selMin, selMax)
            spans.firstOrNull { sp -> sp.start < selMax && (sp.start + sp.length) > selMin && sp.emphasis != null }
                ?.emphasis?.let { highlightColor = it }
        } else if (!hasPendingTypingMarks || selMin != lastSyncedCursor) {
            lastSyncedCursor = selMin
            hasPendingTypingMarks = false
            pendingHighlightChanged = false
            // Prefer the span strictly containing the caret; fall back to the preceding span only at end-of-line/text.
            val activeSpan = spans.firstOrNull { sp ->
                selMin in sp.start until (sp.start + sp.length)
            } ?: spans.firstOrNull { sp ->
                selMin > 0 && selMin == (sp.start + sp.length)
            } ?: paraSpan
            bold = activeSpan?.bold == true
            italic = activeSpan?.italic == true
            underline = activeSpan?.underline == true
            strike = activeSpan?.strike == true
            highlightActive = activeSpan?.emphasis in 1..5
            activeSpan?.emphasis?.let { highlightColor = it }
        }
    }

    val toolbarPage = when (initialOverlay) {
        DetailOverlayPreview.TOOLBAR_PAGE_2, DetailOverlayPreview.HIGHLIGHT_MENU -> 1
        DetailOverlayPreview.TOOLBAR_PAGE_3, DetailOverlayPreview.QUOTE_ACTIVE, DetailOverlayPreview.LIST_STYLE_MENU -> 2
        else -> 0
    }

    // Dismiss non-focusable keyboard toolbar menus on system Back without losing editor focus.
    BackHandler(enabled = activeAttachmentMenuId != null || showKeyboardAttachMenu || showHighlightMenu || showListStyleMenu || showTableMenu) {
        activeAttachmentMenuId = null
        showKeyboardAttachMenu = false
        showHighlightMenu = false
        showListStyleMenu = false
        showTableMenu = false
    }

    // Match Apple Notes: system Back / edge swipe while drawing saves pending strokes before closing.
    BackHandler(enabled = showDrawing) {
        savePendingDrawingAndClose(exitEditing = true)
    }

    val overlayBlurRadius by animateDpAsState(
        targetValue = if (activeAttachmentMenuId != null) 18.dp else 0.dp,
        animationSpec = tween(180),
        label = "attachmentContextBlur",
    )

    GlasmioBackdropHost(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { rootSize = it },
        sampledContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (overlayBlurRadius > 0.dp) Modifier.blur(overlayBlurRadius) else Modifier)
                    .background(if (colors.isDark) NotesPalette.DarkNoteCanvas else NotesPalette.NoteCanvas)
                    .drawBehind {
                        if (paperStyle != PaperStyle.NONE) {
                            val stepDp = when (paperStyle) {
                                PaperStyle.LINES_NARROW -> 20.dp
                                PaperStyle.LINES -> 28.dp
                                PaperStyle.LINES_WIDE -> 38.dp
                                PaperStyle.GRID_SMALL -> 18.dp
                                PaperStyle.GRID -> 28.dp
                                PaperStyle.GRID_LARGE -> 44.dp
                                PaperStyle.NONE -> 28.dp
                            }
                            val step = stepDp.toPx()
                            val lineColor = if (colors.isDark) Color(0x28EBEBF5) else Color(0x183C3C43)
                            var y = step
                            while (y < size.height) {
                                drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                                y += step
                            }
                            if (paperStyle == PaperStyle.GRID_SMALL || paperStyle == PaperStyle.GRID || paperStyle == PaperStyle.GRID_LARGE) {
                                var x = step
                                while (x < size.width) {
                                    drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                                    x += step
                                }
                            }
                        }
                    },
            ) {
                val lines = text.lines()
                val titleText = lines.firstOrNull().orEmpty().replace("\uFFFC", "")
                val restText = lines.drop(1).joinToString("\n").replace("\uFFFC", "").trimStart('\n').trimEnd('\n')
                val hasAudio = attachments.any { it.kind == "audio" }

                val showKeyboardBar = editing && !showDrawing && !showFormatPanel
                val scrollBottomPadding = when {
                    showFormatPanel -> 320.dp
                    showKeyboardBar -> 88.dp
                    else -> 110.dp
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.ime)
                        .scrollEdgeContentFade(
                            progress = { if (showDrawing) 0f else scrollEdgeProgress },
                            headerHeight = statusTop + 62.dp,
                            headerTop = statusTop,
                            solidBackgroundColor = noteBgColor,
                        )
                        .verticalScroll(editorScrollState)
                        .then(
                            if (isLiveMode && !hasAudio && note.editable) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    if (showFormatPanel) showFormatPanel = false
                                    if (!editing) editing = true
                                    if (!editorFocused) {
                                        runCatching {
                                            editorFocusRequester.requestFocus()
                                            keyboardController?.show()
                                        }
                                    } else {
                                        keyboardController?.show()
                                    }
                                }
                            } else {
                                Modifier
                            },
                        )
                        .padding(
                            top = statusTop + 62.dp,
                            bottom = scrollBottomPadding,
                            start = 20.dp,
                            end = 20.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (note.isShared || !note.editable) {
                        val sharedLabel = if (note.isShared) {
                            when {
                                !note.sharedBy.isNullOrBlank() -> stringResource(R.string.shared_by_label, note.sharedBy)
                                note.isPublicShare -> stringResource(R.string.shared_public_label)
                                note.sharedCount != null -> stringResource(R.string.shared_people_count, note.sharedCount)
                                else -> stringResource(R.string.folder_shared)
                            }
                        } else {
                            null
                        }
                        Row(
                            modifier = Modifier
                                .clip(Capsule())
                                .background(colors.elevatedBackground)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (sharedLabel != null) {
                                SfIcon(
                                    systemName = "person.2",
                                    contentDescription = null,
                                    tint = colors.secondaryContent,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = sharedLabel,
                                    fontSize = 12.5.sp,
                                    color = colors.secondaryContent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (!note.editable) {
                                if (sharedLabel != null) {
                                    Text(
                                        text = "·",
                                        fontSize = 12.5.sp,
                                        color = colors.secondaryContent,
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.note_read_only_badge),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.secondaryContent,
                                )
                            }
                        }
                    }
                    // Compute inline table attachment positions inside `fieldValue.text` so text before
                    // a table renders ABOVE it and text after renders BELOW it (matching iCloud Notes).
                    val tablesList = attachments.filter { it.kind == "table" }
                    val inlineTableAnchors: List<Pair<Int, NoteAttachmentModel>> = remember(fieldValue.text, spans, tablesList) {
                        val found = mutableListOf<Pair<Int, NoteAttachmentModel>>()
                        val usedIds = mutableSetOf<String>()
                        spans.forEach { sp ->
                            val attId = sp.attachment ?: return@forEach
                            if (sp.start in fieldValue.text.indices && fieldValue.text[sp.start] == '\uFFFC') {
                                val table = tablesList.firstOrNull {
                                    it.id == attId || resolveTableId(it.id) == resolveTableId(attId)
                                }
                                if (table != null && usedIds.add(table.id)) {
                                    found += sp.start to table
                                }
                            }
                        }
                        found.sortBy { it.first }
                        found
                    }
                    val anchoredTableIds = inlineTableAnchors.mapTo(HashSet()) { it.second.id }
                    val trailingTables = tablesList.filter { it.id !in anchoredTableIds }

                    @Composable
                    fun renderInlineTableItem(table: NoteAttachmentModel) {
                        NoteInlineTable(
                            table = table,
                            showHandles = editing && !showDrawing && !quoteActive,
                            editableCells = isLiveMode && editing && !showDrawing && note.editable,
                            moreMenuAnchor = tableMenuAnchor,
                            cellFormatBits = { r, c ->
                                val _v = tableFormatVersion
                                tableCellFormatBits["${resolveTableId(table.id)}:$r:$c"] ?: 0
                            },
                            cellFormatRuns = { r, c ->
                                val _v = tableFormatVersion
                                tableCellFormatRuns[resolveTableId(table.id)].orEmpty()
                                    .filter { it.row == r && it.col == c }
                            },
                            onCellFocusChange = { r, c, focused ->
                                val tid = resolveTableId(table.id)
                                if (focused) {
                                    focusedTableCell = Triple(table.id, r, c)
                                    val cellBits = tableCellFormatBits["$tid:$r:$c"] ?: (
                                        tableCellFormatRuns[tid].orEmpty()
                                            .filter { it.row == r && it.col == c }
                                            .fold(0) { acc, run -> acc or run.bits }
                                    )
                                    bold = (cellBits and 1) != 0
                                    italic = (cellBits and 2) != 0
                                    underline = (cellBits and 4) != 0
                                    strike = (cellBits and 8) != 0
                                }
                            },
                            onCellChange = { r, c, v ->
                                val updated = NoteTableController.updateCell(table, r, c, v)
                                val nextAtts = attachments.map { if (it.id == table.id) updated else it }
                                attachments = nextAtts
                                lastLocalEditAtMs = System.currentTimeMillis()
                                pushUndoSnapshot(text, spans, nextAtts)
                                if (onUpdateTableCell != null) {
                                    onUpdateTableCell(table.id, r, c, v)
                                } else if (table.id.startsWith("table-") && onUpsertLocalTable != null) {
                                    onUpsertLocalTable(updated, null, null)
                                } else {
                                    commitEdit(text, spans, nextAtts, pushUndo = false)
                                }
                            },
                            onSwapRows = { rowA, rowB ->
                                val grid = NoteTableController.normalizedGrid(table)
                                if (rowA == rowB || rowA !in grid.indices || rowB !in grid.indices) return@NoteInlineTable
                                val mutable = grid.map { it.toMutableList() }.toMutableList()
                                val tmp = mutable[rowA]
                                mutable[rowA] = mutable[rowB]
                                mutable[rowB] = tmp
                                val tid = resolveTableId(table.id)
                                for (c in mutable[rowA].indices) {
                                    val kA = "$tid:$rowA:$c"
                                    val kB = "$tid:$rowB:$c"
                                    val bA = tableCellFormatBits[kA] ?: 0
                                    val bB = tableCellFormatBits[kB] ?: 0
                                    tableCellFormatBits[kA] = bB
                                    tableCellFormatBits[kB] = bA
                                }
                                tableCellFormatRuns[tid]?.let { oldRuns ->
                                    tableCellFormatRuns[tid] = oldRuns.map { run ->
                                        when (run.row) {
                                            rowA -> run.copy(row = rowB)
                                            rowB -> run.copy(row = rowA)
                                            else -> run
                                        }
                                    }
                                }
                                tableFormatVersion++
                                lastTableFormatEditAtMs = System.currentTimeMillis()
                                val updated = table.copy(tableRows = mutable.map { it.toList() })
                                attachments = attachments.map { if (it.id == table.id) updated else it }
                                lastLocalEditAtMs = System.currentTimeMillis()
                            },
                            onCommitMoveRow = { fromRow, toRow ->
                                if (fromRow == toRow) return@NoteInlineTable
                                lastLocalEditAtMs = System.currentTimeMillis()
                                pushUndoSnapshot(text, spans, attachments)
                                onMoveTableSlice?.invoke(table.id, true, fromRow, toRow)
                            },
                            onSwapColumns = { colA, colB ->
                                val grid = NoteTableController.normalizedGrid(table)
                                val colCount = grid.firstOrNull()?.size ?: 0
                                if (colA == colB || colA !in 0 until colCount || colB !in 0 until colCount) return@NoteInlineTable
                                val mutable = grid.map { row ->
                                    val copy = row.toMutableList()
                                    val tmp = copy[colA]
                                    copy[colA] = copy[colB]
                                    copy[colB] = tmp
                                    copy.toList()
                                }
                                val tid = resolveTableId(table.id)
                                for (r in mutable.indices) {
                                    val kA = "$tid:$r:$colA"
                                    val kB = "$tid:$r:$colB"
                                    val bA = tableCellFormatBits[kA] ?: 0
                                    val bB = tableCellFormatBits[kB] ?: 0
                                    tableCellFormatBits[kA] = bB
                                    tableCellFormatBits[kB] = bA
                                }
                                tableCellFormatRuns[tid]?.let { oldRuns ->
                                    tableCellFormatRuns[tid] = oldRuns.map { run ->
                                        when (run.col) {
                                            colA -> run.copy(col = colB)
                                            colB -> run.copy(col = colA)
                                            else -> run
                                        }
                                    }
                                }
                                tableFormatVersion++
                                lastTableFormatEditAtMs = System.currentTimeMillis()
                                val updated = table.copy(tableRows = mutable)
                                attachments = attachments.map { if (it.id == table.id) updated else it }
                                lastLocalEditAtMs = System.currentTimeMillis()
                            },
                            onCommitMoveColumn = { fromCol, toCol ->
                                if (fromCol == toCol) return@NoteInlineTable
                                lastLocalEditAtMs = System.currentTimeMillis()
                                pushUndoSnapshot(text, spans, attachments)
                                onMoveTableSlice?.invoke(table.id, false, fromCol, toCol)
                            },
                            onMoreClick = { isRow, axisIndex ->
                                activeTableId = table.id
                                activeTableIsRow = isRow
                                activeTableAxisIndex = axisIndex
                                showTableMenu = true
                            },
                        )
                    }

                    // Unified read & edit rich renderer in live mode so tapping any line enters edit mode cleanly with zero Select All / Paste popups
                    if (isLiveMode && !hasAudio) {
                        val visualTx = remember(spans, colors.isDark) {
                            RichTextVisualTransformation(
                                spans = spans,
                                accentColor = if (colors.isDark) NotesPalette.YellowBright else NotesPalette.YellowText,
                                darkTheme = colors.isDark,
                            )
                        }
                        val showCursor = editing && note.editable && editorFocused && !showDrawing && !showMoreMenu && !showShareMenu && !showBottomAttachMenu && !showAddLink
                        val hasInlineBlocks = attachments.any { it.kind == "drawing" || it.kind == "image" || it.kind == "table" }
                        var editorTextLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
                        var cursorBlinkOn by remember { mutableStateOf(true) }
                        LaunchedEffect(showCursor, fieldValue.selection, fieldValue.text) {
                            cursorBlinkOn = true
                            if (showCursor && fieldValue.selection.collapsed) {
                                while (true) {
                                    delay(530)
                                    cursorBlinkOn = !cursorBlinkOn
                                }
                            }
                        }
                        val isEmptyEditor = fieldValue.text.isEmpty()
                        if (inlineTableAnchors.isNotEmpty()) {
                            // Segmented inline rendering: keep text BEFORE each table above it and text
                            // AFTER each table below it, matching iCloud Notes byte-for-byte.
                            val rawAll = fieldValue.text
                            val segRanges = mutableListOf<Pair<Int, Int>>()
                            var cursor = 0
                            inlineTableAnchors.forEach { (pos, _) ->
                                val s = cursor.coerceIn(0, rawAll.length)
                                val e = pos.coerceIn(s, rawAll.length)
                                segRanges += s to e
                                cursor = (pos + 1).coerceIn(0, rawAll.length)
                            }
                            segRanges += cursor.coerceIn(0, rawAll.length) to rawAll.length

                            segRanges.forEachIndexed { segIdx, (segStart, segEnd) ->
                                val segText = rawAll.substring(segStart, segEnd)
                                val segSpans = remember(spans, segStart, segEnd) {
                                    spans.mapNotNull { sp ->
                                        val s = maxOf(sp.start, segStart)
                                        val e = minOf(sp.start + sp.length, segEnd)
                                        if (e > s) sp.copy(start = s - segStart, length = e - s) else null
                                    }
                                }
                                val segVisualTx = remember(segSpans, colors.isDark) {
                                    RichTextVisualTransformation(
                                        spans = segSpans,
                                        accentColor = if (colors.isDark) NotesPalette.YellowBright else NotesPalette.YellowText,
                                        darkTheme = colors.isDark,
                                    )
                                }
                                val localSelStart = (fieldValue.selection.start - segStart).coerceIn(0, segText.length)
                                val localSelEnd = (fieldValue.selection.end - segStart).coerceIn(0, segText.length)
                                val segVal = TextFieldValue(segText, TextRange(localSelStart, localSelEnd))
                                val isLastSeg = segIdx == segRanges.lastIndex
                                BasicTextField(
                                    value = segVal,
                                    onValueChange = { nextSeg ->
                                        val fullText = rawAll.substring(0, segStart) + nextSeg.text + rawAll.substring(segEnd)
                                        val gStart = (segStart + nextSeg.selection.start).coerceIn(0, fullText.length)
                                        val gEnd = (segStart + nextSeg.selection.end).coerceIn(0, fullText.length)
                                        applyTextChange(
                                            TextFieldValue(
                                                text = fullText,
                                                selection = TextRange(gStart, gEnd),
                                            ),
                                        )
                                    },
                                    readOnly = showDrawing || !note.editable,
                                    textStyle = TextStyle(
                                        fontSize = if (segText.isEmpty() && segIdx == 0) 26.sp else 16.sp,
                                        lineHeight = if (segText.isEmpty() && segIdx == 0) 32.sp else 22.5.sp,
                                        fontWeight = if (segText.isEmpty() && segIdx == 0) FontWeight.Bold else FontWeight.Normal,
                                        color = colors.content,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                        lineHeightStyle = LineHeightStyle(
                                            alignment = LineHeightStyle.Alignment.Center,
                                            trim = LineHeightStyle.Trim.Both,
                                        ),
                                    ),
                                    visualTransformation = segVisualTx,
                                    cursorBrush = SolidColor(NotesPalette.Yellow),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = if (isLastSeg) 48.dp else 18.dp)
                                        .then(if (segIdx == 0) Modifier.focusRequester(editorFocusRequester) else Modifier)
                                        .onFocusChanged { state ->
                                            if (state.isFocused && !showDrawing && note.editable) {
                                                editorFocused = true
                                                focusedTableCell = null
                                                if (showFormatPanel) showFormatPanel = false
                                                if (!editing) editing = true
                                            }
                                        },
                                )
                                if (segIdx < inlineTableAnchors.size) {
                                    Spacer(Modifier.height(6.dp))
                                    renderInlineTableItem(inlineTableAnchors[segIdx].second)
                                    Spacer(Modifier.height(6.dp))
                                }
                            }
                        } else {
                        BasicTextField(
                            value = fieldValue,
                            onValueChange = ::applyTextChange,
                            readOnly = showDrawing || !note.editable,
                            onTextLayout = { editorTextLayout = it },
                            textStyle = TextStyle(
                                fontSize = if (isEmptyEditor) 26.sp else 16.sp,
                                lineHeight = if (isEmptyEditor) 32.sp else 22.5.sp,
                                fontWeight = if (isEmptyEditor) FontWeight.Bold else FontWeight.Normal,
                                color = colors.content,
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                                lineHeightStyle = LineHeightStyle(
                                    alignment = LineHeightStyle.Alignment.Center,
                                    trim = LineHeightStyle.Trim.Both,
                                ),
                            ),
                            visualTransformation = visualTx,
                            cursorBrush = SolidColor(Color.Transparent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = if (hasInlineBlocks) 32.dp else 420.dp)
                                .focusRequester(editorFocusRequester)
                                .onFocusChanged { state ->
                                    editorFocused = state.isFocused
                                    if (state.isFocused && !showDrawing && note.editable) {
                                        focusedTableCell = null
                                        if (showFormatPanel) showFormatPanel = false
                                        if (!editing) editing = true
                                    }
                                }
                                .drawWithContent {
                                    drawContent()
                                    val layout = editorTextLayout
                                    val hasDecoratedLines = spans.any {
                                        it.quote || it.style == com.moss.notes.editor.NoteParagraphStyle.CHECKLIST
                                    }
                                    if (layout != null && fieldValue.text.isNotEmpty() && hasDecoratedLines) {
                                        val offsetMap = runCatching {
                                            visualTx.filter(AnnotatedString(fieldValue.text)).offsetMapping
                                        }.getOrNull()
                                        if (offsetMap != null) {
                                            val maxLen = layout.layoutInput.text.length
                                            val raw = fieldValue.text
                                            val barColor = if (colors.isDark) Color(0xFF636366) else Color(0xFFC7C7CC)
                                            val barW = 3.dp.toPx()
                                            val barX = 1.dp.toPx()
                                            val barInset = 2.dp.toPx()
                                            val corner = androidx.compose.ui.geometry.CornerRadius(barW * 0.5f, barW * 0.5f)
                                            val circleDiameter = 20.5.dp.toPx()
                                            val circleRadius = circleDiameter * 0.5f
                                            val ringStroke = Stroke(width = 1.6.dp.toPx())
                                            val checkStroke = Stroke(
                                                width = 2.dp.toPx(),
                                                cap = StrokeCap.Round,
                                                join = StrokeJoin.Round,
                                            )
                                            val quoteOffsetPx = 14.sp.toPx()
                                            val levelStepPx = 18.sp.toPx()

                                            var lineStart = 0
                                            var groupTopLine = -1
                                            var groupBottomLine = -1
                                            fun flushQuoteBar() {
                                                if (groupTopLine >= 0 && groupBottomLine >= groupTopLine) {
                                                    val topY = layout.getLineTop(groupTopLine) + barInset
                                                    val botY = layout.getLineBottom(groupBottomLine) - barInset
                                                    if (botY > topY) {
                                                        drawRoundRect(
                                                            color = barColor,
                                                            topLeft = Offset(barX, topY),
                                                            size = Size(barW, botY - topY),
                                                            cornerRadius = corner,
                                                        )
                                                    }
                                                }
                                                groupTopLine = -1
                                                groupBottomLine = -1
                                            }
                                            while (lineStart <= raw.length) {
                                                val nl = raw.indexOf('\n', lineStart)
                                                val lineEnd = if (nl < 0) raw.length else nl
                                                val paraSpan = RichSpanEngine.paragraphSpanForLine(spans, lineStart, lineEnd)
                                                val startOff = offsetMap.originalToTransformed(lineStart).coerceIn(0, maxLen)
                                                val firstLine = layout.getLineForOffset(startOff)
                                                if (paraSpan?.quote == true) {
                                                    val endOrig = (lineEnd - 1).coerceAtLeast(lineStart)
                                                    val endOff = offsetMap.originalToTransformed(endOrig).coerceIn(startOff, maxLen)
                                                    val lastLine = layout.getLineForOffset(endOff)
                                                    if (groupTopLine < 0) {
                                                        groupTopLine = firstLine
                                                    }
                                                    groupBottomLine = maxOf(groupBottomLine, lastLine)
                                                } else {
                                                    flushQuoteBar()
                                                }
                                                if (paraSpan?.style == com.moss.notes.editor.NoteParagraphStyle.CHECKLIST) {
                                                    val leftPx = (if (paraSpan.quote) quoteOffsetPx else 0f) +
                                                        paraSpan.indent.coerceIn(0, 8) * levelStepPx
                                                    val cx = leftPx + circleRadius
                                                    val cy = (layout.getLineTop(firstLine) + layout.getLineBottom(firstLine)) * 0.5f
                                                    if (paraSpan.checked == true) {
                                                        drawCircle(
                                                            color = NotesPalette.Yellow,
                                                            radius = circleRadius,
                                                            center = Offset(cx, cy),
                                                        )
                                                        val checkPath = Path().apply {
                                                            moveTo(cx - circleRadius * 0.36f, cy + circleRadius * 0.02f)
                                                            lineTo(cx - circleRadius * 0.08f, cy + circleRadius * 0.30f)
                                                            lineTo(cx + circleRadius * 0.38f, cy - circleRadius * 0.24f)
                                                        }
                                                        drawPath(
                                                            path = checkPath,
                                                            color = Color.White,
                                                            style = checkStroke,
                                                        )
                                                    } else {
                                                        drawCircle(
                                                            color = barColor,
                                                            radius = circleRadius - ringStroke.width * 0.5f,
                                                            center = Offset(cx, cy),
                                                            style = ringStroke,
                                                        )
                                                    }
                                                }
                                                if (nl < 0) break
                                                lineStart = nl + 1
                                            }
                                            flushQuoteBar()
                                        }
                                    }
                                    if (showCursor && cursorBlinkOn && fieldValue.selection.collapsed) {
                                        if (layout != null) {
                                            val transformedOffset = runCatching {
                                                visualTx.filter(AnnotatedString(fieldValue.text))
                                                    .offsetMapping
                                                    .originalToTransformed(fieldValue.selection.end)
                                            }.getOrDefault(fieldValue.selection.end)
                                                .coerceIn(0, layout.layoutInput.text.length)
                                            val line = layout.getLineForOffset(transformedOffset)
                                            val lineTop = layout.getLineTop(line)
                                            val lineBottom = layout.getLineBottom(line)
                                            val lineH = (lineBottom - lineTop).coerceAtLeast(18.dp.toPx())
                                            val cursorH = (lineH * 0.86f).coerceIn(18.dp.toPx(), lineH)
                                            val centerY = (lineTop + lineBottom) * 0.5f
                                            val rawX = layout.getCursorRect(transformedOffset).left
                                            val strokeW = 2.dp.toPx()
                                            val cx = rawX.coerceIn(strokeW * 0.5f, (size.width - strokeW * 0.5f).coerceAtLeast(strokeW * 0.5f))
                                            drawLine(
                                                color = NotesPalette.Yellow,
                                                start = Offset(cx, centerY - cursorH * 0.5f),
                                                end = Offset(cx, centerY + cursorH * 0.5f),
                                                strokeWidth = strokeW,
                                                cap = StrokeCap.Round,
                                            )
                                        }
                                    }
                                },
                            decorationBox = { inner ->
                                Box(Modifier.fillMaxWidth()) {
                                    if (isEmptyEditor) {
                                        Text(
                                            text = stringResource(R.string.editor_title_placeholder),
                                            fontSize = 26.sp,
                                            lineHeight = 32.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.tertiaryContent,
                                        )
                                    }
                                    inner()
                                }
                            },
                        )
                        }
                    } else if (editing) {
                        BasicTextField(
                            value = text,
                            onValueChange = {
                                text = it
                                onSaveBody(it, attachments)
                            },
                            textStyle = TextStyle(
                                fontSize = 26.sp,
                                lineHeight = 34.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.content,
                            ),
                            cursorBrush = SolidColor(NotesPalette.Yellow),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { _ ->
                                Column {
                                    Text(
                                        text = titleText.ifEmpty { stringResource(R.string.list_new_note) },
                                        fontSize = 26.sp,
                                        lineHeight = 34.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.content,
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    Text(
                                        text = restText,
                                        fontSize = 17.sp,
                                        lineHeight = 25.sp,
                                        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                                        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
                                        fontFamily = if (selectedStyle == 4) FontFamily.Monospace else FontFamily.Default,
                                        textDecoration = when {
                                            underline && strike -> TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
                                            underline -> TextDecoration.Underline
                                            strike -> TextDecoration.LineThrough
                                            else -> TextDecoration.None
                                        },
                                        color = colors.content,
                                    )
                                }
                            },
                        )
                    } else {
                        Text(
                            text = titleText.ifEmpty { note.title },
                            fontSize = 26.sp,
                            lineHeight = 34.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.content,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { editing = true },
                        )
                        if (!hasAudio && restText.isNotEmpty()) {
                            Text(
                                text = restText,
                                fontSize = 16.sp,
                                lineHeight = 22.5.sp,
                                color = colors.content,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { editing = true },
                            )
                        }
                    }

                    // Static preview-only checklist row (live mode renders real interactive checklists inside BasicTextField)
                    if (!isLiveMode && !hasAudio && (note.hasChecklist || isEditPreview)) {
                        val checkView = androidx.compose.ui.platform.LocalView.current
                        val checkFill by androidx.compose.animation.core.animateFloatAsState(
                            targetValue = if (checklistChecked) 1f else 0f,
                            animationSpec = spring(dampingRatio = 0.68f, stiffness = 460f),
                            label = "noteChecklistFill",
                        )
                        val checkRing by androidx.compose.animation.animateColorAsState(
                            targetValue = if (checklistChecked) NotesPalette.Yellow else colors.secondaryContent,
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = 440f),
                            label = "noteChecklistRing",
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable {
                                val toggled = if (isLiveMode) {
                                    RichSpanEngine.toggleChecklistAt(
                                        fieldValue.text,
                                        spans,
                                        fieldValue.selection.start.coerceIn(0, fieldValue.text.length),
                                    )
                                } else null
                                checkView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                                if (toggled != null) {
                                    checklistChecked = toggled.newChecked
                                    commitEdit(fieldValue.text, toggled.spans)
                                } else {
                                    checklistChecked = !checklistChecked
                                }
                            },
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, checkRing, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (checkFill > 0.01f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                val s = checkFill.coerceAtLeast(0f)
                                                scaleX = s
                                                scaleY = s
                                                alpha = checkFill.coerceIn(0f, 1f)
                                            }
                                            .clip(CircleShape)
                                            .background(NotesPalette.Yellow),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        SfIcon("checkmark", null, tint = Color.White, modifier = Modifier.size(13.dp))
                                    }
                                }
                            }
                            if (editing && !quoteActive && !showDrawing) {
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .width(2.dp)
                                        .height(22.dp)
                                        .background(NotesPalette.Yellow),
                                )
                            }
                        }
                    }

                    // Remaining tables without an inline U+FFFC anchor in the body text (e.g. local draft tables).
                    trailingTables.forEach { table ->
                        renderInlineTableItem(table)
                    }

                    // Inline drawing blocks (editable in place, with 全选 / 插入空行 & selection pill)
                    val drawingAttachments = attachments.filter { it.kind == "drawing" }
                    drawingAttachments.forEachIndexed { drawIdx, drawAtt ->
                        NoteInlineDrawingBlock(
                            attachment = drawAtt,
                            isSmall = attachmentViewSize == AttachmentViewSize.SMALL,
                            canSwapUp = drawIdx > 0,
                            isSelected = selectedDrawingId == drawAtt.id,
                            showQuickPrompt = drawingPromptId == drawAtt.id,
                            reloadVersion = drawingReloadVersionById[drawAtt.id] ?: 0,
                            scale = drawingScaleById[drawAtt.id] ?: 1f,
                            onScaleChange = { nextScale -> drawingScaleById[drawAtt.id] = nextScale },
                            onEditDrawing = { openDrawingEditor(drawAtt.id) },
                            onDragStartDismiss = {
                                drawingPromptId = null
                                selectedDrawingId = null
                                showDrawingColorPicker = false
                                showCustomColorEditor = false
                                drawingMoreMenuId = null
                            },
                            onToggleQuickPrompt = {
                                selectedDrawingId = null
                                showDrawingColorPicker = false
                                showCustomColorEditor = false
                                drawingPromptId = if (drawingPromptId == drawAtt.id) null else drawAtt.id
                            },
                            onOpenMoreMenu = { drawingMoreMenuId = drawAtt.id },
                            onTapSpaceBelow = { focusEditorForTyping(insertBlankLine = false) },
                            onDragCommitDp = { deltaDp -> moveDrawingByDrag(drawAtt.id, deltaDp) },
                            onBoundsChanged = { rect -> drawingBoundsById[drawAtt.id] = rect },
                            onResolvedLocalPath = { resolvedPath ->
                                if (drawAtt.localPath != resolvedPath) {
                                    attachments = attachments.map {
                                        if (it.id == drawAtt.id) it.copy(localPath = resolvedPath) else it
                                    }
                                }
                            },
                        )
                    }

                    // PDF / scan document attachments matching iOS 26 Apple Notes screenshots 1–4
                    attachments.filter { it.kind == "document" || it.kind == "scan" }.forEach { docAtt ->
                        val docAnchor = attachmentMenuAnchors.getOrPut(docAtt.id) { GlasmioMenuAnchorState() }
                        NotePdfDocumentCard(
                            attachment = docAtt,
                            cardSize = cardSizeFor(docAtt),
                            menuAnchor = docAnchor,
                            onResolvedLocalPath = { resolvedPath, sizeBytes ->
                                if (docAtt.localPath != resolvedPath || docAtt.sizeBytes != sizeBytes) {
                                    attachments = attachments.map {
                                        if (it.id == docAtt.id) it.copy(localPath = resolvedPath, sizeBytes = sizeBytes) else it
                                    }
                                }
                            },
                            onToggleExpanded = { expand ->
                                val targetSize = if (expand) AttachmentCardSize.LARGE else AttachmentCardSize.SMALL
                                onSetAttachmentCardSize?.invoke(docAtt.id, targetSize)
                            },
                            onTapQuickLook = { path ->
                                quickLookPdf = docAtt.copy(localPath = path) to path
                            },
                            onLongPressMenu = { activeAttachmentMenuId = docAtt.id },
                            isMenuLifted = activeAttachmentMenuId == docAtt.id || attachmentDragController?.activeDrag?.attachment?.id == docAtt.id,
                            modifier = Modifier.onGloballyPositioned { coords ->
                                attachmentBoundsById[docAtt.id] = coords.boundsInRoot()
                            },
                        )
                    }

                    // High-resolution photo / image attachments matching iOS 26 Apple Notes screenshots 1, 5, and 6
                    attachments.filter { it.kind == "image" }.forEach { imgAtt ->
                        val imgAnchor = attachmentMenuAnchors.getOrPut(imgAtt.id) { GlasmioMenuAnchorState() }
                        NotePhotoAttachmentCard(
                            attachment = imgAtt,
                            cardSize = cardSizeFor(imgAtt),
                            menuAnchor = imgAnchor,
                            onResolvedLocalPath = { resolvedPath ->
                                if (imgAtt.localPath != resolvedPath) {
                                    attachments = attachments.map {
                                        if (it.id == imgAtt.id) it.copy(localPath = resolvedPath) else it
                                    }
                                }
                            },
                            onTapOpen = { path ->
                                quickLookImage = imgAtt.copy(localPath = path) to path
                            },
                            onLongPressMenu = { activeAttachmentMenuId = imgAtt.id },
                            isMenuLifted = activeAttachmentMenuId == imgAtt.id || attachmentDragController?.activeDrag?.attachment?.id == imgAtt.id,
                            modifier = Modifier.onGloballyPositioned { coords ->
                                attachmentBoundsById[imgAtt.id] = coords.boundsInRoot()
                            },
                        )
                    }

                    // Inline video attachments with thumbnail & native playback
                    attachments.filter { it.kind == "video" }.forEach { videoAtt ->
                        val videoAnchor = attachmentMenuAnchors.getOrPut(videoAtt.id) { GlasmioMenuAnchorState() }
                        NoteVideoAttachmentCard(
                            attachment = videoAtt,
                            cardSize = cardSizeFor(videoAtt),
                            menuAnchor = videoAnchor,
                            onResolvedLocalPath = { resolvedPath, sizeBytes ->
                                if (videoAtt.localPath != resolvedPath || videoAtt.sizeBytes != sizeBytes) {
                                    attachments = attachments.map {
                                        if (it.id == videoAtt.id) it.copy(localPath = resolvedPath, sizeBytes = sizeBytes) else it
                                    }
                                }
                            },
                            onTapPlay = { path ->
                                quickLookVideo = videoAtt.copy(localPath = path) to path
                            },
                            onLongPressMenu = { activeAttachmentMenuId = videoAtt.id },
                            isMenuLifted = activeAttachmentMenuId == videoAtt.id || attachmentDragController?.activeDrag?.attachment?.id == videoAtt.id,
                            modifier = Modifier.onGloballyPositioned { coords ->
                                attachmentBoundsById[videoAtt.id] = coords.boundsInRoot()
                            },
                        )
                        Spacer(Modifier.height(10.dp))
                    }

                    // Generic files and saved website links
                    attachments.filter { it.kind in setOf("file", "website", "link") }.forEach { fileAtt ->
                        val fileAnchor = attachmentMenuAnchors.getOrPut(fileAtt.id) { GlasmioMenuAnchorState() }
                        NoteGenericFileCard(
                            attachment = fileAtt,
                            menuAnchor = fileAnchor,
                            onResolvedLocalPath = { resolvedPath, sizeBytes ->
                                if (fileAtt.localPath != resolvedPath || fileAtt.sizeBytes != sizeBytes) {
                                    attachments = attachments.map {
                                        if (it.id == fileAtt.id) it.copy(localPath = resolvedPath, sizeBytes = sizeBytes) else it
                                    }
                                }
                            },
                            onOpen = { ready ->
                                if (ready.kind == "website" || ready.kind == "link") {
                                    val url = ready.url
                                    if (!url.isNullOrBlank()) {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                        }
                                    }
                                } else {
                                    NoteAttachmentFileOps.openAttachmentExternally(context, ready)
                                }
                            },
                            onLongPressMenu = { activeAttachmentMenuId = fileAtt.id },
                            modifier = Modifier.onGloballyPositioned { coords ->
                                attachmentBoundsById[fileAtt.id] = coords.boundsInRoot()
                            },
                        )
                    }

                    // Call recording audio cards
                    attachments.filter { it.kind == "audio" }.forEach { audio ->
                        val isThisActive = activeAudioId == audio.id
                        val isThisPlaying = isThisActive && isPlayingAudio
                        val isThisLoading = loadingAudioId == audio.id
                        CallRecordingCard(
                            attachment = audio,
                            isActive = isThisActive,
                            isPlaying = isThisPlaying,
                            isLoading = isThisLoading,
                            positionMs = if (isThisActive) audioPosMs else 0,
                            durationMs = if (isThisActive && audioDurMs > 0) audioDurMs else (audio.durationSeconds ?: 0) * 1000,
                            errorMessage = audioErrorById[audio.id],
                            menuAnchor = recordingMenuAnchor,
                            onTogglePlay = {
                                if (isThisLoading) return@CallRecordingCard
                                if (isThisPlaying) {
                                    audioPlayer.pause()
                                    isPlayingAudio = false
                                    audioPosMs = audioPlayer.currentPositionMs()
                                } else if (isThisActive && audioPlayer.activePath() != null) {
                                    val res = audioPlayer.playOrResume(
                                        path = audioPlayer.activePath()!!,
                                        onCompletion = {
                                            isPlayingAudio = false
                                            audioPosMs = 0
                                            activeAudioId = null
                                        },
                                        onError = { msg ->
                                            isPlayingAudio = false
                                            activeAudioId = null
                                            audioErrorById = audioErrorById + (audio.id to msg)
                                        },
                                    )
                                    if (res.isSuccess) isPlayingAudio = true
                                } else {
                                    loadingAudioId = audio.id
                                    audioErrorById = audioErrorById - audio.id
                                    scope.launch {
                                        val pathRes = NoteAttachmentFileOps.ensurePlayableAudioPath(context, audio)
                                        loadingAudioId = null
                                        val path = pathRes.getOrElse { err ->
                                            audioErrorById = audioErrorById + (audio.id to (err.message ?: context.getString(R.string.editor_err_load_audio)))
                                            return@launch
                                        }
                                        if (audio.localPath != path) {
                                            attachments = attachments.map {
                                                if (it.id == audio.id) it.copy(localPath = path) else it
                                            }
                                        }
                                        val playRes = audioPlayer.playOrResume(
                                            path = path,
                                            onCompletion = {
                                                isPlayingAudio = false
                                                audioPosMs = 0
                                                activeAudioId = null
                                            },
                                            onError = { msg ->
                                                isPlayingAudio = false
                                                activeAudioId = null
                                                audioErrorById = audioErrorById + (audio.id to msg)
                                            },
                                        )
                                        if (playRes.isSuccess) {
                                            activeAudioId = audio.id
                                            isPlayingAudio = true
                                            audioPosMs = audioPlayer.currentPositionMs()
                                            val d = audioPlayer.durationMs()
                                            audioDurMs = if (d > 0) d else (audio.durationSeconds ?: 0) * 1000
                                        }
                                    }
                                }
                            },
                            onSkipBackward15 = {
                                if (isThisActive) {
                                    val next = (audioPlayer.currentPositionMs() - 15_000).coerceAtLeast(0)
                                    audioPlayer.seekTo(next)
                                    audioPosMs = next
                                }
                            },
                            onSkipForward15 = {
                                if (isThisActive) {
                                    val dur = audioPlayer.durationMs().takeIf { it > 0 } ?: audioDurMs
                                    val next = (audioPlayer.currentPositionMs() + 15_000).coerceAtMost(dur)
                                    audioPlayer.seekTo(next)
                                    audioPosMs = next
                                }
                            },
                            onLongClick = { activeAttachmentMenuId = audio.id },
                            isMenuLifted = activeAttachmentMenuId == audio.id || attachmentDragController?.activeDrag?.attachment?.id == audio.id,
                            modifier = Modifier.onGloballyPositioned { coords ->
                                attachmentBoundsById[audio.id] = coords.boundsInRoot()
                            },
                        )
                    }

                    // Static preview-only quote bar indicator (live mode renders real block quotes inside BasicTextField)
                    if (!isLiveMode && quoteActive) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(26.dp)
                                    .clip(Capsule())
                                    .background(if (colors.isDark) Color(0xFF48484A) else Color(0xFFC7C7CC)),
                            )
                            Spacer(Modifier.width(10.dp))
                        }
                    }
                }
            }
        },
        overlayContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { overlayRootBounds = it.boundsInRoot() },
            ) {
                // Floating Liquid Glass action pill for selected / long-pressed inline drawing
                // Hosted in overlayContent with merged GlasmioToolbarActionGroup so pressing/dragging triggers real Liquid Glass deformation.
                val activePillDrawingId = selectedDrawingId ?: drawingPromptId
                val activePillAtt = activePillDrawingId?.let { id -> attachments.firstOrNull { it.id == id } }
                val activePillBounds = activePillDrawingId?.let { drawingBoundsById[it] }
                val pillVisible = !showDrawing && activePillAtt != null && activePillBounds != null && overlayRootBounds.height > 0f
                var lastPillAtt by remember(editorKey) { mutableStateOf<NoteAttachmentModel?>(null) }
                var lastPillY by remember(editorKey) { mutableFloatStateOf(0f) }
                var lastPillWasSelected by remember(editorKey) { mutableStateOf(false) }
                if (pillVisible && activePillAtt != null && activePillBounds != null) {
                    val pillHeightPx = with(density) { 46.dp.toPx() }
                    val gapPx = with(density) { 10.dp.toPx() }
                    val minTopPx = with(density) { (statusTop + 72.dp).toPx() }
                    val maxBottomPx = overlayRootBounds.height - with(density) { (navBottom + 96.dp).toPx() }
                    val relBottom = activePillBounds.bottom - overlayRootBounds.top + gapPx
                    val relTop = activePillBounds.top - overlayRootBounds.top - pillHeightPx - gapPx
                    lastPillY = if (relBottom + pillHeightPx <= maxBottomPx) {
                        relBottom.coerceAtLeast(minTopPx)
                    } else {
                        relTop.coerceIn(minTopPx, (maxBottomPx - pillHeightPx).coerceAtLeast(minTopPx))
                    }
                    lastPillAtt = activePillAtt
                    lastPillWasSelected = selectedDrawingId == activePillAtt.id
                }
                val pillVisState = remember { MutableTransitionState(false) }
                pillVisState.targetState = pillVisible
                AnimatedVisibility(
                    visibleState = pillVisState,
                    enter = fadeIn(tween(160)) +
                        scaleIn(initialScale = 0.84f, animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f)),
                    exit = fadeOut(tween(120)) +
                        scaleOut(targetScale = 0.88f, animationSpec = tween(120)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(0, lastPillY.roundToInt()) },
                ) {
                    val pillAtt = activePillAtt ?: lastPillAtt ?: return@AnimatedVisibility
                    val isSelectionPill = if (pillVisible) selectedDrawingId == pillAtt.id else lastPillWasSelected
                    val strokeSwatchColor = remember(
                        pillAtt.id,
                        pillAtt.drawingStrokes,
                        drawingSwatchOverrideById[pillAtt.id],
                        colors.isDark,
                    ) {
                        val overrideArgb = drawingSwatchOverrideById[pillAtt.id]
                        val argb = overrideArgb ?: pillAtt.drawingStrokes?.firstOrNull { !it.isEraser }?.colorArgb
                        if (argb != null) Color(argb) else if (colors.isDark) Color.White else Color.Black
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AnimatedContent(
                            targetState = isSelectionPill,
                            transitionSpec = {
                                (fadeIn(tween(160)) + scaleIn(initialScale = 0.88f, animationSpec = spring(dampingRatio = 0.80f, stiffness = 440f))) togetherWith
                                    (fadeOut(tween(110)) + scaleOut(targetScale = 0.90f, animationSpec = tween(110)))
                            },
                            label = "drawingFloatingPillMode",
                        ) { selectionMode ->
                            if (selectionMode) {
                                GlasmioToolbarActionGroup(style = GlasmioToolbarActionStyle.Merged) {
                                    GlasmioIconButton(
                                        onClick = {
                                            showDrawingColorPicker = !showDrawingColorPicker
                                            if (!showDrawingColorPicker) showCustomColorEditor = false
                                        },
                                        style = GlassSurfaceStyle.Navigation,
                                        size = 44.dp,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(strokeSwatchColor)
                                                .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                                        )
                                    }
                                    GlasmioIconButton(
                                        onClick = { duplicateDrawing(pillAtt.id) },
                                        style = GlassSurfaceStyle.Navigation,
                                        size = 44.dp,
                                    ) {
                                        SfIcon("plus.square.on.square", stringResource(R.string.action_duplicate), tint = colors.content, modifier = Modifier.size(19.dp))
                                    }
                                    GlasmioIconButton(
                                        onClick = { pendingDeleteDrawingId = pillAtt.id },
                                        style = GlassSurfaceStyle.Navigation,
                                        size = 44.dp,
                                    ) {
                                        SfIcon("trash", stringResource(R.string.action_delete), tint = NotesPalette.DestructiveRed, modifier = Modifier.size(19.dp))
                                    }
                                    GlasmioIconButton(
                                        onClick = { drawingMoreMenuId = pillAtt.id },
                                        style = GlassSurfaceStyle.Navigation,
                                        size = 44.dp,
                                        modifier = Modifier.glasmioMenuAnchor(drawingMoreAnchor, onOpenMenu = { drawingMoreMenuId = pillAtt.id }),
                                    ) {
                                        SfIcon("ellipsis", stringResource(R.string.action_more), tint = colors.content, modifier = Modifier.size(19.dp))
                                    }
                                }
                            } else {
                                GlasmioToolbarActionGroup(style = GlasmioToolbarActionStyle.Merged) {
                                    GlassSurface(
                                        style = GlassSurfaceStyle.Navigation,
                                        shape = Capsule(),
                                        nativeNavigationFlex = true,
                                        onClick = {
                                            drawingPromptId = null
                                            selectedDrawingId = pillAtt.id
                                        },
                                        modifier = Modifier.height(42.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.action_select_all),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.content,
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                        )
                                    }
                                    if (NoteDrawingClipboard.copiedDrawing != null) {
                                        GlassSurface(
                                            style = GlassSurfaceStyle.Navigation,
                                            shape = Capsule(),
                                            nativeNavigationFlex = true,
                                            onClick = { pasteDrawing(afterTargetId = pillAtt.id) },
                                            modifier = Modifier.height(42.dp),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.action_paste),
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = colors.content,
                                                modifier = Modifier.padding(horizontal = 16.dp),
                                            )
                                        }
                                    }
                                    GlassSurface(
                                        style = GlassSurfaceStyle.Navigation,
                                        shape = Capsule(),
                                        nativeNavigationFlex = true,
                                        onClick = { focusEditorForTyping(insertBlankLine = true) },
                                        modifier = Modifier.height(42.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.editor_insert_space),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.content,
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                        )
                                    }
                                }
                            }
                        }

                        val colorPickerVisible = isSelectionPill && showDrawingColorPicker
                        val colorPickerState = remember { MutableTransitionState(false) }
                        colorPickerState.targetState = colorPickerVisible
                        AnimatedVisibility(
                            visibleState = colorPickerState,
                            enter = fadeIn(tween(180)) +
                                scaleIn(
                                    initialScale = 0.82f,
                                    transformOrigin = TransformOrigin(0.5f, 0f),
                                    animationSpec = spring(dampingRatio = 0.76f, stiffness = 420f),
                                ),
                            exit = fadeOut(tween(130)) +
                                scaleOut(
                                    targetScale = 0.86f,
                                    transformOrigin = TransformOrigin(0.5f, 0f),
                                    animationSpec = tween(130),
                                ),
                        ) {
                            DrawingColorPickerPopover(
                                currentColor = strokeSwatchColor,
                                showCustomEditor = showCustomColorEditor,
                                onToggleCustomEditor = { showCustomColorEditor = it },
                                onSelectColor = { chosen ->
                                    recolorDrawingInPlace(pillAtt.id, chosen.toArgb())
                                    showCustomColorEditor = false
                                    showDrawingColorPicker = false
                                },
                            )
                        }
                    }
                }

                // 07-涂鸦绘图工具栏 — placed BELOW the top toolbar so Back / Undo / More / Checkmark
                // remain clickable at all times instead of being intercepted by the full-screen Canvas.
                val drawingState = remember { MutableTransitionState(!isLiveMode && showDrawing) }
                drawingState.targetState = showDrawing
                AnimatedVisibility(
                    visibleState = drawingState,
                    enter = fadeIn(tween(200)) + slideInVertically(spring(0.86f, 350f)) { it / 4 },
                    exit = fadeOut(tween(140)) + slideOutVertically(spring(0.92f, 400f)) { it / 4 },
                ) {
                    NoteDrawingOverlay(
                        onDone = { savePendingDrawingAndClose(exitEditing = false) },
                        onStrokesChanged = { strokesList, w, h ->
                            pendingDrawingStrokes = strokesList
                            if (w > 0) pendingDrawingWidth = w
                            if (h > 0) pendingDrawingHeight = h
                        },
                        initialStrokes = editingDrawingInitialStrokes,
                        existingAttachmentId = editingDrawingId,
                        baseImagePath = editingDrawingBaseImagePath,
                        modifier = Modifier.padding(top = statusTop + 62.dp, bottom = navBottom),
                    )
                }

                val topBarBlurActive by remember(showDrawing) {
                    derivedStateOf { !showDrawing && scrollEdgeProgress > 0f }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(statusTop + 62.dp + 34.dp)
                        .progressiveBlurBackdrop(
                            backdrop = LocalGlassBackdrop.current,
                            active = topBarBlurActive,
                            alpha = { if (showDrawing) 0f else scrollEdgeProgress },
                        ),
                )

                // Top toolbar with real GlasmioToolbarActionGroup + morphing menu anchors
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (overlayBlurRadius > 0.dp) Modifier.blur(overlayBlurRadius) else Modifier)
                        .padding(top = statusTop + 8.dp, start = 16.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    NotesCircularGlassButton(
                        onClick = {
                            if (showDrawing) savePendingDrawingAndClose(exitEditing = true)
                            else onBack()
                        },
                        size = 44.dp,
                        modifier = Modifier
                            .onGloballyPositioned { coords ->
                                attachmentDragController?.backButtonBounds = coords.boundsInRoot()
                            }
                            .then(
                                if (attachmentDragController?.hoveredBackButton == true) {
                                    Modifier.border(2.dp, NotesPalette.Yellow, CircleShape)
                                } else Modifier,
                            ),
                    ) {
                        SfIcon("chevron.left", stringResource(R.string.action_back), tint = colors.content, modifier = Modifier.size(22.dp))
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val showUndoButton = canUndo || editing
                        val undoBtnState = remember { MutableTransitionState(showUndoButton) }
                        undoBtnState.targetState = showUndoButton
                        AnimatedVisibility(
                            visibleState = undoBtnState,
                            enter = fadeIn(tween(180)) +
                                scaleIn(initialScale = 0.72f, animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f)) +
                                expandHorizontally(
                                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                                    expandFrom = Alignment.End,
                                    clip = false,
                                ),
                            exit = fadeOut(tween(120)) +
                                scaleOut(targetScale = 0.72f, animationSpec = tween(140)) +
                                shrinkHorizontally(
                                    animationSpec = spring(dampingRatio = 0.90f, stiffness = 440f),
                                    shrinkTowards = Alignment.End,
                                    clip = false,
                                ),
                        ) {
                            Box(modifier = Modifier.padding(end = 10.dp)) {
                                NotesCircularGlassButton(
                                    onClick = {
                                        val prevAtts = attachments
                                        undoStack.undo()?.let { snap ->
                                            val restoredAtts = (snap.attachments ?: attachments).map { att ->
                                                if (att.kind == "table") {
                                                    val rid = resolveTableId(att.id)
                                                    if (rid != att.id) att.copy(id = rid) else att
                                                } else {
                                                    att
                                                }
                                            }
                                            fieldValue = TextFieldValue(
                                                snap.text,
                                                TextRange(
                                                    snap.selectionStart.coerceIn(0, snap.text.length),
                                                    snap.selectionEnd.coerceIn(0, snap.text.length),
                                                ),
                                            )
                                            hasPendingTypingMarks = false
                                            pendingHighlightChanged = false
                                            if (snap.tableFormats != null) {
                                                tableCellFormatBits.clear()
                                                tableCellFormatBits.putAll(snap.tableFormats)
                                                tableFormatVersion++
                                                lastTableFormatEditAtMs = System.currentTimeMillis()
                                            }
                                            val textOrSpansChanged = snap.text != text || snap.spans != spans
                                            if (textOrSpansChanged) {
                                                commitEdit(snap.text, snap.spans, restoredAtts, pushUndo = false)
                                            } else {
                                                attachments = restoredAtts
                                                lastLocalEditAtMs = System.currentTimeMillis()
                                            }
                                            // Sync restored table rows/cells back to iCloud.
                                            restoredAtts.filter { it.kind == "table" }.forEach { target ->
                                                val prev = prevAtts.firstOrNull {
                                                    resolveTableId(it.id) == resolveTableId(target.id)
                                                }
                                                if (prev != null && prev.tableRows != target.tableRows) {
                                                    onRestoreTableGrid?.invoke(
                                                        target.id,
                                                        NoteTableController.normalizedGrid(target),
                                                    )
                                                }
                                            }
                                        }
                                        canUndo = undoStack.canUndo
                                    },
                                    enabled = canUndo || !isLiveMode,
                                    size = 44.dp,
                                ) {
                                    SfIcon(
                                        "arrow.uturn.backward",
                                        stringResource(R.string.action_undo),
                                        tint = if (canUndo || !isLiveMode) colors.content else colors.tertiaryContent,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }

                        if (note.locked && sessionUnlocked) {
                            Box(modifier = Modifier.padding(end = 10.dp)) {
                                NotesCircularGlassButton(
                                    onClick = {
                                        sessionUnlocked = false
                                        editing = false
                                        focusManager.clearFocus(force = true)
                                        if (isICloudLocked) {
                                            icloudUnlockState = null
                                            icloudPassword = ""
                                            onLockAllNow?.invoke()
                                        }
                                    },
                                    size = 44.dp,
                                ) {
                                    SfIcon(
                                        systemName = "lock.open",
                                        contentDescription = "立即锁定",
                                        tint = colors.content,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }

                        AnimatedContent(
                            targetState = showDrawing,
                            transitionSpec = {
                                (fadeIn(tween(180)) + scaleIn(initialScale = 0.88f, animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f))) togetherWith
                                    (fadeOut(tween(120)) + scaleOut(targetScale = 0.88f, animationSpec = tween(120)))
                            },
                            label = "topRightActionGroup",
                        ) { drawingOpen ->
                            if (!drawingOpen) {
                                GlasmioToolbarActionGroup(style = GlasmioToolbarActionStyle.Merged) {
                                    GlasmioIconButton(
                                        onClick = { showShareMenu = true },
                                        style = GlassSurfaceStyle.Navigation,
                                        size = 44.dp,
                                        modifier = Modifier.glasmioMenuAnchor(
                                            state = shareMenuAnchor,
                                            onOpenMenu = { showShareMenu = true },
                                        ),
                                    ) {
                                        SfIcon("square.and.arrow.up", stringResource(R.string.action_share), tint = colors.content, modifier = Modifier.size(21.dp))
                                    }
                                    GlasmioIconButton(
                                        onClick = { showMoreMenu = true },
                                        style = GlassSurfaceStyle.Navigation,
                                        size = 44.dp,
                                        modifier = Modifier.glasmioMenuAnchor(
                                            state = moreMenuAnchor,
                                            onOpenMenu = { showMoreMenu = true },
                                        ),
                                    ) {
                                        SfIcon("ellipsis", stringResource(R.string.action_more), tint = colors.content, modifier = Modifier.size(22.dp))
                                    }
                                }
                            } else {
                                NotesCircularGlassButton(
                                    onClick = { showMoreMenu = true },
                                    size = 44.dp,
                                    modifier = Modifier.glasmioMenuAnchor(
                                        state = moreMenuAnchor,
                                        onOpenMenu = { showMoreMenu = true },
                                    ),
                                ) {
                                    SfIcon("ellipsis", stringResource(R.string.action_more), tint = colors.content, modifier = Modifier.size(22.dp))
                                }
                            }
                        }

                        val checkBtnState = remember { MutableTransitionState(editing) }
                        checkBtnState.targetState = editing
                        AnimatedVisibility(
                            visibleState = checkBtnState,
                            enter = fadeIn(tween(180)) +
                                scaleIn(initialScale = 0.72f, animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f)) +
                                expandHorizontally(
                                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                                    expandFrom = Alignment.Start,
                                    clip = false,
                                ),
                            exit = fadeOut(tween(120)) +
                                scaleOut(targetScale = 0.72f, animationSpec = tween(140)) +
                                shrinkHorizontally(
                                    animationSpec = spring(dampingRatio = 0.90f, stiffness = 440f),
                                    shrinkTowards = Alignment.Start,
                                    clip = false,
                                ),
                        ) {
                            Box(modifier = Modifier.padding(start = 10.dp)) {
                                NotesYellowCheckButton(
                                    onClick = {
                                        if (showDrawing) {
                                            savePendingDrawingAndClose(exitEditing = true)
                                        } else {
                                            editing = false
                                            showFormatPanel = false
                                            clearEditorFocusAndHideIme()
                                            if (isLiveMode) {
                                                commitEdit(fieldValue.text, spans, attachments)
                                            } else {
                                                onSaveBody(text, attachments)
                                            }
                                        }
                                    },
                                    size = 44.dp,
                                )
                            }
                        }
                    }
                }

                // Non-editing bottom pill toolbar (GlasmioToolbarActionGroup.Merged) + detached compose button
                val showBottomReadBar = !editing && !showDrawing
                val bottomReadBarState = remember { MutableTransitionState(showBottomReadBar) }
                bottomReadBarState.targetState = showBottomReadBar
                AnimatedVisibility(
                    visibleState = bottomReadBarState,
                    enter = slideInVertically(
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f),
                        initialOffsetY = { it / 2 },
                    ) + fadeIn(tween(180)),
                    exit = slideOutVertically(
                        animationSpec = spring(dampingRatio = 0.92f, stiffness = 420f),
                        targetOffsetY = { it / 2 },
                    ) + fadeOut(tween(130)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .then(if (overlayBlurRadius > 0.dp) Modifier.blur(overlayBlurRadius) else Modifier)
                        .padding(start = 20.dp, end = 20.dp, bottom = navBottom + 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassSurface(
                            style = GlassSurfaceStyle.Navigation,
                            shape = Capsule(),
                            modifier = Modifier.height(44.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            if (isLiveMode) {
                                                editing = true
                                                applyParagraphStyle(103)
                                                if (!editorFocused) {
                                                    runCatching {
                                                        editorFocusRequester.requestFocus()
                                                        keyboardController?.show()
                                                    }
                                                }
                                            } else {
                                                checklistChecked = !checklistChecked
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    SfIcon("checklist", stringResource(R.string.editor_checklist), tint = colors.content, modifier = Modifier.size(21.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .glasmioMenuAnchor(
                                            state = bottomAttachAnchor,
                                            onOpenMenu = { showBottomAttachMenu = true },
                                        )
                                        .clickable { showBottomAttachMenu = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    SfIcon("paperclip", stringResource(R.string.editor_attachments), tint = colors.content, modifier = Modifier.size(20.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .clickable { openDrawingEditor() },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    SfIcon("pencil.tip.crop.circle", stringResource(R.string.editor_drawing), tint = colors.content, modifier = Modifier.size(21.dp))
                                }
                            }
                        }

                        NotesCircularGlassButton(onClick = onComposeNew, size = 44.dp) {
                            SfIcon("square.and.pencil", stringResource(R.string.list_new_note), tint = colors.content, modifier = Modifier.size(20.dp))
                        }
                    }
                }

                // Math suggestion floating pill (live SUGGEST mode)
                val suggestion = mathSuggestion?.takeIf {
                    fieldValue.selection.collapsed && fieldValue.selection.end == it.equalsIndex + 1 &&
                        MathExpressionEvaluator.detectTrailingExpression(fieldValue.text, fieldValue.selection.end) == it
                }
                val showMathSuggestion = isLiveMode && editing && suggestion != null && !showDrawing && !showFormatPanel
                val mathPillState = remember { MutableTransitionState(showMathSuggestion) }
                mathPillState.targetState = showMathSuggestion
                AnimatedVisibility(
                    visibleState = mathPillState,
                    enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.88f, animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f)),
                    exit = fadeOut(tween(110)) + scaleOut(targetScale = 0.88f, animationSpec = tween(110)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                        .padding(bottom = 64.dp),
                ) {
                    val activeSuggestion = suggestion ?: return@AnimatedVisibility
                    GlassSurface(
                        style = GlassSurfaceStyle.Navigation,
                        shape = Capsule(),
                        onClick = {
                            val insertText = " ${activeSuggestion.formattedResult}"
                            val at = (activeSuggestion.equalsIndex + 1).coerceIn(0, fieldValue.text.length)
                            val next = fieldValue.text.substring(0, at) + insertText + fieldValue.text.substring(at)
                            val nextSpans = RichSpanEngine.adjustSpansForTextEdit(fieldValue.text, next, spans)
                            val nextCursor = at + insertText.length
                            fieldValue = TextFieldValue(next, TextRange(nextCursor))
                            mathSuggestion = null
                            commitEdit(next, nextSpans)
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.editor_math_insert_pill, activeSuggestion.expression, activeSuggestion.formattedResult),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NotesPalette.YellowText,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }

                // Editing keyboard toolbar
                val showKeyboardBar = editing && !showDrawing && !showFormatPanel
                val keyboardBarState = remember { MutableTransitionState(showKeyboardBar) }
                keyboardBarState.targetState = showKeyboardBar
                AnimatedVisibility(
                    visibleState = keyboardBarState,
                    enter = slideInVertically(
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f),
                        initialOffsetY = { it / 2 },
                    ) + fadeIn(tween(180)),
                    exit = slideOutVertically(
                        animationSpec = spring(dampingRatio = 0.92f, stiffness = 400f),
                        targetOffsetY = { it / 2 },
                    ) + fadeOut(tween(130)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                        .padding(bottom = 8.dp),
                ) {
                    NoteEditorKeyboardToolbar(
                        toolbarPage = toolbarPage,
                        quoteActive = quoteActive,
                        boldActive = bold,
                        italicActive = italic,
                        underlineActive = underline,
                        strikeActive = strike,
                        highlightActive = highlightActive,
                        onOpenFormatPanel = {
                            keyboardController?.hide()
                            showFormatPanel = true
                        },
                        onToggleChecklist = {
                            if (isLiveMode) {
                                val pos = fieldValue.selection.min.coerceIn(0, fieldValue.text.length)
                                val para = RichSpanEngine.paragraphRange(fieldValue.text, pos)
                                val curStyle = RichSpanEngine.paragraphSpanForLine(spans, para.first, if (para.isEmpty()) para.first else para.last + 1)?.style
                                val nextStyle = if (curStyle == com.moss.notes.editor.NoteParagraphStyle.CHECKLIST) null else com.moss.notes.editor.NoteParagraphStyle.CHECKLIST
                                selectedStyle = nextStyle
                                applyParagraphStyle(nextStyle)
                            } else {
                                checklistChecked = !checklistChecked
                            }
                        },
                        onInsertTable = {
                            val newTable = NoteTableController.createEmptyTable(2, 2)
                            attachments = attachments + newTable
                            lastLocalEditAtMs = System.currentTimeMillis()
                            pushUndoSnapshot(text, spans, attachments)
                            val insertPos = if (isLiveMode) {
                                fieldValue.selection.min.coerceIn(0, fieldValue.text.length)
                            } else {
                                text.length
                            }
                            val baseSnapshot = if (isLiveMode) fieldValue.text else text
                            if (onUpsertLocalTable != null) {
                                onUpsertLocalTable(newTable, insertPos, baseSnapshot)
                            } else {
                                commitEdit(text, spans, attachments, pushUndo = false)
                            }
                        },
                        onOpenAttachmentMenu = { showKeyboardAttachMenu = true },
                        onOpenDrawing = { openDrawingEditor() },
                        onToggleBold = {
                            bold = if (isLiveMode) applyMark(RichInlineMark.BOLD, !bold) else !bold
                        },
                        onToggleItalic = {
                            italic = if (isLiveMode) applyMark(RichInlineMark.ITALIC, !italic) else !italic
                        },
                        onToggleUnderline = {
                            underline = if (isLiveMode) applyMark(RichInlineMark.UNDERLINE, !underline) else !underline
                        },
                        onToggleStrike = {
                            strike = if (isLiveMode) applyMark(RichInlineMark.STRIKE, !strike) else !strike
                        },
                        onOpenHighlightMenu = { showHighlightMenu = true },
                        onOpenAddLink = { showAddLink = true },
                        onOutdent = {
                            if (isLiveMode) {
                                val next = RichSpanEngine.changeIndent(fieldValue.text, spans, fieldValue.selection.min, fieldValue.selection.max, -1)
                                commitEdit(fieldValue.text, next)
                            }
                        },
                        onIndent = {
                            if (isLiveMode) {
                                val next = RichSpanEngine.changeIndent(fieldValue.text, spans, fieldValue.selection.min, fieldValue.selection.max, 1)
                                commitEdit(fieldValue.text, next)
                            }
                        },
                        onMoveUp = {
                            if (isLiveMode) {
                                RichSpanEngine.moveParagraph(fieldValue.text, spans, fieldValue.selection.start, -1)?.let { res ->
                                    fieldValue = TextFieldValue(res.text, TextRange(res.newCursorOffset.coerceIn(0, res.text.length)))
                                    commitEdit(res.text, res.spans)
                                }
                            }
                        },
                        onMoveDown = {
                            if (isLiveMode) {
                                RichSpanEngine.moveParagraph(fieldValue.text, spans, fieldValue.selection.start, 1)?.let { res ->
                                    fieldValue = TextFieldValue(res.text, TextRange(res.newCursorOffset.coerceIn(0, res.text.length)))
                                    commitEdit(res.text, res.spans)
                                }
                            }
                        },
                        onToggleQuote = {
                            if (isLiveMode) {
                                toggleQuoteAction()
                            } else {
                                quoteActive = !quoteActive
                            }
                        },
                        onOpenListStyleMenu = { showListStyleMenu = true },
                        attachAnchor = keyboardAttachAnchor,
                        highlightAnchor = highlightAnchor,
                        listStyleAnchor = listStyleAnchor,
                    )
                }

                // 04-格式面板
                val formatPanelState = remember { MutableTransitionState(!isLiveMode && showFormatPanel) }
                formatPanelState.targetState = showFormatPanel
                AnimatedVisibility(
                    visibleState = formatPanelState,
                    enter = slideInVertically(
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 340f),
                        initialOffsetY = { it / 2 },
                    ) + fadeIn(tween(180)),
                    exit = slideOutVertically(
                        animationSpec = spring(dampingRatio = 0.92f, stiffness = 400f),
                        targetOffsetY = { it / 2 },
                    ) + fadeOut(tween(130)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter),
                ) {
                    NoteFormatPanel(
                        selectedStyle = selectedStyle,
                        bold = bold,
                        italic = italic,
                        underline = underline,
                        strike = strike,
                        highlightActive = highlightActive,
                        highlightEmphasis = highlightColor,
                        quoteActive = quoteActive,
                        modifier = Modifier,
                        onSelectStyle = {
                            selectedStyle = it
                            if (isLiveMode) applyParagraphStyle(it)
                        },
                        onToggleMark = { m ->
                            when (m) {
                                "bold" -> bold = if (isLiveMode) applyMark(RichInlineMark.BOLD, !bold) else !bold
                                "italic" -> italic = if (isLiveMode) applyMark(RichInlineMark.ITALIC, !italic) else !italic
                                "underline" -> underline = if (isLiveMode) applyMark(RichInlineMark.UNDERLINE, !underline) else !underline
                                "strike" -> strike = if (isLiveMode) applyMark(RichInlineMark.STRIKE, !strike) else !strike
                            }
                        },
                        onToggleHighlight = {
                            val colorToUse = if (highlightColor in 1..5) highlightColor else 1
                            if (!isLiveMode) {
                                highlightActive = !highlightActive
                            } else if (fieldValue.selection.collapsed) {
                                val nextActive = !highlightActive
                                hasPendingTypingMarks = true
                                pendingHighlightChanged = true
                                highlightActive = nextActive
                                if (nextActive) {
                                    highlightColor = colorToUse
                                    onSetHighlightColor(colorToUse)
                                }
                            } else {
                                val nextEmphasis = if (highlightActive) null else colorToUse
                                highlightActive = nextEmphasis != null
                                if (nextEmphasis != null) {
                                    highlightColor = nextEmphasis
                                    onSetHighlightColor(nextEmphasis)
                                }
                                val next = RichSpanEngine.applyEmphasis(
                                    fieldValue.text,
                                    spans,
                                    fieldValue.selection.min,
                                    fieldValue.selection.max,
                                    nextEmphasis,
                                )
                                commitEdit(fieldValue.text, next)
                            }
                        },
                        onOpenHighlightMenu = { showHighlightMenu = true },
                        highlightAnchor = formatHighlightAnchor,
                        onSelectListStyle = {
                            val nextStyle = if (selectedStyle == it) null else it
                            selectedStyle = nextStyle
                            if (isLiveMode) applyParagraphStyle(nextStyle)
                        },
                        onOutdent = {
                            if (isLiveMode) {
                                val next = RichSpanEngine.changeIndent(fieldValue.text, spans, fieldValue.selection.min, fieldValue.selection.max, -1)
                                commitEdit(fieldValue.text, next)
                            }
                        },
                        onIndent = {
                            if (isLiveMode) {
                                val next = RichSpanEngine.changeIndent(fieldValue.text, spans, fieldValue.selection.min, fieldValue.selection.max, 1)
                                commitEdit(fieldValue.text, next)
                            }
                        },
                        onToggleQuote = {
                            if (isLiveMode) {
                                toggleQuoteAction()
                            } else {
                                quoteActive = !quoteActive
                            }
                        },
                        onClose = {
                            showFormatPanel = false
                            if (isLiveMode && editing) {
                                if (!editorFocused) {
                                    runCatching {
                                        editorFocusRequester.requestFocus()
                                        keyboardController?.show()
                                    }
                                } else {
                                    keyboardController?.show()
                                }
                            }
                        },
                    )
                }

                // 共享菜单 (morphs directly from top-right Share button)
                if (showShareMenu) {
                    GlasmioCascadingMenu(
                        anchorBounds = shareMenuAnchor.bounds,
                        items = listOf(
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.editor_copy_text),
                                systemName = "doc.on.doc",
                                onClick = {
                                    val plainText = (if (isLiveMode) fieldValue.text else text)
                                        .replace("\u200B", "")
                                        .replace("\uFFFC", "")
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText(note.title.ifBlank { context.getString(R.string.folder_notes) }, plainText))
                                },
                            ),
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.editor_export_markdown),
                                systemName = "doc",
                                onClick = {
                                    val currentText = if (isLiveMode) fieldValue.text else text
                                    val md = RichSpanEngine.exportToMarkdown(currentText, spans, attachments)
                                    val safeTitle = note.title.ifBlank { "note" }
                                        .replace(Regex("[/\\\\:*?\"<>|\\s]+"), "_")
                                        .take(48)
                                        .ifBlank { "note" }
                                    val shareIntent = runCatching {
                                        val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
                                        val mdFile = File(sharedDir, "$safeTitle.md")
                                        mdFile.writeText(md, Charsets.UTF_8)
                                        val authority = "${context.packageName}.fileprovider"
                                        val uri = FileProvider.getUriForFile(context, authority, mdFile)
                                        Intent(Intent.ACTION_SEND).apply {
                                            type = "text/markdown"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            putExtra(Intent.EXTRA_SUBJECT, "$safeTitle.md")
                                            putExtra(Intent.EXTRA_TEXT, md)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                    }.getOrElse {
                                        Intent(Intent.ACTION_SEND).apply {
                                            type = "text/markdown"
                                            putExtra(Intent.EXTRA_SUBJECT, "$safeTitle.md")
                                            putExtra(Intent.EXTRA_TEXT, md)
                                        }
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.editor_export_markdown)))
                                    }
                                },
                            ),
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.editor_share_note),
                                systemName = "square.and.arrow.up",
                                separatorBefore = true,
                                onClick = onShare,
                            ),
                        ),
                        title = stringResource(R.string.action_share),
                        expandedDescription = stringResource(R.string.action_expanded),
                        collapsedDescription = stringResource(R.string.action_collapsed),
                        onDismiss = { showShareMenu = false },
                        menuAnchorState = shareMenuAnchor,
                        useAccentIcons = false,
                        morphFromAnchor = shareMenuAnchor.bounds != null,
                        expandFromAnchor = Alignment.End,
                    )
                }

                // 01/02/03/04-更多操作菜单 (morphs directly from top-right ••• / toolbar pill)
                if (showMoreMenu) {
                    GlasmioCascadingMenu(
                        anchorBounds = moreMenuAnchor.bounds,
                        headerActions = listOf(
                            GlasmioCascadingMenuItem(stringResource(R.string.editor_scan), "doc.viewfinder", onClick = {
                                detailInfoAlert = "暂不支持扫描" to "当前版本暂不支持扫描功能。"
                            }),
                            GlasmioCascadingMenuItem(if (note.pinned) "取消置顶" else "置顶", "pin.fill", onClick = onPin),
                            GlasmioCascadingMenuItem(if (note.locked) stringResource(R.string.editor_unlock) else stringResource(R.string.editor_lock), "lock.fill", onClick = { handleLockRequest() }),
                        ),
                        items = listOf(
                            GlasmioCascadingMenuItem(stringResource(R.string.editor_find_in_note), "magnifyingglass", onClick = {}),
                            GlasmioCascadingMenuItem(stringResource(R.string.move_note_title), "folder", onClick = onMove),
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.editor_recent_notes),
                                systemName = "clock",
                                children = recentNotes.map { r ->
                                    GlasmioCascadingMenuItem(
                                        title = r.title,
                                        systemName = "note.text",
                                        onClick = { onOpenNote(r) },
                                    )
                                } + GlasmioCascadingMenuItem(
                                    title = stringResource(R.string.editor_clear_menu),
                                    separatorBefore = true,
                                    onClick = onClearRecentNotes,
                                ),
                            ),
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.settings_math_results),
                                systemName = "equal.circle",
                                onClick = {
                                    detailInfoAlert = "暂不支持数学结果" to "当前版本暂不支持数学结果。"
                                },
                            ),
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.settings_attachment_view),
                                systemName = "attachment.view.layout",
                                children = AttachmentViewSize.entries.map { sz ->
                                    GlasmioCascadingMenuItem(
                                        title = sz.localizedLabel(),
                                        systemName = if (attachmentViewSize == sz) "checkmark" else null,
                                        onClick = { onSetAttachmentViewSize(sz) },
                                    )
                                },
                            ),
                            GlasmioCascadingMenuItem(
                                title = stringResource(R.string.action_delete),
                                systemName = "trash",
                                destructive = true,
                                onClick = { confirmDeleteNote = true },
                            ),
                        ),
                        title = stringResource(R.string.editor_note_actions),
                        expandedDescription = stringResource(R.string.action_expanded),
                        collapsedDescription = stringResource(R.string.action_collapsed),
                        onDismiss = { showMoreMenu = false },
                        menuAnchorState = moreMenuAnchor,
                        useAccentIcons = false,
                    )
                }

                // 04/05-底部工具栏-附件菜单 (morphs directly from bottom paperclip pill)
                if (showBottomAttachMenu) {
                    GlasmioCascadingMenu(
                        anchorBounds = bottomAttachAnchor.bounds ?: Rect(120f, 1800f, 240f, 1920f),
                        items = buildList {
                            if (NoteDrawingClipboard.copiedDrawing != null) {
                                add(GlasmioCascadingMenuItem(stringResource(R.string.editor_paste_drawing), "doc.on.clipboard", onClick = { pasteDrawing() }))
                            }
                            add(GlasmioCascadingMenuItem(stringResource(R.string.editor_attach_file), "doc", separatorBefore = NoteDrawingClipboard.copiedDrawing != null, onClick = {
                                openDocumentLauncher.launch(arrayOf("*/*"))
                            }))
                            add(GlasmioCascadingMenuItem(stringResource(R.string.editor_record_audio), "waveform", onClick = {
                                launchAudioWithPermission()
                            }))
                            add(GlasmioCascadingMenuItem(stringResource(R.string.editor_choose_photo_video), "photo.on.rectangle", separatorBefore = true, onClick = {
                                pickMediaLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                            }))
                            add(GlasmioCascadingMenuItem(stringResource(R.string.editor_take_photo_video), "camera", onClick = {
                                launchCameraWithPermission("image")
                            }))
                            add(GlasmioCascadingMenuItem(stringResource(R.string.editor_scan_documents), "doc.viewfinder", onClick = {
                                detailInfoAlert = "暂不支持扫描文稿" to "当前版本不支持扫描文稿。"
                            }))
                            add(GlasmioCascadingMenuItem(stringResource(R.string.editor_scan_text), "doc.text.viewfinder", onClick = {
                                detailInfoAlert = "暂不支持扫描文本" to "当前版本不支持扫描文本。"
                            }))
                        },
                        title = stringResource(R.string.editor_add_attachment),
                        expandedDescription = stringResource(R.string.action_expanded),
                        collapsedDescription = stringResource(R.string.action_collapsed),
                        onDismiss = { showBottomAttachMenu = false },
                        menuAnchorState = bottomAttachAnchor,
                        useAccentIcons = false,
                        morphFromAnchor = bottomAttachAnchor.bounds != null,
                        expandFromAnchor = Alignment.Start,
                    )
                }

                // 05/06-键盘工具栏-附件菜单 (morphs directly from keyboard paperclip button)
                if (showKeyboardAttachMenu) {
                    GlasmioCascadingMenu(
                        anchorBounds = keyboardAttachAnchor.bounds ?: Rect(700f, 1800f, 820f, 1900f),
                        items = listOf(
                            GlasmioCascadingMenuItem(stringResource(R.string.editor_scan_text), "doc.text.viewfinder", onClick = {
                                detailInfoAlert = "暂不支持扫描文本" to "当前版本不支持扫描文本。"
                            }),
                            GlasmioCascadingMenuItem(stringResource(R.string.editor_scan_documents), "doc.viewfinder", onClick = {
                                detailInfoAlert = "暂不支持扫描文稿" to "当前版本不支持扫描文稿。"
                            }),
                            GlasmioCascadingMenuItem(stringResource(R.string.editor_take_photo_video), "camera", onClick = {
                                launchCameraWithPermission("image")
                            }),
                            GlasmioCascadingMenuItem(stringResource(R.string.editor_choose_photo_video), "photo.on.rectangle", onClick = {
                                pickMediaLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                            }),
                            GlasmioCascadingMenuItem(stringResource(R.string.editor_record_audio), "waveform", separatorBefore = true, onClick = {
                                launchAudioWithPermission()
                            }),
                            GlasmioCascadingMenuItem(stringResource(R.string.editor_attach_file), "doc", onClick = {
                                openDocumentLauncher.launch(arrayOf("*/*"))
                            }),
                        ),
                        title = stringResource(R.string.editor_add_attachment),
                        expandedDescription = stringResource(R.string.action_expanded),
                        collapsedDescription = stringResource(R.string.action_collapsed),
                        onDismiss = { showKeyboardAttachMenu = false },
                        menuAnchorState = keyboardAttachAnchor,
                        useAccentIcons = false,
                        viewportBounds = imeSafeViewport,
                        forceBelowAnchor = false,
                        popupFocusable = false,
                        morphFromAnchor = keyboardAttachAnchor.bounds != null,
                        expandFromAnchor = Alignment.End,
                    )
                }

                // 05/05-表格操作菜单 (matches iOS IMG_5200 & IMG_5201: Delete Row/Col, Add Row/Col, Format BIU submenu, Copy, Cut, Paste)
                if (showTableMenu) {
                    val activeTable = attachments.firstOrNull { it.kind == "table" && (activeTableId == null || it.id == activeTableId) }
                    val isZh = java.util.Locale.getDefault().language.startsWith("zh")
                    val isRow = activeTableIsRow
                    val axisIdx = activeTableAxisIndex
                    val deleteLabel = if (isZh) {
                        if (isRow) "删除 1 行" else "删除 1 列"
                    } else {
                        if (isRow) "Delete 1 Row" else "Delete 1 Column"
                    }
                    val addLabel = if (isZh) {
                        if (isRow) "添加行" else "添加列"
                    } else {
                        if (isRow) "Add Row" else "Add Column"
                    }
                    val formatLabel = if (isZh) "格式" else "Format"
                    val boldLabel = if (isZh) "粗体" else "Bold"
                    val italicLabel = if (isZh) "斜体" else "Italic"
                    val underlineLabel = if (isZh) "下划线" else "Underline"
                    val strikeLabel = if (isZh) "删除线" else "Strikethrough"
                    val copyLabel = if (isZh) "拷贝" else "Copy"
                    val cutLabel = if (isZh) "剪切" else "Cut"
                    val pasteLabel = if (isZh) "粘贴" else "Paste"

                    fun applyTableGrid(updatedGrid: List<List<String>>) {
                        val t = activeTable ?: return
                        val updated = t.copy(tableRows = updatedGrid)
                        val nextAtts = attachments.map { if (it.id == t.id) updated else it }
                        attachments = nextAtts
                        lastLocalEditAtMs = System.currentTimeMillis()
                        pushUndoSnapshot(text, spans, nextAtts)
                        if (t.id.startsWith("table-") && onUpsertLocalTable != null) {
                            onUpsertLocalTable(updated, null, null)
                        } else {
                            commitEdit(text, spans, nextAtts, pushUndo = false)
                        }
                    }

                    fun selectedSliceText(): String {
                        val t = activeTable ?: return ""
                        val grid = NoteTableController.normalizedGrid(t)
                        return if (isRow) {
                            grid.getOrNull(axisIdx)?.joinToString("\t").orEmpty()
                        } else {
                            grid.mapNotNull { it.getOrNull(axisIdx) }.joinToString("\n")
                        }
                    }

                    fun toggleSliceFormat(bit: Int) {
                        val t = activeTable ?: return
                        val tid = resolveTableId(t.id)
                        val grid = NoteTableController.normalizedGrid(t)
                        val targets = if (isRow) {
                            val row = grid.getOrNull(axisIdx) ?: return
                            row.indices.map { c -> axisIdx to c }
                        } else {
                            grid.indices.map { r -> r to axisIdx }
                        }
                        val allHave = targets.isNotEmpty() && targets.all { (r, c) ->
                            ((tableCellFormatBits["$tid:$r:$c"] ?: 0) and bit) != 0
                        }
                        val turnOn = !allHave
                        targets.forEach { (r, c) ->
                            val key = "$tid:$r:$c"
                            val cur = tableCellFormatBits[key] ?: 0
                            val next = if (turnOn) cur or bit else cur and bit.inv()
                            tableCellFormatBits[key] = next
                        }
                        val targetSet = targets.toSet()
                        val otherRuns = tableCellFormatRuns[tid].orEmpty().filterNot { (it.row to it.col) in targetSet }
                        val optimistic = targets.mapNotNull { (r, c) ->
                            val bits = tableCellFormatBits["$tid:$r:$c"] ?: 0
                            val cellLen = grid.getOrNull(r)?.getOrNull(c)?.length ?: 0
                            if (bits != 0 && cellLen > 0) {
                                com.moss.notes.data.NotesRepository.TableCellFormatRun(r, c, 0, cellLen, bits)
                            } else {
                                null
                            }
                        }
                        tableCellFormatRuns[tid] = otherRuns + optimistic
                        tableFormatVersion++
                        lastTableFormatEditAtMs = System.currentTimeMillis()
                        lastLocalEditAtMs = System.currentTimeMillis()
                        pushUndoSnapshot(text, spans, attachments)
                        android.util.Log.i("TableFormat", "toggle bit=$bit on=$turnOn tid=$tid isRow=$isRow axis=$axisIdx ver=$tableFormatVersion")
                        onSetTableSliceFormat?.invoke(t.id, isRow, axisIdx, bit, turnOn) { runs ->
                            applyTableFormatRuns(tid, runs)
                        }
                    }

                    fun sliceHasFormat(bit: Int): Boolean {
                        val _v = tableFormatVersion
                        val t = activeTable ?: return false
                        val tid = resolveTableId(t.id)
                        val grid = NoteTableController.normalizedGrid(t)
                        val targets = if (isRow) {
                            val row = grid.getOrNull(axisIdx) ?: return false
                            row.indices.map { c -> axisIdx to c }
                        } else {
                            grid.indices.map { r -> r to axisIdx }
                        }
                        return targets.isNotEmpty() && targets.all { (r, c) ->
                            ((tableCellFormatBits["$tid:$r:$c"] ?: 0) and bit) != 0
                        }
                    }

                    GlasmioCascadingMenu(
                        anchorBounds = tableMenuAnchor.bounds ?: Rect(260f, 920f, 360f, 980f),
                        items = listOf(
                            GlasmioCascadingMenuItem(deleteLabel, "rectangle.badge.minus", onClick = {
                                val t = activeTable ?: return@GlasmioCascadingMenuItem
                                pendingDeleteTableSlice = Triple(t, isRow, axisIdx)
                            }),
                            GlasmioCascadingMenuItem(addLabel, "rectangle.badge.plus", onClick = {
                                val t = activeTable ?: return@GlasmioCascadingMenuItem
                                val grid = NoteTableController.normalizedGrid(t)
                                shiftFormatBitsOnAdd(t.id, isRow, axisIdx)
                                val next = if (isRow) {
                                    val cols = grid.firstOrNull()?.size ?: 2
                                    val insertAt = (axisIdx + 1).coerceIn(0, grid.size)
                                    grid.toMutableList().apply { add(insertAt, List(cols) { "" }) }.toList()
                                } else {
                                    val cols = grid.firstOrNull()?.size ?: 2
                                    val insertAt = (axisIdx + 1).coerceIn(0, cols)
                                    grid.map { row ->
                                        row.toMutableList().apply { add(insertAt, "") }.toList()
                                    }
                                }
                                val updated = t.copy(tableRows = next)
                                val nextAtts = attachments.map { if (it.id == t.id) updated else it }
                                attachments = nextAtts
                                lastLocalEditAtMs = System.currentTimeMillis()
                                lastTableFormatEditAtMs = System.currentTimeMillis()
                                pushUndoSnapshot(text, spans, nextAtts)
                                if (onAddTableSlice != null) {
                                    onAddTableSlice(t.id, isRow, axisIdx)
                                } else if (t.id.startsWith("table-") && onUpsertLocalTable != null) {
                                    onUpsertLocalTable(updated, null, null)
                                } else {
                                    commitEdit(text, spans, nextAtts, pushUndo = false)
                                }
                            }),
                            GlasmioCascadingMenuItem(
                                title = formatLabel,
                                systemName = "textformat",
                                children = listOf(
                                    GlasmioCascadingMenuItem(boldLabel, "bold", checked = sliceHasFormat(1), dismissOnClick = false, onClick = {
                                        toggleSliceFormat(1)
                                    }),
                                    GlasmioCascadingMenuItem(italicLabel, "italic", checked = sliceHasFormat(2), dismissOnClick = false, onClick = {
                                        toggleSliceFormat(2)
                                    }),
                                    GlasmioCascadingMenuItem(underlineLabel, "underline", checked = sliceHasFormat(4), dismissOnClick = false, onClick = {
                                        toggleSliceFormat(4)
                                    }),
                                    GlasmioCascadingMenuItem(strikeLabel, "strikethrough", checked = sliceHasFormat(8), dismissOnClick = false, onClick = {
                                        toggleSliceFormat(8)
                                    }),
                                ),
                            ),
                            GlasmioCascadingMenuItem(copyLabel, "doc.on.doc", onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Table", selectedSliceText()))
                            }),
                            GlasmioCascadingMenuItem(cutLabel, "scissors", onClick = {
                                val t = activeTable ?: return@GlasmioCascadingMenuItem
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Table", selectedSliceText()))
                                val grid = NoteTableController.normalizedGrid(t)
                                if (isRow && axisIdx in grid.indices) {
                                    val next = grid.mapIndexed { r, row -> if (r == axisIdx) List(row.size) { "" } else row }
                                    applyTableGrid(next)
                                    val batch = next[axisIdx].indices.map { c -> Triple(axisIdx, c, "") }
                                    if (onUpdateTableCellsBatch != null && batch.isNotEmpty()) {
                                        onUpdateTableCellsBatch(t.id, batch)
                                    } else if (onUpdateTableCell != null) {
                                        batch.forEach { (r, c, v) -> onUpdateTableCell(t.id, r, c, v) }
                                    }
                                } else if (!isRow) {
                                    val next = grid.map { row -> row.mapIndexed { c, v -> if (c == axisIdx) "" else v } }
                                    applyTableGrid(next)
                                    val batch = next.indices.map { r -> Triple(r, axisIdx, "") }
                                    if (onUpdateTableCellsBatch != null && batch.isNotEmpty()) {
                                        onUpdateTableCellsBatch(t.id, batch)
                                    } else if (onUpdateTableCell != null) {
                                        batch.forEach { (r, c, v) -> onUpdateTableCell(t.id, r, c, v) }
                                    }
                                }
                            }),
                            GlasmioCascadingMenuItem(pasteLabel, "doc.on.clipboard", onClick = {
                                val t = activeTable ?: return@GlasmioCascadingMenuItem
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                if (clipText.isEmpty()) return@GlasmioCascadingMenuItem
                                val grid = NoteTableController.normalizedGrid(t)
                                if (isRow && axisIdx in grid.indices) {
                                    val values = clipText.split("\t", "\n")
                                    val next = grid.mapIndexed { r, row ->
                                        if (r == axisIdx) row.mapIndexed { c, old -> values.getOrElse(c) { old } } else row
                                    }
                                    applyTableGrid(next)
                                    val batch = next[axisIdx].indices.map { c -> Triple(axisIdx, c, next[axisIdx][c]) }
                                    if (onUpdateTableCellsBatch != null && batch.isNotEmpty()) {
                                        onUpdateTableCellsBatch(t.id, batch)
                                    } else if (onUpdateTableCell != null) {
                                        batch.forEach { (r, c, v) -> onUpdateTableCell(t.id, r, c, v) }
                                    }
                                } else if (!isRow) {
                                    val values = clipText.split("\n", "\t")
                                    val next = grid.mapIndexed { r, row ->
                                        row.mapIndexed { c, old -> if (c == axisIdx) values.getOrElse(r) { old } else old }
                                    }
                                    applyTableGrid(next)
                                    val batch = next.indices.map { r -> Triple(r, axisIdx, next[r][axisIdx]) }
                                    if (onUpdateTableCellsBatch != null && batch.isNotEmpty()) {
                                        onUpdateTableCellsBatch(t.id, batch)
                                    } else if (onUpdateTableCell != null) {
                                        batch.forEach { (r, c, v) -> onUpdateTableCell(t.id, r, c, v) }
                                    }
                                }
                            }),
                        ),
                        title = stringResource(R.string.editor_table_actions),
                        expandedDescription = stringResource(R.string.action_expanded),
                        collapsedDescription = stringResource(R.string.action_collapsed),
                        onDismiss = { showTableMenu = false },
                        menuAnchorState = tableMenuAnchor,
                        useAccentIcons = false,
                        popupFocusable = false,
                        morphFromAnchor = tableMenuAnchor.bounds != null,
                        expandFromAnchor = Alignment.Start,
                    )
                }

                // Floating 5-color Liquid Glass highlight menu matching iOS 26 Apple Notes
                if (showHighlightMenu) {
                    val activeHighlightAnchor = if (showFormatPanel) formatHighlightAnchor else highlightAnchor
                    val colorOptions = listOf(
                        Triple(5, stringResource(R.string.editor_color_blue), NotesPalette.HighlightBlue),
                        Triple(4, stringResource(R.string.editor_color_mint), NotesPalette.HighlightMint),
                        Triple(3, stringResource(R.string.editor_color_orange), NotesPalette.HighlightOrange),
                        Triple(2, stringResource(R.string.editor_color_pink), NotesPalette.HighlightPink),
                        Triple(1, stringResource(R.string.editor_color_purple), NotesPalette.HighlightPurple),
                    )
                    GlasmioCascadingMenu(
                        anchorBounds = activeHighlightAnchor.bounds,
                        items = colorOptions.map { (id, label, dotColor) ->
                            GlasmioCascadingMenuItem(
                                title = label,
                                icon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier.size(16.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (highlightColor == id) {
                                                SfIcon(
                                                    "checkmark",
                                                    null,
                                                    tint = colors.content,
                                                    modifier = Modifier.size(13.dp),
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(dotColor),
                                        )
                                    }
                                },
                                onClick = {
                                    highlightColor = id
                                    onSetHighlightColor(id)
                                    highlightActive = true
                                    if (isLiveMode) {
                                        if (fieldValue.selection.collapsed) {
                                            hasPendingTypingMarks = true
                                            pendingHighlightChanged = true
                                        } else {
                                            val next = RichSpanEngine.applyEmphasis(
                                                fieldValue.text,
                                                spans,
                                                fieldValue.selection.min,
                                                fieldValue.selection.max,
                                                id,
                                            )
                                            commitEdit(fieldValue.text, next)
                                        }
                                    }
                                },
                            )
                        },
                        title = stringResource(R.string.editor_highlight),
                        expandedDescription = stringResource(R.string.action_expanded),
                        collapsedDescription = stringResource(R.string.action_collapsed),
                        onDismiss = { showHighlightMenu = false },
                        menuAnchorState = activeHighlightAnchor,
                        useAccentIcons = false,
                        viewportBounds = imeSafeViewport,
                        forceBelowAnchor = false,
                        popupFocusable = false,
                        morphFromAnchor = activeHighlightAnchor.bounds != null,
                        expandFromAnchor = Alignment.End,
                    )
                }

                // 05/11-列表样式菜单 (morphs directly from list.bullet button)
                if (showListStyleMenu) {
                    GlasmioCascadingMenu(
                        anchorBounds = listStyleAnchor.bounds ?: Rect(820f, 1800f, 940f, 1900f),
                        items = listOf(
                            GlasmioCascadingMenuItem(stringResource(R.string.editor_list_bullet), "list.bullet", onClick = {
                                selectedStyle = 100
                                if (isLiveMode) applyParagraphStyle(100)
                            }),
                            GlasmioCascadingMenuItem(stringResource(R.string.editor_list_dash), "list.dash", onClick = {
                                selectedStyle = 101
                                if (isLiveMode) applyParagraphStyle(101)
                            }),
                            GlasmioCascadingMenuItem(stringResource(R.string.editor_list_number), "list.number", onClick = {
                                selectedStyle = 102
                                if (isLiveMode) applyParagraphStyle(102)
                            }),
                        ),
                        title = stringResource(R.string.editor_list_style),
                        expandedDescription = stringResource(R.string.action_expanded),
                        collapsedDescription = stringResource(R.string.action_collapsed),
                        onDismiss = { showListStyleMenu = false },
                        menuAnchorState = listStyleAnchor,
                        useAccentIcons = false,
                        viewportBounds = imeSafeViewport,
                        forceBelowAnchor = false,
                        popupFocusable = false,
                        morphFromAnchor = listStyleAnchor.bounds != null,
                        expandFromAnchor = Alignment.End,
                    )
                }

                // Inline drawing selection ••• / long-press menu matching IMG_5131.PNG
                if (drawingMoreMenuId != null) {
                    val targetId = drawingMoreMenuId!!
                    GlasmioCascadingMenu(
                        anchorBounds = drawingMoreAnchor.bounds,
                        items = buildList {
                            add(GlasmioCascadingMenuItem(stringResource(R.string.editor_edit_drawing), "pencil.tip.crop.circle", onClick = {
                                openDrawingEditor(targetId)
                            }))
                            add(GlasmioCascadingMenuItem(stringResource(R.string.action_cut), "scissors", separatorBefore = true, onClick = {
                                cutDrawing(targetId)
                            }))
                            add(GlasmioCascadingMenuItem(stringResource(R.string.action_copy), "doc.on.doc", onClick = {
                                copyDrawing(targetId)
                            }))
                            if (NoteDrawingClipboard.copiedDrawing != null) {
                                add(GlasmioCascadingMenuItem(stringResource(R.string.action_paste), "doc.on.clipboard", onClick = {
                                    pasteDrawing(afterTargetId = targetId)
                                }))
                            }
                            add(GlasmioCascadingMenuItem(stringResource(R.string.action_duplicate), "plus.square.on.square", onClick = {
                                duplicateDrawing(targetId)
                            }))
                            add(GlasmioCascadingMenuItem(stringResource(R.string.editor_insert_space_above), "arrow.up.arrow.down", separatorBefore = true, onClick = {
                                selectedDrawingId = null
                                updateDrawingSpacing(targetId, addAboveDp = 80)
                            }))
                            add(GlasmioCascadingMenuItem(stringResource(R.string.editor_insert_space_below), "arrow.up.arrow.down", onClick = {
                                selectedDrawingId = null
                                updateDrawingSpacing(targetId, addBelowDp = 80)
                            }))
                            add(GlasmioCascadingMenuItem(stringResource(R.string.action_delete), "trash", destructive = true, separatorBefore = true, onClick = {
                                pendingDeleteDrawingId = targetId
                            }))
                        },
                        title = stringResource(R.string.editor_drawing_actions),
                        expandedDescription = stringResource(R.string.action_expanded),
                        collapsedDescription = stringResource(R.string.action_collapsed),
                        onDismiss = { drawingMoreMenuId = null },
                        menuAnchorState = drawingMoreAnchor,
                        useAccentIcons = false,
                        morphFromAnchor = drawingMoreAnchor.bounds != null,
                        expandFromAnchor = Alignment.CenterHorizontally,
                    )
                }

                // 04/06-通话录音卡片-长按菜单 (native Liquid Glass GlasmioCascadingMenu)
                if (recordingMenuId != null) {
                    val targetId = recordingMenuId
                    val targetAtt = attachments.firstOrNull { it.id == targetId }
                    GlasmioCascadingMenu(
                        anchorBounds = recordingMenuAnchor.bounds ?: Rect(100f, 680f, 800f, 860f),
                        items = listOf(
                            GlasmioCascadingMenuItem(stringResource(R.string.action_rename), "pencil", onClick = {
                                if (targetAtt != null) renamingAttachment = targetAtt
                            }),
                            GlasmioCascadingMenuItem(stringResource(R.string.action_copy), "doc.on.doc", separatorBefore = true, onClick = {
                                if (targetAtt != null) NoteAttachmentFileOps.copyAttachmentToClipboard(context, targetAtt)
                            }),
                            GlasmioCascadingMenuItem(stringResource(R.string.editor_save_audio_files), "folder", onClick = {
                                if (targetAtt != null) launchSaveToFiles(targetAtt)
                            }),
                            GlasmioCascadingMenuItem(stringResource(R.string.editor_share_audio), "square.and.arrow.up", onClick = {
                                scope.launch {
                                    val target = targetAtt ?: return@launch
                                    val path = NoteAttachmentFileOps.ensurePlayableAudioPath(context, target).getOrNull()
                                    val shareIntent = path?.let {
                                        NoteAttachmentFileOps.createShareAttachmentIntent(context, target.copy(localPath = it))
                                    }
                                    if (shareIntent != null) context.startActivity(shareIntent) else onShare()
                                }
                            }),
                            GlasmioCascadingMenuItem(stringResource(R.string.action_delete), "trash", destructive = true, separatorBefore = true, onClick = {
                                if (targetAtt != null) pendingDeleteAttachment = targetAtt
                            }),
                        ),
                        title = stringResource(R.string.editor_recording_actions),
                        expandedDescription = stringResource(R.string.action_expanded),
                        collapsedDescription = stringResource(R.string.action_collapsed),
                        onDismiss = { recordingMenuId = null },
                        menuAnchorState = recordingMenuAnchor,
                        useAccentIcons = false,
                        morphFromAnchor = false,
                        expandFromAnchor = Alignment.Start,
                    )
                }

                // Full-screen blurred scrim + lifted attachment preview + Liquid Glass menu matching screenshots 3 & 6
                if (activeAttachmentMenuId != null) {
                    val targetAtt = attachments.firstOrNull { it.id == activeAttachmentMenuId }
                    if (targetAtt != null) {
                        val currentCardSize = cardSizeFor(targetAtt)
                        val isImage = targetAtt.kind == "image"
                        val isDoc = targetAtt.kind == "document" || targetAtt.kind == "scan"
                        val isVideo = targetAtt.kind == "video"
                        val isAudio = targetAtt.kind == "audio"
                        val isLink = targetAtt.kind == "website" || targetAtt.kind == "link"
                        val viewAsSubmenu = AttachmentCardSize.entries.map { sz ->
                            AttachmentMenuAction(
                                title = sz.localizedLabel(),
                                systemName = if (currentCardSize == sz) "checkmark" else null,
                                onClick = { onSetAttachmentCardSize?.invoke(targetAtt.id, sz) },
                            )
                        }
                        val sizeText = NoteAttachmentFileOps.formatFileSize(targetAtt.sizeBytes)
                        val menuHeader = when {
                            isDoc -> listOfNotNull(context.getString(R.string.attach_pdf_document), sizeText).joinToString(" · ")
                            isImage -> null
                            isLink -> targetAtt.url ?: context.getString(R.string.attach_website_label)
                            targetAtt.kind == "video" -> listOfNotNull(context.getString(R.string.attach_video_label), sizeText).joinToString(" · ")
                            isAudio -> {
                                val d = targetAtt.durationSeconds ?: 0
                                val durText = if (d > 0) String.format("%d:%02d", d / 60, d % 60) else null
                                listOfNotNull(context.getString(R.string.folder_call_recordings), durText, sizeText).joinToString(" · ")
                            }
                            else -> listOfNotNull(context.getString(R.string.attach_file_label), sizeText).joinToString(" · ")
                        }
                        val menuActions = if (isImage) {
                            // Exact match to screenshot 6: 拷贝 / 共享 / 显示为 (小/中/大) / 删除
                            listOf(
                                AttachmentMenuAction(
                                    title = stringResource(R.string.action_copy),
                                    systemName = "doc.on.doc",
                                    onClick = {
                                        scope.launch {
                                            val path = NoteAttachmentFileOps.ensureDisplayableImagePath(context, targetAtt).getOrNull()
                                            if (path != null) {
                                                NoteAttachmentFileOps.copyAttachmentToClipboard(context, targetAtt.copy(localPath = path))
                                            }
                                        }
                                    },
                                ),
                                AttachmentMenuAction(
                                    title = stringResource(R.string.action_share),
                                    systemName = "square.and.arrow.up",
                                    onClick = {
                                        scope.launch {
                                            val path = NoteAttachmentFileOps.ensureDisplayableImagePath(context, targetAtt).getOrNull()
                                            val intent = path?.let {
                                                NoteAttachmentFileOps.createShareAttachmentIntent(context, targetAtt.copy(localPath = it))
                                            }
                                            if (intent != null) context.startActivity(intent)
                                        }
                                    },
                                ),
                                AttachmentMenuAction(
                                    title = stringResource(R.string.attach_view_as),
                                    subtitle = currentCardSize.localizedLabel(),
                                    systemName = "square.grid.2x2",
                                    submenu = viewAsSubmenu,
                                ),
                                AttachmentMenuAction(
                                    title = stringResource(R.string.action_delete),
                                    systemName = "trash",
                                    destructive = true,
                                    separatorBefore = true,
                                    onClick = { pendingDeleteAttachment = targetAtt },
                                ),
                            )
                        } else {
                            // Exact match to screenshot 3: 快速查看 / 共享 / 保存到“文件” / 打印 / 显示为 / 拷贝 / 重新命名 / 删除
                            buildList {
                                add(
                                    AttachmentMenuAction(
                                        title = if (isDoc || isVideo) stringResource(R.string.attach_quick_look) else stringResource(R.string.attach_open_external),
                                        systemName = if (isVideo) "play.fill" else "eye",
                                        onClick = {
                                            if (isLink) {
                                                targetAtt.url?.let { u ->
                                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }
                                                }
                                                return@AttachmentMenuAction
                                            }
                                            scope.launch {
                                                val path = NoteAttachmentFileOps.ensureDocumentFilePath(context, targetAtt).getOrNull()
                                                    ?: return@launch
                                                val ready = targetAtt.copy(localPath = path)
                                                when {
                                                    isDoc -> quickLookPdf = ready to path
                                                    isVideo -> quickLookVideo = ready to path
                                                    else -> NoteAttachmentFileOps.openAttachmentExternally(context, ready)
                                                }
                                            }
                                        },
                                    ),
                                )
                                add(
                                    AttachmentMenuAction(
                                        title = stringResource(R.string.action_share),
                                        systemName = "square.and.arrow.up",
                                        onClick = {
                                            if (isLink) {
                                                val shareUrl = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, targetAtt.url.orEmpty())
                                                }
                                                context.startActivity(Intent.createChooser(shareUrl, targetAtt.title ?: targetAtt.name))
                                                return@AttachmentMenuAction
                                            }
                                            scope.launch {
                                                val path = NoteAttachmentFileOps.ensureDocumentFilePath(context, targetAtt).getOrNull() ?: return@launch
                                                NoteAttachmentFileOps.createShareAttachmentIntent(context, targetAtt.copy(localPath = path))
                                                    ?.let { context.startActivity(it) }
                                            }
                                        },
                                    ),
                                )
                                if (!isLink) {
                                    add(
                                        AttachmentMenuAction(
                                            title = stringResource(R.string.attach_save_to_files),
                                            systemName = "folder",
                                            onClick = { launchSaveToFiles(targetAtt) },
                                        ),
                                    )
                                }
                                if (isDoc) {
                                    add(
                                        AttachmentMenuAction(
                                            title = stringResource(R.string.attach_print),
                                            systemName = "printer",
                                            onClick = {
                                                scope.launch {
                                                    val path = NoteAttachmentFileOps.ensureDocumentFilePath(context, targetAtt).getOrNull() ?: return@launch
                                                    NoteAttachmentFileOps.printAttachment(context, targetAtt.copy(localPath = path))
                                                }
                                            },
                                        ),
                                    )
                                }
                                if (isDoc || isVideo) {
                                    add(
                                        AttachmentMenuAction(
                                            title = stringResource(R.string.attach_view_as),
                                            subtitle = currentCardSize.localizedLabel(),
                                            systemName = "square.grid.2x2",
                                            separatorBefore = true,
                                            submenu = viewAsSubmenu,
                                        ),
                                    )
                                }
                                add(
                                    AttachmentMenuAction(
                                        title = stringResource(R.string.action_copy),
                                        systemName = "doc.on.doc",
                                        separatorBefore = !isDoc,
                                        onClick = {
                                            if (isLink) {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(ClipData.newPlainText(targetAtt.title ?: targetAtt.name, targetAtt.url.orEmpty()))
                                                return@AttachmentMenuAction
                                            }
                                            scope.launch {
                                                val path = NoteAttachmentFileOps.ensureDocumentFilePath(context, targetAtt).getOrNull() ?: return@launch
                                                NoteAttachmentFileOps.copyAttachmentToClipboard(context, targetAtt.copy(localPath = path))
                                            }
                                        },
                                    ),
                                )
                                add(
                                    AttachmentMenuAction(
                                        title = stringResource(R.string.action_rename),
                                        systemName = "pencil",
                                        onClick = { renamingAttachment = targetAtt },
                                    ),
                                )
                                if (attachmentDragController != null) {
                                    add(
                                        AttachmentMenuAction(
                                            title = "拖到其他备忘录",
                                            systemName = "arrow.up.right.square",
                                            onClick = {
                                                attachmentDragController.startDrag(
                                                    attachment = targetAtt,
                                                    sourceNoteGuid = note.guid,
                                                    pointerWindowOffset = Offset.Zero,
                                                    floatingCarry = true,
                                                )
                                            },
                                        ),
                                    )
                                }
                                add(
                                    AttachmentMenuAction(
                                        title = stringResource(R.string.action_delete),
                                        systemName = "trash",
                                        destructive = true,
                                        separatorBefore = true,
                                        onClick = { pendingDeleteAttachment = targetAtt },
                                    ),
                                )
                            }
                        }
                        AttachmentContextMenuOverlay(
                            attachment = targetAtt,
                            headerCaption = menuHeader,
                            actions = menuActions,
                            onDismiss = { activeAttachmentMenuId = null },
                            modifier = Modifier.zIndex(30f).pointerInput(targetAtt.id, attachmentDragController) {
                                if (attachmentDragController == null) return@pointerInput
                                detectDragGestures(
                                    onDragStart = { startPos ->
                                        activeAttachmentMenuId = null
                                        attachmentDragController.startDrag(
                                            attachment = targetAtt,
                                            sourceNoteGuid = note.guid,
                                            pointerWindowOffset = startPos,
                                            floatingCarry = false,
                                        )
                                        updateAttachmentDragCursor(startPos, targetAtt.id)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val pos = change.position
                                        attachmentDragController.updatePointer(pos)
                                        updateAttachmentDragCursor(pos, targetAtt.id)
                                    },
                                    onDragEnd = {
                                        if (attachmentDragController.activeDrag?.isFloatingCarry != true) {
                                            commitAttachmentReorder(targetAtt.id)
                                        }
                                    },
                                    onDragCancel = {
                                        if (attachmentDragController.activeDrag?.isFloatingCarry != true) {
                                            attachmentDragController.clear()
                                        }
                                    },
                                )
                            },
                        )
                    }
                }

                // Locked note full-screen gate (Skykeep iCloud password unlock OR local device PIN/biometric)
                if (note.locked && !sessionUnlocked) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(25f)
                            .background(if (colors.isDark) Color.Black else Color.White)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {},
                            ),
                    ) {
                        // Keep top-left Back button always accessible above the lock gate
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(top = statusTop + 8.dp, start = 16.dp),
                        ) {
                            NotesCircularGlassButton(onClick = onBack, size = 44.dp) {
                                SfIcon("chevron.left", stringResource(R.string.action_back), tint = colors.content, modifier = Modifier.size(20.dp))
                            }
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .fillMaxWidth()
                                .padding(horizontal = 32.dp),
                        ) {
                            // Giant soft-gray Apple Notes padlock + bottom-right Touch ID badge (matching 95BD4162.png)
                            Box(
                                modifier = Modifier.size(width = 148.dp, height = 160.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                val lockFillColor = if (colors.isDark) Color(0xFF2C2C2E) else Color(0xFFE4E4E7)
                                androidx.compose.foundation.Canvas(
                                    modifier = Modifier.size(width = 116.dp, height = 144.dp),
                                ) {
                                    val w = size.width
                                    val h = size.height
                                    val shackleStroke = w * 0.135f
                                    val shackleOuterW = w * 0.64f
                                    val shackleLeft = (w - shackleOuterW) / 2f + shackleStroke / 2f
                                    val shackleRight = (w + shackleOuterW) / 2f - shackleStroke / 2f
                                    val shackleArcW = shackleRight - shackleLeft
                                    val bodyTop = h * 0.42f
                                    val shacklePath = androidx.compose.ui.graphics.Path().apply {
                                        moveTo(shackleLeft, bodyTop + shackleStroke * 0.4f)
                                        lineTo(shackleLeft, shackleStroke / 2f + shackleArcW / 2f)
                                        arcTo(
                                            rect = androidx.compose.ui.geometry.Rect(
                                                left = shackleLeft,
                                                top = shackleStroke / 2f,
                                                right = shackleRight,
                                                bottom = shackleStroke / 2f + shackleArcW,
                                            ),
                                            startAngleDegrees = 180f,
                                            sweepAngleDegrees = 180f,
                                            forceMoveTo = false,
                                        )
                                        lineTo(shackleRight, bodyTop + shackleStroke * 0.4f)
                                    }
                                    drawPath(
                                        path = shacklePath,
                                        color = lockFillColor,
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                                            width = shackleStroke,
                                            cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                        ),
                                    )
                                    drawRoundRect(
                                        color = lockFillColor,
                                        topLeft = androidx.compose.ui.geometry.Offset(0f, bodyTop),
                                        size = androidx.compose.ui.geometry.Size(w, h - bodyTop),
                                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.18f, w * 0.18f),
                                    )
                                }
                                if (!isICloudLocked) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .offset(x = (-2).dp, y = (-2).dp)
                                            .size(62.dp)
                                            .shadow(
                                                elevation = 10.dp,
                                                shape = CircleShape,
                                                ambientColor = Color(0x28000000),
                                                spotColor = Color(0x28000000),
                                            )
                                            .clip(CircleShape)
                                            .background(if (colors.isDark) Color(0xFF1C1C1E) else Color.White),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        androidx.compose.material3.Icon(
                                            imageVector = Icons.Rounded.Fingerprint,
                                            contentDescription = null,
                                            tint = Color(0xFFFF2D55),
                                            modifier = Modifier.size(40.dp),
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "此备忘录已锁定",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.content,
                            )
                            if (isICloudLocked) {
                                val hint = when (val st = icloudUnlockState) {
                                    is com.moss.notes.data.NoteUnlockState.Locked -> st.hint
                                    is com.moss.notes.data.NoteUnlockState.WrongPassword -> st.hint
                                    else -> null
                                }
                                Text(
                                    text = "输入 iCloud 备忘录密码以查看内容",
                                    fontSize = 14.sp,
                                    color = colors.secondaryContent,
                                )
                                if (!hint.isNullOrBlank()) {
                                    Text(
                                        text = "密码提示：$hint",
                                        fontSize = 13.sp,
                                        color = colors.secondaryContent,
                                    )
                                }
                                when (val st = icloudUnlockState) {
                                    is com.moss.notes.data.NoteUnlockState.WrongPassword -> {
                                        Text(
                                            text = "密码不正确，请重试",
                                            fontSize = 13.sp,
                                            color = NotesPalette.DestructiveRed,
                                        )
                                    }
                                    is com.moss.notes.data.NoteUnlockState.Failed -> {
                                        val friendlyMsg = if (st.message.contains("locked in a way", ignoreCase = true)) {
                                            "此备忘录使用了 Apple 设备密码加密，仅支持在 Apple 设备上解锁，或改为自定义密码锁定后在此查看。"
                                        } else st.message
                                        Text(
                                            text = friendlyMsg,
                                            fontSize = 13.sp,
                                            color = NotesPalette.DestructiveRed,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                    else -> Unit
                                }
                                Spacer(Modifier.height(2.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp)
                                        .clip(Capsule())
                                        .background(if (colors.isDark) Color(0xFF1C1C1E) else Color(0xFFF2F2F7))
                                        .padding(horizontal = 18.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (icloudPassword.isEmpty()) {
                                        Text("输入密码", color = colors.secondaryContent, fontSize = 16.sp)
                                    }
                                    BasicTextField(
                                        value = icloudPassword,
                                        onValueChange = { icloudPassword = it },
                                        singleLine = true,
                                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                        textStyle = TextStyle(color = colors.content, fontSize = 16.sp),
                                        cursorBrush = SolidColor(NotesPalette.Yellow),
                                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                            imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                                        ),
                                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                                            onDone = { submitICloudPassword() },
                                        ),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                GlassSurface(
                                    style = GlassSurfaceStyle.Navigation,
                                    shape = Capsule(),
                                    navigationSurfaceColor = NotesPalette.Yellow,
                                    onClick = { submitICloudPassword() },
                                    modifier = Modifier.height(44.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .background(NotesPalette.Yellow.copy(alpha = 0.86f))
                                            .padding(horizontal = 28.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (icloudUnlocking) {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        } else {
                                            Text(
                                                text = "解锁",
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White,
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = "验证设备密码或生物识别以查看内容",
                                    fontSize = 14.sp,
                                    color = colors.secondaryContent,
                                )
                                Spacer(Modifier.height(4.dp))
                                GlassSurface(
                                    style = GlassSurfaceStyle.Navigation,
                                    shape = Capsule(),
                                    navigationSurfaceColor = NotesPalette.Yellow,
                                    onClick = {
                                        authenticateAndRun("解锁备忘录", "验证身份以查看此备忘录") {
                                            sessionUnlocked = true
                                        }
                                    },
                                    modifier = Modifier.height(44.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .background(NotesPalette.Yellow.copy(alpha = 0.86f))
                                            .padding(horizontal = 28.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "查看备忘录",
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Unified iOS 26 Liquid Glass info alert (replaces all native Android Toasts)
                GlasmioAlertDialog(
                    visible = detailInfoAlert != null,
                    title = detailInfoAlert?.first.orEmpty(),
                    message = detailInfoAlert?.second.orEmpty(),
                    buttons = listOf(
                        GlasmioAlertButtonSpec(
                            label = "好",
                            role = GlasmioAlertButtonRole.Cancel,
                            onClick = { detailInfoAlert = null },
                        ),
                    ),
                    buttonLayout = GlasmioAlertButtonLayout.Stacked,
                    onDismissRequest = { detailInfoAlert = null },
                )

                // Uploading progress pill
                AnimatedVisibility(
                    visible = uploadingAttachment,
                    enter = fadeIn() + slideInVertically { -it },
                    exit = fadeOut() + slideOutVertically { -it },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = statusTop + 56.dp),
                ) {
                    GlassSurface(
                        style = GlassSurfaceStyle.Navigation,
                        shape = Capsule(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            androidx.compose.material3.CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = NotesPalette.Yellow,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = stringResource(R.string.attach_uploading),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.content,
                            )
                        }
                    }
                }

                // Live audio recording Liquid Glass bar
                AnimatedVisibility(
                    visible = isRecordingAudio,
                    enter = fadeIn() + slideInVertically { it },
                    exit = fadeOut() + slideOutVertically { it },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = navBottom + 78.dp, start = 20.dp, end = 20.dp),
                ) {
                    GlassSurface(
                        style = GlassSurfaceStyle.Navigation,
                        shape = Capsule(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(NotesPalette.DestructiveRed),
                            )
                            Text(
                                text = stringResource(R.string.attach_recording_title),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.content,
                            )
                            Text(
                                text = formatAudioMmSs(recordingElapsedSec * 1000),
                                fontSize = 14.sp,
                                color = colors.secondaryContent,
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (colors.isDark) Color(0xFF3A3A3C) else Color(0xFFE5E5EA))
                                    .clickable {
                                        audioRecorder.cancel()
                                        isRecordingAudio = false
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                SfIcon("xmark", stringResource(R.string.action_cancel), tint = colors.content, modifier = Modifier.size(15.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(NotesPalette.Yellow)
                                    .clickable {
                                        val saved = audioRecorder.stop()
                                        isRecordingAudio = false
                                        if (saved != null) dispatchImportedAttachment(saved)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                SfIcon("checkmark", stringResource(R.string.action_done), tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                // Quick Look & Rename Dialogs
                quickLookImage?.let { (att, path) ->
                    ImageQuickLookDialog(
                        attachment = att,
                        localPath = path,
                        onShare = {
                            NoteAttachmentFileOps.createShareAttachmentIntent(context, att.copy(localPath = path))
                                ?.let { context.startActivity(it) }
                        },
                        onPrint = {
                            NoteAttachmentFileOps.printAttachment(context, att.copy(localPath = path))
                        },
                        onDismiss = { quickLookImage = null },
                    )
                }
                quickLookPdf?.let { (att, path) ->
                    PdfQuickLookDialog(
                        attachment = att,
                        localPath = path,
                        onShare = {
                            NoteAttachmentFileOps.createShareAttachmentIntent(context, att.copy(localPath = path))
                                ?.let { context.startActivity(it) }
                        },
                        onPrint = {
                            NoteAttachmentFileOps.printAttachment(context, att.copy(localPath = path))
                        },
                        onOpenExternal = {
                            NoteAttachmentFileOps.openAttachmentExternally(context, att.copy(localPath = path))
                        },
                        onDismiss = { quickLookPdf = null },
                    )
                }

                quickLookVideo?.let { (att, path) ->
                    VideoQuickLookDialog(
                        attachment = att,
                        localPath = path,
                        onShare = {
                            NoteAttachmentFileOps.createShareAttachmentIntent(context, att.copy(localPath = path))
                                ?.let { context.startActivity(it) }
                        },
                        onOpenExternal = {
                            NoteAttachmentFileOps.openAttachmentExternally(context, att.copy(localPath = path))
                        },
                        onDismiss = { quickLookVideo = null },
                    )
                }

                val deletingSlice = pendingDeleteTableSlice
                if (deletingSlice != null) {
                    val (sliceTable, sliceIsRow, sliceIdx) = deletingSlice
                    val isZhDialog = java.util.Locale.getDefault().language.startsWith("zh")
                    val dTitle = if (isZhDialog) {
                        if (sliceIsRow) "删除这一行？" else "删除这一列？"
                    } else {
                        if (sliceIsRow) "Delete 1 Row?" else "Delete 1 Column?"
                    }
                    val dMsg = if (isZhDialog) {
                        if (sliceIsRow) "此操作将从表格中移除该行及其内容。" else "此操作将从表格中移除该列及其内容。"
                    } else {
                        if (sliceIsRow) "This will remove the selected row and its contents." else "This will remove the selected column and its contents."
                    }
                    GlasmioAlertDialog(
                        title = dTitle,
                        message = dMsg,
                        buttons = listOf(
                            GlasmioAlertButtonSpec(
                                label = stringResource(R.string.action_cancel),
                                role = GlasmioAlertButtonRole.Cancel,
                                onClick = { pendingDeleteTableSlice = null },
                            ),
                            GlasmioAlertButtonSpec(
                                label = stringResource(R.string.action_delete),
                                role = GlasmioAlertButtonRole.Destructive,
                                onClick = {
                                    val grid = NoteTableController.normalizedGrid(sliceTable)
                                    val cols = grid.firstOrNull()?.size ?: 0
                                    val deleteWholeTable = (sliceIsRow && grid.size <= 1) || (!sliceIsRow && cols <= 1)
                                    val nextAtts: List<NoteAttachmentModel>
                                    if (deleteWholeTable) {
                                        nextAtts = NoteTableController.deleteTable(attachments, sliceTable.id)
                                        attachments = nextAtts
                                        pushUndoSnapshot(text, spans, nextAtts)
                                        if (onDeleteCloudTable != null) {
                                            onDeleteCloudTable(sliceTable.id)
                                        } else if (sliceTable.id.startsWith("table-")) {
                                            onRemoveLocalTable?.invoke(sliceTable.id)
                                        } else {
                                            commitEdit(text, spans, nextAtts, pushUndo = false)
                                        }
                                    } else {
                                        shiftFormatBitsOnDelete(sliceTable.id, sliceIsRow, sliceIdx)
                                        val nextGrid = if (sliceIsRow) {
                                            grid.filterIndexed { i, _ -> i != sliceIdx }
                                        } else {
                                            grid.map { row -> row.filterIndexed { i, _ -> i != sliceIdx } }
                                        }
                                        val updated = sliceTable.copy(tableRows = nextGrid)
                                        nextAtts = attachments.map { if (it.id == sliceTable.id) updated else it }
                                        attachments = nextAtts
                                        lastTableFormatEditAtMs = System.currentTimeMillis()
                                        pushUndoSnapshot(text, spans, nextAtts)
                                        if (onDeleteTableSlice != null) {
                                            onDeleteTableSlice(sliceTable.id, sliceIsRow, sliceIdx)
                                        } else if (sliceTable.id.startsWith("table-")) {
                                            onUpsertLocalTable?.invoke(updated, null, null)
                                        } else {
                                            commitEdit(text, spans, nextAtts, pushUndo = false)
                                        }
                                    }
                                    lastLocalEditAtMs = System.currentTimeMillis()
                                    pendingDeleteTableSlice = null
                                },
                            ),
                        ),
                        buttonLayout = GlasmioAlertButtonLayout.SideBySide,
                        onDismissRequest = { pendingDeleteTableSlice = null },
                    )
                }

                if (confirmDeleteNote) {
                    GlasmioAlertDialog(
                        title = stringResource(R.string.confirm_delete_note_title),
                        message = stringResource(R.string.confirm_delete_note_message),
                        buttons = listOf(
                            GlasmioAlertButtonSpec(
                                label = stringResource(R.string.action_cancel),
                                role = GlasmioAlertButtonRole.Cancel,
                                onClick = { confirmDeleteNote = false },
                            ),
                            GlasmioAlertButtonSpec(
                                label = stringResource(R.string.action_delete),
                                role = GlasmioAlertButtonRole.Destructive,
                                onClick = {
                                    confirmDeleteNote = false
                                    onDelete()
                                },
                            ),
                        ),
                        buttonLayout = GlasmioAlertButtonLayout.SideBySide,
                        onDismissRequest = { confirmDeleteNote = false },
                    )
                }

                val deletingAtt = pendingDeleteAttachment
                if (deletingAtt != null) {
                    GlasmioAlertDialog(
                        title = stringResource(R.string.confirm_delete_attachment_title),
                        message = stringResource(R.string.confirm_delete_attachment_message),
                        buttons = listOf(
                            GlasmioAlertButtonSpec(
                                label = stringResource(R.string.action_cancel),
                                role = GlasmioAlertButtonRole.Cancel,
                                onClick = { pendingDeleteAttachment = null },
                            ),
                            GlasmioAlertButtonSpec(
                                label = stringResource(R.string.action_delete),
                                role = GlasmioAlertButtonRole.Destructive,
                                onClick = {
                                    attachments = attachments.filterNot { it.id == deletingAtt.id }
                                    onRemoveAttachment?.invoke(deletingAtt.id)
                                    pendingDeleteAttachment = null
                                },
                            ),
                        ),
                        buttonLayout = GlasmioAlertButtonLayout.SideBySide,
                        onDismissRequest = { pendingDeleteAttachment = null },
                    )
                }

                val deletingDrawId = pendingDeleteDrawingId
                if (deletingDrawId != null) {
                    GlasmioAlertDialog(
                        title = stringResource(R.string.confirm_delete_drawing_title),
                        message = stringResource(R.string.confirm_delete_drawing_message),
                        buttons = listOf(
                            GlasmioAlertButtonSpec(
                                label = stringResource(R.string.action_cancel),
                                role = GlasmioAlertButtonRole.Cancel,
                                onClick = { pendingDeleteDrawingId = null },
                            ),
                            GlasmioAlertButtonSpec(
                                label = stringResource(R.string.action_delete),
                                role = GlasmioAlertButtonRole.Destructive,
                                onClick = {
                                    deleteDrawing(deletingDrawId)
                                    pendingDeleteDrawingId = null
                                },
                            ),
                        ),
                        buttonLayout = GlasmioAlertButtonLayout.SideBySide,
                        onDismissRequest = { pendingDeleteDrawingId = null },
                    )
                }
                renamingAttachment?.let { target ->
                    NoteAttachmentRenameDialog(
                        initialName = target.title ?: target.name,
                        onConfirm = { newName ->
                            attachments = NoteAttachmentFileOps.renameAttachment(attachments, target.id, newName)
                            onRenameAttachment?.invoke(target.id, newName)
                            renamingAttachment = null
                        },
                        onDismiss = { renamingAttachment = null },
                    )
                }

                // 05/09-添加链接弹窗
                if (showAddLink) {
                    NoteAddLinkSheet(
                        onDismiss = { showAddLink = false },
                        onConfirm = { url, label ->
                            val insertText = if (label.isNotBlank()) label else url
                            val start = fieldValue.text.length + (if (fieldValue.text.isEmpty() || fieldValue.text.endsWith("\n")) 0 else 1)
                            val sep = if (fieldValue.text.isEmpty() || fieldValue.text.endsWith("\n")) "" else " "
                            val next = fieldValue.text + sep + insertText
                            val adjusted = RichSpanEngine.adjustSpansForTextEdit(fieldValue.text, next, spans)
                            val linked = RichSpanEngine.applyLink(next, adjusted, start, start + insertText.length, url)
                            fieldValue = TextFieldValue(next, TextRange(next.length))
                            commitEdit(next, linked)
                            showAddLink = false
                        },
                        skipEnterAnimation = !isLiveMode,
                    )
                }
            }
        },
    )
}

@Composable
private fun NoteInlineTable(
    table: NoteAttachmentModel,
    showHandles: Boolean,
    editableCells: Boolean = false,
    moreMenuAnchor: GlasmioMenuAnchorState? = null,
    cellFormatBits: (row: Int, col: Int) -> Int = { _, _ -> 0 },
    cellFormatRuns: (row: Int, col: Int) -> List<com.moss.notes.data.NotesRepository.TableCellFormatRun> = { _, _ -> emptyList() },
    onCellFocusChange: (row: Int, col: Int, focused: Boolean) -> Unit = { _, _, _ -> },
    onCellChange: (row: Int, col: Int, value: String) -> Unit = { _, _, _ -> },
    onSwapRows: (rowA: Int, rowB: Int) -> Unit = { _, _ -> },
    onCommitMoveRow: (fromRow: Int, toRow: Int) -> Unit = { _, _ -> },
    onSwapColumns: (colA: Int, colB: Int) -> Unit = { _, _ -> },
    onCommitMoveColumn: (fromCol: Int, toCol: Int) -> Unit = { _, _ -> },
    onMoreClick: (isRow: Boolean, axisIndex: Int) -> Unit,
) {
    val rows = NoteTableController.normalizedGrid(table)
    val rowCount = rows.size
    val colCount = rows.firstOrNull()?.size ?: 0
    val tableColors = GlasmioTheme.colors
    val outerBorder = if (tableColors.isDark) Color(0xFF3A3A3C) else Color(0xFFC6C6C8)
    val cellBorder = outerBorder
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val density = LocalDensity.current

    var activeRow by remember(table.id) { mutableIntStateOf(0) }
    var activeCol by remember(table.id) { mutableIntStateOf(0) }
    var selectedRow by remember(table.id) { mutableStateOf<Int?>(null) }
    var selectedCol by remember(table.id) { mutableStateOf<Int?>(null) }
    var draggingRow by remember(table.id) { mutableStateOf<Int?>(null) }
    var draggingCol by remember(table.id) { mutableStateOf<Int?>(null) }
    var dragAnchorRow by remember(table.id) { mutableStateOf<Int?>(null) }
    var dragAnchorCol by remember(table.id) { mutableStateOf<Int?>(null) }
    var dragAccumPx by remember(table.id) { mutableFloatStateOf(0f) }
    var gridWidthPx by remember(table.id) { mutableFloatStateOf(0f) }

    val rowHeightDp = 34.dp
    val rowHeightPx = with(density) { rowHeightDp.toPx() }
    val handleGutterDp = 22.dp

    if (activeRow >= rowCount && rowCount > 0) activeRow = rowCount - 1
    if (activeCol >= colCount && colCount > 0) activeCol = colCount - 1
    if (selectedRow != null && selectedRow !in 0 until rowCount) selectedRow = null
    if (selectedCol != null && selectedCol !in 0 until colCount) selectedCol = null

    val latestRows by rememberUpdatedState(rows)
    val latestOnSwapRows by rememberUpdatedState(onSwapRows)
    val latestOnCommitMoveRow by rememberUpdatedState(onCommitMoveRow)
    val latestOnSwapColumns by rememberUpdatedState(onSwapColumns)
    val latestOnCommitMoveColumn by rememberUpdatedState(onCommitMoveColumn)
    val latestOnMoreClick by rememberUpdatedState(onMoreClick)

    Box(modifier = Modifier.fillMaxWidth()) {
        // Main table grid stays pinned at exact (0, 0)
        Column(modifier = Modifier.fillMaxWidth()) {
            rows.forEachIndexed { rIdx, row ->
                val isRowSelected = showHandles && selectedRow == rIdx
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(rowHeightDp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { size ->
                                    if (rIdx == 0) gridWidthPx = size.width.toFloat()
                                }
                                .drawBehind {
                                    val strokePx = 0.75.dp.toPx()
                                    val half = strokePx / 2f
                                    // Top border only on first row so adjacent rows never double up.
                                    if (rIdx == 0) {
                                        drawLine(
                                            color = outerBorder,
                                            start = Offset(0f, half),
                                            end = Offset(size.width, half),
                                            strokeWidth = strokePx,
                                        )
                                    }
                                    // Bottom border for every row.
                                    drawLine(
                                        color = outerBorder,
                                        start = Offset(0f, size.height - half),
                                        end = Offset(size.width, size.height - half),
                                        strokeWidth = strokePx,
                                    )
                                    // Left & right outer borders.
                                    drawLine(
                                        color = outerBorder,
                                        start = Offset(half, 0f),
                                        end = Offset(half, size.height),
                                        strokeWidth = strokePx,
                                    )
                                    drawLine(
                                        color = outerBorder,
                                        start = Offset(size.width - half, 0f),
                                        end = Offset(size.width - half, size.height),
                                        strokeWidth = strokePx,
                                    )
                                    // Internal vertical dividers drawn once per boundary.
                                    if (colCount > 1) {
                                        val colW = size.width / colCount.toFloat()
                                        for (div in 1 until colCount) {
                                            val x = colW * div
                                            drawLine(
                                                color = cellBorder,
                                                start = Offset(x, 0f),
                                                end = Offset(x, size.height),
                                                strokeWidth = strokePx,
                                            )
                                        }
                                    }
                                }
                                .then(
                                    if (isRowSelected) {
                                        Modifier
                                            .background(NotesPalette.Yellow.copy(alpha = 0.08f))
                                            .drawBehind {
                                                val s = 2.dp.toPx()
                                                val half = s / 2f
                                                val expand = 1.dp.toPx()
                                                drawRect(
                                                    color = NotesPalette.Yellow,
                                                    topLeft = Offset(0f, -expand + half),
                                                    size = androidx.compose.ui.geometry.Size(
                                                        size.width,
                                                        size.height + expand * 2f - s,
                                                    ),
                                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = s),
                                                )
                                            }
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                row.forEachIndexed { cIdx, cell ->
                                    val isColSelected = showHandles && selectedCol == cIdx
                                    val runs = cellFormatRuns(rIdx, cIdx)
                                    val fmtBits = cellFormatBits(rIdx, cIdx)
                                    val hasPartialRuns = runs.isNotEmpty()
                                    val cellDecorations = buildList {
                                        if (!hasPartialRuns && (fmtBits and 4) != 0) add(TextDecoration.Underline)
                                        if (!hasPartialRuns && (fmtBits and 8) != 0) add(TextDecoration.LineThrough)
                                    }
                                    val cellTextStyle = TextStyle(
                                        fontSize = 15.sp,
                                        color = GlasmioTheme.colors.content,
                                        fontWeight = if (!hasPartialRuns && (fmtBits and 1) != 0) FontWeight.Bold else FontWeight.Normal,
                                        fontStyle = if (!hasPartialRuns && (fmtBits and 2) != 0) FontStyle.Italic else FontStyle.Normal,
                                        textDecoration = when {
                                            cellDecorations.isEmpty() -> TextDecoration.None
                                            cellDecorations.size == 1 -> cellDecorations[0]
                                            else -> TextDecoration.combine(cellDecorations)
                                        },
                                    )
                                    val cellVisualTx = remember(runs, cell) {
                                        if (runs.isEmpty() || cell.isEmpty()) {
                                            androidx.compose.ui.text.input.VisualTransformation.None
                                        } else {
                                            androidx.compose.ui.text.input.VisualTransformation { input ->
                                                val b = AnnotatedString.Builder(input.text)
                                                runs.forEach { run ->
                                                    val s = run.start.coerceIn(0, input.text.length)
                                                    val e = (run.start + run.length).coerceIn(s, input.text.length)
                                                    if (e > s) {
                                                        val decs = buildList {
                                                            if ((run.bits and 4) != 0) add(TextDecoration.Underline)
                                                            if ((run.bits and 8) != 0) add(TextDecoration.LineThrough)
                                                        }
                                                        b.addStyle(
                                                            androidx.compose.ui.text.SpanStyle(
                                                                fontWeight = if ((run.bits and 1) != 0) FontWeight.Bold else FontWeight.Normal,
                                                                fontStyle = if ((run.bits and 2) != 0) FontStyle.Italic else FontStyle.Normal,
                                                                textDecoration = when {
                                                                    decs.isEmpty() -> TextDecoration.None
                                                                    decs.size == 1 -> decs[0]
                                                                    else -> TextDecoration.combine(decs)
                                                                },
                                                            ),
                                                            s,
                                                            e,
                                                        )
                                                    }
                                                }
                                                androidx.compose.ui.text.input.TransformedText(
                                                    b.toAnnotatedString(),
                                                    androidx.compose.ui.text.input.OffsetMapping.Identity,
                                                )
                                            }
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .then(
                                                if (isColSelected) {
                                                    Modifier
                                                        .background(NotesPalette.Yellow.copy(alpha = 0.08f))
                                                        .drawBehind {
                                                            val s = 2.dp.toPx()
                                                            val half = s / 2f
                                                            drawLine(
                                                                color = NotesPalette.Yellow,
                                                                start = Offset(half, 0f),
                                                                end = Offset(half, size.height),
                                                                strokeWidth = s,
                                                            )
                                                            drawLine(
                                                                color = NotesPalette.Yellow,
                                                                start = Offset(size.width - half, 0f),
                                                                end = Offset(size.width - half, size.height),
                                                                strokeWidth = s,
                                                            )
                                                            if (rIdx == 0) {
                                                                drawLine(
                                                                    color = NotesPalette.Yellow,
                                                                    start = Offset(0f, half),
                                                                    end = Offset(size.width, half),
                                                                    strokeWidth = s,
                                                                )
                                                            }
                                                            if (rIdx == rowCount - 1) {
                                                                drawLine(
                                                                    color = NotesPalette.Yellow,
                                                                    start = Offset(0f, size.height - half),
                                                                    end = Offset(size.width, size.height - half),
                                                                    strokeWidth = s,
                                                                )
                                                            }
                                                            // Yellow joint dots at internal row divider intersections
                                                            if (rIdx < rowCount - 1) {
                                                                val dotR = 3.5.dp.toPx()
                                                                drawCircle(
                                                                    color = NotesPalette.Yellow,
                                                                    radius = dotR,
                                                                    center = Offset(half, size.height),
                                                                )
                                                                drawCircle(
                                                                    color = NotesPalette.Yellow,
                                                                    radius = dotR,
                                                                    center = Offset(size.width - half, size.height),
                                                                )
                                                            }
                                                        }
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .padding(horizontal = 8.dp),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        if (editableCells) {
                                            BasicTextField(
                                                value = cell,
                                                onValueChange = { onCellChange(rIdx, cIdx, it) },
                                                singleLine = true,
                                                textStyle = cellTextStyle,
                                                visualTransformation = cellVisualTx,
                                                cursorBrush = SolidColor(NotesPalette.Yellow),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .onFocusChanged { focus ->
                                                        onCellFocusChange(rIdx, cIdx, focus.isFocused)
                                                        if (focus.isFocused) {
                                                            activeRow = rIdx
                                                            activeCol = cIdx
                                                            selectedRow = null
                                                            selectedCol = null
                                                        }
                                                    },
                                            )
                                        } else if (rIdx == 0 && cIdx == 0 && showHandles) {
                                            Box(
                                                modifier = Modifier
                                                    .width(2.dp)
                                                    .height(20.dp)
                                                    .background(NotesPalette.Yellow),
                                            )
                                        } else {
                                            Text(
                                                text = cellVisualTx.filter(AnnotatedString(cell)).text,
                                                style = cellTextStyle,
                                            )
                                        }
                                    }
                                }
                            }
                            // Yellow intersection dots on selected row border (IMG_5198 / IMG_5202)
                            if (isRowSelected && colCount > 1) {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    for (cIdx in 0 until colCount - 1) {
                                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .offset(x = 3.5.dp, y = (-3.5).dp)
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(NotesPalette.Yellow),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .offset(x = 3.5.dp, y = 3.5.dp)
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(NotesPalette.Yellow),
                                            )
                                        }
                                    }
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
            }
        }

        // Single persistent top column `...` handle (pointerInput stays anchored while visuals translate,
        // eliminating coordinate-jump feedback loops during column swaps with non-empty cells)
        if (showHandles && colCount > 0) {
            val shownCol = (selectedCol ?: activeCol).coerceIn(0, colCount - 1)
            val anchorCol = (dragAnchorCol ?: shownCol).coerceIn(0, colCount - 1)
            val isColSelected = selectedCol == shownCol
            val colWidthPx = if (gridWidthPx > 0f) gridWidthPx / colCount.toFloat() else 0f
            val anchorCenterX = if (colWidthPx > 0f) colWidthPx * (anchorCol + 0.5f) else 0f
            val visualShiftX = if (colWidthPx > 0f) colWidthPx * (shownCol - anchorCol) else 0f
            val handleWidthPx = with(density) { 40.dp.toPx() }
            val latestShownCol by rememberUpdatedState(shownCol)
            val latestIsColSelected by rememberUpdatedState(isColSelected)

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        androidx.compose.ui.unit.IntOffset(
                            x = (anchorCenterX - handleWidthPx / 2f).toInt(),
                            y = (-16).dp.roundToPx(),
                        )
                    }
                    .width(40.dp)
                    .height(20.dp)
                    .pointerInput(table.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                val startCol = latestShownCol
                                haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                selectedRow = null
                                selectedCol = startCol
                                activeCol = startCol
                                dragAnchorCol = startCol
                                draggingCol = startCol
                                dragAccumPx = 0f
                            },
                            onDragEnd = {
                                val start = dragAnchorCol
                                val end = draggingCol
                                draggingCol = null
                                dragAnchorCol = null
                                dragAccumPx = 0f
                                if (start != null && end != null && start != end) {
                                    latestOnCommitMoveColumn(start, end)
                                }
                            },
                            onDragCancel = {
                                draggingCol = null
                                dragAnchorCol = null
                                dragAccumPx = 0f
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val current = draggingCol ?: return@detectDragGesturesAfterLongPress
                                val cols = latestRows.firstOrNull()?.size ?: 0
                                if (cols <= 1 || gridWidthPx <= 0f) return@detectDragGesturesAfterLongPress
                                val cw = gridWidthPx / cols.toFloat()
                                dragAccumPx += dragAmount.x
                                val target = when {
                                    dragAccumPx >= cw * 0.5f && current < cols - 1 -> current + 1
                                    dragAccumPx <= -cw * 0.5f && current > 0 -> current - 1
                                    else -> null
                                }
                                if (target != null) {
                                    latestOnSwapColumns(current, target)
                                    haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                    draggingCol = target
                                    selectedCol = target
                                    activeCol = target
                                    dragAccumPx = 0f
                                }
                            },
                        )
                    }
                    .clickable {
                        val c = latestShownCol
                        if (latestIsColSelected) {
                            latestOnMoreClick(false, c)
                        } else {
                            selectedRow = null
                            selectedCol = c
                            activeCol = c
                        }
                    },
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(
                    modifier = Modifier
                        .graphicsLayer { translationX = visualShiftX }
                        .width(34.dp)
                        .height(16.dp)
                        .then(
                            if (moreMenuAnchor != null && isColSelected) {
                                Modifier.glasmioMenuAnchor(moreMenuAnchor)
                            } else {
                                Modifier
                            },
                        )
                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 0.dp, bottomEnd = 0.dp))
                        .background(if (isColSelected) NotesPalette.Yellow else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .size(3.5.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isColSelected) Color.White else tableColors.secondaryContent.copy(alpha = 0.85f),
                                    ),
                            )
                        }
                    }
                }
            }
        }

        // Single persistent left row `⋮` handle (pointerInput stays anchored while visuals translate,
        // eliminating coordinate-jump feedback loops during row swaps with non-empty cells)
        if (showHandles && rowCount > 0 && selectedCol == null) {
            val shownRow = (selectedRow ?: activeRow).coerceIn(0, rowCount - 1)
            val anchorRow = (dragAnchorRow ?: shownRow).coerceIn(0, rowCount - 1)
            val isRowSelected = selectedRow == shownRow
            val visualShiftY = (shownRow - anchorRow) * rowHeightPx
            val latestShownRow by rememberUpdatedState(shownRow)
            val latestIsRowSelected by rememberUpdatedState(isRowSelected)

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        androidx.compose.ui.unit.IntOffset(
                            x = (-24).dp.roundToPx(),
                            y = (rowHeightDp * anchorRow).roundToPx() - if (isRowSelected) 1.dp.roundToPx() else 0,
                        )
                    }
                    .width(24.dp)
                    .height(if (isRowSelected) rowHeightDp + 2.dp else rowHeightDp)
                    .pointerInput(table.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                val startRow = latestShownRow
                                haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                selectedCol = null
                                selectedRow = startRow
                                activeRow = startRow
                                dragAnchorRow = startRow
                                draggingRow = startRow
                                dragAccumPx = 0f
                            },
                            onDragEnd = {
                                val start = dragAnchorRow
                                val end = draggingRow
                                draggingRow = null
                                dragAnchorRow = null
                                dragAccumPx = 0f
                                if (start != null && end != null && start != end) {
                                    latestOnCommitMoveRow(start, end)
                                }
                            },
                            onDragCancel = {
                                draggingRow = null
                                dragAnchorRow = null
                                dragAccumPx = 0f
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val current = draggingRow ?: return@detectDragGesturesAfterLongPress
                                val rCount = latestRows.size
                                if (rCount <= 1 || rowHeightPx <= 0f) return@detectDragGesturesAfterLongPress
                                dragAccumPx += dragAmount.y
                                val target = when {
                                    dragAccumPx >= rowHeightPx * 0.5f && current < rCount - 1 -> current + 1
                                    dragAccumPx <= -rowHeightPx * 0.5f && current > 0 -> current - 1
                                    else -> null
                                }
                                if (target != null) {
                                    latestOnSwapRows(current, target)
                                    haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                    draggingRow = target
                                    selectedRow = target
                                    activeRow = target
                                    dragAccumPx = 0f
                                }
                            },
                        )
                    }
                    .clickable {
                        val r = latestShownRow
                        if (latestIsRowSelected) {
                            latestOnMoreClick(true, r)
                        } else {
                            selectedCol = null
                            selectedRow = r
                            activeRow = r
                        }
                    },
                contentAlignment = Alignment.CenterEnd,
            ) {
                Box(
                    modifier = Modifier
                        .graphicsLayer { translationY = visualShiftY }
                        .width(if (isRowSelected) 16.dp else 18.dp)
                        .fillMaxHeight()
                        .then(
                            if (moreMenuAnchor != null && isRowSelected) {
                                Modifier.glasmioMenuAnchor(moreMenuAnchor)
                            } else {
                                Modifier
                            },
                        )
                        .clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 0.dp, bottomEnd = 0.dp))
                        .background(if (isRowSelected) NotesPalette.Yellow else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .size(3.5.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isRowSelected) Color.White else tableColors.secondaryContent.copy(alpha = 0.85f),
                                    ),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Scans a decoded drawing bitmap on a stride grid to locate the tight normalized (0..1)
 * bounding box of actual ink strokes, ignoring empty background margins.
 */
/**
 * Recolors non-background ink pixels of a raster drawing PNG (e.g. iCloud PencilKit drawing)
 * while preserving anti-aliased edge intensity against the background.
 */
private fun recolorDrawingBitmapFile(
    context: android.content.Context,
    sourcePath: String,
    targetArgb: Int,
): String? = runCatching {
    val src = BitmapFactory.decodeFile(sourcePath) ?: return@runCatching null
    val w = src.width
    val h = src.height
    if (w <= 0 || h <= 0) {
        src.recycle()
        return@runCatching null
    }
    val out = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    src.recycle()

    val bgPixel = pixels[0]
    val bgA = android.graphics.Color.alpha(bgPixel)
    val bgR = android.graphics.Color.red(bgPixel)
    val bgG = android.graphics.Color.green(bgPixel)
    val bgB = android.graphics.Color.blue(bgPixel)

    val tR = android.graphics.Color.red(targetArgb)
    val tG = android.graphics.Color.green(targetArgb)
    val tB = android.graphics.Color.blue(targetArgb)

    for (i in pixels.indices) {
        val px = pixels[i]
        val a = android.graphics.Color.alpha(px)
        if (bgA < 16) {
            if (a >= 12) {
                pixels[i] = android.graphics.Color.argb(a, tR, tG, tB)
            }
        } else {
            val r = android.graphics.Color.red(px)
            val g = android.graphics.Color.green(px)
            val b = android.graphics.Color.blue(px)
            val maxDiff = maxOf(abs(r - bgR), abs(g - bgG), abs(b - bgB))
            if (a >= 12 && maxDiff >= 48) {
                pixels[i] = android.graphics.Color.argb(a, tR, tG, tB)
            } else if (a >= 12 && maxDiff >= 12) {
                val strength = ((maxDiff - 12f) / 36f).coerceIn(0f, 1f)
                val nr = (bgR + (tR - bgR) * strength).roundToInt().coerceIn(0, 255)
                val ng = (bgG + (tG - bgG) * strength).roundToInt().coerceIn(0, 255)
                val nb = (bgB + (tB - bgB) * strength).roundToInt().coerceIn(0, 255)
                pixels[i] = android.graphics.Color.argb(a, nr, ng, nb)
            }
        }
    }
    out.setPixels(pixels, 0, w, 0, 0, w, h)
    val dir = File(context.filesDir, "attachments").apply { mkdirs() }
    val outFile = File(dir, "drawing_recolor_${UUID.randomUUID()}.png")
    FileOutputStream(outFile).use { fos ->
        out.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, fos)
    }
    out.recycle()
    outFile.absolutePath
}.getOrNull()

@Composable
private fun DrawingColorPickerPopover(
    currentColor: Color,
    showCustomEditor: Boolean,
    onToggleCustomEditor: (Boolean) -> Unit,
    onSelectColor: (Color) -> Unit,
) {
    val colors = GlasmioTheme.colors
    val adaptiveInk = if (colors.isDark) Color.White else Color.Black
    // 12 classic Apple Notes / PencilKit colors
    val classicColors = remember(colors.isDark) {
        listOf(
            adaptiveInk,
            Color(0xFF007AFF), // Blue
            Color(0xFF34C759), // Green
            Color(0xFFFFCC00), // Yellow
            Color(0xFFFF9500), // Orange
            Color(0xFFFF3B30), // Red
            Color(0xFFFF2D55), // Pink
            Color(0xFFAF52DE), // Purple
            Color(0xFF5856D6), // Indigo
            Color(0xFF30B0C7), // Teal
            Color(0xFFA2845E), // Brown
            Color(0xFF8E8E93), // Gray
        )
    }

    GlassSurface(
        style = GlassSurfaceStyle.Navigation,
        shape = ContinuousRoundedRectangle(24.dp),
    ) {
        AnimatedContent(
            targetState = showCustomEditor,
            transitionSpec = {
                (fadeIn(tween(180)) + scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f))) togetherWith
                    (fadeOut(tween(110)) + scaleOut(targetScale = 0.94f, animationSpec = tween(110))) using
                    SizeTransform(clip = false) { _, _ -> spring(dampingRatio = 0.82f, stiffness = 380f) }
            },
            label = "drawingColorPickerMode",
        ) { customOpen ->
        if (!customOpen) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Row 1: Top-left rainbow color editor button + first 6 classic colors
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Top-left custom color editor wheel
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.sweepGradient(
                                    listOf(
                                        Color(0xFFFF3B30),
                                        Color(0xFFFF9500),
                                        Color(0xFFFFCC00),
                                        Color(0xFF34C759),
                                        Color(0xFF30B0C7),
                                        Color(0xFF007AFF),
                                        Color(0xFFAF52DE),
                                        Color(0xFFFF2D55),
                                        Color(0xFFFF3B30),
                                    ),
                                ),
                            )
                            .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                            .clickable { onToggleCustomEditor(true) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.9f)),
                        )
                    }

                    classicColors.take(6).forEach { swatch ->
                        val isActive = swatch.toArgb() == currentColor.toArgb()
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .then(
                                    if (isActive) Modifier.border(2.dp, NotesPalette.Yellow, CircleShape).padding(3.dp)
                                    else Modifier,
                                )
                                .clip(CircleShape)
                                .background(swatch)
                                .border(0.75.dp, colors.separator.copy(alpha = 0.6f), CircleShape)
                                .clickable { onSelectColor(swatch) },
                        )
                    }
                }

                // Row 2: Remaining 6 classic colors
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    classicColors.drop(6).forEach { swatch ->
                        val isActive = swatch.toArgb() == currentColor.toArgb()
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .then(
                                    if (isActive) Modifier.border(2.dp, NotesPalette.Yellow, CircleShape).padding(3.dp)
                                    else Modifier,
                                )
                                .clip(CircleShape)
                                .background(swatch)
                                .border(0.75.dp, colors.separator.copy(alpha = 0.6f), CircleShape)
                                .clickable { onSelectColor(swatch) },
                        )
                    }
                }
            }
        } else {
            val initHsv = remember(currentColor) {
                FloatArray(3).also { android.graphics.Color.colorToHSV(currentColor.toArgb(), it) }
            }
            var hue by remember(currentColor) { mutableFloatStateOf(initHsv[0]) }
            var sat by remember(currentColor) { mutableFloatStateOf(initHsv[1].coerceAtLeast(0.15f)) }
            var value by remember(currentColor) { mutableFloatStateOf(initHsv[2].coerceAtLeast(0.25f)) }
            val customColor = remember(hue, sat, value) {
                Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value)))
            }
            val hexLabel = remember(customColor) {
                String.format("#%06X", 0xFFFFFF and customColor.toArgb())
            }

            Column(
                modifier = Modifier
                    .width(280.dp)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable { onToggleCustomEditor(false) },
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon("chevron.left", stringResource(R.string.action_back), tint = colors.content, modifier = Modifier.size(16.dp))
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(customColor)
                                .border(1.dp, colors.separator, CircleShape),
                        )
                        Text(
                            text = hexLabel,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.content,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(NotesPalette.Yellow)
                            .clickable { onSelectColor(customColor) },
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon("checkmark", stringResource(R.string.action_done), tint = Color.White, modifier = Modifier.size(15.dp))
                    }
                }

                // Hue spectrum bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(Capsule())
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xFFFF0000),
                                    Color(0xFFFFFF00),
                                    Color(0xFF00FF00),
                                    Color(0xFF00FFFF),
                                    Color(0xFF0000FF),
                                    Color(0xFFFF00FF),
                                    Color(0xFFFF0000),
                                ),
                            ),
                        ),
                )
                Slider(
                    value = hue,
                    onValueChange = { hue = it },
                    valueRange = 0f..360f,
                    colors = SliderDefaults.colors(
                        thumbColor = customColor,
                        activeTrackColor = customColor,
                        inactiveTrackColor = colors.separator.copy(alpha = 0.4f),
                    ),
                    modifier = Modifier.height(26.dp),
                )
                Slider(
                    value = sat,
                    onValueChange = { sat = it },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = customColor,
                        activeTrackColor = customColor,
                        inactiveTrackColor = colors.separator.copy(alpha = 0.4f),
                    ),
                    modifier = Modifier.height(26.dp),
                )
                Slider(
                    value = value,
                    onValueChange = { value = it },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = customColor,
                        activeTrackColor = customColor,
                        inactiveTrackColor = colors.separator.copy(alpha = 0.4f),
                    ),
                    modifier = Modifier.height(26.dp),
                )
            }
        }
    }
}
}

private fun computeDrawingInkBounds(bmp: android.graphics.Bitmap): Rect {
    val w = bmp.width
    val h = bmp.height
    if (w <= 2 || h <= 2) return Rect(0f, 0f, 1f, 1f)

    // Sample background color from the 4 corners
    val bgPixel = bmp.getPixel(0, 0)
    val bgA = android.graphics.Color.alpha(bgPixel)
    val bgR = android.graphics.Color.red(bgPixel)
    val bgG = android.graphics.Color.green(bgPixel)
    val bgB = android.graphics.Color.blue(bgPixel)

    val stride = maxOf(1, minOf(w, h) / 240)
    var minX = w
    var minY = h
    var maxX = -1
    var maxY = -1

    val rowPixels = IntArray(w)
    var y = 0
    while (y < h) {
        bmp.getPixels(rowPixels, 0, w, 0, y, w, 1)
        var x = 0
        while (x < w) {
            val px = rowPixels[x]
            val a = android.graphics.Color.alpha(px)
            val isInk = if (bgA < 16) {
                a >= 24
            } else {
                val dr = abs(android.graphics.Color.red(px) - bgR)
                val dg = abs(android.graphics.Color.green(px) - bgG)
                val db = abs(android.graphics.Color.blue(px) - bgB)
                a >= 24 && (dr + dg + db) >= 36
            }
            if (isInk) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
            x += stride
        }
        y += stride
    }

    if (maxX < minX || maxY < minY) return Rect(0.08f, 0.08f, 0.92f, 0.92f)
    return Rect(
        left = (minX.toFloat() / w).coerceIn(0f, 0.95f),
        top = (minY.toFloat() / h).coerceIn(0f, 0.95f),
        right = ((maxX + stride).toFloat() / w).coerceIn(0.05f, 1f),
        bottom = ((maxY + stride).toFloat() / h).coerceIn(0.05f, 1f),
    )
}

@Composable
private fun NoteInlineDrawingBlock(
    attachment: NoteAttachmentModel,
    isSmall: Boolean,
    canSwapUp: Boolean,
    isSelected: Boolean,
    showQuickPrompt: Boolean,
    reloadVersion: Int,
    scale: Float,
    onScaleChange: (Float) -> Unit,
    onEditDrawing: () -> Unit,
    onDragStartDismiss: () -> Unit,
    onToggleQuickPrompt: () -> Unit,
    onOpenMoreMenu: () -> Unit,
    onTapSpaceBelow: () -> Unit,
    onDragCommitDp: (Int) -> Unit,
    onBoundsChanged: (Rect) -> Unit,
    onResolvedLocalPath: (String) -> Unit,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val density = LocalDensity.current
    var bitmap by remember(attachment.id) { mutableStateOf<ImageBitmap?>(null) }
    var inkNormBounds by remember(attachment.id) { mutableStateOf(Rect(0f, 0f, 1f, 1f)) }
    var loading by remember(attachment.id) { mutableStateOf(true) }
    var loadError by remember(attachment.id) { mutableStateOf<String?>(null) }
    var dragOffsetY by remember(attachment.id) { mutableFloatStateOf(0f) }
    var isDragging by remember(attachment.id) { mutableStateOf(false) }
    var parentWidthPx by remember(attachment.id) { mutableIntStateOf(0) }
    var imageSize by remember(attachment.id) { mutableStateOf(IntSize.Zero) }
    var containerRootBounds by remember(attachment.id) { mutableStateOf(Rect.Zero) }
    val latestScale by rememberUpdatedState(scale)
    val latestOnScaleChange by rememberUpdatedState(onScaleChange)
    val latestOnDragStartDismiss by rememberUpdatedState(onDragStartDismiss)

    LaunchedEffect(attachment.id, attachment.localPath, reloadVersion) {
        if (bitmap == null) loading = true
        loadError = null
        val pathRes = NoteAttachmentFileOps.ensureDisplayableImagePath(context, attachment)
        val path = pathRes.getOrElse { err ->
            loading = false
            loadError = err.message ?: context.getString(R.string.editor_err_load_drawing)
            return@LaunchedEffect
        }
        onResolvedLocalPath(path)
        val decodedPair = withContext(Dispatchers.IO) {
            runCatching {
                val bmp = BitmapFactory.decodeFile(path) ?: return@runCatching null
                val bounds = computeDrawingInkBounds(bmp)
                bmp.asImageBitmap() to bounds
            }.getOrNull()
        }
        bitmap = decodedPair?.first
        if (decodedPair != null) inkNormBounds = decodedPair.second
        loading = false
        if (decodedPair == null) loadError = context.getString(R.string.editor_err_decode_drawing)
    }

    val padPx = with(density) { 8.dp.toPx() }
    val inkLeftPx = if (imageSize.width > 0) (inkNormBounds.left * imageSize.width - padPx).coerceIn(0f, (imageSize.width - 24f).coerceAtLeast(0f)) else 0f
    val inkTopPx = if (imageSize.height > 0) (inkNormBounds.top * imageSize.height - padPx).coerceIn(0f, (imageSize.height - 24f).coerceAtLeast(0f)) else 0f
    val inkRightPx = if (imageSize.width > 0) (inkNormBounds.right * imageSize.width + padPx).coerceIn((inkLeftPx + 24f).coerceAtMost(imageSize.width.toFloat()), imageSize.width.toFloat()) else imageSize.width.toFloat()
    val inkBottomPx = if (imageSize.height > 0) (inkNormBounds.bottom * imageSize.height + padPx).coerceIn((inkTopPx + 24f).coerceAtMost(imageSize.height.toFloat()), imageSize.height.toFloat()) else imageSize.height.toFloat()

    // Report tight ink bounds in root coordinates so the Liquid Glass floating pill anchors right beneath the actual strokes
    LaunchedEffect(containerRootBounds, inkLeftPx, inkTopPx, inkRightPx, inkBottomPx, imageSize) {
        if (containerRootBounds.width > 0f && imageSize.width > 0 && imageSize.height > 0) {
            onBoundsChanged(
                Rect(
                    left = containerRootBounds.left + inkLeftPx,
                    top = containerRootBounds.top + inkTopPx,
                    right = containerRootBounds.left + inkRightPx,
                    bottom = containerRootBounds.top + inkBottomPx,
                ),
            )
        } else if (containerRootBounds.width > 0f) {
            onBoundsChanged(containerRootBounds)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { if (it.width > 0) parentWidthPx = it.width }
            .graphicsLayer {
                translationY = dragOffsetY
                val dragScale = if (isDragging) 1.02f else 1f
                scaleX = dragScale
                scaleY = dragScale
                alpha = if (isDragging) 0.92f else 1f
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (attachment.extraSpaceAboveDp > 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(attachment.extraSpaceAboveDp.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onTapSpaceBelow,
                    ),
            )
        }

        val clampedScale = scale.coerceIn(0.45f, 1.8f)
        val scaledWidthModifier = if (parentWidthPx > 0 && abs(clampedScale - 1f) > 0.005f) {
            Modifier.requiredWidth(with(density) { (parentWidthPx * clampedScale).toDp() })
        } else {
            Modifier.fillMaxWidth()
        }

        // Inline drawing surface:
        // - Selection box wraps ONLY the tight ink bounding box (never the full blank white canvas)
        // - 4 corner handles resize the drawing smoothly when dragged
        // - Top-left highest-point tag/bookmark handle aligns to the highest ink stroke Y (zero layout shift)
        Box(
            modifier = scaledWidthModifier
                .then(if (isSmall) Modifier.height(140.dp) else Modifier)
                .onGloballyPositioned { containerRootBounds = it.boundsInRoot() }
                .onSizeChanged { imageSize = it }
                .pointerInput(attachment.id, isSelected, canSwapUp, attachment.extraSpaceAboveDp) {
                    val minDragY = if (canSwapUp) Float.NEGATIVE_INFINITY else -with(density) { attachment.extraSpaceAboveDp.dp.toPx() }
                    val dragSlopPx = with(density) { 10.dp.toPx() }
                    var rawDragY = 0f
                    var totalPointerTravelPx = 0f
                    var didMoveBeyondSlop = false
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            rawDragY = 0f
                            totalPointerTravelPx = 0f
                            didMoveBeyondSlop = false
                            isDragging = true
                        },
                        onDragEnd = {
                            val clampedPx = dragOffsetY
                            val deltaDp = with(density) { clampedPx.toDp().value.roundToInt() }
                            val wasDrag = didMoveBeyondSlop || abs(clampedPx) >= dragSlopPx
                            dragOffsetY = 0f
                            isDragging = false
                            if (!wasDrag) {
                                if (isSelected) onOpenMoreMenu() else onToggleQuickPrompt()
                            } else if (abs(deltaDp) >= 4) {
                                onDragCommitDp(deltaDp)
                            }
                        },
                        onDragCancel = {
                            dragOffsetY = 0f
                            isDragging = false
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            totalPointerTravelPx += abs(dragAmount.x) + abs(dragAmount.y)
                            if (!didMoveBeyondSlop && totalPointerTravelPx >= dragSlopPx) {
                                didMoveBeyondSlop = true
                                latestOnDragStartDismiss()
                            }
                            rawDragY = (rawDragY + dragAmount.y).coerceAtLeast(minDragY)
                            dragOffsetY = rawDragY
                        },
                    )
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onEditDrawing,
                ),
            contentAlignment = Alignment.Center,
        ) {
            val img = bitmap
            when {
                img != null -> {
                    Image(
                        bitmap = img,
                        contentDescription = attachment.title ?: attachment.name,
                        contentScale = if (isSmall) ContentScale.Crop else ContentScale.FillWidth,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                loading -> {
                    Text(
                        text = stringResource(R.string.editor_loading_drawing),
                        fontSize = 13.sp,
                        color = colors.secondaryContent,
                        modifier = Modifier.padding(vertical = 28.dp),
                    )
                }
                else -> {
                    Text(
                        text = loadError ?: stringResource(R.string.editor_err_display_drawing),
                        fontSize = 13.sp,
                        color = colors.secondaryContent,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            }

            // Highest-point left-edge Apple Notes tag/bookmark symbol aligned precisely to the top of ink strokes
            if ((isSelected || showQuickPrompt) && imageSize.height > 0) {
                val tagHeight = 16.dp
                val tagHalfHPx = with(density) { (tagHeight / 2).toPx() }
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .offset { IntOffset(0, (inkTopPx - tagHalfHPx).roundToInt().coerceAtLeast(0)) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Canvas(
                        modifier = Modifier.size(width = 24.dp, height = tagHeight),
                    ) {
                        val w = size.width
                        val h = size.height
                        val tipW = h * 0.42f
                        val r = 4.dp.toPx().coerceAtMost(h * 0.4f)
                        val tagPath = Path().apply {
                            moveTo(r, 0f)
                            lineTo(w - tipW, 0f)
                            lineTo(w, h * 0.5f)
                            lineTo(w - tipW, h)
                            lineTo(r, h)
                            quadraticTo(0f, h, 0f, h - r)
                            lineTo(0f, r)
                            quadraticTo(0f, 0f, r, 0f)
                            close()
                        }
                        // Soft drop shadow behind tag
                        drawPath(
                            path = Path().apply {
                                addPath(tagPath, Offset(0f, 1.5.dp.toPx()))
                            },
                            color = Color.Black.copy(alpha = 0.22f),
                        )
                        drawPath(path = tagPath, color = NotesPalette.Yellow)
                        drawPath(
                            path = tagPath,
                            color = Color.White,
                            style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round),
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.92f),
                            radius = 2.dp.toPx(),
                            center = Offset(w - tipW - 3.5.dp.toPx(), h * 0.5f),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(1.dp)
                            .background(NotesPalette.Yellow.copy(alpha = 0.78f)),
                    )
                }
            }

            // Tight ink-hugging yellow selection frame + 4 interactive resize corner handles
            if (isSelected && imageSize.width > 0 && imageSize.height > 0) {
                val boxW = with(density) { (inkRightPx - inkLeftPx).coerceAtLeast(24f).toDp() }
                val boxH = with(density) { (inkBottomPx - inkTopPx).coerceAtLeast(24f).toDp() }
                val handleDotSize = 12.dp
                val touchTargetSize = 28.dp
                val halfTouchPx = with(density) { (touchTargetSize / 2).toPx().roundToInt() }
                val baseDiagPx = maxOf(140f, (inkRightPx - inkLeftPx) + (inkBottomPx - inkTopPx))

                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset { IntOffset(inkLeftPx.roundToInt(), inkTopPx.roundToInt()) }
                        .size(width = boxW, height = boxH),
                ) {
                    // Tight yellow frame around actual ink strokes
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .border(1.5.dp, NotesPalette.Yellow),
                    )

                    @Composable
                    fun CornerHandle(alignment: Alignment, offsetX: Int, offsetY: Int, xSign: Float, ySign: Float) {
                        Box(
                            modifier = Modifier
                                .align(alignment)
                                .offset { IntOffset(offsetX, offsetY) }
                                .size(touchTargetSize)
                                .pointerInput(attachment.id, alignment, baseDiagPx) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        val signedDelta = dragAmount.x * xSign + dragAmount.y * ySign
                                        val next = (latestScale + signedDelta / baseDiagPx).coerceIn(0.45f, 1.8f)
                                        latestOnScaleChange(next)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(handleDotSize)
                                    .graphicsLayer {
                                        shadowElevation = 3.5.dp.toPx()
                                        shape = CircleShape
                                        clip = false
                                        ambientShadowColor = Color.Black.copy(alpha = 0.32f)
                                        spotShadowColor = Color.Black.copy(alpha = 0.32f)
                                    }
                                    .clip(CircleShape)
                                    .background(NotesPalette.Yellow)
                                    .border(2.dp, Color.White, CircleShape),
                            )
                        }
                    }

                    CornerHandle(Alignment.TopStart, -halfTouchPx, -halfTouchPx, -1f, -1f)
                    CornerHandle(Alignment.TopEnd, halfTouchPx, -halfTouchPx, 1f, -1f)
                    CornerHandle(Alignment.BottomStart, -halfTouchPx, halfTouchPx, -1f, 1f)
                    CornerHandle(Alignment.BottomEnd, halfTouchPx, halfTouchPx, 1f, 1f)
                }
            }
        }

        // Tappable area below the drawing: tap to focus editor & type; long-press for Liquid Glass quick prompt
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height((48 + attachment.extraSpaceBelowDp).dp)
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onTapSpaceBelow,
                    onLongClick = onToggleQuickPrompt,
                ),
        )
    }
}

@Composable
private fun NoteDrawingImageCard(
    attachment: NoteAttachmentModel,
    isSmall: Boolean,
    onResolvedLocalPath: (String) -> Unit,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    var bitmap by remember(attachment.id, attachment.localPath) { mutableStateOf<ImageBitmap?>(null) }
    var loading by remember(attachment.id, attachment.localPath) { mutableStateOf(true) }
    var loadError by remember(attachment.id, attachment.localPath) { mutableStateOf<String?>(null) }

    LaunchedEffect(attachment.id, attachment.localPath) {
        loading = true
        loadError = null
        val pathRes = NoteAttachmentFileOps.ensureDisplayableImagePath(context, attachment)
        val path = pathRes.getOrElse { err ->
            loading = false
            loadError = err.message ?: context.getString(R.string.editor_err_load_image)
            return@LaunchedEffect
        }
        onResolvedLocalPath(path)
        val decoded = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
        }
        bitmap = decoded
        loading = false
        if (decoded == null) loadError = context.getString(R.string.editor_err_decode_image)
    }

    val shape = ContinuousRoundedRectangle(16.dp)
    val borderColor = if (colors.isDark) Color(0xFF3A3A3C) else Color(0x1A000000)
    val cardBg = if (colors.isDark) Color(0xFF1C1C1E) else Color.White

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isSmall) Modifier.height(140.dp) else Modifier)
            .clip(shape)
            .background(cardBg)
            .border(0.6.dp, borderColor, shape),
        contentAlignment = Alignment.Center,
    ) {
        val img = bitmap
        when {
            img != null -> {
                Image(
                    bitmap = img,
                    contentDescription = attachment.title ?: attachment.name,
                    contentScale = if (isSmall) ContentScale.Crop else ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            loading -> {
                Text(
                    text = if (attachment.kind == "drawing") stringResource(R.string.editor_loading_drawing) else stringResource(R.string.editor_loading_image),
                    fontSize = 13.sp,
                    color = colors.secondaryContent,
                    modifier = Modifier.padding(vertical = 28.dp),
                )
            }
            else -> {
                Text(
                    text = loadError ?: stringResource(R.string.editor_err_display_attachment),
                    fontSize = 13.sp,
                    color = colors.secondaryContent,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }
    }
}
}

private fun formatAudioMmSs(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val m = totalSec / 60
    val s = totalSec % 60
    return "%02d:%02d".format(m, s)
}

@Composable
private fun Skip15Icon(
    forward: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = remember(tint) {
        TextStyle(
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = tint,
            letterSpacing = (-0.4).sp,
        )
    }
    Canvas(modifier = modifier.size(26.dp)) {
        val strokePx = 2.0.dp.toPx()
        val inset = strokePx + 2.dp.toPx()
        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
        val topLeft = Offset(inset, inset + 1.5.dp.toPx())
        if (forward) {
            // goforward.15: top-right gap (~12:00 to 1:35), counter-clockwise arc from 12:00 around left/bottom/right
            drawArc(
                color = tint,
                startAngle = -90f,
                sweepAngle = -310f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        } else {
            // gobackward.15: top-left gap (~10:25 to 12:00), clockwise arc from 12:00 around right/bottom/left
            drawArc(
                color = tint,
                startAngle = -90f,
                sweepAngle = 310f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        // Crisp directional arrowhead at 12 o'clock pointing into the open gap
        val cx = size.width * 0.5f
        val topY = topLeft.y
        val head = 3.8.dp.toPx()
        val arrow = Path().apply {
            if (forward) {
                moveTo(cx + head * 0.95f, topY)
                lineTo(cx - head * 0.35f, topY - head * 0.9f)
                lineTo(cx - head * 0.35f, topY + head * 0.9f)
            } else {
                moveTo(cx - head * 0.95f, topY)
                lineTo(cx + head * 0.35f, topY - head * 0.9f)
                lineTo(cx + head * 0.35f, topY + head * 0.9f)
            }
            close()
        }
        drawPath(arrow, color = tint)

        val measured = textMeasurer.measure("15", style = labelStyle)
        drawText(
            textLayoutResult = measured,
            topLeft = Offset(
                x = (size.width - measured.size.width) * 0.5f,
                y = topLeft.y + (arcSize.height - measured.size.height) * 0.52f,
            ),
        )
    }
}

@Composable
private fun CallRecordingCard(
    attachment: NoteAttachmentModel,
    isActive: Boolean,
    isPlaying: Boolean,
    isLoading: Boolean,
    positionMs: Int,
    durationMs: Int,
    errorMessage: String? = null,
    menuAnchor: GlasmioMenuAnchorState? = null,
    onTogglePlay: () -> Unit,
    onSkipBackward15: () -> Unit,
    onSkipForward15: () -> Unit,
    onLongClick: () -> Unit,
    isMenuLifted: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    var probedDurationSec by remember(attachment.id, attachment.localPath) { mutableStateOf<Int?>(null) }
    LaunchedEffect(attachment.id, attachment.localPath, attachment.durationSeconds) {
        if ((attachment.durationSeconds ?: 0) <= 0) {
            val path = attachment.localPath
            if (!path.isNullOrBlank()) {
                val secs = withContext(Dispatchers.IO) {
                    NoteAttachmentFileOps.probeMediaDurationSeconds(path)
                }
                if (secs != null && secs > 0) probedDurationSec = secs
            }
        }
    }
    val totalSec = attachment.durationSeconds?.takeIf { it > 0 } ?: probedDurationSec ?: 0
    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (isMenuLifted) 0f else 1f }
            .then(
                if (menuAnchor != null) Modifier.glasmioMenuAnchor(menuAnchor) else Modifier,
            )
            .clip(ContinuousRoundedRectangle(22.dp))
            .background(if (colors.isDark) Color(0xFF1C1C1E) else Color(0xFFEEEEF2))
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
                onLongClick = onLongClick,
            )
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = attachment.name,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.content,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = formatRecordingDateTime(attachment.recordedAtEpochSec ?: 0L),
                    fontSize = 13.sp,
                    color = colors.secondaryContent,
                )
                when {
                    errorMessage != null -> {
                        Text(
                            text = errorMessage,
                            fontSize = 12.sp,
                            color = NotesPalette.DestructiveRed,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    isActive -> {
                        Text(
                            text = "${formatAudioMmSs(positionMs)} / ${formatAudioMmSs(durationMs)}",
                            fontSize = 13.sp,
                            color = colors.secondaryContent,
                        )
                    }
                    else -> {
                        val durLabel = when {
                            totalSec in 1..59 -> formatAudioMmSs(totalSec * 1000)
                            totalSec >= 60 -> stringResource(R.string.editor_call_duration_min, totalSec / 60)
                            else -> "00:00"
                        }
                        Text(
                            text = durLabel,
                            fontSize = 13.sp,
                            color = colors.secondaryContent,
                        )
                    }
                }
            }
            if (isActive) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onSkipBackward15),
                        contentAlignment = Alignment.Center,
                    ) {
                        Skip15Icon(forward = false, tint = colors.content)
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onTogglePlay),
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon(
                            systemName = if (isPlaying) "pause.fill" else "play.fill",
                            contentDescription = if (isPlaying) stringResource(R.string.action_pause) else stringResource(R.string.action_play),
                            tint = colors.content,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onSkipForward15),
                        contentAlignment = Alignment.Center,
                    ) {
                        Skip15Icon(forward = true, tint = colors.content)
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .clip(Capsule())
                        .background(if (colors.isDark) Color(0xFF2C2C2E) else Color.White)
                        .clickable(enabled = !isLoading, onClick = onTogglePlay)
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!isLoading) {
                        SfIcon(
                            systemName = "play.fill",
                            contentDescription = stringResource(R.string.action_play),
                            tint = colors.content,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Text(
                        text = if (isLoading) stringResource(R.string.action_loading) else stringResource(R.string.action_play),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.content,
                    )
                }
            }
        }
        if (!attachment.transcript.isNullOrBlank()) {
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                thickness = 0.5.dp,
                color = colors.separator,
            )
            Text(stringResource(R.string.editor_transcript), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.secondaryContent)
            Spacer(Modifier.height(4.dp))
            Text(
                text = attachment.transcript,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = colors.secondaryContent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// --- Compose Previews for 1:1 screenshot verification against references/04 & 05 ---

@Composable
private fun PreviewDetailShell(
    overlay: DetailOverlayPreview,
    note: NoteItemModel = SampleNotesFixtures.notes.first(),
) {
    NotesTheme(darkTheme = false) {
        GlasmioIconProvider(resolver = NotesIconResolver) {
            NoteDetailScreen(
                note = note,
                recentNotes = SampleNotesFixtures.recentNotes,
                mathResultsMode = MathResultsMode.SUGGEST,
                attachmentViewSize = AttachmentViewSize.LARGE,
                paperStyle = PaperStyle.NONE,
                lastHighlightColor = 1,
                onBack = {},
                onSaveBody = { _, _ -> },
                onPin = {},
                onLock = {},
                onMove = {},
                onDelete = {},
                onComposeNew = {},
                onOpenNote = {},
                onClearRecentNotes = {},
                onSetMathResultsMode = {},
                onSetAttachmentViewSize = {},
                onSetPaperStyle = {},
                onSetHighlightColor = {},
                onShare = {},
                initialOverlay = overlay,
            )
        }
    }
}

@Preview(name = "04-01-更多操作菜单", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewDetailMoreMenu() = PreviewDetailShell(DetailOverlayPreview.MORE_MENU)

@Preview(name = "04-05-底部附件菜单", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewDetailBottomAttach() = PreviewDetailShell(DetailOverlayPreview.BOTTOM_ATTACH_MENU)

@Preview(name = "04-06-通话录音长按菜单", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewDetailCallRecordingMenu() = PreviewDetailShell(
    overlay = DetailOverlayPreview.CALL_RECORDING_MENU,
    note = SampleNotesFixtures.callRecordingNote1,
)

@Preview(name = "05-01-键盘工具栏1", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewDetailToolbar1() = PreviewDetailShell(DetailOverlayPreview.TOOLBAR_PAGE_1)

@Preview(name = "05-02-键盘工具栏2", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewDetailToolbar2() = PreviewDetailShell(DetailOverlayPreview.TOOLBAR_PAGE_2)

@Preview(name = "05-03-键盘工具栏3", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewDetailToolbar3() = PreviewDetailShell(DetailOverlayPreview.TOOLBAR_PAGE_3)

@Preview(name = "05-04-格式面板", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewDetailFormatPanel() = PreviewDetailShell(DetailOverlayPreview.FORMAT_PANEL)

@Preview(name = "05-05-表格操作菜单", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewDetailTableMenu() = PreviewDetailShell(
    overlay = DetailOverlayPreview.TABLE_MENU,
    note = SampleNotesFixtures.gingerWithTable,
)

@Preview(name = "05-06-键盘附件菜单", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewDetailKeyboardAttach() = PreviewDetailShell(
    overlay = DetailOverlayPreview.KEYBOARD_ATTACH_MENU,
    note = SampleNotesFixtures.gingerWithTable,
)

@Preview(name = "05-07-涂鸦绘图工具栏", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewDetailDrawing() = PreviewDetailShell(
    overlay = DetailOverlayPreview.DRAWING,
    note = SampleNotesFixtures.gingerWithTable,
)

@Preview(name = "05-08-高亮颜色菜单", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewDetailHighlightMenu() = PreviewDetailShell(
    overlay = DetailOverlayPreview.HIGHLIGHT_MENU,
    note = SampleNotesFixtures.gingerWithTable,
)

@Preview(name = "05-09-添加链接弹窗", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewDetailAddLink() = PreviewDetailShell(DetailOverlayPreview.ADD_LINK)

@Preview(name = "05-10-引用块激活态", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewDetailQuoteActive() = PreviewDetailShell(
    overlay = DetailOverlayPreview.QUOTE_ACTIVE,
    note = SampleNotesFixtures.gingerWithTable,
)

@Preview(name = "05-11-列表样式菜单", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewDetailListStyleMenu() = PreviewDetailShell(
    overlay = DetailOverlayPreview.LIST_STYLE_MENU,
    note = SampleNotesFixtures.gingerWithTable,
)
