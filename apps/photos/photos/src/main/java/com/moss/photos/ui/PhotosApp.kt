package com.moss.photos.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kyant.shapes.Capsule
import com.moss.photos.data.LibraryFilter
import com.moss.photos.data.MediaStoreRepository
import com.moss.photos.data.PhotoAlbumModel
import com.moss.photos.data.PhotoAsset
import com.moss.photos.data.PhotosRepository
import com.moss.photos.data.PhotosThemeMode
import com.moss.photos.data.UploadDestination
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonLayout
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.GlasmioToolbarActionStyle
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderAction
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderGroup
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderSpec
import io.github.neoruaa.glasmio.scaffold.GlasmioNavigationOperation
import io.github.neoruaa.glasmio.scaffold.GlasmioNavigationScaffold
import io.github.neoruaa.glasmio.scaffold.navigation.GlasmioNavHeaderMotion
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenu
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioMenuSeparator
import io.github.neoruaa.glasmio.ui.GlasmioNavigationBar
import io.github.neoruaa.glasmio.ui.GlasmioTabItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class PhotosTab {
    LIBRARY,
    COLLECTIONS,
}

private class LibraryColumnSwitcherRef {
    var switchColumns: (Int) -> Unit = {}
}

private data class DetailRoute(
    val title: String,
    val album: PhotoAlbumModel? = null,
    val smartKey: String? = null,
    val presetAssets: List<PhotoAsset>? = null,
)

private data class ViewerRoute(
    val assets: List<PhotoAsset>,
    val initialIndex: Int,
    val slideshow: Boolean = false,
    val sourceRect: Rect? = null,
    val sourceThumbPx: Int = 260,
)

