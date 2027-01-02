package com.moss.notes.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.kyant.capsule.ContinuousRoundedRectangle
import com.moss.notes.AppAboutConfig
import com.moss.notes.AppLanguage
import com.moss.notes.AppLanguageStore
import com.moss.notes.LegalLibrary
import com.moss.notes.LegalRepository
import com.moss.notes.LocalAppLanguageController
import com.moss.notes.R
import com.moss.notes.data.AttachmentViewSize
import com.moss.notes.data.MathResultsMode
import com.moss.notes.data.NotesPreferences
import com.moss.notes.data.PaperStyle
import com.moss.notes.data.SyncBannerState
import com.moss.notes.theme.NotesPalette
import com.moss.notes.theme.NotesTheme
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import io.github.neoruaa.glasmio.icons.GlasmioIconProvider
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioPopUpButton
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import androidx.compose.runtime.CompositionLocalProvider
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize

enum class NotesThemeMode(val key: String, val label: String) {
    SYSTEM("system", "跟随系统"),
    DARK("dark", "深色"),
    LIGHT("light", "浅色");

    companion object {
        fun of(key: String?): NotesThemeMode = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

private sealed interface SettingsSubpage {
    val depth: Int

    data object Main : SettingsSubpage {
        override val depth: Int = 0
    }

    data object LinesAndGrids : SettingsSubpage {
        override val depth: Int = 1
    }

    data object RemindersShowcase : SettingsSubpage {
        override val depth: Int = 1
    }

    data object Licenses : SettingsSubpage {
        override val depth: Int = 1
    }

    data class LicenseDetail(val libraryId: String) : SettingsSubpage {
        override val depth: Int = 2
    }

    data class LicenseNotice(val libraryId: String) : SettingsSubpage {
        override val depth: Int = 3
    }
}

private sealed interface RemindersDownloadPhase {
    data object Idle : RemindersDownloadPhase
    data object Checking : RemindersDownloadPhase
    data class Downloading(val percent: Int) : RemindersDownloadPhase
    data object ReadyToInstall : RemindersDownloadPhase
    data class Error(val message: String) : RemindersDownloadPhase
}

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
 * Full-screen pushed Settings page matching Todo-reminders' Display / Application / Support / Legal UX
 * with internal secondary navigation for Lines & Grids and Open Source Licenses.
 */
@Composable
fun NotesSettingsSheet(
    icloudSignedIn: Boolean,
    icloudAppleId: String?,
    syncState: SyncBannerState,
    pendingChanges: Int,
    adpPaused: Boolean,
    prefs: NotesPreferences,
    themeMode: NotesThemeMode,
    onChangeThemeMode: (NotesThemeMode) -> Unit,
    onOpenICloudAccount: () -> Unit,
    onSyncNow: () -> Unit,
    onToggleShowCallRecordings: (Boolean) -> Unit,
    onSetMathResultsMode: (MathResultsMode) -> Unit,
    onSetPaperStyle: (PaperStyle) -> Unit,
    onSetAttachmentViewSize: (AttachmentViewSize) -> Unit,
    onLockAllNotes: () -> Unit,
    onClearRecentNotes: () -> Unit,
    onReopenOnboarding: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    skipEnterAnimation: Boolean = false,
) {
    val colors = GlasmioTheme.colors
    var subpage by remember { mutableStateOf<SettingsSubpage>(SettingsSubpage.Main) }

    fun navigateBack() {
        subpage = when (val current = subpage) {
            SettingsSubpage.Main -> SettingsSubpage.Main
            SettingsSubpage.LinesAndGrids -> SettingsSubpage.Main
            SettingsSubpage.RemindersShowcase -> SettingsSubpage.Main
            SettingsSubpage.Licenses -> SettingsSubpage.Main
            is SettingsSubpage.LicenseDetail -> SettingsSubpage.Licenses
            is SettingsSubpage.LicenseNotice -> SettingsSubpage.LicenseDetail(current.libraryId)
        }
    }

    BackHandler(enabled = subpage != SettingsSubpage.Main) {
        navigateBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.groupedBackground),
    ) {
        AnimatedContent(
            targetState = subpage,
            transitionSpec = {
                val forward = targetState.depth >= initialState.depth
                val enterSlide = slideInHorizontally(
                    animationSpec = spring(dampingRatio = 0.90f, stiffness = 380f),
                    initialOffsetX = { if (forward) it else -it / 3 },
                ) + fadeIn(tween(180))
                val exitSlide = slideOutHorizontally(
                    animationSpec = spring(dampingRatio = 0.92f, stiffness = 400f),
                    targetOffsetX = { if (forward) -it / 3 else it },
                ) + fadeOut(tween(140))
                enterSlide togetherWith exitSlide
            },
            label = "settingsSubpage",
        ) { currentPage ->
            when (currentPage) {
                SettingsSubpage.Main -> SettingsMainPage(
                    icloudSignedIn = icloudSignedIn,
                    icloudAppleId = icloudAppleId,
                    syncState = syncState,
                    pendingChanges = pendingChanges,
                    adpPaused = adpPaused,
                    prefs = prefs,
                    themeMode = themeMode,
                    onChangeThemeMode = onChangeThemeMode,
                    onOpenICloudAccount = onOpenICloudAccount,
                    onSyncNow = onSyncNow,
                    onSetMathResultsMode = onSetMathResultsMode,
                    onOpenLinesAndGrids = { subpage = SettingsSubpage.LinesAndGrids },
                    onOpenRemindersShowcase = { subpage = SettingsSubpage.RemindersShowcase },
                    onOpenLicenses = { subpage = SettingsSubpage.Licenses },
                    onReopenOnboarding = onReopenOnboarding,
                    onClose = onDismiss,
                )

                SettingsSubpage.LinesAndGrids -> SettingsLinesAndGridsPage(
                    selectedStyle = prefs.paperStyle,
                    onSelectStyle = onSetPaperStyle,
                    onBack = ::navigateBack,
                )

                SettingsSubpage.RemindersShowcase -> SettingsRemindersShowcasePage(
                    onBack = ::navigateBack,
                )

                SettingsSubpage.Licenses -> SettingsLicensesPage(
                    onBack = ::navigateBack,
                    onSelectLibrary = { id -> subpage = SettingsSubpage.LicenseDetail(id) },
                )

                is SettingsSubpage.LicenseDetail -> SettingsLicenseDetailPage(
                    libraryId = currentPage.libraryId,
                    onBack = ::navigateBack,
                    onOpenNotice = { id -> subpage = SettingsSubpage.LicenseNotice(id) },
                )

                is SettingsSubpage.LicenseNotice -> SettingsThirdPartyNoticePage(
                    libraryId = currentPage.libraryId,
                    onBack = ::navigateBack,
                )
            }
        }
    }
}

@Composable
private fun SettingsMainPage(
    icloudSignedIn: Boolean,
    icloudAppleId: String?,
    syncState: SyncBannerState,
    pendingChanges: Int,
    adpPaused: Boolean,
    prefs: NotesPreferences,
    themeMode: NotesThemeMode,
    onChangeThemeMode: (NotesThemeMode) -> Unit,
    onOpenICloudAccount: () -> Unit,
    onSyncNow: () -> Unit,
    onSetMathResultsMode: (MathResultsMode) -> Unit,
    onOpenLinesAndGrids: () -> Unit,
    onOpenRemindersShowcase: () -> Unit,
    onOpenLicenses: () -> Unit,
    onReopenOnboarding: (() -> Unit)?,
    onClose: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val context = LocalContext.current
    val languageController = LocalAppLanguageController.current
    val metadata = remember(context) { LegalRepository.readAppBuildMetadata(context) }
    var autoCheckUpdates by remember(context) { mutableStateOf(AppLanguageStore.autoCheckUpdatesEnabled(context)) }
    var companionDownloadApp by remember { mutableStateOf<NotesCompanionApp?>(null) }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val pageBg = colors.groupedBackground
    val scrollState = rememberScrollState()
    val blurDistPx = with(LocalDensity.current) { 24.dp.toPx() }
    val scrollEdgeProgress by remember(scrollState, blurDistPx) {
        derivedStateOf { (scrollState.value / blurDistPx).coerceIn(0f, 1f) }
    }
    val pageControlBackdrop = rememberCanvasBackdrop(pageBg)

    GlasmioBackdropHost(
        modifier = Modifier.fillMaxSize(),
        sampledContent = {
            GlasmioBackdropProvider(pageControlBackdrop) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(pageBg),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .scrollEdgeContentFade(
                                progress = { scrollEdgeProgress },
                                headerHeight = statusTop + 62.dp,
                                headerTop = statusTop,
                                solidBackgroundColor = pageBg,
                            )
                            .verticalScroll(scrollState)
                            .padding(
                                top = statusTop + 68.dp,
                                bottom = navBottom + 28.dp,
                                start = 16.dp,
                                end = 16.dp,
                            ),
                        verticalArrangement = Arrangement.spacedBy(22.dp),
                    ) {
                        // Section 1: iCloud Account & Skykeep Sync
                        SettingsSection(stringResource(R.string.settings_icloud_section)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenICloudAccount)
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AppleICloudIcon(
                                    size = 34.dp,
                                    cornerRadius = 9.dp,
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (icloudSignedIn) {
                                            icloudAppleId ?: stringResource(R.string.settings_icloud_signed_in)
                                        } else {
                                            stringResource(R.string.settings_icloud_sign_in)
                                        },
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.content,
                                    )
                                    val subtitle = when {
                                        !icloudSignedIn -> stringResource(R.string.settings_icloud_subtitle_signed_out)
                                        adpPaused -> stringResource(R.string.settings_icloud_subtitle_adp)
                                        syncState == SyncBannerState.SYNCING -> stringResource(R.string.settings_icloud_subtitle_syncing)
                                        pendingChanges > 0 -> stringResource(R.string.settings_icloud_subtitle_pending, pendingChanges)
                                        else -> stringResource(R.string.settings_icloud_subtitle_connected)
                                    }
                                    Text(subtitle, fontSize = 13.sp, color = colors.secondaryContent)
                                }
                                SfIcon("chevron.right", null, tint = colors.tertiaryContent, modifier = Modifier.size(16.dp))
                            }
                            if (icloudSignedIn) {
                                HorizontalDivider(Modifier.padding(start = 64.dp), thickness = 0.5.dp, color = colors.separator)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .clickable(enabled = syncState != SyncBannerState.SYNCING, onClick = onSyncNow)
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (syncState == SyncBannerState.SYNCING) R.string.settings_icloud_syncing
                                            else R.string.settings_icloud_sync_now,
                                        ),
                                        fontSize = 16.sp,
                                        color = NotesPalette.Terracotta,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }

