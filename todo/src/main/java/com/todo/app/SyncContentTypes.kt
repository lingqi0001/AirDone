package com.todo.app

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.PathParser
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import io.github.neoruaa.glasmio.ui.LocalGlasmioPixelControls
import io.github.neoruaa.glasmio.ui.glasmioGroupedListSeparator

/** Plan A grouped sections on the Sync Content page (matches iOS `SyncContentGroup`). */
internal enum class SyncContentGroup(val titleRes: Int) {
    Data(R.string.sync_content_group_data),
    Device(R.string.sync_content_group_device),
    Media(R.string.sync_content_group_media),
    ;

    val categories: List<SyncContentCategory>
        get() = SyncContentCategory.entries.filter { it.group == this }
}

internal enum class SyncContentCategory(
    val id: String,
    val group: SyncContentGroup,
    val titleRes: Int,
    val subtitleRes: Int,
    val iconPath: String,
    val pixelGrid: Array<String>,
) {
    Reminders(
        id = "reminders",
        group = SyncContentGroup.Data,
        titleRes = R.string.sync_content_reminders,
        subtitleRes = R.string.sync_content_reminders_sub,
        iconPath = "M3 6L5 8L8.5 4 M3 16L5 18L8.5 14 M12 6H21 M12 16H21",
        pixelGrid = arrayOf(
            "...........",
            "...#.......",
            "..#...#####",
            "#.#........",
            ".#.........",
            "...........",
            "...#.......",
            "..#...#####",
            "#.#........",
            ".#.........",
            "...........",
        ),
    ),
    Settings(
        id = "settings",
        group = SyncContentGroup.Device,
        titleRes = R.string.sync_content_settings,
        subtitleRes = R.string.sync_content_settings_sub,
        iconPath = "M3 7H13 M19 7H21 M16 4.5A2.5 2.5 0 1 1 15.9 4.5Z M3 17H5 M11 17H21 M8 14.5A2.5 2.5 0 1 1 7.9 14.5Z",
        pixelGrid = arrayOf(
            "...........",
            "......###..",
            "#####.#.#.#",
            "......###..",
            "...........",
            "...........",
            "..###......",
            "#.#.#.#####",
            "..###......",
            "...........",
            "...........",
        ),
    ),
    Media(
        id = "media",
        group = SyncContentGroup.Media,
        titleRes = R.string.sync_content_media,
        subtitleRes = R.string.sync_content_media_lan_sub,
        iconPath = "M5 4H19Q22 4 22 7V17Q22 20 19 20H5Q2 20 2 17V7Q2 4 5 4Z M2 17L8 11L13 16L16 13L22 18 M16 8H16.2",
        pixelGrid = arrayOf(
            ".#########.",
            "#.........#",
            "#......##.#",
            "#...#..##.#",
            "#..#.#....#",
            "#.#...#.#.#",
            "##.....#.##",
            "#.........#",
            ".#########.",
            "...........",
            "...........",
        ),
    ),
    ;

    /** Copies this category's slice of [source] onto [target]. Together all non-media categories cover every field of [AppSnapshot]. */
    fun copyInto(source: AppSnapshot, target: AppSnapshot): AppSnapshot = when (this) {
        Reminders -> target.copy(
            lists = source.lists,
            pinnedListIds = source.pinnedListIds,
            smartListPreferences = source.smartListPreferences,
            templates = source.templates,
            recentlyDeleted = source.recentlyDeleted,
            tagCatalog = source.tagCatalog,
            todaySectionOrder = source.todaySectionOrder,
            groceryPreferences = source.groceryPreferences,
        )
        Settings -> target.copy(preferences = source.preferences)
        Media -> target // Images travel apart from the snapshot.
    }

    companion object {
        fun fromId(id: String): SyncContentCategory? = entries.firstOrNull { it.id == id }
    }
}

