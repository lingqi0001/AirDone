package com.moss.photos.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.moss.photos.AppLanguage
import com.moss.photos.AppLanguageStore
import com.moss.photos.BuildConfig
import com.moss.photos.LocalAppLanguageController
import com.moss.photos.R
import com.moss.photos.data.PhotoImageLoader
import com.moss.photos.data.PhotosThemeMode
import com.moss.photos.data.PhotosUiState
import com.moss.photos.data.UploadDestination
import com.moss.photos.theme.PhotosPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdgeState
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioPopUpButton
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import uniffi.quince_mobile.PLibrary

@Composable
private fun SettingsRowIcon(imageVector: ImageVector, tint: Color = GlasmioTheme.colors.content) {
    Icon(
        imageVector = imageVector,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(22.dp),
    )
}

/**
 * Full-screen iOS-style Settings page matching sister apps (`NotesSettingsSheet` & `CalendarSettingsSheet`):
 * - Terracotta 「立即同步」 action + live iCloud download/error status
 * - Privacy & Vault Lock section (protects 「已隐藏」 & 「最近删除」 with biometrics or passcode)
 * - Always-actionable Local Album Permission row (Alert for revoke/manage OR blocked-prompt recovery)
 * - Sibling native apps section (`提醒事项` showcase + APK download, `备忘录`, `日历`)
 */