                        // Section 2: Display (Dark Mode + Language, matching Todo-reminders)
                        SettingsSection(stringResource(R.string.settings_ui_display)) {
                            GlasmioListRow(
                                title = stringResource(R.string.settings_dark_mode),
                                leading = { SettingsRowIcon(Icons.Outlined.Palette) },
                                showTopSeparator = false,
                                showDisclosure = false,
                                trailing = {
                                    GlasmioPopUpButton(
                                        selected = themeMode,
                                        items = NotesThemeMode.entries,
                                        onSelected = onChangeThemeMode,
                                        label = { mode ->
                                            when (mode) {
                                                NotesThemeMode.SYSTEM -> stringResource(R.string.dark_mode_option_system)
                                                NotesThemeMode.DARK -> stringResource(R.string.dark_mode_option_dark)
                                                NotesThemeMode.LIGHT -> stringResource(R.string.dark_mode_option_light)
                                            }
                                        },
                                        tint = colors.secondaryContent,
                                    )
                                },
                            )
                            GlasmioListRow(
                                title = stringResource(R.string.settings_language),
                                leading = { SettingsRowIcon(Icons.Outlined.Translate) },
                                showTopSeparator = true,
                                showDisclosure = false,
                                trailing = {
                                    val localeEntries = remember(context) { AppLanguage.entries(context) }
                                    GlasmioPopUpButton(
                                        selected = languageController.current,
                                        items = localeEntries,
                                        onSelected = { selected ->
                                            languageController.setLanguage(selected)
                                        },
                                        label = { lang ->
                                            if (lang.isSystem) stringResource(R.string.language_option_system)
                                            else AppLanguage.displayName(context, lang)
                                        },
                                        tint = colors.secondaryContent,
                                    )
                                },
                            )
                        }

                        // Section 3: Notes defaults (Math Results + Lines & Grids)
                        SettingsSection(stringResource(R.string.settings_notes_section)) {
                            GlasmioListRow(
                                title = stringResource(R.string.settings_math_results),
                                leading = { SettingsRowIcon(Icons.Outlined.Calculate) },
                                showTopSeparator = false,
                                showDisclosure = false,
                                trailing = {
                                    GlasmioPopUpButton(
                                        selected = prefs.mathResultsMode,
                                        items = MathResultsMode.entries,
                                        onSelected = onSetMathResultsMode,
                                        label = { mode ->
                                            when (mode) {
                                                MathResultsMode.OFF -> stringResource(R.string.settings_math_off)
                                                MathResultsMode.SUGGEST -> stringResource(R.string.settings_math_suggest)
                                                MathResultsMode.INSERT -> stringResource(R.string.settings_math_insert)
                                            }
                                        },
                                        tint = colors.secondaryContent,
                                    )
                                },
                            )
                            GlasmioListRow(
                                title = stringResource(R.string.settings_paper_style),
                                leading = { SettingsRowIcon(Icons.Outlined.GridOn) },
                                detail = paperStyleSummaryLabel(prefs.paperStyle),
                                showTopSeparator = true,
                                showDisclosure = true,
                                onClick = onOpenLinesAndGrids,
                            )
                        }

