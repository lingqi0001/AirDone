package com.moss.notes.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.sp
import com.moss.notes.data.NoteAccountType
import com.moss.notes.data.NoteAttachmentModel
import com.moss.notes.data.NoteItemModel
import com.moss.notes.data.NoteSpanModel
import com.moss.notes.theme.NotesPalette
import uniffi.quince_mobile.NFormat
import uniffi.quince_mobile.NMark
import kotlin.math.max
import kotlin.math.min

/**
 * Paragraph style constants aligned with Skykeep / Apple Notes Topotext (`NSpan.style`).
 */
object NoteParagraphStyle {
    val BODY: Int? = null
    const val TITLE: Int = 0
    const val HEADING: Int = 1
    const val SUBHEADING: Int = 2
    const val MONOSPACED: Int = 4
    const val BULLET: Int = 100
    const val DASH: Int = 101
    const val NUMBERED: Int = 102
    const val CHECKLIST: Int = 103
}

enum class RichInlineMark {
    BOLD,
    ITALIC,
    UNDERLINE,
    STRIKE,
}

data class ParagraphMoveResult(
    val text: String,
    val spans: List<NoteSpanModel>,
    val newCursorOffset: Int,
)

data class ChecklistToggleResult(
    val spans: List<NoteSpanModel>,
    val paragraphStart: Int,
    val newChecked: Boolean,
)

data class EditorSnapshot(
    val text: String,
    val spans: List<NoteSpanModel>,
    val selectionStart: Int = 0,
    val selectionEnd: Int = 0,
    val attachments: List<NoteAttachmentModel>? = null,
    val tableFormats: Map<String, Int>? = null,
)

/**
 * Bounded undo/redo stack for the rich-text note editor.
 */
class NoteUndoRedoStack(private val maxHistory: Int = 100) {
    private val undoStack = ArrayDeque<EditorSnapshot>()
    private val redoStack = ArrayDeque<EditorSnapshot>()

    val canUndo: Boolean get() = undoStack.size > 1
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val size: Int get() = undoStack.size

    fun reset(initial: EditorSnapshot) {
        undoStack.clear()
        redoStack.clear()
        undoStack.addLast(initial)
    }

    fun push(snapshot: EditorSnapshot) {
        val current = undoStack.lastOrNull()
        if (current != null &&
            current.text == snapshot.text &&
            current.spans == snapshot.spans &&
            current.attachments == snapshot.attachments &&
            current.tableFormats == snapshot.tableFormats
        ) {
            // Update selection in-place without creating a duplicate history entry.
            undoStack.removeLast()
            undoStack.addLast(snapshot)
            return
        }
        undoStack.addLast(snapshot)
        while (undoStack.size > maxHistory) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    fun undo(): EditorSnapshot? {
        if (undoStack.size <= 1) return null
        val popped = undoStack.removeLast()
        redoStack.addLast(popped)
        return undoStack.lastOrNull()
    }

    fun redo(): EditorSnapshot? {
        if (redoStack.isEmpty()) return null
        val restored = redoStack.removeLast()
        undoStack.addLast(restored)
        return restored
    }
}

/**
 * Pure rich-text span engine operating on UTF-16 character offsets, aligned with
 * Skykeep's `NSpan` / `NFormat` model and Apple Notes paragraph semantics.
 */
object RichSpanEngine {
    fun initialSnapshot(note: NoteItemModel): EditorSnapshot {
        // Only existing cloud summaries may have a title but no downloaded body.
        val summaryOnly = note.account == NoteAccountType.ICLOUD && !note.guid.startsWith("icloud-draft-")
        val text = if (summaryOnly && note.body.isEmpty()) note.title else note.body
        return EditorSnapshot(text, note.spans.ifEmpty { defaultTitleSpans(text) }, text.length, text.length)
    }

    fun defaultTitleSpans(text: String): List<NoteSpanModel> {
        val length = text.indexOf('\n').let { if (it < 0) text.length else it }
        if (length == 0) return emptyList()
        return listOf(NoteSpanModel(start = 0, length = length, style = NoteParagraphStyle.TITLE, bold = true))
    }


