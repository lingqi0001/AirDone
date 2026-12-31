package com.todo.app

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.widget.Toast
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import java.io.FileOutputStream
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

internal data class PrintableItem(
    val reminder: ListReminder,
    val accentColor: Color,
    val listName: String? = null,
    val hideDateWhenScheduledToday: Boolean = false,
    val completedLine: String? = null,
)

internal data class PrintableSection(
    val title: String? = null,
    val items: List<PrintableItem>,
)

internal data class PrintableGroup(
    val header: String? = null,
    val headerColor: Color? = null,
    val sections: List<PrintableSection>,
)

internal data class PrintableDocument(
    val title: String,
    val accentColor: Color,
    val groups: List<PrintableGroup>,
    val showFlagIcon: Boolean = true,
)

internal fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}

/**
 * Prints a [PrintableDocument] via Android's native [PrintManager] and [PrintedPdfDocument],
 * avoiding off-screen WebView lifecycle issues and rendering crisp vector output.
 */
internal fun printDocument(context: Context, document: PrintableDocument) {
    val locale = Locale.getDefault()
    val isZh = locale.language == "zh"
    val activity = context.findActivity()
    if (activity == null || activity.isFinishing || activity.isDestroyed) {
        Toast.makeText(
            context.applicationContext,
            SharedText.stringForLanguage(R.string.copy_todo_print_helper_unable_to_start_printing, isZh),
            Toast.LENGTH_SHORT,
        ).show()
        return
    }
    val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager
    if (printManager == null) {
        Toast.makeText(
            activity,
            SharedText.stringForLanguage(R.string.copy_todo_print_helper_print_service_is_unavailable, isZh),
            Toast.LENGTH_SHORT,
        ).show()
        return
    }
    val jobName = document.title.trim().ifBlank { context.getString(R.string.default_list_reminders) }
    runCatching {
        printManager.print(
            jobName,
            TodoPrintDocumentAdapter(activity, jobName, document),
            PrintAttributes.Builder().build(),
        )
    }.onFailure { err ->
        android.util.Log.e("TodoPrint", "Failed to open print preview", err)
        val detail = listOfNotNull(err.javaClass.simpleName, err.message?.takeIf { it.isNotBlank() })
            .joinToString(": ")
        Toast.makeText(
            activity,
            SharedText.stringForLanguage(R.string.copy_todo_print_helper_failed_to_open_print_preview, isZh, "${detail}"),
            Toast.LENGTH_LONG,
        ).show()
    }
}

/**
 * Filters out blank/uncommitted placeholder reminders so only real items are printed.
 */
internal fun ListReminder.isPrintable(): Boolean = title.isNotBlank()

/**
 * Ensures accent colors remain legible on white print paper.
 */
private fun Color.toPrintableArgb(): Int {
    val r = red
    val g = green
    val b = blue
    val luminance = 0.2126f * r + 0.7152f * g + 0.0722f * b
    return if (luminance > 0.72f) {
        Color(
            red = r * 0.55f,
            green = g * 0.55f,
            blue = b * 0.55f,
            alpha = 1f,
        ).toArgb()
    } else {
        copy(alpha = 1f).toArgb()
    }
}

private sealed interface PrintBlock {
    val height: Float
    val keepWithNext: Boolean

    data class DocHeader(
        val titleLayout: StaticLayout,
        val subtitleLayout: StaticLayout,
        val accentArgb: Int,
        override val height: Float,
    ) : PrintBlock {
        override val keepWithNext: Boolean get() = false
    }

    data class GroupHeader(
        val layout: StaticLayout,
        val dotColorArgb: Int?,
        override val height: Float,
    ) : PrintBlock {
        override val keepWithNext: Boolean get() = true
    }

    data class SectionHeader(
        val layout: StaticLayout,
        override val height: Float,
    ) : PrintBlock {
        override val keepWithNext: Boolean get() = true
    }