@Composable
fun PhotosApp(
    repository: PhotosRepository,
    themeMode: PhotosThemeMode,
    onChangeThemeMode: (PhotosThemeMode) -> Unit,
) {
    val uiState by repository.state.collectAsState()
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val scope = rememberCoroutineScope()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // Skykeep first-run onboarding state
    var showingOnboarding by remember {
        mutableStateOf(ICloudPhotosOnboardingPrefs.shouldShow(context, uiState.hasICloudSession))
    }

    // Local MediaStore read permissions with smart Alert recovery / revoke management
    var permAlertKind by remember { mutableStateOf<LocalPermissionAlertKind?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        LocalPermissionPrefs.markAsked(context)
        repository.refreshAll()
        if (!MediaStoreRepository.hasReadPermission(context) && isLocalPermissionPermanentlyBlocked(context)) {
            permAlertKind = LocalPermissionAlertKind.DENIED_OPEN_SETTINGS
        }
    }
    val requestLocalPermission = {
        when {
            MediaStoreRepository.hasReadPermission(context) -> {
                permAlertKind = LocalPermissionAlertKind.GRANTED_MANAGE_SETTINGS
            }
            isLocalPermissionPermanentlyBlocked(context) -> {
                permAlertKind = LocalPermissionAlertKind.DENIED_OPEN_SETTINGS
            }
            else -> {
                LocalPermissionPrefs.markAsked(context)
                permissionLauncher.launch(MediaStoreRepository.requiredPermissions())
            }
        }
    }

    val permDialogBackdrop = rememberCanvasBackdrop(colors.groupedBackground)

    // Show Skykeep first-run onboarding flow on initial launch
    if (showingOnboarding) {
        Box(Modifier.fillMaxSize()) {
            ICloudPhotosOnboardingScreen(
                uiState = uiState,
                onRequestLocalPermission = requestLocalPermission,
                onSyncNow = repository::syncICloudNow,
                onSessionChanged = repository::refreshAll,
                onFinish = { showingOnboarding = false },
            )
            GlasmioBackdropProvider(permDialogBackdrop) {
                LocalPermissionAlertDialog(
                    kind = permAlertKind,
                    onOpenSettings = {
                        permAlertKind = null
                        openAppPermissionSettings(context)
                    },
                    onDismiss = { permAlertKind = null },
                )
            }
        }
        return
    }

    // Shared backdrop & dynamic Liquid Glass top-bar motion across root tabs
    val tabBackdrop = rememberLayerBackdrop()
    val sheetBackdrop = rememberCanvasBackdrop(colors.groupedBackground)
    val compactProgress = remember { mutableFloatStateOf(0f) }

    var activeTab by rememberSaveable { mutableStateOf(PhotosTab.LIBRARY) }
    val headerMotion = remember {
        GlasmioNavHeaderMotion(initialKey = activeTab) { _, _, _ ->
            GlasmioNavigationOperation.Tab
        }
    }

    LaunchedEffect(activeTab) {
        delay(650L)
        headerMotion.finish(activeTab)
    }

    // Root tab shared top-bar menu states & anchors
    val libraryFilterAnchor = rememberGlasmioMenuAnchorState()
    val libraryMoreAnchor = rememberGlasmioMenuAnchorState()
    val collectionsMoreAnchor = rememberGlasmioMenuAnchorState()
    var libraryFilterMenuExpanded by remember { mutableStateOf(false) }
    var libraryMoreMenuExpanded by remember { mutableStateOf(false) }
    var collectionsMoreMenuExpanded by remember { mutableStateOf(false) }

    // Hoisted Library grid density & Collections display options so the shared top-bar menus control them directly
    var libraryColumns by remember { mutableIntStateOf(uiState.defaultGridColumns) }
    LaunchedEffect(uiState.defaultGridColumns) {
        libraryColumns = uiState.defaultGridColumns
    }
    val libraryColumnSwitcher = remember { LibraryColumnSwitcherRef() }

    val displayPrefs = remember(context) { context.getSharedPreferences("photos_collections_prefs", android.content.Context.MODE_PRIVATE) }
    var albumDensity by remember { mutableIntStateOf(displayPrefs.getInt("album_density", 2)) }
    var showMemories by remember { mutableStateOf(displayPrefs.getBoolean("show_memories", true)) }
    var showPinned by remember { mutableStateOf(displayPrefs.getBoolean("show_pinned", true)) }
    var showAlbums by remember { mutableStateOf(displayPrefs.getBoolean("show_albums", true)) }
    var showMediaTypes by remember { mutableStateOf(displayPrefs.getBoolean("show_media_types", true)) }
    var showUtilities by remember { mutableStateOf(displayPrefs.getBoolean("show_utilities", true)) }
    var collectionsOrder by remember {
        val raw = displayPrefs.getString("collections_order", null)
        val parsed = raw?.split(",")?.filter { it in DefaultCollectionSectionOrder }?.distinct().orEmpty()
        mutableStateOf(
            if (parsed.size == DefaultCollectionSectionOrder.size) parsed
            else DefaultCollectionSectionOrder,
        )
    }
    var hiddenCollections by remember {
        mutableStateOf(displayPrefs.getStringSet("hidden_collections", emptySet())?.toSet().orEmpty())
    }
    var reorderSheetOpen by rememberSaveable { mutableStateOf(false) }

    fun saveDisplayPref(key: String, value: Boolean) {
        displayPrefs.edit().putBoolean(key, value).apply()
    }
    fun saveAlbumDensity(mode: Int) {
        albumDensity = mode
        displayPrefs.edit().putInt("album_density", mode).apply()
    }

    // Private vault unlock tracking (protects "已隐藏" and "最近删除"; auto-relocks on leave / ON_STOP)
    var vaultUnlockedKey by remember { mutableStateOf<String?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                vaultUnlockedKey = null
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var detailRoute by remember { mutableStateOf<DetailRoute?>(null) }
    var savedDetailSmartKey by rememberSaveable { mutableStateOf<String?>(null) }
    var savedDetailAlbumId by rememberSaveable { mutableStateOf<String?>(null) }
    var savedDetailTitle by rememberSaveable { mutableStateOf<String?>(null) }
    var detailAssets by remember { mutableStateOf<List<PhotoAsset>>(emptyList()) }
    var viewerRoute by remember { mutableStateOf<ViewerRoute?>(null) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(detailRoute) {
        val route = detailRoute
        when {
            route == null -> {
                savedDetailSmartKey = null
                savedDetailAlbumId = null
                savedDetailTitle = null
            }
            route.smartKey != null -> {
                savedDetailSmartKey = route.smartKey
                savedDetailAlbumId = null
                savedDetailTitle = route.title
            }
            route.album != null -> {
                savedDetailSmartKey = null
                savedDetailAlbumId = route.album.id
                savedDetailTitle = route.title
            }
            else -> {
                savedDetailSmartKey = null
                savedDetailAlbumId = null
                savedDetailTitle = null
            }
        }
    }
    LaunchedEffect(savedDetailSmartKey, savedDetailAlbumId, savedDetailTitle, uiState.albums) {
        if (detailRoute != null) return@LaunchedEffect
        val title = savedDetailTitle ?: return@LaunchedEffect
        val smart = savedDetailSmartKey
        val albumId = savedDetailAlbumId
        when {
            smart != null -> detailRoute = DetailRoute(title = title, smartKey = smart)
            albumId != null -> uiState.albums.firstOrNull { it.id == albumId }?.let { album ->
                detailRoute = DetailRoute(title = title, album = album)
            }
        }
    }

    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showSelectedReview by rememberSaveable { mutableStateOf(false) }

    var uploadSheetOpen by rememberSaveable { mutableStateOf(false) }
    var pendingUploadDestination by remember { mutableStateOf(uiState.preferredUploadDestination) }
    var pendingTargetCustomAlbumId by remember { mutableStateOf<String?>(null) }
    var accountSheetOpen by rememberSaveable { mutableStateOf(false) }
    var createAlbumOpen by rememberSaveable { mutableStateOf(false) }
    var pendingNewAlbumAssetId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(detailRoute, uiState.allAssets, uiState.hiddenAssets, uiState.deletedAssets) {
        val route = detailRoute ?: return@LaunchedEffect
        detailAssets = when {
            route.presetAssets != null -> route.presetAssets
            route.album != null -> repository.loadAlbumAssets(route.album)
            route.smartKey != null -> repository.loadSmartViewAssets(route.smartKey)
            else -> emptyList()
        }
    }

    LaunchedEffect(uiState.uploadProgress.active, uiState.uploadProgress.message) {
        if (!uiState.uploadProgress.active && uiState.uploadProgress.message != null) {
            delay(3200L)
            repository.clearUploadNotice()
        }
    }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            repository.uploadOrImport(
                uris = uris,
                destination = pendingUploadDestination,
                targetCustomAlbumId = pendingTargetCustomAlbumId,
            )
        }
        pendingTargetCustomAlbumId = null
    }

    val openUploadPicker: (UploadDestination?, String?) -> Unit = { preselected, customAlbumId ->
        pendingUploadDestination = preselected ?: uiState.preferredUploadDestination
        pendingTargetCustomAlbumId = customAlbumId
        uploadSheetOpen = true
    }

    val toggleSelect: (String) -> Unit = { id ->
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

    val exitSelection = {
        selectionMode = false
        selectedIds = emptySet()
        showSelectedReview = false
    }

    val selectedAssetList = remember(selectedIds, uiState.allAssets, detailAssets) {
        val pool = (detailAssets + uiState.allAssets).associateBy { it.id }
        selectedIds.mapNotNull { pool[it] }
    }

    val customAlbums = remember(uiState.albums) {
        uiState.albums.filter { it.isCustom || (it.source == com.moss.photos.data.PhotoSource.ICLOUD && !it.isShared) }
    }

    // Keep viewer assets synchronized with live repository updates (favorite, date/location, etc.)
    val liveViewerAssets = remember(viewerRoute, uiState.allAssets, uiState.hiddenAssets, uiState.deletedAssets) {
        val v = viewerRoute ?: return@remember emptyList()
        val livePool = (uiState.allAssets + uiState.hiddenAssets + uiState.deletedAssets).associateBy { it.id }
        v.assets.map { livePool[it.id] ?: it }
    }

    val tabItems = remember {
        listOf(
            GlasmioTabItem(
                key = PhotosTab.LIBRARY,
                label = "图库",
                symbol = SfSymbol.Quadrants,
                systemName = "photo.on.rectangle",
            ),
            GlasmioTabItem(
                key = PhotosTab.COLLECTIONS,
                label = "精选集",
                symbol = SfSymbol.Layers,
                systemName = "rectangle.stack.fill",
            ),
        )
    }

    BackHandler(
        enabled = libraryFilterMenuExpanded || libraryMoreMenuExpanded || collectionsMoreMenuExpanded ||
            reorderSheetOpen || showSelectedReview || uploadSheetOpen || accountSheetOpen ||
            createAlbumOpen || searchOpen || settingsOpen || selectionMode || detailRoute != null,
    ) {
        when {
            libraryFilterMenuExpanded -> libraryFilterMenuExpanded = false
            libraryMoreMenuExpanded -> libraryMoreMenuExpanded = false
            collectionsMoreMenuExpanded -> collectionsMoreMenuExpanded = false
            reorderSheetOpen -> reorderSheetOpen = false
            showSelectedReview -> showSelectedReview = false
            uploadSheetOpen -> uploadSheetOpen = false
            accountSheetOpen -> accountSheetOpen = false
            createAlbumOpen -> {
                createAlbumOpen = false
                pendingNewAlbumAssetId = null
            }
            searchOpen -> searchOpen = false
            settingsOpen -> settingsOpen = false
            selectionMode -> exitSelection()
            detailRoute != null -> detailRoute = null
        }
    }

    Box(Modifier.fillMaxSize()) {
        // 1. Root Tabs with shared Liquid Glass dynamic top toolbar (GlasmioNavigationScaffold)
        // Switching 图库 ↔ 精选集 morphs the top-right toolbar in place instead of recreating a new bar.
        val rootSelectionMode = selectionMode && detailRoute == null
        GlasmioNavigationScaffold(
            motion = headerMotion,
            contentBackdrop = tabBackdrop,
            header = { entryKey ->
                when (entryKey) {
                    PhotosTab.LIBRARY -> GlasmioHeaderSpec(
                        title = "图库",
                        trailing = listOf(
                            GlasmioHeaderGroup(
                                key = "trailing_primary",
                                style = GlasmioToolbarActionStyle.Merged,
                                actions = listOf(
                                    GlasmioHeaderAction(
                                        key = "filter",
                                        visualKey = "filter",
                                        contentDescription = "筛选与排序",
                                        menuAnchor = libraryFilterAnchor,
                                        onClick = { libraryFilterMenuExpanded = true },
                                    ) {
                                        SfIcon(
                                            systemName = "line.3.horizontal.decrease",
                                            contentDescription = null,
                                            size = 22.dp,
                                            tint = colors.content,
                                        )
                                    },
                                    GlasmioHeaderAction(
                                        key = "more",
                                        visualKey = "ellipsis",
                                        contentDescription = "更多",
                                        menuAnchor = libraryMoreAnchor,
                                        onClick = { libraryMoreMenuExpanded = true },
                                    ) {
                                        SfIcon(
                                            systemName = "ellipsis",
                                            contentDescription = null,
                                            size = 21.dp,
                                            tint = colors.content,
                                        )
                                    },
                                ),
                            ),
                            GlasmioHeaderGroup(
                                key = "trailing_select",
                                style = GlasmioToolbarActionStyle.Separated,
                                actions = listOf(
                                    GlasmioHeaderAction(
                                        key = "select",
                                        visualKey = rootSelectionMode,
                                        contentDescription = if (rootSelectionMode) "取消选择" else "选择",
                                        onClick = {
                                            val next = !rootSelectionMode
                                            selectionMode = next
                                            if (!next) selectedIds = emptySet()
                                        },
                                    ) {
                                        if (rootSelectionMode) {
                                            SfIcon(
                                                systemName = "xmark",
                                                contentDescription = null,
                                                size = 18.dp,
                                                tint = colors.content,
                                            )
                                        } else {
                                            Text(
                                                text = "选择",
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = colors.content,
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        }
                                    },
                                ),
                            ),
                        ),
                    )

                    else -> GlasmioHeaderSpec(
                        title = "精选集",
                        trailing = listOf(
                            GlasmioHeaderGroup(
                                key = "trailing_primary",
                                style = GlasmioToolbarActionStyle.Merged,
                                actions = listOf(
                                    GlasmioHeaderAction(
                                        key = "more",
                                        visualKey = "ellipsis",
                                        contentDescription = "显示选项",
                                        menuAnchor = collectionsMoreAnchor,
                                        onClick = { collectionsMoreMenuExpanded = true },
                                    ) {
                                        SfIcon(
                                            systemName = "ellipsis",
                                            contentDescription = null,
                                            size = 21.dp,
                                            tint = colors.content,
                                        )
                                    },
                                    GlasmioHeaderAction(
                                        key = "settings",
                                        visualKey = "gearshape",
                                        contentDescription = "设置",
                                        onClick = { settingsOpen = true },
                                    ) {
                                        SfIcon(
                                            systemName = "gearshape",
                                            contentDescription = null,
                                            size = 21.dp,
                                            tint = colors.content,
                                        )
                                    },
                                ),
                            ),
                        ),
                    )
                }
            },
            bottomBar = {
                // Floating Liquid Glass Bottom Navigation Bar + Detached Search Button (exact 58.dp parity!)
                val showBottomNav = !selectionMode && !searchOpen && !settingsOpen && viewerRoute == null &&
                    !showSelectedReview && !uploadSheetOpen && !accountSheetOpen && detailRoute == null
                AnimatedVisibility(
                    visible = showBottomNav,
                    enter = fadeIn(tween(180)) + slideInVertically { it / 3 },
                    exit = fadeOut(tween(140)) + slideOutVertically { it / 3 },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = navBarBottom + 14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        GlasmioNavigationBar(
                            items = tabItems,
                            selectedKey = activeTab,
                            onSelected = { tab ->
                                detailRoute = null
                                libraryFilterMenuExpanded = false
                                libraryMoreMenuExpanded = false
                                collectionsMoreMenuExpanded = false
                                if (tab != activeTab) {
                                    if (selectionMode) exitSelection()
                                    headerMotion.beginNavigation(activeTab, tab, isPop = false)
                                    activeTab = tab
                                }
                            },
                            onExpand = {},
                            compactProgress = compactProgress,
                            // >= NavigationBarSurfaceHeight (62.dp) unlocks full 28.dp tab bar icons matching iOS 27.2 Photos!
                            surfaceHeight = 62.dp,
                            compactSize = 62.dp,
                            modifier = Modifier.width(220.dp),
                        )

                        GlasmioIconButton(
                            onClick = { searchOpen = true },
                            size = 62.dp,
                            style = GlassSurfaceStyle.Navigation,
                        ) {
                            SfIcon("magnifyingglass", "搜索", size = 27.dp, tint = colors.content)
                        }
                    }
                }

                // Shared top-bar menus morphing directly from their GlasmioHeaderAction anchors
                GlasmioMenu(
                    expanded = libraryFilterMenuExpanded,
                    onExpandedChange = { libraryFilterMenuExpanded = it },
                    itemCount = 10,
                    menuWidth = 250.dp,
                    heightOverride = FilterSortMenuHeight,
                    externalAnchorBounds = libraryFilterAnchor.bounds,
                    menuAnchorState = libraryFilterAnchor,
                    keepAnchorVisible = true,
                    fullScreen = true,
                    anchor = { Spacer(Modifier.size(1.dp)) },
                ) { childBackdrop, close ->
                    FilterSortMenuBody(
                        sortOrder = uiState.sortOrder,
                        filter = uiState.filter,
                        showScreenshots = uiState.showScreenshotsInLibrary,
                        childBackdrop = childBackdrop,
                        onSortChange = repository::setSortOrder,
                        onFilterChange = repository::setFilter,
                        onToggleScreenshots = { repository.setShowScreenshots(!uiState.showScreenshotsInLibrary) },
                        onClose = close,
                    )
                }

                if (libraryMoreMenuExpanded) {
                    val densityChildren = PhotoGridZoomLevels.map { cols ->
                        val active = cols == libraryColumns
                        GlasmioCascadingMenuItem(
                            title = gridColumnLabel(cols),
                            systemName = if (active) "checkmark" else null,
                            onClick = { libraryColumnSwitcher.switchColumns(cols) },
                        )
                    }
                    val moreItems = buildList {
                        add(
                            GlasmioCascadingMenuItem(
                                title = "上传照片",
                                subtitle = "iCloud 或本机",
                                systemName = "square.and.arrow.up",
                                onClick = { openUploadPicker(null, null) },
                            ),
                        )
                        add(
                            GlasmioCascadingMenuItem(
                                title = "网格密度",
                                subtitle = "当前 ${libraryColumns} 列",
                                systemName = "square.grid.3x3",
                                children = densityChildren,
                            ),
                        )
                        if (uiState.hasICloudSession) {
                            add(
                                GlasmioCascadingMenuItem(
                                    title = "立即同步",
                                    systemName = "arrow.triangle.2.circlepath",
                                    separatorBefore = true,
                                    onClick = repository::syncICloudNow,
                                ),
                            )
                        }
                        add(
                            GlasmioCascadingMenuItem(
                                title = "设置",
                                systemName = "gearshape",
                                separatorBefore = !uiState.hasICloudSession,
                                onClick = { settingsOpen = true },
                            ),
                        )
                    }
                    GlasmioCascadingMenu(
                        anchorBounds = libraryMoreAnchor.bounds,
                        menuAnchorState = libraryMoreAnchor,
                        title = "图库选项",
                        expandedDescription = "已展开",
                        collapsedDescription = "已折叠",
                        useAccentIcons = false,
                        items = moreItems,
                        onDismiss = { libraryMoreMenuExpanded = false },
                    )
                }

                // Collections "..." Display Options menu (official iOS 27.2 Photos layout):
                // icon-only sliding Liquid Glass density strip + 全部展开/全部折叠 + 重新排序 + actions
                GlasmioMenu(
                    expanded = collectionsMoreMenuExpanded,
                    onExpandedChange = { collectionsMoreMenuExpanded = it },
                    itemCount = 5,
                    menuWidth = 236.dp,
                    heightOverride = 276.dp,
                    externalAnchorBounds = collectionsMoreAnchor.bounds,
                    menuAnchorState = collectionsMoreAnchor,
                    keepAnchorVisible = true,
                    fullScreen = true,
                    anchor = { Spacer(Modifier.size(1.dp)) },
                ) { childBackdrop, close ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        CollectionsDensitySegmentedStrip(
                            selectedDensity = albumDensity,
                            onSelect = { mode ->
                                saveAlbumDensity(mode)
                                close()
                            },
                        )
                    }
                    GlasmioMenuSeparator(horizontalInset = 12.dp)
                    val allExpanded = showMemories && showPinned && showAlbums && showMediaTypes && showUtilities
                    GlasmioMenuItem(
                        title = if (allExpanded) "全部折叠" else "全部展开",
                        systemName = if (allExpanded) "rectangle.compress.vertical" else "rectangle.expand.vertical",
                        backdrop = childBackdrop,
                        onClick = {
                            val next = !allExpanded
                            showMemories = next; saveDisplayPref("show_memories", next)
                            showPinned = next; saveDisplayPref("show_pinned", next)
                            showAlbums = next; saveDisplayPref("show_albums", next)
                            showMediaTypes = next; saveDisplayPref("show_media_types", next)
                            showUtilities = next; saveDisplayPref("show_utilities", next)
                            close()
                        },
                    )
                    GlasmioMenuItem(
                        title = "重新排序",
                        systemName = "arrow.up.arrow.down",
                        backdrop = childBackdrop,
                        onClick = {
                            close()
                            reorderSheetOpen = true
                        },
                    )
                    GlasmioMenuSeparator(horizontalInset = 12.dp)
                    GlasmioMenuItem(
                        title = "上传照片",
                        systemName = "square.and.arrow.up",
                        backdrop = childBackdrop,
                        onClick = { close(); openUploadPicker(null, null) },
                    )
                    GlasmioMenuItem(
                        title = "新建相簿",
                        systemName = "folder.badge.plus",
                        backdrop = childBackdrop,
                        onClick = {
                            close()
                            pendingNewAlbumAssetId = null
                            createAlbumOpen = true
                        },
                    )
                }
            },
        ) {
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(160)) },
                label = "photosTabSwitch",
            ) { tab ->
                if (tab == PhotosTab.LIBRARY) {
                    LibraryScreen(
                        uiState = uiState,
                        backdrop = tabBackdrop,
                        columns = libraryColumns,
                        onColumnsChange = { libraryColumns = it },
                        onBindColumnSwitcher = { libraryColumnSwitcher.switchColumns = it },
                        selectionMode = rootSelectionMode,
                        selectedIds = selectedIds,
                        onToggleSelectionMode = { on ->
                            selectionMode = on
                            if (!on) selectedIds = emptySet()
                        },
                        onToggleSelect = toggleSelect,
                        onSetSelectedIds = { selectedIds = it },
                        onOpenViewer = { list, idx, rect, thumbPx ->
                            viewerRoute = ViewerRoute(list, idx, sourceRect = rect, sourceThumbPx = thumbPx)
                        },
                        onOpenUploadPicker = { dest -> openUploadPicker(dest, null) },
                        onOpenAccountSheet = { accountSheetOpen = true },
                        onRequestLocalPermission = requestLocalPermission,
                        onShareSelected = {
                            scope.launch { repository.shareAssets(context, selectedAssetList) }
                        },
                        onShowSelectedSheet = { showSelectedReview = true },
                        onDeleteSelected = {
                            repository.setDeleted(selectedAssetList, deleted = true)
                            exitSelection()
                        },
                    )
                } else {
                    CollectionsScreen(
                        uiState = uiState,
                        backdrop = tabBackdrop,
                        albumDensity = albumDensity,
                        sectionOrder = collectionsOrder,
                        hiddenSections = hiddenCollections,
                        showMemories = showMemories,
                        showPinned = showPinned,
                        showAlbums = showAlbums,
                        showMediaTypes = showMediaTypes,
                        showUtilities = showUtilities,
                        onToggleMemories = {
                            val next = !showMemories; showMemories = next; saveDisplayPref("show_memories", next)
                        },
                        onTogglePinned = {
                            val next = !showPinned; showPinned = next; saveDisplayPref("show_pinned", next)
                        },
                        onToggleAlbums = {
                            val next = !showAlbums; showAlbums = next; saveDisplayPref("show_albums", next)
                        },
                        onToggleMediaTypes = {
                            val next = !showMediaTypes; showMediaTypes = next; saveDisplayPref("show_media_types", next)
                        },
                        onToggleUtilities = {
                            val next = !showUtilities; showUtilities = next; saveDisplayPref("show_utilities", next)
                        },
                        onOpenAlbum = { album ->
                            exitSelection()
                            vaultUnlockedKey = null
                            detailRoute = DetailRoute(title = album.title, album = album)
                        },
                        onOpenSmartView = { key, title ->
                            exitSelection()
                            if (key != "hidden" && key != "deleted") {
                                vaultUnlockedKey = null
                            } else if (vaultUnlockedKey != key) {
                                vaultUnlockedKey = null
                            }
                            detailRoute = DetailRoute(title = title, smartKey = key)
                        },
                        onOpenMemory = { mem ->
                            exitSelection()
                            detailRoute = DetailRoute(title = mem.title, presetAssets = mem.assets)
                        },
                        onOpenUploadPicker = { dest -> openUploadPicker(dest, null) },
                        onOpenCreateAlbum = {
                            pendingNewAlbumAssetId = null
                            createAlbumOpen = true
                        },
                    )
                }
            }
        }

        // 2. Album Detail Push/Pop Transition (overlays root tabs' shared top & bottom bars cleanly)
        AnimatedVisibility(
            visible = detailRoute != null,
            enter = slideInHorizontally(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
                initialOffsetX = { it },
            ) + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
                targetOffsetX = { it },
            ) + fadeOut(tween(160)),
        ) {
            val route = detailRoute
            if (route != null) {
                val requiresLock = (route.smartKey == "hidden" || route.smartKey == "deleted") &&
                    PrivateVaultPrefs.isLockEnabled(context) &&
                    vaultUnlockedKey != route.smartKey
                if (requiresLock) {
                    PrivateVaultLockGate(
                        title = route.title,
                        onUnlocked = { vaultUnlockedKey = route.smartKey },
                        onBack = {
                            exitSelection()
                            vaultUnlockedKey = null
                            detailRoute = null
                        },
                    )
                } else {
                    AlbumDetailScreen(
                        title = route.title,
                        album = route.album,
                        assets = detailAssets,
                        selectionMode = selectionMode,
                        selectedIds = selectedIds,
                        onBack = {
                            exitSelection()
                            if (route.smartKey == "hidden" || route.smartKey == "deleted") {
                                vaultUnlockedKey = null
                            }
                            detailRoute = null
                        },
                    onToggleSelectionMode = { on ->
                        selectionMode = on
                        if (!on) selectedIds = emptySet()
                    },
                    onToggleSelect = toggleSelect,
                    onSetSelectedIds = { selectedIds = it },
                    onSelectAll = { ids -> selectedIds = ids.toSet() },
                    onOpenViewer = { list, idx, rect, thumbPx ->
                        viewerRoute = ViewerRoute(list, idx, sourceRect = rect, sourceThumbPx = thumbPx)
                    },
                    onStartSlideshow = { list -> viewerRoute = ViewerRoute(list, 0, slideshow = true) },
                    onAddPhotos = {
                        val customId = route.album?.takeIf { it.isCustom }?.id
                        openUploadPicker(null, customId)
                    },
                    onDeleteAlbum = route.album?.takeIf {
                        it.isCustom || (it.source == com.moss.photos.data.PhotoSource.ICLOUD && !it.isShared && it.iCloudAlbumId != null)
                    }?.let { targetAlbum ->
                        {
                            repository.deleteCustomAlbum(targetAlbum.id)
                            detailRoute = null
                        }
                    },
                    onShareSelected = {
                        scope.launch { repository.shareAssets(context, selectedAssetList) }
                    },
                    onShowSelectedSheet = { showSelectedReview = true },
                        onDeleteSelected = {
                            val isDeletedView = route.smartKey == "deleted"
                            repository.setDeleted(selectedAssetList, deleted = !isDeletedView, expunge = isDeletedView)
                            exitSelection()
                        },
                    )
                }
            }
        }

        // 4. Full-screen Settings Page (native iOS horizontal spring push/pop)
        AnimatedVisibility(
            visible = settingsOpen,
            enter = slideInHorizontally(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
                initialOffsetX = { it },
            ) + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
                targetOffsetX = { it },
            ) + fadeOut(tween(160)),
        ) {
            PhotosSettingsScreen(
                uiState = uiState,
                themeMode = themeMode,
                onChangeThemeMode = onChangeThemeMode,
                onChangeGridColumns = repository::setDefaultGridColumns,
                onToggleShowScreenshots = repository::setShowScreenshots,
                onChangePreferredUpload = repository::setPreferredUploadDestination,
                onChangeLibraryScope = repository::setPhotoLibraryScope,
                onOpenAccountSheet = { accountSheetOpen = true },
                onRequestLocalPermission = requestLocalPermission,
                onSyncNow = repository::syncICloudNow,
                onReopenOnboarding = {
                    settingsOpen = false
                    showingOnboarding = true
                },
                onShowNotice = repository::showTransientNotice,
                onBack = { settingsOpen = false },
            )
        }

        // 5. Search Overlay with smooth slide+fade animation
        AnimatedVisibility(
            visible = searchOpen,
            enter = fadeIn(tween(180)) + slideInVertically { it / 12 },
            exit = fadeOut(tween(150)) + slideOutVertically { it / 12 },
        ) {
            SearchOverlay(
                uiState = uiState,
                onOpenViewer = { list, idx, rect, thumbPx ->
                    viewerRoute = ViewerRoute(list, idx, sourceRect = rect, sourceThumbPx = thumbPx)
                },
                onDismiss = { searchOpen = false },
            )
        }

        // 6. Fullscreen Photo & Video Viewer — owns its own silky source-position Hero expand & gradual background fade
        viewerRoute?.let { v ->
            PhotoViewerOverlay(
                assets = liveViewerAssets.ifEmpty { v.assets },
                initialIndex = v.initialIndex,
                slideshow = v.slideshow,
                sourceRect = v.sourceRect,
                sourceThumbPx = v.sourceThumbPx,
                hasICloudSession = uiState.hasICloudSession,
                customAlbums = customAlbums,
                onLoadPhotoDetail = repository::loadPhotoDetail,
                onDiscoveredLivePhoto = repository::markAssetAsLive,
                onDismiss = { viewerRoute = null },
                onShare = { asset -> scope.launch { repository.shareAssets(context, listOf(asset)) } },
                onToggleFavorite = { asset -> repository.setFavorite(listOf(asset), !asset.isFavorite) },
                onCopy = { asset -> scope.launch { repository.copyAssetToClipboard(context, asset) } },
                onDuplicate = { asset -> repository.duplicateAsset(context, asset) },
                onToggleHidden = { asset ->
                    repository.setHidden(listOf(asset), !asset.isHidden)
                    viewerRoute = null
                },
                onAddToCustomAlbum = { albumId, asset ->
                    repository.addAssetsToCustomAlbum(albumId, listOf(asset.id))
                },
                onRequestCreateAlbumForAsset = { asset ->
                    pendingNewAlbumAssetId = asset.id
                    createAlbumOpen = true
                },
                onAdjustDateTime = { asset, newSec ->
                    repository.adjustDateTime(asset, newSec)
                },
                onAdjustLocation = { asset, loc ->
                    repository.adjustLocation(asset, loc)
                },
                onDelete = { asset ->
                    repository.setDeleted(listOf(asset), deleted = true)
                    viewerRoute = null
                },
                onSaveOriginal = { asset ->
                    repository.saveOriginalToGallery(context, asset)
                },
                onUploadLocalToICloud = { asset ->
                    asset.localUri?.let { uri ->
                        repository.uploadOrImport(listOf(uri), UploadDestination.ICLOUD)
                    }
                },
                onLiveError = { msg ->
                    repository.showTransientNotice(msg, isError = true)
                },
            )
        }

        // 7. Global Upload / Action Feedback Pill (visible above tabs AND viewer!)
        val progress = uiState.uploadProgress
        AnimatedVisibility(
            visible = progress.active || progress.message != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = navBarBottom + 86.dp, start = 24.dp, end = 24.dp),
        ) {
            GlasmioBackdropProvider(sheetBackdrop) {
                GlassSurface(
                    shape = Capsule(),
                    style = GlassSurfaceStyle.Navigation,
                    modifier = Modifier
                        .height(42.dp)
                        .clickable { if (!progress.active) repository.clearUploadNotice() },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (progress.active) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = colors.accent,
                            )
                        } else {
                            SfIcon(
                                systemName = if (progress.error != null) "exclamationmark.triangle" else "checkmark.circle.fill",
                                contentDescription = null,
                                size = 16.dp,
                                tint = if (progress.error != null) colors.destructive else colors.accent,
                            )
                        }
                        Text(
                            text = progress.message ?: "",
                            style = IosTypography.subheadline,
                            fontWeight = FontWeight.Medium,
                            color = colors.content,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // 8. Authentic GlasmioBottomSheets & GlasmioAlertDialog — always mounted with a clean
        // theme-matched canvas backdrop so light-mode sheets stay crisp light and spring animate!
        GlasmioBackdropProvider(sheetBackdrop) {
            SelectedReviewSheet(
                visible = showSelectedReview,
                selectedAssets = selectedAssetList,
                onToggleSelect = toggleSelect,
                onClearAll = exitSelection,
                onDismiss = { showSelectedReview = false },
            )

            UploadSourceSheet(
                visible = uploadSheetOpen,
                initialDestination = pendingUploadDestination,
                hasICloudSession = uiState.hasICloudSession,
                appleId = uiState.appleId,
                onSelectAndLaunchPicker = { dest, rememberDefault ->
                    pendingUploadDestination = dest
                    if (rememberDefault) repository.setPreferredUploadDestination(dest)
                    uploadSheetOpen = false
                    mediaPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                    )
                },
                onOpenAccountSheet = { accountSheetOpen = true },
                onDismiss = { uploadSheetOpen = false },
            )

            ICloudAccountSheet(
                visible = accountSheetOpen,
                uiState = uiState,
                onRequestLocalPermission = requestLocalPermission,
                onSyncNow = repository::syncICloudNow,
                onSessionChanged = repository::refreshAll,
                onReopenOnboarding = {
                    settingsOpen = false
                    showingOnboarding = true
                },
                onDismiss = { accountSheetOpen = false },
            )

            CreateAlbumDialog(
                visible = createAlbumOpen,
                onCreate = { title ->
                    val initialIds = listOfNotNull(pendingNewAlbumAssetId)
                    repository.createCustomAlbum(title, initialAssetIds = initialIds)
                    pendingNewAlbumAssetId = null
                },
                onDismiss = {
                    createAlbumOpen = false
                    pendingNewAlbumAssetId = null
                },
            )

            LocalPermissionAlertDialog(
                kind = permAlertKind,
                onOpenSettings = {
                    permAlertKind = null
                    openAppPermissionSettings(context)
                },
                onDismiss = { permAlertKind = null },
            )
        }

        // Full-screen Collections Reorder page (replaces bottom-sheet drawer)
        AnimatedVisibility(
            visible = reorderSheetOpen,
            enter = slideInVertically(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
                initialOffsetY = { it / 3 },
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
                targetOffsetY = { it / 3 },
            ) + fadeOut(tween(160)),
        ) {
            CollectionsReorderPage(
                initialOrder = collectionsOrder,
                hiddenKeys = hiddenCollections,
                onApply = { nextOrder, nextHidden ->
                    collectionsOrder = nextOrder
                    hiddenCollections = nextHidden
                    displayPrefs.edit()
                        .putString("collections_order", nextOrder.joinToString(","))
                        .putStringSet("hidden_collections", nextHidden)
                        .apply()
                },
                onDismiss = { reorderSheetOpen = false },
            )
        }
    }
}

@Composable
private fun LocalPermissionAlertDialog(
    kind: LocalPermissionAlertKind?,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val active = kind ?: return
    val isGranted = active == LocalPermissionAlertKind.GRANTED_MANAGE_SETTINGS
    GlasmioAlertDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = if (isGranted) "本机相册权限已开启" else "需要前往系统设置授权",
        message = if (isGranted) {
            "出于 Android 系统安全限制，应用无法直接取消已授予的权限。你可以前往系统应用设置中关闭或修改照片与视频访问权限。"
        } else {
            "系统已拒绝或不再自动弹出相册权限请求窗口。请前往系统应用设置中开启「照片和视频」权限，然后返回本应用即可自动刷新。"
        },
        buttonLayout = GlasmioAlertButtonLayout.SideBySide,
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = "取消",
                role = GlasmioAlertButtonRole.Cancel,
                onClick = onDismiss,
            ),
            GlasmioAlertButtonSpec(
                label = if (isGranted) "去系统设置管理" else "去设置授权",
                role = GlasmioAlertButtonRole.Default,
                onClick = onOpenSettings,
            ),
        ),
    )
}