    /**
     * Adjusts span offsets when `oldText` is edited into `newText`.
     * Uses common-prefix / common-suffix diffing so single-region edits preserve
     * surrounding formatting accurately.
     */
    fun adjustSpansForTextEdit(
        oldText: String,
        newText: String,
        spans: List<NoteSpanModel>,
    ): List<NoteSpanModel> {
        if (oldText == newText) return normalizeSpans(spans, newText.length)
        if (spans.isEmpty()) return emptyList()
        if (newText.isEmpty()) return emptyList()

        val minLen = min(oldText.length, newText.length)
        var prefix = 0
        while (prefix < minLen && oldText[prefix] == newText[prefix]) {
            prefix++
        }
        var oldEnd = oldText.length
        var newEnd = newText.length
        while (oldEnd > prefix && newEnd > prefix && oldText[oldEnd - 1] == newText[newEnd - 1]) {
            oldEnd--
            newEnd--
        }

        val editStart = prefix
        val deletedLen = oldEnd - prefix
        val insertedLen = newEnd - prefix
        val delta = insertedLen - deletedLen

        val adjusted = mutableListOf<NoteSpanModel>()
        for (span in spans) {
            val sStart = span.start
            val sEnd = span.start + span.length
            if (span.length <= 0) continue

            val (newStart, newSpanEnd) = when {
                // Span completely before the edit.
                sEnd < editStart -> sStart to sEnd
                // Span ends right at editStart: expand if pure insertion inside same paragraph.
                sEnd == editStart -> {
                    val insertedHasNewline = insertedLen > 0 && newText.substring(editStart, editStart + insertedLen).contains('\n')
                    if (deletedLen == 0 && insertedLen > 0 && !insertedHasNewline) {
                        sStart to (sEnd + insertedLen)
                    } else {
                        sStart to sEnd
                    }
                }
                // Span completely after the edited region.
                sStart >= oldEnd -> (sStart + delta) to (sEnd + delta)
                // Span completely inside the deleted region.
                sStart >= editStart && sEnd <= oldEnd -> {
                    if (insertedLen > 0 && sStart == editStart) {
                        editStart to (editStart + insertedLen)
                    } else {
                        continue
                    }
                }
                // Edit is completely inside the span.
                sStart <= editStart && sEnd >= oldEnd -> sStart to (sEnd + delta)
                // Span starts before editStart and ends inside deleted region.
                sStart < editStart && sEnd > editStart && sEnd <= oldEnd -> sStart to editStart
                // Span starts inside deleted region and ends after oldEnd.
                else -> (editStart + insertedLen) to (sEnd + delta)
            }

            val clampedStart = newStart.coerceIn(0, newText.length)
            val clampedEnd = newSpanEnd.coerceIn(clampedStart, newText.length)
            if (clampedEnd > clampedStart) {
                adjusted += span.copy(start = clampedStart, length = clampedEnd - clampedStart)
            }
        }
        return normalizeSpans(adjusted, newText.length)
    }

    /** Returns the [start, end) range of the paragraph containing [offset] (excluding trailing '\n'). */
    fun paragraphRange(text: String, offset: Int): IntRange {
        if (text.isEmpty()) return 0 until 0
        val safe = offset.coerceIn(0, text.length)
        var start = safe
        while (start > 0 && text[start - 1] != '\n') {
            start--
        }
        var end = start
        while (end < text.length && text[end] != '\n') {
            end++
        }
        return start until end
    }

    /** Returns all paragraph [start, end) ranges intersecting [start, end), or the caret paragraph. */
    fun selectedParagraphRanges(text: String, start: Int, end: Int): List<IntRange> {
        if (text.isEmpty()) return emptyList()
        val s = min(start, end).coerceIn(0, text.length)
        val e = max(start, end).coerceIn(0, text.length)
        val ranges = mutableListOf<IntRange>()
        var cursor = paragraphRange(text, s).first
        while (cursor <= text.length) {
            val r = paragraphRange(text, cursor)
            ranges += r
            val nextLineStart = if (r.isEmpty()) cursor + 1 else r.last + 2
            if (nextLineStart >= e) break
            cursor = nextLineStart
        }
        return ranges
    }

    /** Finds the authoritative paragraph span for a single line `[lineStart, lineEnd]` without
     * letting a formatted segment later in the line leak onto an unstyled line start. */
    fun paragraphSpanForLine(spans: List<NoteSpanModel>, lineStart: Int, lineEnd: Int): NoteSpanModel? {
        if (spans.isEmpty()) return null
        // Primary: span covering the first character of the line (or its newline if empty).
        spans.firstOrNull { sp ->
            sp.start <= lineStart && (sp.start + sp.length) > lineStart
        }?.let { return it }
        // Secondary: if the line has content and lineStart had no span, check its trailing newline
        // (matching Apple Notes newline-owned paragraph style) only if the line is empty.
        if (lineEnd == lineStart) {
            return spans.firstOrNull { sp ->
                sp.start <= lineEnd && (sp.start + sp.length) > lineEnd
            }
        }
        return null
    }

    /** Applies a paragraph style to all paragraphs intersecting [start, end), or the caret paragraph. */
    fun applyParagraphStyle(
        text: String,
        spans: List<NoteSpanModel>,
        start: Int,
        end: Int,
        style: Int?,
    ): List<NoteSpanModel> {
        val paragraphs = selectedParagraphRanges(text, start, end)
        if (paragraphs.isEmpty()) return spans
        var current = spans
        for (para in paragraphs) {
            val pStart = para.first
            val pEnd = if (para.isEmpty()) pStart else para.last + 1
            // Include trailing newline if present so newline-carried Apple Notes paragraph style updates too.
            val endWithNl = if (pEnd < text.length && text[pEnd] == '\n') pEnd + 1 else pEnd
            if (endWithNl <= pStart) continue
            current = transformRange(current, pStart, endWithNl) { existing ->
                val nextChecked = when (style) {
                    NoteParagraphStyle.CHECKLIST -> existing.checked ?: false
                    else -> null
                }
                val nextIndent = if (style == null) 0 else existing.indent
                existing.copy(style = style, checked = nextChecked, indent = nextIndent)
            }
        }
        return normalizeSpans(current, text.length)
    }