    data class ReminderRow(
        val item: PrintableItem,
        val showFlagIcon: Boolean,
        val titleLayout: StaticLayout,
        val notesLayout: StaticLayout?,
        val metaParts: List<MetaPart>,
        val metaLinesHeight: Float,
        val extraLineLayouts: List<StaticLayout>,
        val subtaskRows: List<SubtaskRowLayout>,
        val accentArgb: Int,
        val showDivider: Boolean,
        override val height: Float,
    ) : PrintBlock {
        override val keepWithNext: Boolean get() = false
    }

    data class EmptyState(
        val layout: StaticLayout,
        override val height: Float,
    ) : PrintBlock {
        override val keepWithNext: Boolean get() = false
    }
}

private data class SubtaskRowLayout(
    val completed: Boolean,
    val titleLayout: StaticLayout,
    val height: Float,
)

private sealed interface MetaPart {
    val width: Float
    val height: Float

    data class TextPart(
        val text: String,
        val colorArgb: Int,
        val bold: Boolean = false,
        override val width: Float,
        override val height: Float,
    ) : MetaPart

    data class RepeatPart(
        val label: String,
        val colorArgb: Int,
        override val width: Float,
        override val height: Float,
    ) : MetaPart

    data class UrgentPart(
        val colorArgb: Int,
        override val width: Float,
        override val height: Float,
    ) : MetaPart
}