/** Copies all [categories] from [source] onto [target]. */
internal fun copySyncCategories(
    categories: Collection<SyncContentCategory>,
    source: AppSnapshot,
    target: AppSnapshot,
): AppSnapshot = categories.fold(target) { acc, category -> category.copyInto(source, acc) }

internal fun syncContentSummary(context: Context, enabledCount: Int): String = when {
    enabledCount >= SyncContentCategory.entries.size -> context.getString(R.string.sync_content_all)
    enabledCount <= 0 -> context.getString(R.string.lan_auto_none)
    else -> context.getString(R.string.sync_content_count, enabledCount)
}

/** 24x24 icon: exact mockup line glyph in Liquid/Frosted skin, 11x11 bitmap grid in Pixel skin. */
@Composable
internal fun SyncContentIcon(category: SyncContentCategory, tint: Color, modifier: Modifier = Modifier) {
    val pixel = LocalReminderPixel.current != null || LocalGlasmioPixelControls.current != null
    if (pixel) {
        val u = cellPx(2.dp)
        val density = LocalDensity.current
        val grid = category.pixelGrid
        val side = with(density) { (11 * u).toDp() }
        Canvas(modifier.size(side)) {
            val uf = u.toFloat()
            for (y in grid.indices) {
                val row = grid[y]
                for (x in row.indices) {
                    if (row[x] == '#') {
                        drawRect(tint, Offset(x * uf, y * uf), Size(uf, uf))
                    }
                }
            }
        }
    } else {
        val path = remember(category) { PathParser.createPathFromPathData(category.iconPath).asComposePath() }
        Canvas(modifier.size(24.dp)) {
            scale(this.size.width / 24f, pivot = Offset.Zero) {
                drawPath(path, tint, style = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/** Grouped Sync Content row with wrapping subtitle so longer locales never clip. */
@Composable
private fun SyncContentRow(
    category: SyncContentCategory,
    checked: Boolean,
    showTopSeparator: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = GlasmioTheme.colors
    val pixel = LocalGlasmioPixelControls.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val overlay = when {
        !isPressed -> Color.Transparent
        pixel != null -> pixel.accent.copy(alpha = 0.22f)
        colors.isDark -> Color(0xFFD1D1D6).copy(alpha = 0.24f)
        else -> Color(0xFF8E8E93).copy(alpha = 0.28f)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .heightIn(min = 68.dp)
            .background(overlay)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SyncContentIcon(category = category, tint = colors.content)
        Spacer(Modifier.width(12.dp))
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .glasmioGroupedListSeparator(colors.separator, visible = showTopSeparator, horizontalInset = 0.dp)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = stringResource(category.titleRes),
                    style = IosTypography.body,
                    color = colors.content,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(category.subtitleRes),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = colors.secondaryContent,
                )
            }
            GlasmioSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
            )
        }
    }
}

/** Plan A grouped Sync Content page for Local Network Sync (matches iOS `SyncContentSettingsView`). */
@Composable
internal fun LanSyncContentPage(pageBackgroundColor: Color) {
    val context = LocalContext.current
    AboutPageShell(stringResource(R.string.sync_content_title), pageBackgroundColor) {
        item(key = "lan-sync-content") {
            val autoRevision = LanSyncManager.autoRevision
            val disabledCategories = remember(autoRevision) { LanSyncManager.disabledCategories(context) }
            SyncContentGroup.entries.forEachIndexed { groupIndex, group ->
                if (groupIndex > 0) Spacer(Modifier.height(12.dp))
                SecondaryPageSectionTitle(stringResource(group.titleRes))
                GlasmioGroupedList {
                    group.categories.forEachIndexed { rowIndex, category ->
                        SyncContentRow(
                            category = category,
                            checked = category !in disabledCategories,
                            showTopSeparator = rowIndex > 0,
                            onCheckedChange = { on -> LanSyncManager.setCategoryOn(context, category, on) },
                        )
                    }
                }
            }
            GlasmioGroupedTableFooter(stringResource(R.string.sync_content_lan_footer))
        }
    }
}