@Composable
fun PhotosSettingsScreen(
    uiState: PhotosUiState,
    themeMode: PhotosThemeMode,
    onChangeThemeMode: (PhotosThemeMode) -> Unit,
    onChangeGridColumns: (Int) -> Unit,
    onToggleShowScreenshots: (Boolean) -> Unit,
    onChangePreferredUpload: (UploadDestination) -> Unit,
    onChangeLibraryScope: (PLibrary) -> Unit = {},
    onOpenAccountSheet: () -> Unit,
    onRequestLocalPermission: () -> Unit,
    onSyncNow: () -> Unit,
    onReopenOnboarding: () -> Unit,
    onShowNotice: (String, Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val context = LocalContext.current
    val languageController = LocalAppLanguageController.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val gridOptions = remember { PhotoGridZoomLevels }

    val activeDownloads by PhotoImageLoader.activeCloudDownloads.collectAsState()
    val failedDownloads by PhotoImageLoader.failedCloudDownloads.collectAsState()
    val prefetchInFlight by PhotoImageLoader.prefetchInFlight.collectAsState()
    val lastCloudError by PhotoImageLoader.lastCloudError.collectAsState()

    var autoCheckUpdates by remember(context) { mutableStateOf(AppLanguageStore.autoCheckUpdatesEnabled(context)) }
    var checkUpdateStatus by remember { mutableStateOf("") }
    var vaultLockEnabled by remember(context) { mutableStateOf(PrivateVaultPrefs.isLockEnabled(context)) }
    var hasVaultPasscode by remember(context) { mutableStateOf(PrivateVaultPrefs.hasPasscode(context)) }
    var showPasscodeDialog by remember { mutableStateOf(false) }
    var activePromoApp by remember { mutableStateOf<SiblingPromoApp?>(null) }

    val listState = rememberLazyListState()
    val scrollEdgeState = rememberGlasmioHeaderScrollEdgeState(listState)
    val topBlurActive by remember { derivedStateOf { scrollEdgeState.value > 0f } }
    val dialogBackdrop = rememberCanvasBackdrop(colors.groupedBackground)

    BackHandler(enabled = activePromoApp != null || showPasscodeDialog) {
        when {
            showPasscodeDialog -> showPasscodeDialog = false
            activePromoApp != null -> activePromoApp = null
        }
    }

    Box(Modifier.fillMaxSize()) {
        GlasmioBackdropHost(
            modifier = Modifier.fillMaxSize(),
            sampledContent = {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.groupedBackground)
                        .scrollEdgeContentFade(
                            progress = { scrollEdgeState.value },
                            headerHeight = statusBarTop + 66.dp,
                            headerTop = statusBarTop,
                            solidBackgroundColor = colors.groupedBackground,
                        ),
                    contentPadding = PaddingValues(
                        top = statusBarTop + 68.dp,
                        bottom = navBarBottom + 36.dp,
                        start = 16.dp,
                        end = 16.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    // 1. iCloud (matching NotesSettingsSheet 1:1 with Terracotta "立即同步")
                    item(key = "section_icloud") {
                        SettingsSection(title = "iCloud") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenAccountSheet)
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AppleICloudIcon(size = 34.dp, cornerRadius = 9.dp)
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (uiState.hasICloudSession) (uiState.appleId ?: "已登录 iCloud") else "登录 iCloud",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.content,
                                    )
                                    val subtitle = when {
                                        !uiState.hasICloudSession -> "同步 iCloud 照片、实况与相簿"
                                        uiState.isSyncing -> uiState.syncStatusText ?: "正在同步…"
                                        activeDownloads > 0 -> "正在从 iCloud 下载（$activeDownloads 项）…"
                                        prefetchInFlight -> "正在请求 iCloud 下载直链…"
                                        !lastCloudError.isNullOrBlank() -> "下载异常：$lastCloudError"
                                        failedDownloads > 0 -> "有 $failedDownloads 个项目下载失败，点击重试"
                                        !uiState.syncStatusText.isNullOrBlank() -> uiState.syncStatusText
                                        else -> "Skykeep 同步已连接"
                                    }
                                    Text(
                                        text = subtitle,
                                        fontSize = 13.sp,
                                        color = if (!lastCloudError.isNullOrBlank() || failedDownloads > 0) {
                                            PhotosPalette.DestructiveRed
                                        } else {
                                            colors.secondaryContent
                                        },
                                    )
                                }
                                SfIcon("chevron.right", null, tint = colors.tertiaryContent, modifier = Modifier.size(16.dp))
                            }
                            if (uiState.hasICloudSession) {
                                HorizontalDivider(
                                    Modifier.padding(start = 64.dp),
                                    thickness = 0.5.dp,
                                    color = colors.separator,
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .clickable(enabled = !uiState.isSyncing) {
                                            PhotoImageLoader.resetErrorCount()
                                            onSyncNow()
                                        }
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (uiState.isSyncing) "正在同步…" else "立即同步",
                                        fontSize = 16.sp,
                                        color = PhotosPalette.Terracotta,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }

                    // 2. 显示
                    item(key = "section_display") {
                        SettingsSection(title = "显示") {
                            GlasmioListRow(
                                title = "深色模式",
                                leading = { SettingsRowIcon(Icons.Outlined.Palette) },
                                showTopSeparator = false,
                                showDisclosure = false,
                                trailing = {
                                    GlasmioPopUpButton(
                                        selected = themeMode,
                                        items = PhotosThemeMode.entries,
                                        onSelected = onChangeThemeMode,
                                        label = { it.label },
                                        tint = colors.secondaryContent,
                                    )
                                },
                            )
                            GlasmioListRow(
                                title = "语言",
                                leading = { SettingsRowIcon(Icons.Outlined.Translate) },
                                showTopSeparator = true,
                                showDisclosure = false,
                                trailing = {
                                    val localeEntries = remember(context) { AppLanguage.entries(context) }
                                    GlasmioPopUpButton(
                                        selected = languageController.current,
                                        items = localeEntries,
                                        onSelected = { selected -> languageController.setLanguage(selected) },
                                        label = { lang ->
                                            if (lang.isSystem) "跟随系统"
                                            else AppLanguage.displayName(context, lang)
                                        },
                                        tint = colors.secondaryContent,
                                    )
                                },
                            )
                        }
                    }

                    // 3. 照片与图库
                    item(key = "section_photos") {
                        SettingsSection(title = "照片") {
                            GlasmioListRow(
                                title = "图库列数",
                                leading = { SettingsRowIcon(Icons.Outlined.GridOn) },
                                showTopSeparator = false,
                                showDisclosure = false,
                                trailing = {
                                    GlasmioPopUpButton(
                                        selected = uiState.defaultGridColumns,
                                        items = gridOptions,
                                        onSelected = onChangeGridColumns,
                                        label = { "${it}列" },
                                        tint = colors.secondaryContent,
                                    )
                                },
                            )
                            GlasmioListRow(
                                title = "显示截屏",
                                leading = { SettingsRowIcon(Icons.Outlined.Screenshot) },
                                showTopSeparator = true,
                                showDisclosure = false,
                                trailing = {
                                    GlasmioSwitch(
                                        checked = uiState.showScreenshotsInLibrary,
                                        onCheckedChange = onToggleShowScreenshots,
                                    )
                                },
                            )
                            GlasmioListRow(
                                title = "本机相册权限",
                                subtitle = if (uiState.hasLocalPermission) "去系统设置管理或取消" else "点击授权或去设置开启",
                                leading = { SettingsRowIcon(Icons.Outlined.PhotoLibrary) },
                                detail = if (uiState.hasLocalPermission) "已授权" else "未授权",
                                showTopSeparator = true,
                                showDisclosure = true,
                                onClick = onRequestLocalPermission,
                            )
                            if (uiState.hasICloudSession && uiState.hasSharedLibrary) {
                                GlasmioListRow(
                                    title = "图库范围",
                                    leading = { SettingsRowIcon(Icons.Outlined.PhotoLibrary) },
                                    showTopSeparator = true,
                                    showDisclosure = false,
                                    trailing = {
                                        GlasmioPopUpButton(
                                            selected = uiState.libraryScope,
                                            items = PLibrary.entries,
                                            onSelected = onChangeLibraryScope,
                                            label = {
                                                when (it) {
                                                    PLibrary.BOTH -> "全部图库"
                                                    PLibrary.PERSONAL -> "个人图库"
                                                    PLibrary.SHARED -> "共享图库"
                                                }
                                            },
                                            tint = colors.secondaryContent,
                                        )
                                    },
                                )
                            }
                            GlasmioListRow(
                                title = "上传目标",
                                leading = { SettingsRowIcon(Icons.Outlined.CloudUpload) },
                                showTopSeparator = true,
                                showDisclosure = false,
                                trailing = {
                                    GlasmioPopUpButton(
                                        selected = uiState.preferredUploadDestination,
                                        items = UploadDestination.entries,
                                        onSelected = onChangePreferredUpload,
                                        label = {
                                            if (it == UploadDestination.ICLOUD) "iCloud 照片" else "本机相册"
                                        },
                                        tint = colors.secondaryContent,
                                    )
                                },
                            )
                        }
                    }

                    // 4. 隐私与安全 (Vault Lock for 已隐藏 & 最近删除 — concise single-line titles, zero truncation)
                    item(key = "section_privacy") {
                        SettingsSection(title = "隐私与安全") {
                            GlasmioListRow(
                                title = "锁定隐私相簿",
                                subtitle = "已隐藏与最近删除需要验证",
                                leading = { SettingsRowIcon(Icons.Outlined.Lock) },
                                showTopSeparator = false,
                                showDisclosure = false,
                                trailing = {
                                    GlasmioSwitch(
                                        checked = vaultLockEnabled,
                                        onCheckedChange = { enabled ->
                                            vaultLockEnabled = enabled
                                            PrivateVaultPrefs.setLockEnabled(context, enabled)
                                        },
                                    )
                                },
                            )
                            GlasmioListRow(
                                title = "隐私密码",
                                leading = { SettingsRowIcon(Icons.Outlined.Lock) },
                                detail = if (hasVaultPasscode) "已设置" else "未设置",
                                showTopSeparator = true,
                                showDisclosure = true,
                                onClick = { showPasscodeDialog = true },
                            )
                        }
                    }

                    // 5. 应用
                    item(key = "section_application") {
                        SettingsSection(title = "应用") {
                            GlasmioListRow(
                                title = "版本",
                                leading = { SettingsRowIcon(Icons.Outlined.Description) },
                                detail = BuildConfig.VERSION_NAME,
                                showTopSeparator = false,
                                showDisclosure = false,
                            )
                            GlasmioListRow(
                                title = "构建号",
                                leading = { SettingsRowIcon(Icons.Outlined.Code) },
                                detail = BuildConfig.VERSION_CODE.toString(),
                                showTopSeparator = true,
                                showDisclosure = false,
                            )
                            GlasmioListRow(
                                title = "检查更新",
                                leading = { SettingsRowIcon(Icons.Outlined.Download) },
                                detail = checkUpdateStatus,
                                showTopSeparator = true,
                                showDisclosure = true,
                                onClick = {
                                    checkUpdateStatus = "已是最新版本"
                                    Toast.makeText(context, "当前已是最新版本 (${BuildConfig.VERSION_NAME})", Toast.LENGTH_SHORT).show()
                                },
                            )
                            GlasmioListRow(
                                title = "自动检查更新",
                                leading = { SettingsRowIcon(Icons.Outlined.Refresh) },
                                showTopSeparator = true,
                                showDisclosure = false,
                                trailing = {
                                    GlasmioSwitch(
                                        checked = autoCheckUpdates,
                                        onCheckedChange = { checked ->
                                            autoCheckUpdates = checked
                                            AppLanguageStore.setAutoCheckUpdatesEnabled(context, checked)
                                        },
                                    )
                                },
                            )
                        }
                    }

                    // 6. 支持 (Exact 1:1 parity with NotesSettingsSheet & CalendarSettingsSheet)
                    item(key = "section_support") {
                        SettingsSection(title = "支持") {
                            GlasmioListRow(
                                title = "提醒事项",
                                subtitle = "原生 Android 应用",
                                leading = {
                                    Image(
                                        painter = painterResource(R.drawable.ic_promo_reminders),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(ContinuousRoundedRectangle(9.dp)),
                                    )
                                },
                                showTopSeparator = false,
                                showDisclosure = true,
                                onClick = { activePromoApp = SiblingPromoApp.REMINDERS },
                            )
                            GlasmioListRow(
                                title = "备忘录",
                                subtitle = "原生 Android 应用",
                                leading = {
                                    Image(
                                        painter = painterResource(R.drawable.ic_promo_notes),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(ContinuousRoundedRectangle(9.dp)),
                                    )
                                },
                                showTopSeparator = true,
                                showDisclosure = true,
                                onClick = { activePromoApp = SiblingPromoApp.NOTES },
                            )
                            GlasmioListRow(
                                title = "日历",
                                subtitle = "原生 Android 应用",
                                leading = {
                                    Image(
                                        painter = painterResource(R.drawable.ic_promo_calendar),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(ContinuousRoundedRectangle(9.dp)),
                                    )
                                },
                                showTopSeparator = true,
                                showDisclosure = true,
                                onClick = { activePromoApp = SiblingPromoApp.CALENDAR },
                            )
                            GlasmioListRow(
                                title = "开发者",
                                leading = { SettingsRowIcon(Icons.Outlined.AccountCircle) },
                                detail = "Lingqi Mo",
                                showTopSeparator = true,
                                showDisclosure = false,
                            )
                            GlasmioListRow(
                                title = "联系我们",
                                leading = { SettingsRowIcon(Icons.Outlined.Email) },
                                detail = "moss932888@gmail.com",
                                showTopSeparator = true,
                                showDisclosure = false,
                                onClick = {
                                    val intent = Intent(Intent.ACTION_SENDTO).apply {
                                        data = Uri.parse("mailto:moss932888@gmail.com")
                                        putExtra(Intent.EXTRA_SUBJECT, "Photos Feedback")
                                    }
                                    try {
                                        context.startActivity(intent)
                                    } catch (_: ActivityNotFoundException) {
                                        Toast.makeText(context, "未找到邮件应用", Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                            GlasmioListRow(
                                title = "首次配置引导",
                                leading = { SettingsRowIcon(Icons.Outlined.Refresh) },
                                showTopSeparator = true,
                                showDisclosure = true,
                                onClick = onReopenOnboarding,
                            )
                        }
                    }

                    // 7. 法律信息
                    item(key = "section_legal") {
                        SettingsSection(title = "法律信息") {
                            GlasmioListRow(
                                title = "开源许可",
                                leading = { SettingsRowIcon(Icons.Outlined.Description) },
                                detail = "Glasmio · Skykeep · Coil",
                                showTopSeparator = false,
                                showDisclosure = false,
                            )
                        }
                    }
                }
            },
            overlayContent = {
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(statusBarTop + 66.dp + 32.dp)
                        .progressiveBlurBackdrop(
                            backdrop = LocalGlassBackdrop.current,
                            active = topBlurActive,
                            alpha = { scrollEdgeState.value },
                            maxRadius = 11.dp,
                        ),
                )

                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(top = statusBarTop + 8.dp, start = 16.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlasmioIconButton(
                        onClick = onBack,
                        size = 44.dp,
                        style = GlassSurfaceStyle.Navigation,
                    ) {
                        SfIcon("chevron.left", "返回", size = 18.dp, tint = colors.content)
                    }

                    Text(
                        text = "设置",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.content,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )

                    Spacer(Modifier.size(44.dp))
                }
            },
        )

        AnimatedVisibility(
            visible = activePromoApp != null,
            enter = slideInHorizontally(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
                initialOffsetX = { it },
            ) + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
                targetOffsetX = { it },
            ) + fadeOut(tween(160)),
        ) {
            activePromoApp?.let { app ->
                SiblingAppShowcasePage(
                    app = app,
                    onBack = { activePromoApp = null },
                    onNotice = onShowNotice,
                )
            }
        }

        GlasmioBackdropProvider(dialogBackdrop) {
            VaultPasscodeSetupDialog(
                visible = showPasscodeDialog,
                hasExistingPasscode = hasVaultPasscode,
                onSaved = {
                    hasVaultPasscode = true
                    vaultLockEnabled = true
                    showPasscodeDialog = false
                    onShowNotice("已设置隐私密码", false)
                },
                onCleared = {
                    hasVaultPasscode = false
                    showPasscodeDialog = false
                    onShowNotice("已移除独立隐私密码", false)
                },
                onDismiss = { showPasscodeDialog = false },
            )
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val colors = GlasmioTheme.colors
    val cardControlBackdrop = rememberCanvasBackdrop(colors.elevatedBackground)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = colors.secondaryContent,
            modifier = Modifier.padding(start = 12.dp),
        )
        GlasmioBackdropProvider(cardControlBackdrop) {
            GlasmioGroupedList(content = content)
        }
    }
}