    /** Computes whether every character in `[start, end)` carries each inline mark. */
    fun rangeHasMark(
        spans: List<NoteSpanModel>,
        start: Int,
        end: Int,
        mark: RichInlineMark,
    ): Boolean {
        val s = min(start, end)
        val e = max(start, end)
        if (e <= s) return false
        return isRangeFullyMarked(spans, s, e) { span ->
            when (mark) {
                RichInlineMark.BOLD -> span.bold
                RichInlineMark.ITALIC -> span.italic
                RichInlineMark.UNDERLINE -> span.underline
                RichInlineMark.STRIKE -> span.strike
            }
        }
    }

    /** Computes whether every character in `[start, end)` carries a highlight emphasis. */
    fun rangeHasEmphasis(
        spans: List<NoteSpanModel>,
        start: Int,
        end: Int,
    ): Boolean {
        val s = min(start, end)
        val e = max(start, end)
        if (e <= s) return false
        return isRangeFullyMarked(spans, s, e) { span ->
            span.emphasis in 1..5
        }
    }

    /** Toggles an inline mark (bold/italic/underline/strike) on [start, end). */
    fun toggleInlineMark(
        text: String,
        spans: List<NoteSpanModel>,
        start: Int,
        end: Int,
        mark: RichInlineMark,
    ): Pair<List<NoteSpanModel>, Boolean> {
        val (s, e) = effectiveRange(text, start, end)
        if (e <= s) return spans to false
        val allHaveMark = isRangeFullyMarked(spans, s, e) { span ->
            when (mark) {
                RichInlineMark.BOLD -> span.bold
                RichInlineMark.ITALIC -> span.italic
                RichInlineMark.UNDERLINE -> span.underline
                RichInlineMark.STRIKE -> span.strike
            }
        }
        val turnOn = !allHaveMark
        val updated = transformRange(spans, s, e) { span ->
            when (mark) {
                RichInlineMark.BOLD -> span.copy(bold = turnOn)
                RichInlineMark.ITALIC -> span.copy(italic = turnOn)
                RichInlineMark.UNDERLINE -> span.copy(underline = turnOn)
                RichInlineMark.STRIKE -> span.copy(strike = turnOn)
            }
        }
        return normalizeSpans(updated, text.length) to turnOn
    }

    /** Applies pending typing marks to a newly inserted character range without altering the rest of the line. */
    fun applyTypingMarks(
        textLength: Int,
        spans: List<NoteSpanModel>,
        insertStart: Int,
        insertLength: Int,
        bold: Boolean,
        italic: Boolean,
        underline: Boolean,
        strike: Boolean,
        emphasis: Int? = null,
        updateEmphasis: Boolean = false,
    ): List<NoteSpanModel> {
        if (insertLength <= 0) return spans
        val s = insertStart.coerceIn(0, textLength)
        val e = (insertStart + insertLength).coerceIn(s, textLength)
        if (e <= s) return spans
        val validEmphasis = emphasis?.takeIf { it in 1..5 }
        val updated = transformRange(spans, s, e) { sp ->
            sp.copy(
                bold = bold,
                italic = italic,
                underline = underline,
                strike = strike,
                emphasis = if (updateEmphasis) validEmphasis else sp.emphasis,
            )
        }
        return normalizeSpans(updated, textLength)
    }

    /** Applies or clears 5-color highlight (`emphasis` 1..5, or null to clear). */
    fun applyEmphasis(
        text: String,
        spans: List<NoteSpanModel>,
        start: Int,
        end: Int,
        emphasis: Int?,
    ): List<NoteSpanModel> {
        val (s, e) = effectiveRange(text, start, end)
        if (e <= s) return spans
        val valid = emphasis?.takeIf { it in 1..5 }
        val updated = transformRange(spans, s, e) { it.copy(emphasis = valid) }
        return normalizeSpans(updated, text.length)
    }

    /** Applies or removes a hyperlink URL on [start, end). */
    fun applyLink(
        text: String,
        spans: List<NoteSpanModel>,
        start: Int,
        end: Int,
        url: String?,
    ): List<NoteSpanModel> {
        val (s, e) = effectiveRange(text, start, end)
        if (e <= s) return spans
        val cleanUrl = url?.trim()?.takeIf { it.isNotEmpty() }
        val updated = transformRange(spans, s, e) { it.copy(link = cleanUrl) }
        return normalizeSpans(updated, text.length)
    }

    /** Increases or decreases paragraph indent level (`0..8`) for affected paragraphs. */
    fun changeIndent(
        text: String,
        spans: List<NoteSpanModel>,
        start: Int,
        end: Int,
        delta: Int,
    ): List<NoteSpanModel> {
        val paragraphs = selectedParagraphRanges(text, start, end)
        if (paragraphs.isEmpty()) return spans
        var current = spans
        for (para in paragraphs) {
            val pStart = para.first
            val pEnd = if (para.isEmpty()) pStart else para.last + 1
            if (pEnd <= pStart) continue
            current = transformRange(current, pStart, pEnd) {
                it.copy(indent = (it.indent + delta).coerceIn(0, 8))
            }
        }
        return normalizeSpans(current, text.length)
    }

