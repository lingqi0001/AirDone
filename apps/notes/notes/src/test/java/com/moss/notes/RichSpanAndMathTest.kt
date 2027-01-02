package com.moss.notes

import androidx.compose.ui.text.AnnotatedString
import com.moss.notes.data.MathResultsMode
import com.moss.notes.data.NoteAccountType
import com.moss.notes.data.NoteItemModel
import com.moss.notes.data.NoteSpanModel
import com.moss.notes.editor.EditorSnapshot
import com.moss.notes.editor.MathExpressionEvaluator
import com.moss.notes.editor.NoteParagraphStyle
import com.moss.notes.editor.NoteTableController
import com.moss.notes.editor.NoteUndoRedoStack
import com.moss.notes.editor.RichInlineMark
import com.moss.notes.editor.RichSpanEngine
import com.moss.notes.editor.RichTextVisualTransformation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RichSpanAndMathTest {

    @Test
    fun draftTitleIsNotEditableContentAndUndoRestoresTheOriginalSelection() {
        val local = NoteItemModel(guid = "local-note-1", title = "新建备忘录")
        val cloud = local.copy(guid = "icloud-draft-2", account = NoteAccountType.ICLOUD)
        for (note in listOf(local, cloud)) {
            assertEquals(EditorSnapshot("", emptyList()), RichSpanEngine.initialSnapshot(note))
        }
        assertEquals(cloud.title, RichSpanEngine.initialSnapshot(cloud.copy(guid = "existing")).text)

        val initial = RichSpanEngine.initialSnapshot(local.copy(body = "Title\nBody"))
        val history = NoteUndoRedoStack()
        history.reset(initial)
        history.push(initial.copy(text = "Title\nBody!"))
        assertEquals(EditorSnapshot("Title\nBody", listOf(
            NoteSpanModel(start = 0, length = 5, style = NoteParagraphStyle.TITLE, bold = true),
        ), 10, 10), history.undo())
    }

    @Test
    fun togglingTypingMarksDoesNotAddOrClearHighlight() {
        val spans = listOf(NoteSpanModel(start = 0, length = 1, emphasis = 2))
        val marked = RichSpanEngine.applyTypingMarks(
            textLength = 2, spans = spans, insertStart = 0, insertLength = 2,
            bold = true, italic = false, underline = false, strike = false,
        )
        assertEquals(listOf(spans.single().copy(bold = true), NoteSpanModel(start = 1, length = 1, bold = true)), marked)

        assertTrue(RichSpanEngine.rangeHasEmphasis(spans, 0, 1))
        assertFalse(RichSpanEngine.rangeHasEmphasis(spans, 0, 2))
        val highlighted = RichSpanEngine.applyTypingMarks(
            textLength = 2, spans = emptyList(), insertStart = 0, insertLength = 2,
            bold = false, italic = false, underline = false, strike = false,
            emphasis = 5, updateEmphasis = true,
        )
        assertEquals(listOf(NoteSpanModel(start = 0, length = 2, emphasis = 5)), highlighted)
        val cleared = RichSpanEngine.applyTypingMarks(
            textLength = 2, spans = highlighted, insertStart = 0, insertLength = 2,
            bold = false, italic = false, underline = false, strike = false,
            emphasis = null, updateEmphasis = true,
        )
        assertTrue(cleared.isEmpty())
    }

    @Test
    fun spanOffsetCarryOnInsertDeleteAndReplace() {
        val oldText = "Hello World"
        val spans = listOf(NoteSpanModel(start = 6, length = 5, bold = true))

        // Insert prefix "Say " -> "World" shifts from 6..11 to 10..15
        val afterPrefix = RichSpanEngine.adjustSpansForTextEdit(oldText, "Say Hello World", spans)
        assertEquals(1, afterPrefix.size)
        assertEquals(10, afterPrefix[0].start)
        assertEquals(5, afterPrefix[0].length)

        // Insert inside bold span -> "WorXYZld" expands from length 5 to 8
        val afterInnerInsert = RichSpanEngine.adjustSpansForTextEdit(oldText, "Hello WorXYZld", spans)
        assertEquals(6, afterInnerInsert[0].start)
        assertEquals(8, afterInnerInsert[0].length)

        // Delete part of bold span -> "Hello Wo" shrinks from length 5 to 2
        val afterTailDelete = RichSpanEngine.adjustSpansForTextEdit(oldText, "Hello Wo", spans)
        assertEquals(6, afterTailDelete[0].start)
        assertEquals(2, afterTailDelete[0].length)
    }

    @Test
    fun inlineMarksHighlightLinkIndentQuoteAndChecklistToggle() {
        val text = "Title\nBuy milk\nCall mom"
        var spans = RichSpanEngine.applyParagraphStyle(text, emptyList(), 0, 5, NoteParagraphStyle.TITLE)
        spans = RichSpanEngine.applyParagraphStyle(text, spans, 6, 14, NoteParagraphStyle.CHECKLIST)

        // Toggle bold on "Buy"
        val (boldSpans, turnedOn) = RichSpanEngine.toggleInlineMark(text, spans, 6, 9, RichInlineMark.BOLD)
        assertTrue(turnedOn)
        assertTrue(boldSpans.any { it.start == 6 && it.length == 3 && it.bold })

        // Toggle bold again -> off
        val (unboldSpans, turnedOnAgain) = RichSpanEngine.toggleInlineMark(text, boldSpans, 6, 9, RichInlineMark.BOLD)
        assertFalse(turnedOnAgain)
        assertFalse(unboldSpans.any { it.start == 6 && it.bold })

        // 5-color emphasis & hyperlink
        val emphasized = RichSpanEngine.applyEmphasis(text, unboldSpans, 10, 14, 3)
        assertTrue(emphasized.any { it.start == 10 && it.length == 4 && it.emphasis == 3 })
        val linked = RichSpanEngine.applyLink(text, emphasized, 15, 23, "https://apple.com")
        assertTrue(linked.any { it.start == 15 && it.length == 8 && it.link == "https://apple.com" })

        // Indent and quote
        val indented = RichSpanEngine.changeIndent(text, linked, 6, 14, +1)
        assertTrue(indented.any { it.start == 6 && it.indent == 1 })
        val quoted = RichSpanEngine.toggleBlockQuote(text, indented, 15, 23)
        assertTrue(quoted.any { it.start == 15 && it.quote })

        // Checklist toggle
        val checkedResult = RichSpanEngine.toggleChecklistAt(text, quoted, 8)
        assertNotNull(checkedResult)
        assertTrue(checkedResult!!.newChecked)
        assertEquals(6, checkedResult.paragraphStart)
        assertTrue(checkedResult.spans.any { it.start == 6 && it.checked == true })
    }

    @Test
    fun moveParagraphUpAndDownPreservesSpansAndCursor() {
        val text = "First\nSecond\nThird"
        val spans = listOf(
            NoteSpanModel(start = 6, length = 6, bold = true), // "Second"
            NoteSpanModel(start = 13, length = 5, italic = true), // "Third"
        )

        // Move "Second" up -> "Second\nFirst\nThird"
        val movedUp = RichSpanEngine.moveParagraph(text, spans, cursorOffset = 8, direction = -1)
        assertEquals("Second\nFirst\nThird", movedUp.text)
        assertEquals(2, movedUp.newCursorOffset)
        assertTrue(movedUp.spans.any { it.start == 0 && it.length == 6 && it.bold })
        assertTrue(movedUp.spans.any { it.start == 13 && it.length == 5 && it.italic })

        // Move "Second" back down -> "First\nSecond\nThird"
        val movedDown = RichSpanEngine.moveParagraph(movedUp.text, movedUp.spans, movedUp.newCursorOffset, direction = +1)
        assertEquals(text, movedDown.text)
        assertEquals(8, movedDown.newCursorOffset)
        assertTrue(movedDown.spans.any { it.start == 6 && it.length == 6 && it.bold })
    }

    @Test
    fun selectionEndingAtNextLineStartDoesNotFormatThatLine() {
        val text = "One\nTwo"
        for ((start, end) in listOf(0 to 4, 4 to 0)) {
            val styled = RichSpanEngine.applyParagraphStyle(text, emptyList(), start, end, NoteParagraphStyle.HEADING)
            // Covers "One\n" (indices 0..3) so newline-owned paragraph style syncs cleanly without touching "Two" (4..6).
            assertEquals(listOf(NoteSpanModel(start = 0, length = 4, style = NoteParagraphStyle.HEADING)), styled)
        }
        assertEquals(listOf(4 until 7), RichSpanEngine.selectedParagraphRanges(text, 4, 4))
    }

    @Test
    fun movingParagraphPreservesFormattingOutsideSwappedLines() {
        val text = "A\nBB\nC\nDD"
        val spans = listOf(NoteSpanModel(start = 0, length = text.length, bold = true))
        val moved = RichSpanEngine.moveParagraph(text, spans, cursorOffset = 3, direction = 1)
        assertEquals("A\nC\nBB\nDD", moved.text)
        assertEquals(spans, moved.spans)
    }

    @Test
    fun visualTransformationOffsetMappingRoundTripsAllPositions() {
        val text = "Heading\nItem one\nItem two\nQuote\nBuy milk"
        val spans = listOf(
            NoteSpanModel(start = 0, length = 7, style = NoteParagraphStyle.HEADING),
            NoteSpanModel(start = 8, length = 8, style = NoteParagraphStyle.NUMBERED, indent = 1),
            NoteSpanModel(start = 17, length = 8, style = NoteParagraphStyle.NUMBERED, indent = 1),
            NoteSpanModel(start = 26, length = 5, quote = true),
            NoteSpanModel(start = 32, length = 8, style = NoteParagraphStyle.CHECKLIST, checked = false),
        )
        val vt = RichTextVisualTransformation(spans = spans)
        val transformed = vt.filter(AnnotatedString(text))

        assertTrue(transformed.text.text.contains("1. Item one"))
        assertTrue(transformed.text.text.contains("2. Item two"))
        assertTrue(transformed.text.text.contains("Quote"))
        assertFalse(transformed.text.text.contains("│ Quote"))
        assertFalse(transformed.text.text.contains("○ "))
        assertFalse(transformed.text.text.contains("● "))
        assertTrue(transformed.text.paragraphStyles.any { it.item.textIndent != null })
        val mergedVt = RichTextVisualTransformation(
            spans = listOf(
                NoteSpanModel(start = 0, length = 10, style = NoteParagraphStyle.CHECKLIST, quote = true),
            ),
        )
        val merged = mergedVt.filter(AnnotatedString("Item1\nItem2"))
        assertEquals(1, merged.text.paragraphStyles.size)

        // Every original offset must round-trip cleanly through originalToTransformed -> transformedToOriginal.
        for (orig in 0..text.length) {
            val trans = transformed.offsetMapping.originalToTransformed(orig)
            assertTrue(trans in 0..transformed.text.length)
            val back = transformed.offsetMapping.transformedToOriginal(trans)
            assertEquals("Round-trip failed at orig=$orig", orig, back)
        }
    }

    @Test
    fun undoRedoStackWorksAndClearsRedoOnNewBranch() {
        val stack = NoteUndoRedoStack(maxHistory = 5)
        stack.reset(EditorSnapshot("a", emptyList(), 1, 1))
        assertFalse(stack.canUndo)
        assertFalse(stack.canRedo)

        stack.push(EditorSnapshot("ab", emptyList(), 2, 2))
        stack.push(EditorSnapshot("abc", emptyList(), 3, 3))
        assertTrue(stack.canUndo)

        assertEquals("ab", stack.undo()?.text)
        assertTrue(stack.canRedo)
        assertEquals("abc", stack.redo()?.text)

        assertEquals("ab", stack.undo()?.text)
        stack.push(EditorSnapshot("abX", emptyList(), 3, 3))
        assertFalse(stack.canRedo)
        assertEquals("ab", stack.undo()?.text)
    }

    @Test
    fun tableControllerEditsRowsColsTsvAndConvertToPlainText() {
        var table = NoteTableController.createEmptyTable(rows = 2, cols = 2, name = "Budget")
        table = NoteTableController.updateCell(table, 0, 0, "Item")
        table = NoteTableController.updateCell(table, 0, 1, "Cost")
        table = NoteTableController.updateCell(table, 1, 0, "Coffee")
        table = NoteTableController.updateCell(table, 1, 1, "5")

        assertEquals("Item\tCost\nCoffee\t5", NoteTableController.toTsv(table))
        assertEquals("Item  |  Cost\nCoffee  |  5", NoteTableController.toPlainText(table))

        table = NoteTableController.addRow(table)
        table = NoteTableController.addColumn(table)
        assertEquals(3, table.tableRows?.size)
        assertEquals(3, table.tableRows?.first()?.size)

        table = NoteTableController.deleteRow(table, 2)
        table = NoteTableController.deleteColumn(table, 2)
        assertEquals(2, table.tableRows?.size)
        assertEquals(2, table.tableRows?.first()?.size)

        val (newBody, remaining) = NoteTableController.convertTableToPlainText("Notes", listOf(table), table.id)
        assertTrue(newBody.contains("Coffee  |  5"))
        assertTrue(remaining.isEmpty())
    }

    @Test
    fun mathEvaluatorHandlesExpressionsAndModes() {
        assertEquals(46.0, MathExpressionEvaluator.evaluateExpression("12+34")!!, 1e-9)
        assertEquals(14.0, MathExpressionEvaluator.evaluateExpression("2 + 3 * 4")!!, 1e-9)
        assertEquals(20.0, MathExpressionEvaluator.evaluateExpression("(2 + 3) × 4")!!, 1e-9)
        assertEquals(2.5, MathExpressionEvaluator.evaluateExpression("5 ÷ 2")!!, 1e-9)
        assertEquals(256.0, MathExpressionEvaluator.evaluateExpression("2^8")!!, 1e-9)
        assertEquals(-7.0, MathExpressionEvaluator.evaluateExpression("-3 − 4")!!, 1e-9)
        assertNull(MathExpressionEvaluator.evaluateExpression("10 / 0"))
        assertNull(MathExpressionEvaluator.evaluateExpression("12 +"))

        // INSERT mode
        val input = "总计 12+34="
        val inserted = MathExpressionEvaluator.applyMathResult(input, input.length, MathResultsMode.INSERT)
        assertNotNull(inserted)
        assertTrue(inserted!!.autoInserted)
        assertEquals("总计 12+34=46", inserted.updatedText)

        // SUGGEST mode
        val suggested = MathExpressionEvaluator.applyMathResult(input, input.length, MathResultsMode.SUGGEST)
        assertNotNull(suggested)
        assertFalse(suggested!!.autoInserted)
        assertEquals(input, suggested.updatedText)
        assertEquals("46", suggested.detection.formattedResult)

        // OFF mode
        assertNull(MathExpressionEvaluator.applyMathResult(input, input.length, MathResultsMode.OFF))

        // Plain number without operator should not trigger
        assertNull(MathExpressionEvaluator.detectTrailingExpression("42=", 3))
    }
}
