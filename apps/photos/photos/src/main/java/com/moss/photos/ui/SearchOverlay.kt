package com.moss.photos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.moss.photos.data.PhotoAsset
import com.moss.photos.data.PhotoSource
import com.moss.photos.data.PhotosUiState
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioSearchToolbar

@Composable
fun SearchOverlay(
    uiState: PhotosUiState,
    onOpenViewer: (List<PhotoAsset>, Int, Rect?, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var query by remember { mutableStateOf(TextFieldValue()) }

    val quickChips = listOf("个人收藏", "实况", "视频", "截屏", "iCloud", "本机", "2026")

    val results = remember(query.text, uiState.allAssets) {
        val q = query.text.trim().lowercase()
        if (q.isEmpty()) uiState.allAssets.take(60)
        else uiState.allAssets.filter { asset ->
            when (q) {
                "个人收藏", "收藏", "favorite" -> asset.isFavorite
                "实况", "实况照片", "live" -> asset.isLive
                "视频", "video" -> asset.isVideo
                "截屏", "screenshot" -> asset.isScreenshot
                "icloud", "云端" -> asset.source == PhotoSource.ICLOUD
                "本机", "本地", "local" -> asset.source == PhotoSource.LOCAL
                else -> {
                    val yearStr = PhotoFormatters.yearOf(asset.takenAtSec).toString()
                    val dateStr = PhotoFormatters.dateTitle(asset.takenAtSec)
                    (asset.filename?.lowercase()?.contains(q) == true) ||
                        (asset.bucketName?.lowercase()?.contains(q) == true) ||
                        (asset.locationLabel?.lowercase()?.contains(q) == true) ||
                        yearStr.contains(q) ||
                        dateStr.contains(q)
                }
            }
        }
    }

    GlasmioBackdropHost(
        modifier = Modifier.fillMaxSize(),
        sampledContent = {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.groupedBackground)
                    .padding(top = statusBarTop + 12.dp),
            ) {
                Text(
                    text = "搜索",
                    style = IosTypography.largeTitle,
                    fontWeight = FontWeight.Bold,
                    color = colors.content,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Spacer(Modifier.height(10.dp))

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(quickChips) { chip ->
                        val active = query.text.equals(chip, ignoreCase = true)
                        GlasmioButton(
                            onClick = { query = TextFieldValue(if (active) "" else chip) },
                            size = GlasmioButtonSize.Small,
                            style = GlassSurfaceStyle.Navigation,
                            emphasis = if (active) GlassEmphasis.Prominent else GlassEmphasis.Regular,
                            sampleBackdrop = false,
                        ) {
                            Text(
                                text = chip,
                                style = IosTypography.subheadline,
                                color = if (active) Color.White else colors.content,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))

                Text(
                    text = if (query.text.isBlank()) "最近照片" else "找到 ${results.size} 个项目",
                    style = IosTypography.subheadline,
                    color = colors.secondaryContent,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )

                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(
                        top = 4.dp,
                        bottom = navBarBottom + 96.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    itemsIndexed(results, key = { _, it -> "search:${it.id}" }) { idx, asset ->
                        PhotoThumbnailCell(
                            asset = asset,
                            thumbPx = 260,
                            selectionMode = false,
                            selected = false,
                            dense = false,
                            onClick = {},
                            onClickWithBounds = { rect -> onOpenViewer(results, idx, rect, 260) },
                            onLongClick = {},
                        )
                    }
                }
            }
        },
        overlayContent = {
            GlasmioSearchToolbar(
                query = query,
                onQueryChange = { query = it },
                onSearch = {},
                onCancel = onDismiss,
                cancelLabel = "取消",
                placeholder = "搜索照片、实况、地点、年份…",
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .padding(bottom = navBarBottom),
            )
        },
    )
}