    /** Toggles block quote styling on all affected paragraphs. */
    fun toggleBlockQuote(
        text: String,
        spans: List<NoteSpanModel>,
        start: Int,
        end: Int,
    ): List<NoteSpanModel> {
        val paragraphs = selectedParagraphRanges(text, start, end)
        if (paragraphs.isEmpty()) return spans
        val allQuoted = paragraphs.all { para ->
            val pStart = para.first
            val pEnd = if (para.isEmpty()) pStart else para.last + 1
            val endWithNl = if (pEnd < text.length && text[pEnd] == '\n') pEnd + 1 else pEnd
            endWithNl <= pStart || isRangeFullyMarked(spans, pStart, endWithNl) { it.quote }
        }
        val nextQuote = !allQuoted
        var current = spans
        for (para in paragraphs) {
            val pStart = para.first
            val pEnd = if (para.isEmpty()) pStart else para.last + 1
            val endWithNl = if (pEnd < text.length && text[pEnd] == '\n') pEnd + 1 else pEnd
            if (endWithNl <= pStart) continue
            current = transformRange(current, pStart, endWithNl) { it.copy(quote = nextQuote) }
        }
        return normalizeSpans(current, text.length)
    }

    /**
     * Toggles the checklist state (`checked`) of the paragraph containing [offset].
     * Returns null if the paragraph is not a checklist item.
     */
    fun toggleChecklistAt(
        text: String,
        spans: List<NoteSpanModel>,
        offset: Int,
    ): ChecklistToggleResult? {
        val para = paragraphRange(text, offset)
        val pStart = para.first
        val pEnd = if (para.isEmpty()) pStart else para.last + 1
        if (pEnd <= pStart) return null
        val paraSpan = spans.firstOrNull { span ->
            span.start < pEnd && (span.start + span.length) > pStart &&
                (span.style == NoteParagraphStyle.CHECKLIST || span.checked != null)
        } ?: return null

        val nextChecked = !(paraSpan.checked ?: false)
        val updated = transformRange(spans, pStart, pEnd) {
            it.copy(style = NoteParagraphStyle.CHECKLIST, checked = nextChecked)
        }
        return ChecklistToggleResult(
            spans = normalizeSpans(updated, text.length),
            paragraphStart = pStart,
            newChecked = nextChecked,
        )
    }

    /**
     * Moves the paragraph containing [cursorOffset] up (`direction = -1`) or down (`direction = +1`),
     * preserving all inline and paragraph spans.
     */
    fun moveParagraph(
        text: String,
        spans: List<NoteSpanModel>,
        cursorOffset: Int,
        direction: Int,
    ): ParagraphMoveResult {
        if (text.isEmpty() || direction == 0) {
            return ParagraphMoveResult(text, spans, cursorOffset.coerceIn(0, text.length))
        }
        val lines = text.split('\n')
        if (lines.size <= 1) {
            return ParagraphMoveResult(text, spans, cursorOffset.coerceIn(0, text.length))
        }

        // Compute [start, end) of each line in original text.
        val lineRanges = mutableListOf<IntRange>()
        var pos = 0
        for (line in lines) {
            lineRanges += pos until (pos + line.length)
            pos += line.length + 1
        }

        val safeCursor = cursorOffset.coerceIn(0, text.length)
        val currentIdx = lineRanges.indexOfLast { it.first <= safeCursor }
        val targetIdx = (currentIdx + if (direction < 0) -1 else 1).coerceIn(0, lines.lastIndex)
        if (targetIdx == currentIdx) {
            return ParagraphMoveResult(text, spans, safeCursor)
        }

        val firstIdx = min(currentIdx, targetIdx)
        val secondIdx = max(currentIdx, targetIdx)
        val firstRange = lineRanges[firstIdx]
        val secondRange = lineRanges[secondIdx]
        val firstLen = lines[firstIdx].length
        val secondLen = lines[secondIdx].length

        val newLines = lines.toMutableList()
        val tmp = newLines[firstIdx]
        newLines[firstIdx] = newLines[secondIdx]
        newLines[secondIdx] = tmp
        val newText = newLines.joinToString("\n")

        // New start positions for the swapped paragraphs:
        // first paragraph moves to firstRange.first + secondLen + 1
        // second paragraph moves to firstRange.first
        val firstDelta = secondLen + 1
        val secondDelta = -(firstLen + 1)

        val movedSpans = mutableListOf<NoteSpanModel>()
        val firstEnd = firstRange.first + firstLen
        val secondEnd = secondRange.first + secondLen
        for (span in spans) {
            val sStart = span.start
            val sEnd = span.start + span.length
            if (sEnd <= firstRange.first || sStart >= secondEnd) {
                movedSpans += span
                continue
            }

            // Keep both tails of a multi-line span and move the separator to the new line break.
            fun copySegment(start: Int, end: Int, delta: Int = 0) {
                val from = max(sStart, start)
                val to = min(sEnd, end)
                if (from < to) movedSpans += span.copy(start = from + delta, length = to - from)
            }
            copySegment(0, firstRange.first)
            copySegment(firstRange.first, firstEnd, firstDelta)
            copySegment(firstEnd, secondRange.first, secondLen - firstLen)
            copySegment(secondRange.first, secondEnd, secondDelta)
            copySegment(secondEnd, text.length)
        }

        val offsetInCurrentLine = (safeCursor - lineRanges[currentIdx].first).coerceIn(0, lines[currentIdx].length)
        val newCurrentLineStart = if (currentIdx == firstIdx) {
            firstRange.first + firstDelta
        } else {
            firstRange.first
        }
        val newCursor = (newCurrentLineStart + offsetInCurrentLine).coerceIn(0, newText.length)

        return ParagraphMoveResult(
            text = newText,
            spans = normalizeSpans(movedSpans, newText.length),
            newCursorOffset = newCursor,
        )
    }