                        // Section 4: Application (Version, Build, Check for Updates, Auto-check for Updates)
                        SettingsSection(stringResource(R.string.copy_about_screens_application)) {
                            GlasmioListRow(
                                title = stringResource(R.string.about_label_version),
                                leading = { SettingsRowIcon(Icons.Outlined.Description) },
                                detail = metadata.versionName,
                                showTopSeparator = false,
                                showDisclosure = false,
                                onClick = null,
                            )
                            GlasmioListRow(
                                title = stringResource(R.string.about_label_build),
                                leading = { SettingsRowIcon(Icons.Outlined.Code) },
                                detail = metadata.versionCode.toString(),
                                showTopSeparator = true,
                                showDisclosure = false,
                                onClick = null,
                            )
                            if (com.moss.notes.NotesAppUpdateController.isEnabled) {
                                val updateState = com.moss.notes.NotesAppUpdateController.state
                                val updateDetail = when (updateState) {
                                    is com.moss.notes.NotesUpdateUiState.Checking -> stringResource(R.string.app_update_status_checking)
                                    is com.moss.notes.NotesUpdateUiState.UpToDate -> stringResource(R.string.app_update_status_up_to_date)
                                    is com.moss.notes.NotesUpdateUiState.Available -> stringResource(R.string.app_update_status_available, updateState.info.versionName)
                                    is com.moss.notes.NotesUpdateUiState.Downloading -> stringResource(R.string.app_update_status_downloading, updateState.percent)
                                    is com.moss.notes.NotesUpdateUiState.ReadyToInstall,
                                    is com.moss.notes.NotesUpdateUiState.NeedsInstallPermission -> stringResource(R.string.app_update_status_ready)
                                    is com.moss.notes.NotesUpdateUiState.Failed -> stringResource(R.string.app_update_status_failed)
                                    com.moss.notes.NotesUpdateUiState.Idle -> ""
                                }
                                GlasmioListRow(
                                    title = stringResource(R.string.app_update_check_title),
                                    leading = { SettingsRowIcon(Icons.Outlined.Download) },
                                    detail = updateDetail,
                                    showTopSeparator = true,
                                    showDisclosure = true,
                                    onClick = {
                                        when (updateState) {
                                            is com.moss.notes.NotesUpdateUiState.Available,
                                            is com.moss.notes.NotesUpdateUiState.Downloading,
                                            is com.moss.notes.NotesUpdateUiState.ReadyToInstall,
                                            is com.moss.notes.NotesUpdateUiState.NeedsInstallPermission ->
                                                com.moss.notes.NotesAppUpdateController.reopenDialog()
                                            else -> com.moss.notes.NotesAppUpdateController.checkForUpdates(context, manual = true)
                                        }
                                    },
                                )
                            }
                            GlasmioListRow(
                                title = stringResource(R.string.app_update_auto_check),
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

                        // Section 5: Support (Reminders + Calendar + Photos + Created by + Contact)
                        SettingsSection(stringResource(R.string.copy_about_screens_support)) {
                            GlasmioListRow(
                                title = stringResource(R.string.promo_download_reminders_title),
                                subtitle = stringResource(R.string.promo_native_android_subtitle),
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
                                onClick = onOpenRemindersShowcase,
                            )
                            GlasmioListRow(
                                title = stringResource(R.string.promo_download_calendar_title),
                                subtitle = stringResource(R.string.promo_native_android_subtitle),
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
                                onClick = { companionDownloadApp = NotesCompanionApp.CALENDAR },
                            )
                            GlasmioListRow(
                                title = stringResource(R.string.promo_download_photos_title),
                                subtitle = stringResource(R.string.promo_native_android_subtitle),
                                leading = {
                                    Image(
                                        painter = painterResource(R.drawable.ic_promo_photos),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(ContinuousRoundedRectangle(9.dp)),
                                    )
                                },
                                showTopSeparator = true,
                                showDisclosure = true,
                                onClick = { companionDownloadApp = NotesCompanionApp.PHOTOS },
                            )
                            GlasmioListRow(
                                title = stringResource(R.string.about_label_created_by),
                                leading = { SettingsRowIcon(Icons.Outlined.AccountCircle) },
                                detail = AppAboutConfig.developerName,
                                showTopSeparator = true,
                                showDisclosure = false,
                                onClick = null,
                            )
                            GlasmioListRow(
                                title = stringResource(R.string.about_label_contact),
                                leading = { SettingsRowIcon(Icons.Outlined.Email) },
                                detail = AppAboutConfig.contactEmail,
                                showTopSeparator = true,
                                showDisclosure = false,
                                onClick = { openEmailIntent(context, AppAboutConfig.contactEmail, metadata.appName) },
                            )
                            if (onReopenOnboarding != null) {
                                GlasmioListRow(
                                    title = "首次配置引导",
                                    leading = { SettingsRowIcon(Icons.Outlined.Refresh) },
                                    showTopSeparator = true,
                                    showDisclosure = true,
                                    onClick = onReopenOnboarding,
                                )
                            }
                        }

                        // Section 6: Legal (Open Source Licenses)
                        SettingsSection(stringResource(R.string.copy_about_screens_legal)) {
                            GlasmioListRow(
                                title = stringResource(R.string.about_open_source_licenses),
                                leading = { SettingsRowIcon(Icons.Outlined.Description) },
                                showTopSeparator = false,
                                showDisclosure = true,
                                onClick = onOpenLicenses,
                            )
                        }

                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        },
        overlayContent = {
            SettingsSheetHeader(
                title = stringResource(R.string.settings_title),
                scrollEdgeProgress = scrollEdgeProgress,
                leadingIcon = "chevron.left",
                leadingDescription = stringResource(R.string.action_back),
                onLeadingClick = onClose,
            )
            NotesCompanionDownloadSheet(
                app = companionDownloadApp,
                onDismiss = { companionDownloadApp = null },
            )
        },
    )
}

private data class RemindersShowcaseData(
    val tagline: String,
    val mediaUrls: List<String>,
)

@Composable
private fun SettingsRemindersShowcasePage(
    onBack: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val context = LocalContext.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val pageBg = colors.groupedBackground
    val listState = rememberLazyListState()
    val blurDistPx = with(LocalDensity.current) { 24.dp.toPx() }
    val scrollEdgeProgress by remember(blurDistPx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / blurDistPx).coerceIn(0f, 1f)
        }
    }
    var showDownloadDrawer by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var showcase by remember { mutableStateOf<RemindersShowcaseData?>(null) }
    var loadError by remember { mutableStateOf(false) }

    LaunchedEffect(reloadKey) {
        loadError = false
        showcase = null
        val fetched = withContext(Dispatchers.IO) {
            fetchRemindersShowcaseData()
        }
        if (fetched == null) {
            loadError = true
        } else {
            showcase = fetched
        }
    }

    GlasmioBackdropHost(
        modifier = Modifier.fillMaxSize(),
        sampledContent = {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .background(pageBg)
                    .scrollEdgeContentFade(
                        progress = { scrollEdgeProgress },
                        headerHeight = statusTop + 62.dp,
                        headerTop = statusTop,
                        solidBackgroundColor = pageBg,
                    )
                    .padding(horizontal = 16.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    top = statusTop + 72.dp,
                    bottom = navBottom + 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "reminders-hero") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ContinuousRoundedRectangle(22.dp))
                            .background(colors.elevatedBackground)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(R.drawable.ic_promo_reminders),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(ContinuousRoundedRectangle(13.dp)),
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.promo_download_reminders_title),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.content,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.promo_download_reminders_subtitle),
                                    fontSize = 14.sp,
                                    color = colors.secondaryContent,
                                )
                            }
                        }

                        val tagline = showcase?.tagline
                            ?: "Create & edit on Android with the same UI as Apple Reminders and view everything instantly on your Apple devices."
                        Text(
                            text = tagline,
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.content,
                        )
                    }
                }

                val currentShowcase = showcase
                when {
                    currentShowcase == null && !loadError -> {
                        item(key = "reminders-loading") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 2.5.dp,
                                    color = NotesPalette.Yellow,
                                )
                                Text(
                                    text = stringResource(R.string.promo_reminders_loading_showcase),
                                    fontSize = 14.sp,
                                    color = colors.secondaryContent,
                                )
                            }
                        }
                    }
                    loadError -> {
                        item(key = "reminders-error") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(ContinuousRoundedRectangle(20.dp))
                                    .background(colors.elevatedBackground)
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.promo_reminders_showcase_error),
                                    fontSize = 15.sp,
                                    color = colors.secondaryContent,
                                    textAlign = TextAlign.Center,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(NotesPalette.Terracotta)
                                            .clickable { reloadKey++ }
                                            .padding(horizontal = 18.dp, vertical = 9.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.promo_reminders_retry),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = NotesPalette.TerracottaOnPrimary,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.separator.copy(alpha = 0.4f))
                                            .clickable { openExternalUri(context, AppAboutConfig.remindersReleasesUri()) }
                                            .padding(horizontal = 18.dp, vertical = 9.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.promo_reminders_view_web),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.content,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    currentShowcase != null -> {
                        items(currentShowcase.mediaUrls.size, key = { idx -> "showcase_media_$idx" }) { idx ->
                            GitHubAnimatedMediaCard(url = currentShowcase.mediaUrls[idx])
                        }
                    }
                }
            }
        },
        overlayContent = {
            SettingsSheetHeader(
                title = stringResource(R.string.promo_download_reminders_title),
                scrollEdgeProgress = scrollEdgeProgress,
                leadingIcon = "chevron.left",
                leadingDescription = stringResource(R.string.action_back),
                onLeadingClick = onBack,
                trailingContent = {
                    YellowDownloadGlassButton(
                        label = stringResource(R.string.promo_reminders_download_short),
                        onClick = { showDownloadDrawer = true },
                    )
                },
            )
            if (showDownloadDrawer) {
                RemindersDownloadDrawer(
                    onDismiss = { showDownloadDrawer = false },
                )
            }
        },
    )
}

