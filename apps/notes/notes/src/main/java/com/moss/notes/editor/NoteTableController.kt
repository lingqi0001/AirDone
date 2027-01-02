package com.moss.notes.editor
import com.moss.notes.R

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import com.moss.notes.data.NoteAttachmentModel
import java.util.UUID

/**
 * Reserved bridge interface for syncing inline table cell edits to Rust/CloudKit
 * (`quince_icloud::notes::set_table_cell_cloudkit_raw`).
 *
 * Once `set_table_cell_cloudkit_raw` is exported via UniFFI and rebuilt with `cargo-ndk`,
 * provide a concrete implementation backed by `Account` without changing any caller code.
 */
interface TableCloudKitBridge {
    suspend fun setTableCell(
        noteGuid: String,
        attachmentId: String,
        row: Int,
        column: Int,
        text: String,
    ): Result<Unit>
}

object NoOpTableCloudKitBridge : TableCloudKitBridge {
    override suspend fun setTableCell(
        noteGuid: String,
        attachmentId: String,
        row: Int,
        column: Int,
        text: String,
    ): Result<Unit> = Result.success(Unit)
}

/**
 * Inline table editing, TSV/plain-text serialization, clipboard/share actions,
 * and structural row/column mutations.
 */
object NoteTableController {

    fun createEmptyTable(
        rows: Int = 2,
        cols: Int = 2,
        name: String = "Table",
    ): NoteAttachmentModel {
        val safeRows = rows.coerceAtLeast(1)
        val safeCols = cols.coerceAtLeast(1)
        val grid = List(safeRows) { List(safeCols) { "" } }
        return NoteAttachmentModel(
            id = "table-${UUID.randomUUID()}",
            kind = "table",
            name = name,
            uti = "com.apple.notes.table",
            tableRows = grid,
        )
    }

    /** Ensures every row in [table] has equal column count and at least 1x1 dimensions. */
    fun normalizedGrid(table: NoteAttachmentModel): List<List<String>> {
        val raw = table.tableRows.orEmpty()
        if (raw.isEmpty()) return listOf(listOf(""))
        val colCount = raw.maxOf { it.size }.coerceAtLeast(1)
        return raw.map { row ->
            if (row.size >= colCount) row.take(colCount)
            else row + List(colCount - row.size) { "" }
        }
    }

    fun updateCell(
        table: NoteAttachmentModel,
        row: Int,
        col: Int,
        value: String,
    ): NoteAttachmentModel {
        val grid = normalizedGrid(table).map { it.toMutableList() }.toMutableList()
        if (row !in grid.indices || col !in grid[row].indices) return table
        grid[row][col] = value
        return table.copy(tableRows = grid.map { it.toList() })
    }

    fun addRow(
        table: NoteAttachmentModel,
        atIndex: Int? = null,
    ): NoteAttachmentModel {
        val grid = normalizedGrid(table).toMutableList()
        val cols = grid.first().size
        val insertAt = (atIndex ?: grid.size).coerceIn(0, grid.size)
        grid.add(insertAt, List(cols) { "" })
        return table.copy(tableRows = grid)
    }

    fun deleteRow(
        table: NoteAttachmentModel,
        rowIndex: Int,
    ): NoteAttachmentModel {
        val grid = normalizedGrid(table).toMutableList()
        if (grid.size <= 1 || rowIndex !in grid.indices) return table
        grid.removeAt(rowIndex)
        return table.copy(tableRows = grid)
    }

    fun addColumn(
        table: NoteAttachmentModel,
        atIndex: Int? = null,
    ): NoteAttachmentModel {
        val grid = normalizedGrid(table)
        val cols = grid.first().size
        val insertAt = (atIndex ?: cols).coerceIn(0, cols)
        val next = grid.map { row ->
            row.toMutableList().apply { add(insertAt, "") }.toList()
        }
        return table.copy(tableRows = next)
    }

    fun deleteColumn(
        table: NoteAttachmentModel,
        colIndex: Int,
    ): NoteAttachmentModel {
        val grid = normalizedGrid(table)
        val cols = grid.first().size
        if (cols <= 1 || colIndex !in 0 until cols) return table
        val next = grid.map { row ->
            row.toMutableList().apply { removeAt(colIndex) }.toList()
        }
        return table.copy(tableRows = next)
    }

    /** Formats table as Tab-Separated Values (TSV) suitable for spreadsheet/clipboard paste. */
    fun toTsv(table: NoteAttachmentModel): String {
        val grid = normalizedGrid(table)
        return grid.joinToString("\n") { row ->
            row.joinToString("\t") { cell ->
                cell.replace("\t", " ").replace("\r\n", " ").replace("\n", " ")
            }
        }
    }

    /** Formats table as clean plain text for "转换为纯文本" or sharing. */
    fun toPlainText(table: NoteAttachmentModel): String {
        val grid = normalizedGrid(table)
        return grid.mapNotNull { row ->
            val nonEmpty = row.map { it.trim() }.filter { it.isNotEmpty() }
            if (nonEmpty.isEmpty()) null else nonEmpty.joinToString("  |  ")
        }.joinToString("\n")
    }

    /** Copies table TSV to Android system clipboard. */
    fun copyTableToClipboard(context: Context, table: NoteAttachmentModel): String {
        val tsv = toTsv(table)
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(table.name.ifBlank { context.getString(R.string.editor_table) }, tsv))
        return tsv
    }

    /** Creates an Android share chooser [Intent] for sharing the table as plain text. */
    fun createShareTableIntent(table: NoteAttachmentModel): Intent {
        val text = toPlainText(table).ifBlank { toTsv(table) }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, table.name.ifBlank { "Table" })
            putExtra(Intent.EXTRA_TEXT, text)
        }
        return Intent.createChooser(send, null)
    }

    /**
     * Converts the target table into plain text appended to [body] and removes the table
     * from [attachments].
     */
    fun convertTableToPlainText(
        body: String,
        attachments: List<NoteAttachmentModel>,
        tableId: String,
    ): Pair<String, List<NoteAttachmentModel>> {
        val target = attachments.firstOrNull { it.id == tableId && it.kind == "table" }
            ?: return body to attachments
        val plain = toPlainText(target)
        val updatedBody = when {
            plain.isBlank() -> body
            body.isBlank() -> plain
            body.endsWith("\n") -> "$body$plain"
            else -> "$body\n\n$plain"
        }
        val remaining = attachments.filterNot { it.id == tableId }
        return updatedBody to remaining
    }

    /** Deletes a table attachment from [attachments]. */
    fun deleteTable(
        attachments: List<NoteAttachmentModel>,
        tableId: String,
    ): List<NoteAttachmentModel> = attachments.filterNot { it.id == tableId }
}