    /** Converts a paragraph style into Skykeep UniFFI [NFormat.Style]. */
    fun toStyleFormat(style: Int?): NFormat = NFormat.Style(style?.toUInt())

    /** Converts an inline mark toggle into Skykeep UniFFI [NFormat.Mark]. */
    fun toMarkFormat(mark: RichInlineMark, on: Boolean): NFormat = NFormat.Mark(
        mark = when (mark) {
            RichInlineMark.BOLD -> NMark.BOLD
            RichInlineMark.ITALIC -> NMark.ITALIC
            RichInlineMark.UNDERLINE -> NMark.UNDERLINE
            RichInlineMark.STRIKE -> NMark.STRIKE
        },
        on = on,
    )

    /** Converts an indent delta into Skykeep UniFFI [NFormat.Indent]. */
    fun toIndentFormat(delta: Int): NFormat = NFormat.Indent(delta)

    /**
     * Exports note text, rich [spans], and table [attachments] to clean Markdown.
     */
    fun exportToMarkdown(
        text: String,
        spans: List<NoteSpanModel>,
        attachments: List<NoteAttachmentModel> = emptyList(),
    ): String {
        val raw = text.replace("\u200B", "").replace("\uFFFC", "")
        val lines = raw.split('\n')
        val numberedCounters = mutableMapOf<Int, Int>()
        val out = StringBuilder()
        var offset = 0

        for (lineIdx in lines.indices) {
            val line = lines[lineIdx]
            val lineStart = offset
            val lineEnd = offset + line.length
            offset = lineEnd + 1

            val paraSpan = spans.firstOrNull { sp ->
                sp.start <= lineStart && (sp.start + sp.length) > lineStart
            } ?: spans.firstOrNull { sp ->
                sp.start >= lineStart && sp.start < lineEnd
            }

            val indentLevel = (paraSpan?.indent ?: 0).coerceIn(0, 8)
            val style = paraSpan?.style
            val quote = paraSpan?.quote == true

            if (style != NoteParagraphStyle.NUMBERED) {
                numberedCounters.remove(indentLevel)
            }

            val prefix = buildString {
                if (indentLevel > 0) repeat(indentLevel) { append("  ") }
                if (quote) append("> ")
                when (style) {
                    NoteParagraphStyle.TITLE -> append("# ")
                    NoteParagraphStyle.HEADING -> append("## ")
                    NoteParagraphStyle.SUBHEADING -> append("### ")
                    NoteParagraphStyle.BULLET, NoteParagraphStyle.DASH -> append("- ")
                    NoteParagraphStyle.NUMBERED -> {
                        val n = (numberedCounters[indentLevel] ?: 0) + 1
                        numberedCounters[indentLevel] = n
                        append("$n. ")
                    }
                    NoteParagraphStyle.CHECKLIST -> {
                        append(if (paraSpan?.checked == true) "- [x] " else "- [ ] ")
                    }
                }
            }

            val formattedLine = if (line.isEmpty()) {
                ""
            } else if (style == NoteParagraphStyle.MONOSPACED) {
                "`$line`"
            } else {
                formatLineInlineMarkdown(
                    fullText = raw,
                    lineStart = lineStart,
                    lineEnd = lineEnd,
                    spans = spans,
                    isHeading = style == NoteParagraphStyle.TITLE ||
                        style == NoteParagraphStyle.HEADING ||
                        style == NoteParagraphStyle.SUBHEADING,
                )
            }

            out.append(prefix).append(formattedLine)
            if (lineIdx < lines.lastIndex) out.append('\n')
        }

        val tables = attachments.filter { it.kind == "table" && !it.tableRows.isNullOrEmpty() }
        for (table in tables) {
            val rows = table.tableRows ?: continue
            val colCount = rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: continue
            if (out.isNotEmpty() && !out.endsWith("\n\n")) {
                out.append(if (out.endsWith('\n')) "\n" else "\n\n")
            }
            rows.forEachIndexed { rIdx, row ->
                val cells = (0 until colCount).map { c ->
                    row.getOrNull(c).orEmpty().replace("|", "\\|").replace("\n", " ")
                }
                out.append("| ").append(cells.joinToString(" | ")).append(" |\n")
                if (rIdx == 0) {
                    out.append("| ").append((0 until colCount).joinToString(" | ") { "---" }).append(" |\n")
                }
            }
        }

        return out.toString().trimEnd()
    }

