package com.moss.photos.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.kyant.shapes.Capsule
import com.moss.photos.data.MemoryCardModel
import com.moss.photos.data.PhotoAlbumModel
import com.moss.photos.data.PhotoAsset
import com.moss.photos.data.PhotoImageLoader
import com.moss.photos.data.PhotoSource
import com.moss.photos.data.PhotosUiState
import com.moss.photos.data.UploadDestination
import com.moss.photos.data.rememberAssetThumbRequest
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import io.github.neoruaa.glasmio.glass.trackBackdropPosition
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdgeState
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow

@Composable
fun CollectionsScreen(
    uiState: PhotosUiState,
    backdrop: LayerBackdrop,
    albumDensity: Int,
    sectionOrder: List<String> = DefaultCollectionSectionOrder,
    hiddenSections: Set<String> = emptySet(),
    showMemories: Boolean,
    showPinned: Boolean,
    showAlbums: Boolean,
    showMediaTypes: Boolean,
    showUtilities: Boolean,
    onToggleMemories: () -> Unit,
    onTogglePinned: () -> Unit,
    onToggleAlbums: () -> Unit,
    onToggleMediaTypes: () -> Unit,
    onToggleUtilities: () -> Unit,
    onOpenAlbum: (PhotoAlbumModel) -> Unit,
    onOpenSmartView: (key: String, title: String) -> Unit,
    onOpenMemory: (MemoryCardModel) -> Unit,
    onOpenUploadPicker: (UploadDestination?) -> Unit,
    onOpenCreateAlbum: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val controlBackdrop = rememberCanvasBackdrop(colors.groupedBackground)
    // Scoped strictly to the scrolling list so progressiveBlurBackdrop never samples
    // GlasmioNavigationScaffold's outer `backdrop` (self-cycle SIGSEGV in RenderNode::prepareTreeImpl).
    val listBlurBackdrop = rememberLayerBackdrop()
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val favoriteCount = remember(uiState.allAssets) { uiState.allAssets.count { it.isFavorite } }
    val videoCount = remember(uiState.allAssets) { uiState.allAssets.count { it.isVideo } }
    val screenshotCount = remember(uiState.allAssets) { uiState.allAssets.count { it.isScreenshot } }
    val liveCount = remember(uiState.allAssets) { uiState.allAssets.count { it.isLive } }
    val localCount = remember(uiState.allAssets) { uiState.allAssets.count { it.source == PhotoSource.LOCAL } }
    val cloudCount = remember(uiState.allAssets) { uiState.allAssets.count { it.source == PhotoSource.ICLOUD } }

    val listState = rememberLazyListState()
    val scrollEdgeState = rememberGlasmioHeaderScrollEdgeState(listState)
    val topBlurActive by remember { derivedStateOf { scrollEdgeState.value > 0f } }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(listBlurBackdrop, reuseContent = true)
                .trackBackdropPosition(listBlurBackdrop)
                .background(colors.groupedBackground)
                .scrollEdgeContentFade(
                    progress = { scrollEdgeState.value },
                    headerHeight = statusBarTop + 72.dp,
                    headerTop = statusBarTop,
                    solidBackgroundColor = colors.groupedBackground,
                ),
            contentPadding = PaddingValues(
                top = statusBarTop + 76.dp,
                bottom = navBarBottom + 104.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            sectionOrder.forEach { sectionKey ->
                if (sectionKey in hiddenSections) return@forEach
                when (sectionKey) {
                    "memories" -> if (uiState.memories.isNotEmpty()) {
                        item(key = "section_memories") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SectionHeaderRow(
                                    title = "回忆",
                                    expanded = showMemories,
                                    onClick = onToggleMemories,
                                )
                                AnimatedVisibility(visible = showMemories) {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(uiState.memories, key = { it.id }) { mem ->
                                            MemoryTile(mem = mem, onClick = { onOpenMemory(mem) })
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "pinned" -> item(key = "section_pinned") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionHeaderRow(
                                title = "固定",
                                expanded = showPinned,
                                onClick = onTogglePinned,
                            )
                            AnimatedVisibility(visible = showPinned) {
                                val pinnedCards = remember(uiState.allAssets, favoriteCount, localCount, cloudCount) {
                                    listOf(
                                        Triple("favorites", "个人收藏" to favoriteCount, uiState.allAssets.firstOrNull { it.isFavorite }),
                                        Triple("recents", "最近项目" to uiState.allAssets.size, uiState.allAssets.firstOrNull()),
                                        Triple("icloud", "iCloud 照片" to cloudCount, uiState.allAssets.firstOrNull { it.source == PhotoSource.ICLOUD }),
                                        Triple("local", "本机相册" to localCount, uiState.allAssets.firstOrNull { it.source == PhotoSource.LOCAL }),
                                    )
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(pinnedCards, key = { it.first }) { (key, titleCount, cover) ->
                                        PinnedTile(
                                            title = titleCount.first,
                                            count = titleCount.second,
                                            cover = cover,
                                            onClick = { onOpenSmartView(key, titleCount.first) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    "albums" -> item(key = "section_albums") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable(onClick = onToggleAlbums),
                                ) {
                                    Text(
                                        text = "相簿",
                                        style = IosTypography.title2,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.content,
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    SfIcon(
                                        systemName = if (showAlbums) "chevron.down" else "chevron.right",
                                        contentDescription = null,
                                        size = 15.dp,
                                        tint = colors.secondaryContent,
                                    )
                                }
                                GlasmioBackdropProvider(controlBackdrop) {
                                    GlasmioButton(
                                        onClick = onOpenCreateAlbum,
                                        size = GlasmioButtonSize.Small,
                                        style = GlassSurfaceStyle.Navigation,
                                        sampleBackdrop = false,
                                    ) {
                                        SfIcon("plus", null, size = 14.dp, tint = colors.content)
                                        Spacer(Modifier.width(4.dp))
                                        Text("新建相簿", color = colors.content, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }

                            AnimatedVisibility(visible = showAlbums) {
                                if (uiState.albums.isEmpty()) {
                                    Text(
                                        text = "暂无相簿，可新建相簿或导入本机相册",
                                        style = IosTypography.subheadline,
                                        color = colors.secondaryContent,
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                } else {
                                    val cols = when (albumDensity) {
                                        0 -> 1
                                        1 -> 3
                                        else -> 2
                                    }
                                    Column(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        uiState.albums.chunked(cols).forEach { rowAlbums ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                rowAlbums.forEach { album ->
                                                    AlbumGridCard(
                                                        album = album,
                                                        compact = cols == 3,
                                                        onClick = { onOpenAlbum(album) },
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                }
                                                repeat(cols - rowAlbums.size) {
                                                    Spacer(Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "media_types" -> item(key = "section_media_types") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionHeaderRow(
                                title = "媒体类型",
                                expanded = showMediaTypes,
                                onClick = onToggleMediaTypes,
                            )
                            AnimatedVisibility(visible = showMediaTypes) {
                                val types = listOf(
                                    Triple("videos", "视频" to videoCount, "video"),
                                    Triple("screenshots", "截屏" to screenshotCount, "camera.viewfinder"),
                                    Triple("live", "实况照片" to liveCount, "livephoto"),
                                    Triple("favorites", "个人收藏" to favoriteCount, "heart"),
                                    Triple("portrait", "人像" to 0, "person.crop.square"),
                                    Triple("panoramas", "全景照片" to 0, "pano"),
                                )
                                Box(Modifier.padding(horizontal = 16.dp)) {
                                    GlasmioGroupedList {
                                        types.forEachIndexed { idx, (key, titleCount, icon) ->
                                            GlasmioListRow(
                                                title = titleCount.first,
                                                detail = if (titleCount.second > 0) titleCount.second.toString() else "0",
                                                systemName = icon,
                                                iconTint = colors.content,
                                                showTopSeparator = idx > 0,
                                                showDisclosure = true,
                                                onClick = { onOpenSmartView(key, titleCount.first) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "utilities" -> item(key = "section_utilities") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionHeaderRow(
                                title = "更多项目",
                                expanded = showUtilities,
                                onClick = onToggleUtilities,
                            )
                            AnimatedVisibility(visible = showUtilities) {
                                val vaultLocked = PrivateVaultPrefs.isLockEnabled(LocalContext.current)
                                Box(Modifier.padding(horizontal = 16.dp)) {
                                    GlasmioGroupedList {
                                        GlasmioListRow(
                                            title = "上传到 iCloud",
                                            systemName = "icloud.and.arrow.up",
                                            iconTint = colors.content,
                                            showTopSeparator = false,
                                            showDisclosure = true,
                                            onClick = { onOpenUploadPicker(UploadDestination.ICLOUD) },
                                        )
                                        GlasmioListRow(
                                            title = "导入本机相册",
                                            systemName = "photo.badge.plus",
                                            iconTint = colors.content,
                                            showDisclosure = true,
                                            onClick = { onOpenUploadPicker(UploadDestination.LOCAL) },
                                        )
                                        GlasmioListRow(
                                            title = "已隐藏",
                                            detail = if (vaultLocked) null else uiState.hiddenAssets.size.takeIf { it > 0 }?.toString(),
                                            systemName = "eye.slash",
                                            iconTint = colors.content,
                                            showDisclosure = true,
                                            onClick = { onOpenSmartView("hidden", "已隐藏") },
                                            trailing = {
                                                if (vaultLocked) {
                                                    SfIcon("lock.fill", null, size = 14.dp, tint = colors.secondaryContent)
                                                }
                                            },
                                        )
                                        GlasmioListRow(
                                            title = "最近删除",
                                            detail = if (vaultLocked) null else uiState.deletedAssets.size.takeIf { it > 0 }?.toString(),
                                            systemName = "trash",
                                            iconTint = colors.content,
                                            showDisclosure = true,
                                            onClick = { onOpenSmartView("deleted", "最近删除") },
                                            trailing = {
                                                if (vaultLocked) {
                                                    SfIcon("lock.fill", null, size = 14.dp, tint = colors.secondaryContent)
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Authentic Glasmio top progressive soft-edge blur mask (软遮罩)
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(statusBarTop + 72.dp + 32.dp)
                .progressiveBlurBackdrop(
                    backdrop = listBlurBackdrop,
                    active = topBlurActive,
                    alpha = { scrollEdgeState.value },
                    maxRadius = 11.dp,
                ),
        )

        // Left page title aligned with GlasmioNavigationScaffold's shared top-right toolbar
        Text(
            text = "精选集",
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = colors.content,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = statusBarTop + 9.dp, start = 16.dp),
        )
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = IosTypography.title2,
            fontWeight = FontWeight.Bold,
            color = colors.content,
        )
        Spacer(Modifier.width(4.dp))
        SfIcon(
            systemName = if (expanded) "chevron.down" else "chevron.right",
            contentDescription = null,
            size = 14.dp,
            tint = colors.secondaryContent,
        )
    }
}

@Composable
private fun MemoryTile(
    mem: MemoryCardModel,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val req = rememberAssetThumbRequest(mem.coverAsset, 420)
    Box(
        modifier = Modifier
            .width(172.dp)
            .height(216.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(GlasmioTheme.colors.elevatedBackground)
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = req,
            imageLoader = PhotoImageLoader.get(context),
            contentDescription = mem.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(88.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)))),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp),
        ) {
            Text(
                text = mem.title,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = mem.subtitle,
                color = Color.White.copy(alpha = 0.85f),
                style = IosTypography.caption,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PinnedTile(
    title: String,
    count: Int,
    cover: PhotoAsset?,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    Box(
        modifier = Modifier
            .width(136.dp)
            .height(136.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(colors.elevatedBackground)
            .clickable(onClick = onClick),
    ) {
        if (cover != null) {
            val req = rememberAssetThumbRequest(cover, 320)
            AsyncImage(
                model = req,
                imageLoader = PhotoImageLoader.get(context),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)))),
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp),
        ) {
            Text(
                text = title,
                color = if (cover != null) Color.White else colors.content,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$count",
                color = if (cover != null) Color.White.copy(alpha = 0.85f) else colors.secondaryContent,
                style = IosTypography.caption,
            )
        }
    }
}

@Composable
private fun AlbumGridCard(
    album: PhotoAlbumModel,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    Column(
        modifier = modifier.clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(if (compact) 14.dp else 18.dp))
                .background(colors.elevatedBackground),
        ) {
            if (album.coverAsset != null) {
                val req = rememberAssetThumbRequest(album.coverAsset, if (compact) 260 else 400)
                AsyncImage(
                    model = req,
                    imageLoader = PhotoImageLoader.get(context),
                    contentDescription = album.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                SfIcon(
                    systemName = "photo.stack",
                    contentDescription = null,
                    size = 32.dp,
                    tint = colors.secondaryContent,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(Capsule())
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                SfIcon(
                    systemName = if (album.source == PhotoSource.ICLOUD) "icloud" else "iphone",
                    contentDescription = null,
                    size = 11.dp,
                    tint = Color.White,
                )
            }
        }
        Text(
            text = album.title,
            style = if (compact) IosTypography.footnote else IosTypography.subheadline,
            fontWeight = FontWeight.Medium,
            color = colors.content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "${album.count}个项目",
            style = IosTypography.caption,
            color = colors.secondaryContent,
            maxLines = 1,
        )
    }
}