@Composable
private fun YellowDownloadGlassButton(
    label: String,
    onClick: () -> Unit,
) {
    val baseColors = LocalGlassColors.current
    CompositionLocalProvider(
        LocalGlassColors provides baseColors.copy(
            prominentContainer = NotesPalette.Yellow,
        ),
    ) {
        GlasmioButton(
            onClick = onClick,
            modifier = Modifier.height(44.dp),
            style = GlassSurfaceStyle.Navigation,
            emphasis = GlassEmphasis.Prominent,
        ) {
            Text(
                text = label,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun GitHubAnimatedMediaCard(
    url: String,
) {
    val colors = GlasmioTheme.colors
    val context = LocalContext.current
    var drawable by remember(url) { mutableStateOf<Drawable?>(null) }
    var failed by remember(url) { mutableStateOf(false) }

    LaunchedEffect(url) {
        failed = false
        val decoded = withContext(Dispatchers.IO) {
            loadCachedAnimatedDrawable(context, url)
        }
        if (decoded != null) {
            drawable = decoded
        } else {
            failed = true
        }
    }

    DisposableEffect(drawable) {
        val current = drawable
        if (current is AnimatedImageDrawable) {
            current.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
            current.start()
        }
        onDispose {
            if (current is AnimatedImageDrawable) { current.stop() }
        }
    }

    if (failed) return

    val shape = ContinuousRoundedRectangle(20.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.elevatedBackground)
            .border(0.5.dp, colors.separator.copy(alpha = 0.5f), shape),
    ) {
        val currentDrawable = drawable
        if (currentDrawable == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                    color = NotesPalette.Yellow,
                )
            }
        } else {
            AndroidView(
                factory = { ctx ->
                    ImageView(ctx).apply {
                        adjustViewBounds = true
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                },
                update = { iv ->
                    iv.setImageDrawable(currentDrawable)
                    if (currentDrawable is AnimatedImageDrawable && !currentDrawable.isRunning) {
                        currentDrawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                        currentDrawable.start()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun fetchRemindersShowcaseData(): RemindersShowcaseData? {
    val owner = AppAboutConfig.remindersRepoOwner
    val repo = AppAboutConfig.remindersRepoName
    var rawBranch = "main"
    var markdown: String? = null

    for (branch in listOf("main", "master")) {
        val readmeUrl = Uri.Builder()
            .scheme("https")
            .authority("raw.githubusercontent.com")
            .appendPath(owner)
            .appendPath(repo)
            .appendPath(branch)
            .appendPath("README.md")
            .build()
            .toString()
        val text = fetchPlainText(readmeUrl)
        if (!text.isNullOrBlank()) {
            rawBranch = branch
            markdown = text
            break
        }
    }

    if (markdown.isNullOrBlank()) {
        val apiUrl = Uri.Builder()
            .scheme("https")
            .authority("api.github.com")
            .appendPath("repos")
            .appendPath(owner)
            .appendPath(repo)
            .appendPath("readme")
            .build()
            .toString()
        val json = fetchJsonObject(apiUrl)
        val dlUrl = json?.optString("download_url")?.takeIf { it.startsWith("http") }
        if (dlUrl != null) { markdown = fetchPlainText(dlUrl) }
    }

    val content = markdown ?: return null
    return parseReadmeToShowcase(content, owner, repo, rawBranch)
}

private fun fetchPlainText(urlString: String): String? = runCatching {
    val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = true
        connectTimeout = 10_000
        readTimeout = 15_000
        requestMethod = "GET"
        setRequestProperty("User-Agent", "Notes-Android")
    }
    try {
        if (conn.responseCode !in 200..299) return@runCatching null
        conn.inputStream.bufferedReader().use { it.readText() }
    } finally {
        conn.disconnect()
    }
}.getOrNull()

private fun parseReadmeToShowcase(
    markdown: String,
    owner: String,
    repo: String,
    branch: String,
): RemindersShowcaseData {
    val mediaUrls = mutableListOf<String>()
    val seenUrls = mutableSetOf<String>()
    val mdImageRegex = Regex("!\\[([^\\]]*)\\]\\(([^)\\s]+)(?:\\s+\"[^\"]*\")?\\)")
    val htmlImgRegex = Regex("<img[^>]*src=\"([^\"]+)\"[^>]*>", RegexOption.IGNORE_CASE)
    val htmlAltRegex = Regex("alt=\"([^\"]*)\"", RegexOption.IGNORE_CASE)
    val htmlWidthRegex = Regex("width=\"?(\\d+)\"?", RegexOption.IGNORE_CASE)
    val linkRegex = Regex("\\[([^\\]]+)\\]\\([^)]+\\)")
    val htmlTagRegex = Regex("<[^>]+>")

    fun isIconOrBadge(url: String, alt: String, widthPx: Int?): Boolean {
        val lowerUrl = url.lowercase()
        val lowerAlt = alt.lowercase()
        if (lowerUrl.contains("shields.io") || lowerUrl.contains("badge") || lowerUrl.endsWith(".svg")) return true
        val fileName = lowerUrl.substringAfterLast('/').substringBefore('?')
        if (
            fileName.contains("icon") ||
            fileName.contains("logo") ||
            fileName.contains("ic_launcher") ||
            fileName.contains("favicon") ||
            lowerAlt.contains("app icon") ||
            lowerAlt == "icon" ||
            lowerAlt == "logo"
        ) return true
        if (widthPx != null && widthPx <= 200 && !lowerUrl.endsWith(".gif")) return true
        return false
    }

    fun addMedia(rawSrc: String, alt: String, widthPx: Int? = null) {
        val resolved = resolveGitHubMediaUrl(rawSrc.trim(), owner, repo, branch) ?: return
        if (isIconOrBadge(resolved, alt, widthPx)) return
        if (seenUrls.add(resolved)) {
            mediaUrls.add(resolved)
        }
    }

    var tagline: String? = null
    var inCodeBlock = false
    for (rawLine in markdown.lines()) {
        val line = rawLine.trim()
        if (line.startsWith("```")) {
            inCodeBlock = !inCodeBlock
            continue
        }
        if (inCodeBlock || line.isEmpty()) continue

        mdImageRegex.findAll(line).forEach { m ->
            addMedia(m.groupValues[2], m.groupValues[1])
        }
        htmlImgRegex.findAll(line).forEach { m ->
            val tag = m.value
            val alt = htmlAltRegex.find(tag)?.groupValues?.getOrNull(1).orEmpty()
            val widthPx = htmlWidthRegex.find(tag)?.groupValues?.getOrNull(1)?.toIntOrNull()
            addMedia(m.groupValues[1], alt, widthPx)
        }

        if (tagline == null && !line.startsWith("#") && !line.startsWith("|") && !line.startsWith("---") && !line.startsWith("<!--")) {
            val cleaned = line
                .replace(mdImageRegex, "")
                .replace(linkRegex, "$1")
                .replace(htmlTagRegex, "")
                .replace("**", "")
                .replace("__", "")
                .replace("`", "")
                .trim()
            val lower = cleaned.lowercase()
            if (
                cleaned.length >= 35 &&
                (lower.contains("apple reminders") || lower.contains("apple device")) &&
                !lower.contains("android 10") &&
                !lower.contains("wear os")
            ) {
                tagline = cleaned
            }
        }
    }

    return RemindersShowcaseData(
        tagline = tagline
            ?: "Create & edit on Android with the same UI as Apple Reminders and view everything instantly on your Apple devices.",
        mediaUrls = mediaUrls,
    )
}

private fun resolveGitHubMediaUrl(src: String, owner: String, repo: String, branch: String): String? {
    if (src.isBlank()) return null
    if (src.startsWith("http://") || src.startsWith("https://")) {
        val uri = runCatching { Uri.parse(src) }.getOrNull() ?: return src
        if (uri.host.equals("github.com", ignoreCase = true)) {
            val segs = uri.pathSegments
            if (segs.size >= 5 && segs[2] == "blob") {
                val builder = Uri.Builder()
                    .scheme("https")
                    .authority("raw.githubusercontent.com")
                    .appendPath(segs[0])
                    .appendPath(segs[1])
                for (i in 3 until segs.size) { builder.appendPath(segs[i]) }
                return builder.build().toString()
            }
        }
        return src
    }
    val cleanPath = src.removePrefix("./").removePrefix("/")
    val builder = Uri.Builder()
        .scheme("https")
        .authority("raw.githubusercontent.com")
        .appendPath(owner)
        .appendPath(repo)
        .appendPath(branch)
    cleanPath.split("/").filter { it.isNotBlank() }.forEach { builder.appendPath(it) }
    return builder.build().toString()
}

private fun loadCachedAnimatedDrawable(context: Context, urlString: String): Drawable? = runCatching {
    val cacheDir = File(context.cacheDir, "reminders_showcase").apply { mkdirs() }
    val file = File(cacheDir, "media_${urlString.hashCode().toUInt().toString(16)}.bin")
    if (!file.exists() || file.length() == 0L) {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 30_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Notes-Android")
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            val tmp = File(cacheDir, "${file.name}.tmp")
            conn.inputStream.use { input ->
                FileOutputStream(tmp).use { output -> input.copyTo(output) }
            }
            if (tmp.length() > 0L) tmp.renameTo(file)
        } finally {
            conn.disconnect()
        }
    }
    if (!file.exists() || file.length() == 0L) return@runCatching null
    val source = ImageDecoder.createSource(file)
    ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
        val maxW = 1080
        if (info.size.width > maxW) {
            val targetH = (info.size.height.toLong() * maxW / info.size.width).toInt().coerceAtLeast(1)
            decoder.setTargetSize(maxW, targetH)
        }
    }
}.getOrNull()

@Composable
private fun RemindersDownloadDrawer(
    onDismiss: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf<RemindersDownloadPhase>(RemindersDownloadPhase.Idle) }
    var lastProgress by remember { mutableIntStateOf(0) }
    val errorFallback = stringResource(R.string.promo_reminders_download_error)
    val permissionHint = stringResource(R.string.promo_reminders_install_permission)

    fun startDirectDownload() {
        if (phase is RemindersDownloadPhase.Checking || phase is RemindersDownloadPhase.Downloading) return
        phase = RemindersDownloadPhase.Checking
        lastProgress = 0
        scope.launch {
            val result = runCatching {
                val target = withContext(Dispatchers.IO) { resolveRemindersApkTarget() }
                    ?: error(errorFallback)
                downloadRemindersApk(context, target) { pct ->
                    lastProgress = pct
                    phase = RemindersDownloadPhase.Downloading(pct)
                }
            }
            result.onSuccess { apkFile ->
                phase = RemindersDownloadPhase.ReadyToInstall
                launchApkInstaller(context, apkFile, permissionHint)
            }.onFailure { err ->
                phase = RemindersDownloadPhase.Error(err.message?.takeIf { it.isNotBlank() } ?: errorFallback)
            }
        }
    }

    GlasmioBottomSheet(
        onDismissRequest = onDismiss,
        visible = true,
        fitContent = true,
        title = stringResource(R.string.promo_download_reminders_title),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_promo_reminders),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(64.dp)
                    .clip(ContinuousRoundedRectangle(16.dp)),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.promo_download_reminders_title),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = colors.content,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.promo_download_reminders_subtitle),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = colors.secondaryContent,
                textAlign = TextAlign.Center,
            )

            when (val current = phase) {
                is RemindersDownloadPhase.Downloading -> {
                    Spacer(Modifier.height(16.dp))
                    LinearProgressIndicator(
                        progress = { (current.percent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = NotesPalette.Terracotta,
                        trackColor = colors.separator,
                    )
                }
                is RemindersDownloadPhase.Error -> {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = current.message,
                        fontSize = 13.sp,
                        color = NotesPalette.DestructiveRed,
                        textAlign = TextAlign.Center,
                    )
                }
                else -> Unit
            }

            Spacer(Modifier.height(20.dp))
            val isBusy = phase is RemindersDownloadPhase.Checking || phase is RemindersDownloadPhase.Downloading
            val buttonLabel = when (val current = phase) {
                RemindersDownloadPhase.Idle,
                is RemindersDownloadPhase.Error,
                -> stringResource(R.string.promo_reminders_download_button)
                RemindersDownloadPhase.Checking -> stringResource(R.string.promo_reminders_checking)
                is RemindersDownloadPhase.Downloading -> stringResource(R.string.promo_reminders_downloading, current.percent)
                RemindersDownloadPhase.ReadyToInstall -> stringResource(R.string.promo_reminders_installing)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(CircleShape)
                    .background(
                        if (isBusy) NotesPalette.Terracotta.copy(alpha = 0.72f)
                        else NotesPalette.Terracotta,
                    )
                    .clickable(enabled = !isBusy, onClick = ::startDirectDownload),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = buttonLabel,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NotesPalette.TerracottaOnPrimary,
                )
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.promo_reminders_view_web),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = colors.secondaryContent,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        onDismiss()
                        openExternalUri(context, AppAboutConfig.remindersReleasesUri())
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

private data class RemindersApkTarget(val url: String, val sha256: String?)

private fun resolveRemindersApkTarget(): RemindersApkTarget? {
    val hexSha = Regex("^[0-9a-f]{64}$")
    val manifestUrl = Uri.Builder()
        .scheme("https")
        .authority("raw.githubusercontent.com")
        .appendPath(AppAboutConfig.remindersRepoOwner)
        .appendPath(AppAboutConfig.remindersRepoName)
        .appendPath("main")
        .appendPath("update.json")
        .build()
        .toString()

    fetchJsonObject(manifestUrl)?.let { json ->
        val candidate = listOf("apkUrl", "apk_url", "downloadUrl", "download_url", "url")
            .firstNotNullOfOrNull { key ->
                json.optString(key).takeIf { com.moss.notes.NotesAppUpdater.isAllowedUpdateUrl(it) && it.endsWith(".apk", ignoreCase = true) }
            }
        val sha = json.optString("sha256").trim().lowercase().takeIf { hexSha.matches(it) }
        if (candidate != null) return RemindersApkTarget(candidate, sha)
    }

    val latestReleaseApiUrl = Uri.Builder()
        .scheme("https")
        .authority("api.github.com")
        .appendPath("repos")
        .appendPath(AppAboutConfig.remindersRepoOwner)
        .appendPath(AppAboutConfig.remindersRepoName)
        .appendPath("releases")
        .appendPath("latest")
        .build()
        .toString()

    fetchJsonObject(latestReleaseApiUrl)?.let { json ->
        val assets = json.optJSONArray("assets") ?: return null
        var fallback: RemindersApkTarget? = null
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name")
            val dl = asset.optString("browser_download_url")
            if (!name.endsWith(".apk", ignoreCase = true) || !com.moss.notes.NotesAppUpdater.isAllowedUpdateUrl(dl)) continue
            val lower = name.lowercase()
            if (lower.startsWith("notes-") || lower.contains("wear")) continue
            val sha = asset.optString("digest").trim().removePrefix("sha256:").lowercase().takeIf { hexSha.matches(it) }
            if (lower.startsWith("chrono-reminders-")) return RemindersApkTarget(dl, sha)
            if (fallback == null) fallback = RemindersApkTarget(dl, sha)
        }
        return fallback
    }
    return null
}

private fun fetchJsonObject(urlString: String): JSONObject? = runCatching {
    val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 10_000
        requestMethod = "GET"
        setRequestProperty("Accept", "application/json")
        setRequestProperty("User-Agent", "Notes-Android")
    }
    try {
        if (conn.responseCode !in 200..299) return@runCatching null
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        JSONObject(text)
    } finally {
        conn.disconnect()
    }
}.getOrNull()