    private fun formatLineInlineMarkdown(
        fullText: String,
        lineStart: Int,
        lineEnd: Int,
        spans: List<NoteSpanModel>,
        isHeading: Boolean,
    ): String {
        val overlapping = spans.filter { it.start < lineEnd && (it.start + it.length) > lineStart }
        if (overlapping.isEmpty()) return fullText.substring(lineStart, lineEnd)

        val points = sortedSetOf(lineStart, lineEnd)
        for (sp in overlapping) {
            points += max(lineStart, sp.start)
            points += min(lineEnd, sp.start + sp.length)
        }
        val sorted = points.toList()
        val sb = StringBuilder()
        for (i in 0 until sorted.lastIndex) {
            val segStart = sorted[i]
            val segEnd = sorted[i + 1]
            if (segEnd <= segStart) continue
            var chunk = fullText.substring(segStart, segEnd)
            val active = overlapping.firstOrNull { it.start <= segStart && (it.start + it.length) >= segEnd }
            if (active != null && chunk.isNotBlank()) {
                val link = active.link?.takeIf { it.isNotBlank() }
                if (active.strike) chunk = "~~$chunk~~"
                if (active.italic) chunk = "*$chunk*"
                if (active.bold && !isHeading) chunk = "**$chunk**"
                if (link != null) chunk = "[$chunk]($link)"
            }
            sb.append(chunk)
        }
        return sb.toString()
    }

    /** Normalizes, clamps, sorts, and coalesces adjacent identical spans. */
    fun normalizeSpans(spans: List<NoteSpanModel>, textLength: Int): List<NoteSpanModel> {
        if (spans.isEmpty() || textLength <= 0) return emptyList()
        val cleaned = spans.mapNotNull { span ->
            val s = span.start.coerceIn(0, textLength)
            val e = (span.start + span.length).coerceIn(s, textLength)
            if (e > s && !span.isDefaultEmpty()) span.copy(start = s, length = e - s) else null
        }.sortedWith(compareBy<NoteSpanModel> { it.start }.thenBy { it.length })

        if (cleaned.isEmpty()) return emptyList()
        val merged = mutableListOf(cleaned.first())
        for (i in 1 until cleaned.size) {
            val prev = merged.last()
            val cur = cleaned[i]
            if (prev.start + prev.length == cur.start && prev.sameFormattingAs(cur)) {
                merged[merged.lastIndex] = prev.copy(length = prev.length + cur.length)
            } else {
                merged += cur
            }
        }
        return merged
    }

    private fun effectiveRange(text: String, start: Int, end: Int): Pair<Int, Int> {
        val s = min(start, end).coerceIn(0, text.length)
        val e = max(start, end).coerceIn(0, text.length)
        if (e > s) return s to e
        // When selection is collapsed, apply to current paragraph.
        val para = paragraphRange(text, s)
        val pEnd = if (para.isEmpty()) para.first else para.last + 1
        return para.first to pEnd
    }

    private fun isRangeFullyMarked(
        spans: List<NoteSpanModel>,
        start: Int,
        end: Int,
        predicate: (NoteSpanModel) -> Boolean,
    ): Boolean {
        if (end <= start) return false
        var coveredUntil = start
        val relevant = spans
            .filter { it.start < end && (it.start + it.length) > start && predicate(it) }
            .sortedBy { it.start }
        for (sp in relevant) {
            if (sp.start > coveredUntil) return false
            coveredUntil = max(coveredUntil, min(end, sp.start + sp.length))
            if (coveredUntil >= end) return true
        }
        return coveredUntil >= end
    }

    private fun transformRange(
        spans: List<NoteSpanModel>,
        rangeStart: Int,
        rangeEnd: Int,
        mutate: (NoteSpanModel) -> NoteSpanModel,
    ): List<NoteSpanModel> {
        if (rangeEnd <= rangeStart) return spans
        val result = mutableListOf<NoteSpanModel>()
        val coveredIntervals = mutableListOf<IntRange>()

        for (span in spans) {
            val sStart = span.start
            val sEnd = span.start + span.length
            if (sEnd <= rangeStart || sStart >= rangeEnd) {
                result += span
                continue
            }
            // Left untouched segment
            if (sStart < rangeStart) {
                result += span.copy(start = sStart, length = rangeStart - sStart)
            }
            // Overlapping mutated segment
            val midStart = max(sStart, rangeStart)
            val midEnd = min(sEnd, rangeEnd)
            if (midEnd > midStart) {
                result += mutate(span.copy(start = midStart, length = midEnd - midStart))
                coveredIntervals += midStart until midEnd
            }
            // Right untouched segment
            if (sEnd > rangeEnd) {
                result += span.copy(start = rangeEnd, length = sEnd - rangeEnd)
            }
        }

        // Fill any gaps in [rangeStart, rangeEnd) that had no existing span.
        coveredIntervals.sortBy { it.first }
        var cursor = rangeStart
        for (iv in coveredIntervals) {
            if (iv.first > cursor) {
                result += mutate(NoteSpanModel(start = cursor, length = iv.first - cursor))
            }
            cursor = max(cursor, iv.last + 1)
        }
        if (cursor < rangeEnd) {
            result += mutate(NoteSpanModel(start = cursor, length = rangeEnd - cursor))
        }
        return result
    }
}

private fun NoteSpanModel.isDefaultEmpty(): Boolean =
    style == null &&
        indent == 0 &&
        checked == null &&
        !bold &&
        !italic &&
        !underline &&
        !strike &&
        link == null &&
        attachment == null &&
        !quote &&
        emphasis == null

private fun NoteSpanModel.sameFormattingAs(other: NoteSpanModel): Boolean =
    style == other.style &&
        indent == other.indent &&
        checked == other.checked &&
        bold == other.bold &&
        italic == other.italic &&
        underline == other.underline &&
        strike == other.strike &&
        link == other.link &&
        attachment == other.attachment &&
        quote == other.quote &&
        emphasis == other.emphasis

/**
 * Editable Jetpack Compose [VisualTransformation] that renders Apple Notes / Skykeep
 * rich spans (titles, headings, monospaced, bold/italic/underline/strike, 5-color highlights,
 * hyperlinks, blockquotes, indentation, and bullet/dash/numbered/checklist prefixes) with
 * exact bidirectional cursor and selection [OffsetMapping].
 */
class RichTextVisualTransformation(
    private val spans: List<NoteSpanModel>,
    private val accentColor: Color = NotesPalette.Yellow,
    private val mutedColor: Color = Color(0xFF8E8E93),
    private val codeBackground: Color = Color(0x148E8E93),
    private val darkTheme: Boolean = false,
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty()) {
            return TransformedText(text, OffsetMapping.Identity)
        }