private class TodoPrintDocumentAdapter(
    private val activity: Activity,
    private val jobName: String,
    private val document: PrintableDocument,
) : PrintDocumentAdapter() {

    private var currentAttributes: PrintAttributes = PrintAttributes.Builder().build()
    private var pages: List<List<PrintBlock>> = emptyList()
    private var marginLeft = 36f
    private var marginTop = 36f
    private var marginRight = 36f
    private var marginBottom = 42f
    private var pageWidthPt = 595f
    private var pageHeightPt = 842f

    private val isZh = Locale.getDefault().language == "zh"
    private val is24Hour = android.text.format.DateFormat.is24HourFormat(activity)

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        currentAttributes = newAttributes
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }

        val media = newAttributes.mediaSize
        pageWidthPt = ((media?.widthMils ?: 8268) * 72f / 1000f).coerceAtLeast(240f)
        pageHeightPt = ((media?.heightMils ?: 11693) * 72f / 1000f).coerceAtLeast(320f)
        val minMargins = newAttributes.minMargins
        marginLeft = maxOf(36f, ((minMargins?.leftMils ?: 0) * 72f / 1000f))
        marginTop = maxOf(36f, ((minMargins?.topMils ?: 0) * 72f / 1000f))
        marginRight = maxOf(36f, ((minMargins?.rightMils ?: 0) * 72f / 1000f))
        marginBottom = maxOf(42f, ((minMargins?.bottomMils ?: 0) * 72f / 1000f))

        val contentWidth = (pageWidthPt - marginLeft - marginRight).coerceAtLeast(160f)
        val contentHeight = (pageHeightPt - marginTop - marginBottom).coerceAtLeast(200f)

        val blocks = buildBlocks(contentWidth)
        pages = paginateBlocks(blocks, contentHeight)

        val info = PrintDocumentInfo.Builder(jobName)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(pages.size)
            .build()
        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pageRanges: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback,
    ) {
        val pdf = PrintedPdfDocument(activity, currentAttributes)
        try {
            val totalPages = pages.size
            for (pageIndex in pages.indices) {
                if (!isPageInRange(pageRanges, pageIndex)) continue
                if (cancellationSignal?.isCanceled == true) {
                    callback.onWriteCancelled()
                    return
                }
                val page = pdf.startPage(pageIndex)
                drawPage(page.canvas, pages[pageIndex], pageIndex, totalPages)
                pdf.finishPage(page)
            }
            FileOutputStream(destination.fileDescriptor).use { out ->
                pdf.writeTo(out)
            }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (t: Throwable) {
            callback.onWriteFailed(t.message)
        } finally {
            pdf.close()
        }
    }

    private fun buildBlocks(contentWidth: Float): List<PrintBlock> {
        val blocks = mutableListOf<PrintBlock>()
        val accentArgb = document.accentColor.toPrintableArgb()

        val allItems = document.groups.flatMap { g -> g.sections.flatMap { it.items } }
        val totalCount = allItems.size
        val completedCount = allItems.count { it.reminder.completed }
        val activeCount = totalCount - completedCount
        val dateText = DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault()).format(Date())
        val countSummary = when {
            totalCount == 0 -> SharedText.stringForLanguage(R.string.copy_todo_print_helper_0_reminders, isZh)
            completedCount > 0 && activeCount > 0 ->
                SharedText.stringForLanguage(R.string.copy_todo_print_helper_active_completed, isZh, "${activeCount}", "${completedCount}")
            completedCount > 0 ->
                SharedText.stringForLanguage(R.string.copy_todo_print_helper_completed, isZh, "${completedCount}")
            else ->
                SharedText.quantityForLanguage(R.plurals.copy_print_reminder_count, totalCount, isZh, totalCount)
        }

        val docTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentArgb
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val docSubtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_SECONDARY
            textSize = 9.5f
        }
        val titleLayout = StaticLayout.Builder.obtain(
            document.title.ifBlank { jobName },
            0,
            document.title.ifBlank { jobName }.length,
            docTitlePaint,
            contentWidth.toInt(),
        ).build()
        val subtitleStr = "$countSummary  ·  $dateText"
        val subtitleLayout = StaticLayout.Builder.obtain(
            subtitleStr,
            0,
            subtitleStr.length,
            docSubtitlePaint,
            contentWidth.toInt(),
        ).build()
        val headerHeight = titleLayout.height + 4f + subtitleLayout.height + 12f
        blocks += PrintBlock.DocHeader(titleLayout, subtitleLayout, accentArgb, headerHeight)

        if (totalCount == 0) {
            val emptyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_SECONDARY
                textSize = 12f
            }
            val emptyText = SharedText.stringForLanguage(R.string.copy_todo_print_helper_no_reminders, isZh)
            val emptyLayout = StaticLayout.Builder.obtain(
                emptyText,
                0,
                emptyText.length,
                emptyPaint,
                contentWidth.toInt(),
            ).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
            blocks += PrintBlock.EmptyState(emptyLayout, emptyLayout.height + 64f)
            return blocks
        }

        val groupPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_SECTION
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val nowMillis = System.currentTimeMillis()
        val locale = Locale.getDefault()

        document.groups.forEach { group ->
            val nonEmptySections = group.sections.filter { it.items.isNotEmpty() }
            if (nonEmptySections.isEmpty()) return@forEach

            if (!group.header.isNullOrBlank()) {
                val dotArgb = group.headerColor?.toPrintableArgb()
                val p = TextPaint(groupPaint).apply {
                    color = dotArgb ?: COLOR_PRIMARY
                }
                val textWidth = (contentWidth - if (dotArgb != null) 14f else 0f).toInt().coerceAtLeast(80)
                val layout = StaticLayout.Builder.obtain(
                    group.header,
                    0,
                    group.header.length,
                    p,
                    textWidth,
                ).build()
                blocks += PrintBlock.GroupHeader(
                    layout = layout,
                    dotColorArgb = dotArgb,
                    height = 12f + layout.height + 6f,
                )
            }

            nonEmptySections.forEach { section ->
                if (!section.title.isNullOrBlank()) {
                    val secLayout = StaticLayout.Builder.obtain(
                        section.title,
                        0,
                        section.title.length,
                        sectionPaint,
                        contentWidth.toInt(),
                    ).build()
                    blocks += PrintBlock.SectionHeader(
                        layout = secLayout,
                        height = 10f + secLayout.height + 5f,
                    )
                }

                section.items.forEachIndexed { idx, item ->
                    val showDivider = idx < section.items.lastIndex
                    blocks += buildReminderBlock(
                        item = item,
                        contentWidth = contentWidth,
                        nowMillis = nowMillis,
                        locale = locale,
                        showDivider = showDivider,
                    )
                }
            }
        }
        return blocks
    }

    private fun buildReminderBlock(
        item: PrintableItem,
        contentWidth: Float,
        nowMillis: Long,
        locale: Locale,
        showDivider: Boolean,
    ): PrintBlock.ReminderRow {
        val r = item.reminder
        val done = r.completed
        val itemAccent = item.accentColor.toPrintableArgb()
        val hasFlag = r.flagged && document.showFlagIcon

        val leftInset = 20f
        val flagReserve = if (hasFlag) 18f else 0f
        val textWidth = (contentWidth - leftInset - flagReserve).toInt().coerceAtLeast(80)
        val fullBodyWidth = (contentWidth - leftInset).toInt().coerceAtLeast(80)

        // Title (with priority prefix)
        val titleBuilder = SpannableStringBuilder()
        if (r.priority > 0) {
            val bang = "!".repeat(r.priority) + " "
            titleBuilder.append(bang)
            titleBuilder.setSpan(
                ForegroundColorSpan(if (done) COLOR_MUTED else itemAccent),
                0,
                bang.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
            titleBuilder.setSpan(
                StyleSpan(Typeface.BOLD),
                0,
                bang.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
        }
        val titleStart = titleBuilder.length
        titleBuilder.append(r.title)
        titleBuilder.setSpan(
            ForegroundColorSpan(if (done) COLOR_MUTED else COLOR_PRIMARY),
            titleStart,
            titleBuilder.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
        )

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 11f
            color = if (done) COLOR_MUTED else COLOR_PRIMARY
        }
        val titleLayout = StaticLayout.Builder.obtain(
            titleBuilder,
            0,
            titleBuilder.length,
            titlePaint,
            textWidth,
        ).build()

        // Notes
        val notesPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 9.2f
            color = COLOR_SECONDARY
        }
        val notesLayout = if (r.notes.isNotBlank()) {
            StaticLayout.Builder.obtain(
                r.notes,
                0,
                r.notes.length,
                notesPaint,
                fullBodyWidth,
            ).build()
        } else null

        // Metadata parts (matching ReminderMetadataDisplay)
        val dueZone = r.timeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
        val dueAt = r.dueAt.takeIf { r.dateEnabled }
        val isOverdue = dueAt != null && !done && (
            if (r.timeEnabled) dueAt < nowMillis
            else Instant.ofEpochMilli(dueAt).atZone(dueZone).toLocalDate()
                .isBefore(Instant.ofEpochMilli(nowMillis).atZone(dueZone).toLocalDate())
            )
        val metaColor = if (isOverdue) COLOR_OVERDUE else COLOR_SECONDARY

        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 9f
        }
        val metaFontMetrics = metaPaint.fontMetrics
        val metaLineHeight = metaFontMetrics.descent - metaFontMetrics.ascent

        val metaParts = mutableListOf<MetaPart>()
        if (!item.listName.isNullOrBlank()) {
            val w = metaPaint.measureText(item.listName)
            metaParts += MetaPart.TextPart(item.listName, COLOR_SECONDARY, false, w, metaLineHeight)
        }
        if (dueAt != null) {
            val zoned = Instant.ofEpochMilli(dueAt).atZone(dueZone)
            val today = LocalDate.now(dueZone)
            val dueDate = zoned.toLocalDate()
            val omitDate = item.hideDateWhenScheduledToday && !dueDate.isAfter(today)
            val dateText = when {
                omitDate && r.timeEnabled -> formatTimeSubtitle(zoned.toLocalTime(), is24Hour = is24Hour, locale = locale)
                omitDate -> null
                r.timeEnabled -> "${formatDateSubtitle(dueDate, locale = locale)}, ${formatTimeSubtitle(zoned.toLocalTime(), is24Hour = is24Hour, locale = locale)}"
                else -> formatDateSubtitle(dueDate, locale = locale)
            }
            if (dateText != null) {
                val w = metaPaint.measureText(dateText)
                metaParts += MetaPart.TextPart(dateText, metaColor, false, w, metaLineHeight)
            }
        }
        val repeatLabel = r.repeatRule?.takeIf { it.isActive }?.let { rule ->
            if (rule.preset == RepeatPreset.Custom) {
                buildCustomRepeatCompactSummary(
                    frequency = rule.frequency,
                    interval = rule.interval,
                    weekdays = rule.weekdays,
                    monthDays = rule.monthDays,
                    yearMonths = rule.yearMonths,
                    yearDays = rule.yearDays,
                    patternMode = rule.patternMode,
                    ordinal = rule.ordinal,
                    weekdayOption = rule.weekdayOption,
                    locale = locale,
                )
            } else {
                repeatPresetLabel(rule.preset, isZh)
            }
        }
        if (repeatLabel != null) {
            val w = 11f + 3f + metaPaint.measureText(repeatLabel)
            metaParts += MetaPart.RepeatPart(repeatLabel, metaColor, w, metaLineHeight)
        }
        if (r.urgent) {
            metaParts += MetaPart.UrgentPart(metaColor, 11f, metaLineHeight)
        }

        val metaLinesHeight = if (metaParts.isEmpty()) 0f else {
            var lineX = 0f
            var lines = 1
            metaParts.forEachIndexed { idx, part ->
                val gap = if (idx == 0 || lineX == 0f) 0f else 8f
                if (lineX + gap + part.width > fullBodyWidth && lineX > 0f) {
                    lines++
                    lineX = part.width
                } else {
                    lineX += gap + part.width
                }
            }
            lines * (metaLineHeight + 2f)
        }

        // Extra lines: completedLine, tags, location/messaging, url
        val extraLineLayouts = mutableListOf<StaticLayout>()
        if (!item.completedLine.isNullOrBlank()) {
            extraLineLayouts += StaticLayout.Builder.obtain(
                item.completedLine,
                0,
                item.completedLine.length,
                notesPaint,
                fullBodyWidth,
            ).build()
        }
        if (r.tags.isNotEmpty()) {
            val tagText = r.tags.joinToString("  ") { "#$it" }
            val tagPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 8.8f
                color = COLOR_TAG
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            extraLineLayouts += StaticLayout.Builder.obtain(
                tagText,
                0,
                tagText.length,
                tagPaint,
                fullBodyWidth,
            ).build()
        }
        val contextLabels = buildList {
            if (r.locationEnabled) {
                val displayPreset = if (r.locationPreset == ReminderLocationPreset.Current) {
                    quickLocationPreset(r.locationName)
                } else r.locationPreset
                val locTitle = r.locationName.ifBlank { locationDefaultTitle(r.locationPreset, isZh) }
                if (locTitle.isNotBlank()) {
                    val label = when (displayPreset) {
                        ReminderLocationPreset.GettingIn, ReminderLocationPreset.GettingOut ->
                            locationDefaultTitle(displayPreset, isZh)
                        ReminderLocationPreset.Home ->
                            if (r.locationTrigger == LocationTriggerType.Leaving) {
                                SharedText.stringForLanguage(R.string.copy_todo_print_helper_leaving_home, isZh)
                            } else {
                                SharedText.stringForLanguage(R.string.copy_todo_print_helper_arriving_home, isZh)
                            }
                        ReminderLocationPreset.Current ->
                            locationDefaultTitle(ReminderLocationPreset.Current, isZh)
                        else -> "${locationTriggerLabel(r.locationTrigger, isZh)}: $locTitle"
                    }
                    add(label)
                }
            }
            if (r.whenMessagingEnabled && r.messagingContactName.isNotBlank()) {
                add((SharedText.stringForLanguage(R.string.copy_todo_print_helper_messaging, isZh)) + r.messagingContactName)
            }
        }
        if (contextLabels.isNotEmpty()) {
            val ctxText = contextLabels.joinToString("  ·  ")
            extraLineLayouts += StaticLayout.Builder.obtain(
                ctxText,
                0,
                ctxText.length,
                notesPaint,
                fullBodyWidth,
            ).build()
        }
        if (r.url.isNotBlank()) {
            val urlPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 8.8f
                color = COLOR_URL
            }
            extraLineLayouts += StaticLayout.Builder.obtain(
                r.url,
                0,
                r.url.length,
                urlPaint,
                fullBodyWidth,
            ).build()
        }

        // Subtasks (filter out blank subtasks)
        val subWidth = (fullBodyWidth - 16f).toInt().coerceAtLeast(60)
        val subtaskRows = r.subtasks.filter { it.title.isNotBlank() }.map { sub ->
            val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 9.5f
                color = if (sub.completed) COLOR_MUTED else COLOR_SUBTASK
            }
            val subLayout = StaticLayout.Builder.obtain(
                sub.title,
                0,
                sub.title.length,
                subPaint,
                subWidth,
            ).build()
            SubtaskRowLayout(
                completed = sub.completed,
                titleLayout = subLayout,
                height = subLayout.height + 4f,
            )
        }

        var totalHeight = 6f + titleLayout.height
        if (notesLayout != null) totalHeight += 2.5f + notesLayout.height
        if (metaLinesHeight > 0f) totalHeight += 2.5f + metaLinesHeight
        extraLineLayouts.forEach { totalHeight += 2.5f + it.height }
        if (subtaskRows.isNotEmpty()) {
            totalHeight += 4f
            subtaskRows.forEach { totalHeight += it.height }
        }
        totalHeight += if (showDivider) 7f else 6f

        return PrintBlock.ReminderRow(
            item = item,
            showFlagIcon = hasFlag,
            titleLayout = titleLayout,
            notesLayout = notesLayout,
            metaParts = metaParts,
            metaLinesHeight = metaLinesHeight,
            extraLineLayouts = extraLineLayouts,
            subtaskRows = subtaskRows,
            accentArgb = itemAccent,
            showDivider = showDivider,
            height = totalHeight,
        )
    }

    private fun paginateBlocks(blocks: List<PrintBlock>, maxPageHeight: Float): List<List<PrintBlock>> {
        if (blocks.isEmpty()) return listOf(emptyList())
        val result = mutableListOf<MutableList<PrintBlock>>()
        var currentPage = mutableListOf<PrintBlock>()
        var currentY = 0f

        var i = 0
        while (i < blocks.size) {
            val block = blocks[i]
            val nextBlock = blocks.getOrNull(i + 1)
            val requiredHeight = if (block.keepWithNext && nextBlock != null) {
                block.height + nextBlock.height
            } else {
                block.height
            }

            if (currentPage.isNotEmpty() && currentY + requiredHeight > maxPageHeight) {
                result.add(currentPage)
                currentPage = mutableListOf()
                currentY = 0f
            }
            currentPage.add(block)
            currentY += block.height
            i++
        }
        if (currentPage.isNotEmpty()) {
            result.add(currentPage)
        }
        return result
    }

    private fun drawPage(canvas: Canvas, blocks: List<PrintBlock>, pageIndex: Int, totalPages: Int) {
        val contentWidth = pageWidthPt - marginLeft - marginRight
        var y = marginTop

        blocks.forEach { block ->
            when (block) {
                is PrintBlock.DocHeader -> {
                    canvas.save()
                    canvas.translate(marginLeft, y)
                    block.titleLayout.draw(canvas)
                    canvas.translate(0f, block.titleLayout.height + 4f)
                    block.subtitleLayout.draw(canvas)
                    canvas.restore()
                }

                is PrintBlock.GroupHeader -> {
                    var textX = marginLeft
                    val topY = y + 12f
                    if (block.dotColorArgb != null) {
                        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = block.dotColorArgb
                            style = Paint.Style.FILL
                        }
                        val dotCenterY = topY + block.layout.height / 2f
                        canvas.drawCircle(marginLeft + 4f, dotCenterY, 4f, dotPaint)
                        textX += 14f
                    }
                    canvas.save()
                    canvas.translate(textX, topY)
                    block.layout.draw(canvas)
                    canvas.restore()
                }

                is PrintBlock.SectionHeader -> {
                    val topY = y + 10f
                    canvas.save()
                    canvas.translate(marginLeft, topY)
                    block.layout.draw(canvas)
                    canvas.restore()
                }

                is PrintBlock.ReminderRow -> {
                    drawReminderRow(canvas, block, marginLeft, y, contentWidth)
                }

                is PrintBlock.EmptyState -> {
                    canvas.save()
                    canvas.translate(marginLeft, y + 32f)
                    block.layout.draw(canvas)
                    canvas.restore()
                }
            }
            y += block.height
        }

        // Page footer
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 8.5f
            textAlign = Paint.Align.RIGHT
        }
        val minBottom = (currentAttributes.minMargins?.bottomMils ?: 0) * 72f / 1000f
        val footerY = pageHeightPt - maxOf(18f, minBottom + 8f)
        val footerText = SharedText.stringForLanguage(R.string.copy_print_page_footer, isZh, pageIndex + 1, totalPages)
        canvas.drawText(footerText, pageWidthPt - marginRight, footerY, footerPaint)
    }

    private fun drawReminderRow(
        canvas: Canvas,
        block: PrintBlock.ReminderRow,
        x: Float,
        y: Float,
        contentWidth: Float,
    ) {
        val topY = y + 6f
        val leftInset = 20f
        val circleRadius = 5.5f
        val circleCenterX = x + 6.5f
        val firstLineMidY = topY + (block.titleLayout.getLineBottom(0) - block.titleLayout.getLineTop(0)) / 2f

        drawReminderCircle(
            canvas = canvas,
            cx = circleCenterX,
            cy = firstLineMidY,
            radius = circleRadius,
            checked = block.item.reminder.completed,
            accentArgb = block.accentArgb,
        )

        var curY = topY
        canvas.save()
        canvas.translate(x + leftInset, curY)
        block.titleLayout.draw(canvas)
        canvas.restore()

        if (block.showFlagIcon) {
            val flagColor = if (block.item.reminder.completed) COLOR_MUTED else COLOR_FLAG
            val flagSize = 12f
            drawFlagIcon(
                canvas = canvas,
                x = x + contentWidth - flagSize,
                y = firstLineMidY - flagSize / 2f,
                size = flagSize,
                colorArgb = flagColor,
            )
        }

        curY += block.titleLayout.height

        block.notesLayout?.let { notes ->
            curY += 2.5f
            canvas.save()
            canvas.translate(x + leftInset, curY)
            notes.draw(canvas)
            canvas.restore()
            curY += notes.height
        }

        if (block.metaParts.isNotEmpty()) {
            curY += 2.5f
            drawMetaParts(canvas, block.metaParts, x + leftInset, curY, contentWidth - leftInset)
            curY += block.metaLinesHeight
        }

        block.extraLineLayouts.forEach { layout ->
            curY += 2.5f
            canvas.save()
            canvas.translate(x + leftInset, curY)
            layout.draw(canvas)
            canvas.restore()
            curY += layout.height
        }

        if (block.subtaskRows.isNotEmpty()) {
            curY += 4f
            block.subtaskRows.forEach { sub ->
                val subCircleX = x + leftInset + 5f
                val subMidY = curY + (sub.titleLayout.getLineBottom(0) - sub.titleLayout.getLineTop(0)) / 2f
                drawReminderCircle(
                    canvas = canvas,
                    cx = subCircleX,
                    cy = subMidY,
                    radius = 4f,
                    checked = sub.completed,
                    accentArgb = block.accentArgb,
                )
                canvas.save()
                canvas.translate(x + leftInset + 16f, curY)
                sub.titleLayout.draw(canvas)
                canvas.restore()
                curY += sub.height
            }
        }
    }

    private fun drawMetaParts(
        canvas: Canvas,
        parts: List<MetaPart>,
        startX: Float,
        startY: Float,
        maxWidth: Float,
    ) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 9f
        }
        val baselineOffset = -paint.fontMetrics.ascent
        val lineHeight = paint.fontMetrics.descent - paint.fontMetrics.ascent
        var curX = startX
        var curY = startY

        parts.forEachIndexed { idx, part ->
            val gap = if (idx == 0 || curX == startX) 0f else 8f
            if (curX - startX + gap + part.width > maxWidth && curX > startX) {
                curX = startX
                curY += lineHeight + 2f
            } else {
                curX += gap
            }

            when (part) {
                is MetaPart.TextPart -> {
                    paint.color = part.colorArgb
                    canvas.drawText(part.text, curX, curY + baselineOffset, paint)
                }
                is MetaPart.RepeatPart -> {
                    drawRepeatIcon(canvas, curX, curY + (lineHeight - 9f) / 2f, 9f, part.colorArgb)
                    paint.color = part.colorArgb
                    canvas.drawText(part.label, curX + 12f, curY + baselineOffset, paint)
                }
                is MetaPart.UrgentPart -> {
                    drawAlarmIcon(canvas, curX, curY + (lineHeight - 9.5f) / 2f, 9.5f, part.colorArgb)
                }
            }
            curX += part.width
        }
    }

    private fun drawReminderCircle(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        checked: Boolean,
        accentArgb: Int,
    ) {
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.15f
            color = if (checked) accentArgb else COLOR_CIRCLE_UNCHECKED
        }
        canvas.drawCircle(cx, cy, radius, strokePaint)
        if (checked) {
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = accentArgb
            }
            canvas.drawCircle(cx, cy, (radius - 2.1f).coerceAtLeast(1.5f), fillPaint)
        }
    }

    private fun drawFlagIcon(canvas: Canvas, x: Float, y: Float, size: Float, colorArgb: Int) {
        val u = size / 24f
        val polePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.85f * u
            strokeCap = Paint.Cap.ROUND
            color = colorArgb
        }
        canvas.drawLine(x + 5.8f * u, y + 5.2f * u, x + 5.8f * u, y + 20.2f * u, polePaint)

        val flagPath = Path().apply {
            moveTo(x + 5.8f * u, y + 5.2f * u)
            cubicTo(x + 10.0f * u, y + 3.7f * u, x + 14.3f * u, y + 7.0f * u, x + 19.0f * u, y + 5.2f * u)
            lineTo(x + 19.0f * u, y + 13.8f * u)
            cubicTo(x + 14.8f * u, y + 15.8f * u, x + 9.6f * u, y + 12.0f * u, x + 5.8f * u, y + 13.6f * u)
            close()
        }
        val flagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = colorArgb
        }
        canvas.drawPath(flagPath, flagPaint)
    }

    private fun drawRepeatIcon(canvas: Canvas, x: Float, y: Float, size: Float, colorArgb: Int) {
        val u = size / 24f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f * u
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = colorArgb
        }
        val oval = RectF(x + 4f * u, y + 5f * u, x + 20f * u, y + 19f * u)
        canvas.drawArc(oval, -150f, 120f, false, paint)
        canvas.drawArc(oval, 30f, 120f, false, paint)
    }

    private fun drawAlarmIcon(canvas: Canvas, x: Float, y: Float, size: Float, colorArgb: Int) {
        val u = size / 24f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.9f * u
            strokeCap = Paint.Cap.ROUND
            color = colorArgb
        }
        canvas.drawCircle(x + 12f * u, y + 13f * u, 7f * u, paint)
        canvas.drawLine(x + 12f * u, y + 9.5f * u, x + 12f * u, y + 13f * u, paint)
        canvas.drawLine(x + 12f * u, y + 13f * u, x + 14.5f * u, y + 14.5f * u, paint)
        canvas.drawLine(x + 5f * u, y + 5.5f * u, x + 7.5f * u, y + 4f * u, paint)
        canvas.drawLine(x + 19f * u, y + 5.5f * u, x + 16.5f * u, y + 4f * u, paint)
    }

    private fun isPageInRange(ranges: Array<out PageRange>, pageIndex: Int): Boolean {
        for (range in ranges) {
            if (pageIndex in range.start..range.end) return true
        }
        return false
    }

    private companion object {
        const val COLOR_PRIMARY = 0xFF1C1C1E.toInt()
        const val COLOR_SECONDARY = 0xFF6E6E73.toInt()
        const val COLOR_MUTED = 0xFF8E8E93.toInt()
        const val COLOR_SECTION = 0xFF3A3A3C.toInt()
        const val COLOR_SUBTASK = 0xFF3A3A3C.toInt()
        const val COLOR_CIRCLE_UNCHECKED = 0xFFA2A2A7.toInt()
        const val COLOR_DIVIDER = 0xFFE5E5EA.toInt()
        const val COLOR_OVERDUE = 0xFFFF3B30.toInt()
        const val COLOR_FLAG = 0xFFFF9500.toInt()
        const val COLOR_TAG = 0xFF174A7E.toInt()
        const val COLOR_URL = 0xFF0A84FF.toInt()
    }
}