private suspend fun downloadRemindersApk(
    context: Context,
    target: RemindersApkTarget,
    onProgress: (Int) -> Unit,
): File = withContext(Dispatchers.IO) {
    val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
    val targetFile = File(updatesDir, "reminders-latest.apk")
    val partFile = File(updatesDir, "reminders-latest.apk.part")
    partFile.delete()
    var currentUrl = target.url
    var conn: HttpURLConnection? = null
    for (hop in 0..5) {
        if (!com.moss.notes.NotesAppUpdater.isAllowedUpdateUrl(currentUrl)) {
            error("Untrusted download host")
        }
        val next = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 30_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Notes-Android")
        }
        val code = next.responseCode
        if (code in 301..308 && code != 304) {
            val location = next.getHeaderField("Location")?.trim().orEmpty()
            next.disconnect()
            if (location.isEmpty()) error("Empty redirect")
            currentUrl = java.net.URI(currentUrl).resolve(location).toString()
        } else {
            conn = next
            break
        }
    }
    val activeConn = conn ?: error("Too many redirects")
    val digest = java.security.MessageDigest.getInstance("SHA-256")
    try {
        if (activeConn.responseCode !in 200..299) {
            error("HTTP ${activeConn.responseCode}")
        }
        val total = activeConn.contentLengthLong
        var downloaded = 0L
        var lastPct = -1
        activeConn.inputStream.use { input ->
            FileOutputStream(partFile).use { output ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                    output.write(buffer, 0, read)
                    downloaded += read
                    if (total > 0L) {
                        val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                        if (pct != lastPct) {
                            lastPct = pct
                            withContext(Dispatchers.Main) { onProgress(pct) }
                        }
                    }
                }
                output.flush()
            }
        }
        val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
        if (target.sha256 != null && actualSha != target.sha256) {
            partFile.delete()
            error("Checksum verification failed")
        }
        if (!partFile.renameTo(targetFile)) {
            partFile.copyTo(targetFile, overwrite = true)
            partFile.delete()
        }
        withContext(Dispatchers.Main) { onProgress(100) }
        targetFile
    } catch (t: Throwable) {
        partFile.delete()
        throw t
    } finally {
        activeConn.disconnect()
    }
}