        // Precompute paragraph prefixes (indent spaces, quote bar, list/checklist marker)
        // and build an exact original->transformed offset table.
        val lineStarts = mutableListOf(0)
        for (i in raw.indices) {
            if (raw[i] == '\n') {
                lineStarts += (i + 1)
            }
        }

        val origToTrans = IntArray(raw.length + 1)
        val transToOrigList = mutableListOf<Int>()
        val builder = AnnotatedString.Builder()

        val numberedCounters = mutableMapOf<Int, Int>()
        val prefixRanges = mutableListOf<IntRange>()
        var pendingParaStyle: androidx.compose.ui.text.ParagraphStyle? = null
        var pendingParaStart = 0
        var pendingParaEnd = 0
        fun flushPendingParaStyle() {
            val st = pendingParaStyle
            if (st != null && pendingParaEnd > pendingParaStart) {
                builder.addStyle(st, pendingParaStart, pendingParaEnd)
            }
            pendingParaStyle = null
        }

        // Precompute per-line ParagraphStyle so we know where MultiParagraph will split paragraphs.
        val lineMeta = lineStarts.indices.map { lineIdx ->
            val lineStart = lineStarts[lineIdx]
            val lineEnd = if (lineIdx + 1 < lineStarts.size) lineStarts[lineIdx + 1] - 1 else raw.length
            val paraSpan = RichSpanEngine.paragraphSpanForLine(spans, lineStart, lineEnd)
            val indentLevel = (paraSpan?.indent ?: 0).coerceIn(0, 8)
            val style = paraSpan?.style
            val quote = paraSpan?.quote == true
            val isChecklist = style == NoteParagraphStyle.CHECKLIST
            val lineParaStyle = if (style != null || quote || indentLevel > 0) {
                val paraLineHeight = when (style) {
                    NoteParagraphStyle.TITLE -> 32.sp
                    NoteParagraphStyle.HEADING -> 26.sp
                    NoteParagraphStyle.SUBHEADING -> 22.5.sp
                    NoteParagraphStyle.MONOSPACED -> 20.sp
                    NoteParagraphStyle.CHECKLIST -> 25.sp
                    null -> androidx.compose.ui.unit.TextUnit.Unspecified
                    else -> 22.5.sp
                }
                val totalIndentSp = (if (quote) 14 else 0) +
                    (if (isChecklist) 30 else 0) +
                    indentLevel * 18
                val textIndent = if (totalIndentSp > 0) {
                    TextIndent(firstLine = totalIndentSp.sp, restLine = totalIndentSp.sp)
                } else {
                    null
                }
                androidx.compose.ui.text.ParagraphStyle(
                    lineHeight = paraLineHeight,
                    lineHeightStyle = if (style != null) {
                        LineHeightStyle(
                            alignment = LineHeightStyle.Alignment.Center,
                            trim = if (isChecklist) LineHeightStyle.Trim.None else LineHeightStyle.Trim.Both,
                        )
                    } else {
                        null
                    },
                    textIndent = textIndent,
                )
            } else {
                null
            }
            Triple(paraSpan, indentLevel, lineParaStyle)
        }