private fun launchApkInstaller(context: Context, apkFile: File, permissionHint: String) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
        com.moss.notes.NotesAlertBridge.show?.invoke("需要安装权限", permissionHint)
        runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        com.moss.notes.NotesAlertBridge.show?.invoke("安装失败", context.getString(R.string.promo_reminders_download_error))
    }
}

@Composable
private fun paperStyleSummaryLabel(style: PaperStyle): String = when (style) {
    PaperStyle.NONE -> stringResource(R.string.settings_paper_none)
    PaperStyle.LINES_NARROW, PaperStyle.LINES, PaperStyle.LINES_WIDE -> stringResource(R.string.settings_paper_lines)
    PaperStyle.GRID_SMALL, PaperStyle.GRID, PaperStyle.GRID_LARGE -> stringResource(R.string.settings_paper_grid)
}

@Composable
private fun SettingsLinesAndGridsPage(
    selectedStyle: PaperStyle,
    onSelectStyle: (PaperStyle) -> Unit,
    onBack: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val pageBg = colors.groupedBackground
    val scrollState = rememberScrollState()
    val blurDistPx = with(LocalDensity.current) { 24.dp.toPx() }
    val scrollEdgeProgress by remember(scrollState, blurDistPx) {
        derivedStateOf { (scrollState.value / blurDistPx).coerceIn(0f, 1f) }
    }
    val rows: List<Pair<PaperStyle, PaperStyle?>> = listOf(
        PaperStyle.NONE to null,
        PaperStyle.LINES_NARROW to PaperStyle.LINES,
        PaperStyle.LINES_WIDE to PaperStyle.GRID_SMALL,
        PaperStyle.GRID to PaperStyle.GRID_LARGE,
    )

    GlasmioBackdropHost(
        modifier = Modifier.fillMaxSize(),
        sampledContent = {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(pageBg)
                    .scrollEdgeContentFade(
                        progress = { scrollEdgeProgress },
                        headerHeight = statusTop + 62.dp,
                        headerTop = statusTop,
                        solidBackgroundColor = pageBg,
                    )
                    .verticalScroll(scrollState)
                    .padding(
                        top = statusTop + 74.dp,
                        bottom = navBottom + 36.dp,
                        start = 36.dp,
                        end = 36.dp,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_paper_subtitle),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = colors.secondaryContent,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                )
                rows.forEach { (left, right) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                    ) {
                        PaperStylePreviewTile(
                            style = left,
                            selected = selectedStyle == left,
                            onClick = { onSelectStyle(left) },
                            modifier = Modifier.weight(1f),
                        )
                        if (right != null) {
                            PaperStylePreviewTile(
                                style = right,
                                selected = selectedStyle == right,
                                onClick = { onSelectStyle(right) },
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        },
        overlayContent = {
            SettingsSheetHeader(
                title = stringResource(R.string.settings_paper_style),
                scrollEdgeProgress = scrollEdgeProgress,
                leadingIcon = "chevron.left",
                leadingDescription = stringResource(R.string.action_back),
                onLeadingClick = onBack,
            )
        },
    )
}

@Composable
private fun PaperStylePreviewTile(
    style: PaperStyle,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    val shape = ContinuousRoundedRectangle(12.dp)
    val tileBg = if (colors.isDark) Color(0xFF2C2C2E) else Color.White
    val borderColor = if (selected) {
        Color(0xFF0A84FF)
    } else {
        if (colors.isDark) Color(0xFF3A3A3C) else Color(0xFFD1D1D6)
    }
    val lineColor = if (colors.isDark) Color(0xFF8E8E93) else Color(0xFFA0A0A5)

    Box(
        modifier = modifier
            .aspectRatio(1.06f)
            .clip(shape)
            .background(tileBg)
            .border(if (selected) 2.dp else 0.75.dp, borderColor, shape)
            .clickable(onClick = onClick),
    ) {
        if (style != PaperStyle.NONE) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val padX = size.width * 0.11f
                val padY = size.height * 0.13f
                val left = padX
                val right = size.width - padX
                val top = padY
                val bottom = size.height - padY
                val w = right - left
                val h = bottom - top
                val stroke = 1.dp.toPx()

                when (style) {
                    PaperStyle.NONE -> Unit
                    PaperStyle.LINES_NARROW -> {
                        val count = 7
                        for (i in 0 until count) {
                            val y = top + h * i / (count - 1)
                            drawLine(lineColor, Offset(left, y), Offset(right, y), strokeWidth = stroke)
                        }
                    }
                    PaperStyle.LINES -> {
                        val count = 3
                        for (i in 0 until count) {
                            val y = top + h * (i + 0.5f) / count
                            drawLine(lineColor, Offset(left, y), Offset(right, y), strokeWidth = stroke)
                        }
                    }
                    PaperStyle.LINES_WIDE -> {
                        val count = 2
                        for (i in 0 until count) {
                            val y = top + h * (i + 0.45f) / count
                            drawLine(lineColor, Offset(left, y), Offset(right, y), strokeWidth = stroke)
                        }
                    }
                    PaperStyle.GRID_SMALL -> {
                        val cols = 8
                        val rows = 6
                        for (r in 0..rows) {
                            val y = top + h * r / rows
                            drawLine(lineColor, Offset(left, y), Offset(right, y), strokeWidth = stroke)
                        }
                        for (c in 0..cols) {
                            val x = left + w * c / cols
                            drawLine(lineColor, Offset(x, top), Offset(x, bottom), strokeWidth = stroke)
                        }
                    }
                    PaperStyle.GRID -> {
                        val cols = 4
                        val rows = 3
                        for (r in 0..rows) {
                            val y = top + h * r / rows
                            drawLine(lineColor, Offset(left, y), Offset(right, y), strokeWidth = stroke)
                        }
                        for (c in 0..cols) {
                            val x = left + w * c / cols
                            drawLine(lineColor, Offset(x, top), Offset(x, bottom), strokeWidth = stroke)
                        }
                    }
                    PaperStyle.GRID_LARGE -> {
                        val cols = 2
                        val rows = 2
                        for (r in 0..rows) {
                            val y = top + h * r / rows
                            drawLine(lineColor, Offset(left, y), Offset(right, y), strokeWidth = stroke)
                        }
                        for (c in 0..cols) {
                            val x = left + w * c / cols
                            drawLine(lineColor, Offset(x, top), Offset(x, bottom), strokeWidth = stroke)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsLicensesPage(
    onBack: () -> Unit,
    onSelectLibrary: (String) -> Unit,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var libraries by remember { mutableStateOf<List<LegalLibrary>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val blurDistPx = with(LocalDensity.current) { 24.dp.toPx() }
    val scrollEdgeProgress by remember(listState, blurDistPx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / blurDistPx).coerceIn(0f, 1f)
        }
    }

    LaunchedEffect(context) {
        LegalRepository.loadLibraries(context)
            .onSuccess {
                libraries = it
                loadError = null
            }
            .onFailure { err ->
                loadError = err.message ?: context.getString(R.string.license_missing_error)
            }
    }

    val pageBg = colors.groupedBackground
    GlasmioBackdropHost(
        modifier = Modifier.fillMaxSize(),
        sampledContent = {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .background(pageBg)
                    .scrollEdgeContentFade(
                        progress = { scrollEdgeProgress },
                        headerHeight = statusTop + 62.dp,
                        headerTop = statusTop,
                        solidBackgroundColor = pageBg,
                    )
                    .padding(horizontal = 16.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    top = statusTop + 68.dp,
                    bottom = navBottom + 28.dp,
                ),
            ) {
                item(key = "licenses-intro") {
                    Text(
                        text = stringResource(R.string.open_source_licenses_intro),
                        style = IosTypography.subheadline.copy(fontSize = 14.sp, lineHeight = 20.sp),
                        color = colors.secondaryContent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                }
                val err = loadError
                val items = libraries
                if (err != null) {
                    item(key = "licenses-error") {
                        GlasmioGroupedList {
                            Text(
                                text = stringResource(R.string.license_load_error, err),
                                style = IosTypography.body,
                                color = NotesPalette.DestructiveRed,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                } else if (items != null) {
                    item(key = "licenses-list") {
                        GlasmioGroupedList {
                            items.forEachIndexed { index, library ->
                                val metaLine = listOfNotNull(
                                    library.version,
                                    library.authors.takeIf { it.isNotBlank() },
                                    library.licenseName,
                                ).joinToString(" · ")
                                GlasmioListRow(
                                    title = library.name,
                                    subtitle = metaLine,
                                    showTopSeparator = index > 0,
                                    showDisclosure = true,
                                    onClick = { onSelectLibrary(library.id) },
                                )
                            }
                        }
                    }
                }
            }
        },
        overlayContent = {
            SettingsSheetHeader(
                title = stringResource(R.string.open_source_licenses_title),
                scrollEdgeProgress = scrollEdgeProgress,
                leadingIcon = "chevron.left",
                leadingDescription = stringResource(R.string.action_back),
                onLeadingClick = onBack,
            )
        },
    )
}

@Composable
private fun SettingsLicenseDetailPage(
    libraryId: String,
    onBack: () -> Unit,
    onOpenNotice: (String) -> Unit,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var library by remember(libraryId) { mutableStateOf<LegalLibrary?>(null) }
    var licenseText by remember(libraryId) { mutableStateOf<String?>(null) }
    var attributionText by remember(libraryId) { mutableStateOf<String?>(null) }
    var errorMessage by remember(libraryId) { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val blurDistPx = with(LocalDensity.current) { 24.dp.toPx() }
    val scrollEdgeProgress by remember(listState, blurDistPx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / blurDistPx).coerceIn(0f, 1f)
        }
    }

    LaunchedEffect(context, libraryId) {
        LegalRepository.loadLibraries(context)
            .onSuccess { list ->
                val matched = list.firstOrNull { it.id == libraryId }
                if (matched == null) {
                    errorMessage = context.getString(R.string.license_not_found)
                } else {
                    library = matched
                    LegalRepository.loadAssetText(context, matched.licenseAssetPath)
                        .onSuccess { licenseText = it }
                        .onFailure { err ->
                            errorMessage = err.message ?: context.getString(R.string.license_missing_error)
                        }
                    matched.attributionAssetPath?.let { attrPath ->
                        LegalRepository.loadAssetText(context, attrPath)
                            .onSuccess { attributionText = it }
                    }
                }
            }
            .onFailure { err ->
                errorMessage = err.message ?: context.getString(R.string.license_missing_error)
            }
    }

    val currentLibrary = library
    val fullCopyText = remember(currentLibrary, attributionText, licenseText) {
        buildString {
            if (currentLibrary != null) {
                appendLine(currentLibrary.name)
                if (currentLibrary.copyright.isNotBlank()) appendLine(currentLibrary.copyright)
                appendLine(currentLibrary.licenseName)
                appendLine()
            }
            attributionText?.let {
                appendLine(it.trim())
                appendLine()
            }
            licenseText?.let { append(it) }
        }.trim()
    }

    val pageBg = colors.groupedBackground
    GlasmioBackdropHost(
        modifier = Modifier.fillMaxSize(),
        sampledContent = {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .background(pageBg)
                    .scrollEdgeContentFade(
                        progress = { scrollEdgeProgress },
                        headerHeight = statusTop + 62.dp,
                        headerTop = statusTop,
                        solidBackgroundColor = pageBg,
                    )
                    .padding(horizontal = 16.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    top = statusTop + 68.dp,
                    bottom = navBottom + 28.dp,
                ),
            ) {
                val err = errorMessage
                if (err != null) {
                    item(key = "detail-error") {
                        GlasmioGroupedList {
                            Text(
                                text = stringResource(R.string.license_load_error, err),
                                style = IosTypography.body,
                                color = NotesPalette.DestructiveRed,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                } else if (currentLibrary != null) {
                    item(key = "detail-metadata") {
                        GlasmioGroupedList {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = currentLibrary.name,
                                    style = IosTypography.title3.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.content,
                                )
                                if (currentLibrary.authors.isNotBlank()) {
                                    Text(
                                        text = currentLibrary.authors,
                                        style = IosTypography.subheadline,
                                        color = colors.secondaryContent,
                                    )
                                }
                                currentLibrary.version?.let { ver ->
                                    Text(
                                        text = "${stringResource(R.string.about_label_version)}: $ver",
                                        style = IosTypography.subheadline,
                                        color = colors.secondaryContent,
                                    )
                                }
                                Text(
                                    text = currentLibrary.licenseName,
                                    style = IosTypography.subheadline.copy(fontWeight = FontWeight.Medium),
                                    color = NotesPalette.YellowText,
                                )
                                if (currentLibrary.copyright.isNotBlank()) {
                                    Text(
                                        text = currentLibrary.copyright,
                                        style = IosTypography.footnote,
                                        color = colors.secondaryContent,
                                    )
                                }
                                currentLibrary.description?.let { desc ->
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = desc,
                                        style = IosTypography.subheadline.copy(lineHeight = 20.sp),
                                        color = colors.content,
                                    )
                                }
                                if (currentLibrary.isModified) {
                                    Spacer(Modifier.height(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(ContinuousRoundedRectangle(10.dp))
                                            .background(NotesPalette.Yellow.copy(alpha = 0.14f))
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.license_modified_notice, currentLibrary.name),
                                            style = IosTypography.footnote.copy(lineHeight = 18.sp),
                                            color = colors.content,
                                        )
                                    }
                                }
                            }

                            currentLibrary.repositoryUrl?.let { repoUrl ->
                                GlasmioListRow(
                                    title = stringResource(R.string.license_view_source_code),
                                    leading = { SettingsRowIcon(Icons.Outlined.Code) },
                                    showTopSeparator = true,
                                    showDisclosure = true,
                                    onClick = { openExternalUri(context, Uri.parse(repoUrl)) },
                                )
                            }

                            currentLibrary.noticeAssetPath?.let {
                                GlasmioListRow(
                                    title = stringResource(R.string.license_third_party_notices),
                                    leading = { SettingsRowIcon(Icons.Outlined.Description) },
                                    showTopSeparator = true,
                                    showDisclosure = true,
                                    onClick = { onOpenNotice(currentLibrary.id) },
                                )
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                    }

                    licenseText?.let { body ->
                        legalTextParagraphs(body, colors.content)
                    }
                }
            }
        },
        overlayContent = {
            SettingsSheetHeader(
                title = currentLibrary?.name ?: stringResource(R.string.open_source_licenses_title),
                scrollEdgeProgress = scrollEdgeProgress,
                leadingIcon = "chevron.left",
                leadingDescription = stringResource(R.string.action_back),
                onLeadingClick = onBack,
                trailingContent = {
                    if (fullCopyText.isNotBlank()) {
                        NotesCircularGlassButton(
                            onClick = { copyLicenseText(context, currentLibrary?.name ?: "License", fullCopyText) },
                            size = 44.dp,
                        ) {
                            SfIcon("doc.on.doc", stringResource(R.string.license_copy_text), tint = colors.content, modifier = Modifier.size(19.dp))
                        }
                    } else {
                        Spacer(Modifier.size(44.dp))
                    }
                },
            )
        },
    )
}

@Composable
private fun SettingsThirdPartyNoticePage(
    libraryId: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var noticeText by remember(libraryId) { mutableStateOf<String?>(null) }
    var errorMessage by remember(libraryId) { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val blurDistPx = with(LocalDensity.current) { 24.dp.toPx() }
    val scrollEdgeProgress by remember(listState, blurDistPx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / blurDistPx).coerceIn(0f, 1f)
        }
    }

    LaunchedEffect(context, libraryId) {
        LegalRepository.loadLibraries(context)
            .onSuccess { list ->
                val noticePath = list.firstOrNull { it.id == libraryId }?.noticeAssetPath
                if (noticePath == null) {
                    errorMessage = context.getString(R.string.license_not_found)
                } else {
                    LegalRepository.loadAssetText(context, noticePath)
                        .onSuccess { noticeText = it }
                        .onFailure { err ->
                            errorMessage = err.message ?: context.getString(R.string.license_missing_error)
                        }
                }
            }
            .onFailure { err ->
                errorMessage = err.message ?: context.getString(R.string.license_missing_error)
            }
    }

    val pageBg = colors.groupedBackground
    GlasmioBackdropHost(
        modifier = Modifier.fillMaxSize(),
        sampledContent = {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .background(pageBg)
                    .scrollEdgeContentFade(
                        progress = { scrollEdgeProgress },
                        headerHeight = statusTop + 62.dp,
                        headerTop = statusTop,
                        solidBackgroundColor = pageBg,
                    )
                    .padding(horizontal = 16.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    top = statusTop + 68.dp,
                    bottom = navBottom + 28.dp,
                ),
            ) {
                val err = errorMessage
                if (err != null) {
                    item(key = "notice-error") {
                        GlasmioGroupedList {
                            Text(
                                text = stringResource(R.string.license_load_error, err),
                                style = IosTypography.body,
                                color = NotesPalette.DestructiveRed,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                } else {
                    noticeText?.let { body ->
                        legalTextParagraphs(body, colors.content)
                    }
                }
            }
        },
        overlayContent = {
            SettingsSheetHeader(
                title = stringResource(R.string.license_third_party_notices),
                scrollEdgeProgress = scrollEdgeProgress,
                leadingIcon = "chevron.left",
                leadingDescription = stringResource(R.string.action_back),
                onLeadingClick = onBack,
                trailingContent = {
                    val text = noticeText
                    if (!text.isNullOrBlank()) {
                        NotesCircularGlassButton(
                            onClick = { copyLicenseText(context, "Third-Party Notices", text) },
                            size = 44.dp,
                        ) {
                            SfIcon("doc.on.doc", stringResource(R.string.license_copy_text), tint = colors.content, modifier = Modifier.size(19.dp))
                        }
                    } else {
                        Spacer(Modifier.size(44.dp))
                    }
                },
            )
        },
    )
}

@Composable
private fun SettingsSheetHeader(
    title: String,
    scrollEdgeProgress: Float,
    leadingIcon: String,
    leadingDescription: String,
    onLeadingClick: () -> Unit,
    trailingContent: @Composable () -> Unit = { Spacer(Modifier.size(44.dp)) },
) {
    val colors = GlasmioTheme.colors
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(statusTop + 62.dp + 30.dp)
                .progressiveBlurBackdrop(
                    backdrop = LocalGlassBackdrop.current,
                    active = scrollEdgeProgress > 0f,
                    alpha = { scrollEdgeProgress },
                ),
        )

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = statusTop + 8.dp, start = 16.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NotesCircularGlassButton(onClick = onLeadingClick, size = 44.dp) {
                SfIcon(leadingIcon, leadingDescription, tint = colors.content, modifier = Modifier.size(20.dp))
            }
            Text(
                text = title,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                textAlign = TextAlign.Center,
            )
            trailingContent()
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

private fun LazyListScope.legalTextParagraphs(body: String, color: Color) {
    val paragraphs = body.split("\n\n")
    items(paragraphs.size) { index ->
        SelectionContainer {
            Text(
                text = paragraphs[index],
                style = IosTypography.footnote.copy(fontSize = 13.sp, lineHeight = 20.sp),
                color = color,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
            )
        }
    }
}

private fun copyLicenseText(context: Context, label: String, text: String) {
    if (text.isBlank()) return
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    com.moss.notes.NotesAlertBridge.show?.invoke("已拷贝", context.getString(R.string.license_copied_notice))
}

private fun openExternalUri(context: Context, uri: Uri) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    }.onFailure {
        com.moss.notes.NotesAlertBridge.show?.invoke("无法打开链接", context.getString(R.string.about_error_open_link))
    }
}

private fun openEmailIntent(context: Context, email: String, subjectAppName: String) {
    val intent = Intent(Intent.ACTION_SENDTO).apply {
        data = Uri.parse("mailto:$email")
        putExtra(Intent.EXTRA_SUBJECT, "$subjectAppName Feedback")
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        com.moss.notes.NotesAlertBridge.show?.invoke("无法发送邮件", context.getString(R.string.about_error_no_email_app))
    } catch (_: Throwable) {
        com.moss.notes.NotesAlertBridge.show?.invoke("无法打开链接", context.getString(R.string.about_error_open_link))
    }
}

@Preview(name = "设置页面", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewNotesSettingsSheet() {
    NotesTheme(darkTheme = false) {
        GlasmioIconProvider(resolver = NotesIconResolver) {
            NotesSettingsSheet(
                icloudSignedIn = false,
                icloudAppleId = null,
                syncState = SyncBannerState.OFFLINE_LOCAL,
                pendingChanges = 0,
                adpPaused = false,
                prefs = NotesPreferences(),
                themeMode = NotesThemeMode.SYSTEM,
                onChangeThemeMode = {},
                onOpenICloudAccount = {},
                onSyncNow = {},
                onToggleShowCallRecordings = {},
                onSetMathResultsMode = {},
                onSetPaperStyle = {},
                onSetAttachmentViewSize = {},
                onLockAllNotes = {},
                onClearRecentNotes = {},
                onDismiss = {},
                skipEnterAnimation = true,
            )
        }
    }
}