        for (lineIdx in lineStarts.indices) {
            val lineStart = lineStarts[lineIdx]
            val lineEnd = if (lineIdx + 1 < lineStarts.size) lineStarts[lineIdx + 1] - 1 else raw.length
            val paraTransStart = builder.length

            val (paraSpan, indentLevel, computedParaStyle) = lineMeta[lineIdx]
            val style = paraSpan?.style

            val prefix = buildString {
                when (style) {
                    NoteParagraphStyle.BULLET -> append("• ")
                    NoteParagraphStyle.DASH -> append("— ")
                    NoteParagraphStyle.NUMBERED -> {
                        val nextNum = (numberedCounters[indentLevel] ?: 0) + 1
                        numberedCounters[indentLevel] = nextNum
                        append("$nextNum. ")
                    }
                    NoteParagraphStyle.CHECKLIST -> Unit
                }
            }

            if (style != NoteParagraphStyle.NUMBERED) {
                numberedCounters.remove(indentLevel)
            }

            if (prefix.isNotEmpty()) {
                val prefixStart = builder.length
                builder.append(prefix)
                prefixRanges += prefixStart until builder.length
                builder.addStyle(
                    SpanStyle(color = mutedColor, fontWeight = FontWeight.SemiBold),
                    prefixStart,
                    builder.length,
                )
                repeat(prefix.length) {
                    transToOrigList += lineStart
                }
            }

            // Copy line characters, hiding inline U+FFFC attachment placeholders.
            for (origIdx in lineStart until lineEnd) {
                origToTrans[origIdx] = builder.length
                val ch = raw[origIdx]
                if (ch != '\uFFFC') {
                    builder.append(ch)
                    transToOrigList += origIdx
                }
            }

            // Handle trailing '\n': at a ParagraphStyle boundary, Compose MultiParagraph already
            // starts a new vertical paragraph; leaving '\n' inside the preceding paragraph causes
            // StaticLayout to render a synthetic ghost blank line (~22.5sp gap). Replacing the
            // boundary '\n' with '\u200B' eliminates the ghost line while preserving 1-to-1 offsets.
            val hasNextLine = lineIdx + 1 < lineStarts.size
            if (hasNextLine) {
                val isStyleBoundaryAfter = computedParaStyle != lineMeta[lineIdx + 1].third
                origToTrans[lineEnd] = builder.length
                builder.append(if (isStyleBoundaryAfter) '\u200B' else '\n')
                transToOrigList += lineEnd
            }

            val paraTransEnd = builder.length
            val lineParaStyle = if (paraTransEnd > paraTransStart) computedParaStyle else null
            if (lineParaStyle == pendingParaStyle && lineParaStyle != null) {
                pendingParaEnd = paraTransEnd
            } else {
                flushPendingParaStyle()
                if (lineParaStyle != null) {
                    pendingParaStyle = lineParaStyle
                    pendingParaStart = paraTransStart
                    pendingParaEnd = paraTransEnd
                }
            }
        }
        flushPendingParaStyle()
        origToTrans[raw.length] = builder.length
        transToOrigList += raw.length

        // Apply rich SpanStyles mapped through origToTrans.
        for (span in spans) {
            val sOrig = span.start.coerceIn(0, raw.length)
            val eOrig = (span.start + span.length).coerceIn(sOrig, raw.length)
            if (eOrig <= sOrig) continue
            val sTrans = origToTrans[sOrig]
            val eTrans = origToTrans[eOrig]
            if (eTrans <= sTrans) continue

            val spanStyle = buildSpanStyle(span)
            builder.addStyle(spanStyle, sTrans, eTrans)
        }

        // Keep list prefixes free of underline/strikethrough/highlight leaked from multi-line spans.
        for (range in prefixRanges) {
            builder.addStyle(
                SpanStyle(
                    color = mutedColor,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = TextDecoration.None,
                    background = Color.Transparent,
                ),
                range.first,
                range.last + 1,
            )
        }

        val transformed = builder.toAnnotatedString()
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                return origToTrans[offset.coerceIn(0, raw.length)]
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clamped = offset.coerceIn(0, transToOrigList.lastIndex)
                return transToOrigList[clamped]
            }
        }

        return TransformedText(transformed, mapping)
    }

    private fun buildSpanStyle(span: NoteSpanModel): SpanStyle {
        val fontSize = when (span.style) {
            NoteParagraphStyle.TITLE -> 26.sp
            NoteParagraphStyle.HEADING -> 21.sp
            NoteParagraphStyle.SUBHEADING -> 17.sp
            NoteParagraphStyle.MONOSPACED -> 14.sp
            else -> androidx.compose.ui.unit.TextUnit.Unspecified
        }
        val fontWeight = when {
            span.bold -> FontWeight.Bold
            span.style == NoteParagraphStyle.TITLE -> FontWeight.Bold
            span.style == NoteParagraphStyle.HEADING -> FontWeight.Bold
            span.style == NoteParagraphStyle.SUBHEADING -> FontWeight.SemiBold
            else -> null
        }
        val fontFamily = if (span.style == NoteParagraphStyle.MONOSPACED) FontFamily.Monospace else null
        val fontStyle = if (span.italic) FontStyle.Italic else null

        val decorations = mutableListOf<TextDecoration>()
        if (span.underline || !span.link.isNullOrBlank()) decorations += TextDecoration.Underline
        if (span.strike || span.checked == true) decorations += TextDecoration.LineThrough
        val decoration = when (decorations.size) {
            0 -> null
            1 -> decorations.first()
            else -> TextDecoration.combine(decorations)
        }

        val highlight = NotesPalette.highlightColor(span.emphasis)
        val background = when {
            highlight != null -> highlight.copy(alpha = if (darkTheme) 0.38f else 0.28f)
            span.style == NoteParagraphStyle.MONOSPACED -> codeBackground
            else -> Color.Unspecified
        }

        val color = when {
            !span.link.isNullOrBlank() -> accentColor
            span.checked == true -> mutedColor
            else -> Color.Unspecified
        }

        return SpanStyle(
            color = color,
            fontSize = fontSize,
            fontWeight = fontWeight,
            fontStyle = fontStyle,
            fontFamily = fontFamily,
            textDecoration = decoration,
            background = background,
        )
    }
}
