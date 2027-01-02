package com.todo.app

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.spring
import com.kyant.capsule.ContinuousRoundedRectangle
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioPopUpButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
private fun AboutRowIcon(imageVector: ImageVector, tint: Color = GlasmioTheme.colors.content) {
    if (reminderPixelOn()) {
        val symbol = when (imageVector) {
            Icons.Outlined.AccountCircle -> "person.crop.circle"
            Icons.Outlined.Wifi -> "wifi"
            Icons.Outlined.CalendarMonth -> "calendar"
            Icons.Outlined.Translate -> "character.bubble"
            Icons.Outlined.Palette -> "paintpalette"
            Icons.Outlined.Language -> "globe"
            Icons.Outlined.StarOutline -> "star"
            Icons.Outlined.Policy -> "hand.raised"
            Icons.Outlined.Gavel -> "hammer"
            Icons.Outlined.Code -> "chevron.left.forwardslash.chevron.right"
            Icons.Outlined.Download -> "arrow.down.circle"
            Icons.Outlined.Refresh -> "arrow.clockwise"
            else -> "doc.text"
        }
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            PixelSymbol(symbol, tint, rows = 11, cell = 1.75.dp)
        }
        return
    }
    Icon(
        imageVector = imageVector,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(22.dp),
    )
}

private const val NOTES_MANIFEST_URL = "https://raw.githubusercontent.com/lingqi0001/AirDone/main/update-notes.json"
private const val NOTES_FALLBACK_RELEASE_URL = "https://github.com/lingqi0001/AirDone/releases/tag/notes-v0.1.0"

@Composable
private fun NotesAndroidPromoIcon() {
    val shape = ContinuousRoundedRectangle(9.dp)
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFFFFFFFF), Color(0xFFF2F2F6)),
                ),
            )
            .border(0.5.dp, Color.Black.copy(alpha = 0.10f), shape),
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val headerH = h * 0.31f
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFFBD95B), Color(0xFFE7BA2E)),
                    startY = 0f,
                    endY = headerH,
                ),
                topLeft = Offset.Zero,
                size = Size(w, headerH),
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.30f), Color.Transparent),
                    startY = 0f,
                    endY = headerH * 0.55f,
                ),
                topLeft = Offset.Zero,
                size = Size(w, headerH * 0.55f),
            )
            drawLine(
                color = Color(0xFFD5B035),
                start = Offset(0f, headerH),
                end = Offset(w, headerH),
                strokeWidth = 1.dp.toPx(),
            )
            val lineColor = Color(0xFFD8D8DC)
            val lineStroke = 0.85.dp.toPx()
            val ys = floatArrayOf(h * 0.52f, h * 0.69f, h * 0.86f)
            for (y in ys) {
                drawLine(
                    color = lineColor,
                    start = Offset(w * 0.08f, y),
                    end = Offset(w * 0.92f, y),
                    strokeWidth = lineStroke,
                )
            }
        }
    }
}

private suspend fun resolveNotesReleasePageUrl(): String = withContext(Dispatchers.IO) {
    val raw = runCatching { AppUpdater.fetchText("$NOTES_MANIFEST_URL?ts=${System.currentTimeMillis()}") }.getOrNull()
        ?: return@withContext NOTES_FALLBACK_RELEASE_URL
    val tag = runCatching { JSONObject(raw).optString("tag").trim() }.getOrNull().orEmpty()
    if (tag.startsWith("notes-v")) {
        "https://github.com/${BuildConfig.UPDATE_REPO}/releases/tag/$tag"
    } else {
        NOTES_FALLBACK_RELEASE_URL
    }
}

@Composable
internal fun AboutScreen(
    pageBackgroundColor: Color,
    onOpenLicenses: () -> Unit,
    onOpenSync: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    onOpenICloudReminders: () -> Unit = {},
    onOpenSupportMatrix: () -> Unit = {},
    onOpenAccount: () -> Unit,
    onOpenReminderSettings: () -> Unit = {},
    sidebarHomeActive: Boolean = false,
    sidebarHomeModeEnabled: Boolean = false,
    onSidebarHomeModeEnabledChange: (Boolean) -> Unit = {},
    sidebarHomeRoute: String = "detail:today",
    onSidebarHomeRouteChange: (String) -> Unit = {},
    userLists: List<UserList> = emptyList(),
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val metadata = remember(context) { LegalRepository.readAppBuildMetadata(context) }
    remember(context) { AccountSessionStore.initialize(context) }
    val account = AccountSessionStore.current

    AboutPageShell(
        title = stringResource(R.string.settings_title),
        pageBackgroundColor = pageBackgroundColor,
    ) {
        item(key = "section-icloud-reminders") {
            ICloudRemindersCard(onOpenICloudReminders)
            Spacer(Modifier.height(12.dp))
        }
        item(key = "section-sync") {
            SyncAcrossDevicesCard(onOpenSync)
            Spacer(Modifier.height(12.dp))
        }
        item(key = "section-downloads") {
            DownloadVersionsCard(onClick = onOpenDownloads)
            Spacer(Modifier.height(24.dp))
        }

        item(key = "section-account") {
            SecondaryPageSectionTitle(stringResource(R.string.account_title))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = account?.email ?: stringResource(R.string.account_sign_in),
                    subtitle = stringResource(if (account == null) R.string.account_sign_in_subtitle else R.string.account_signed_in),
                    leading = { AboutRowIcon(Icons.Outlined.AccountCircle) },
                    leadingSpacing = 14.dp,
                    separatorUnderLeading = true,
                    showTopSeparator = false,
                    onClick = onOpenAccount,
                )
            }
            Spacer(Modifier.height(16.dp))
        }

        item(key = "section-appearance") {
            val themeController = LocalAppThemeController.current
            SecondaryPageSectionTitle(stringResource(R.string.settings_ui_display))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = stringResource(R.string.settings_dark_mode),
                    leading = { AboutRowIcon(Icons.Outlined.Palette) },
                    leadingSpacing = 14.dp,
                    separatorUnderLeading = true,
                    showTopSeparator = false,
                    showDisclosure = false,
                    trailing = {
                        GlasmioPopUpButton(
                            selected = themeController.current,
                            items = AppThemeMode.entries,
                            onSelected = { selected ->
                                themeController.setThemeMode(selected)
                            },
                            label = { mode ->
                                when (mode) {
                                    AppThemeMode.SYSTEM -> stringResource(R.string.dark_mode_option_system)
                                    AppThemeMode.DARK -> stringResource(R.string.dark_mode_option_dark)
                                    AppThemeMode.LIGHT -> stringResource(R.string.dark_mode_option_light)
                                }
                            },
                            tint = colors.secondaryContent,
                        )
                    },
                )
                val languageController = LocalAppLanguageController.current
                GlasmioListRow(
                    title = stringResource(R.string.settings_language),
                    leading = { AboutRowIcon(Icons.Outlined.Translate) },
                    leadingSpacing = 14.dp,
                    separatorUnderLeading = true,
                    showTopSeparator = true,
                    showDisclosure = false,
                    trailing = {
                        GlasmioPopUpButton(
                            selected = languageController.current,
                            items = AppLanguage.entries(LocalContext.current),
                            onSelected = { selected ->
                                languageController.setLanguage(selected)
                            },
                            label = { lang ->
                                if (lang.isSystem) stringResource(R.string.language_option_system)
                                else AppLanguage.displayName(LocalContext.current, lang)
                            },
                            tint = colors.secondaryContent,
                        )
                    },
                )
            }
            Spacer(Modifier.height(24.dp))
            SecondaryPageSectionTitle(stringResource(R.string.settings_ui_on_open))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = stringResource(R.string.settings_sidebar_home_mode),
                    leading = { SidebarLeftIcon(tint = colors.content) },
                    leadingSpacing = 14.dp,
                    separatorUnderLeading = true,
                    showTopSeparator = false,
                    showDisclosure = false,
                    trailing = {
                        GlasmioSwitch(
                            checked = sidebarHomeModeEnabled,
                            onCheckedChange = onSidebarHomeModeEnabledChange,
                        )
                    },
                )
                val groupSuffix = stringResource(R.string.sidebar_home_group_suffix)
                val smartOptions = listOf(
                    "detail:today" to stringResource(R.string.smart_list_today),
                    "detail:scheduled" to stringResource(R.string.smart_list_scheduled),
                    "detail:all" to stringResource(R.string.smart_list_all),
                    "detail:flagged" to stringResource(R.string.smart_list_flagged),
                    "detail:urgent" to stringResource(R.string.smart_list_urgent),
                    "detail:completed" to stringResource(R.string.smart_list_completed),
                )
                val listOptions = userLists.filter { !it.isGroup }.map { "user-list:${it.id}" to it.name }
                val groupOptions = userLists.filter { it.isGroup }.map { "group:${it.id}" to "${it.name} ($groupSuffix)" }
                val allOptions = smartOptions + listOptions + groupOptions
                val selectedOption = allOptions.firstOrNull { it.first == sidebarHomeRoute } ?: smartOptions.first()
                AnimatedVisibility(
                    visible = sidebarHomeActive,
                    enter = expandVertically(
                        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 380f),
                    ) + fadeIn(animationSpec = tween(180)),
                    exit = shrinkVertically(
                        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 380f),
                    ) + fadeOut(animationSpec = tween(150)),
                ) {
                    GlasmioListRow(
                        title = stringResource(R.string.copy_about_screens_default_list),
                        leading = { AboutRowIcon(Icons.Outlined.Description) },
                        leadingSpacing = 14.dp,
                        separatorUnderLeading = true,
                        showTopSeparator = true,
                        showDisclosure = false,
                        trailing = {
                            GlasmioPopUpButton(
                                selected = selectedOption,
                                items = allOptions,
                                onSelected = { onSidebarHomeRouteChange(it.first) },
                                label = { it.second },
                                tint = colors.secondaryContent,
                            )
                        },
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }

        item(key = "reminder-permissions") {
            SecondaryPageSectionTitle(stringResource(R.string.notification_channel_reminders))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = stringResource(R.string.reminder_alarm_permissions),
                    leading = { AboutRowIcon(Icons.Outlined.Notifications) },
                    leadingSpacing = 14.dp,
                    showTopSeparator = false,
                    onClick = onOpenReminderSettings,
                )
            }
            Spacer(Modifier.height(16.dp))
        }

        item(key = "section-application") {
            SecondaryPageSectionTitle(stringResource(R.string.copy_about_screens_application))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = stringResource(R.string.about_label_version),
                    leading = { AboutRowIcon(Icons.Outlined.Description) },
                    detail = metadata.versionName,
                    showTopSeparator = false,
                    showDisclosure = false,
                    onClick = null,
                )
                GlasmioListRow(
                    title = stringResource(R.string.about_label_build),
                    leading = { AboutRowIcon(Icons.Outlined.Code) },
                    detail = metadata.versionCode.toString(),
                    showTopSeparator = true,
                    showDisclosure = false,
                    onClick = null,
                )
                if (AppUpdateController.isEnabled) {
                    var autoCheck by remember { mutableStateOf(AppUpdater.autoCheckEnabled(context)) }
                    val updateState = AppUpdateController.state
                    val updateDetail = when (updateState) {
                        is AppUpdateUiState.Checking -> stringResource(R.string.app_update_status_checking)
                        is AppUpdateUiState.UpToDate -> stringResource(R.string.app_update_status_up_to_date)
                        is AppUpdateUiState.Available -> stringResource(R.string.app_update_status_available, updateState.info.versionName)
                        is AppUpdateUiState.Downloading -> stringResource(R.string.app_update_status_downloading, updateState.percent)
                        is AppUpdateUiState.ReadyToInstall,
                        is AppUpdateUiState.NeedsInstallPermission -> stringResource(R.string.app_update_status_ready)
                        is AppUpdateUiState.Failed -> stringResource(R.string.app_update_status_failed)
                        AppUpdateUiState.Idle -> ""
                    }
                    GlasmioListRow(
                        title = stringResource(R.string.app_update_check_title),
                        leading = { AboutRowIcon(Icons.Outlined.Download) },
                        detail = updateDetail,
                        showTopSeparator = true,
                        showDisclosure = true,
                        onClick = {
                            when (updateState) {
                                is AppUpdateUiState.Available,
                                is AppUpdateUiState.Downloading,
                                is AppUpdateUiState.ReadyToInstall,
                                is AppUpdateUiState.NeedsInstallPermission -> AppUpdateController.reopenDialog()
                                else -> AppUpdateController.checkForUpdates(context, manual = true)
                            }
                        },
                    )
                    GlasmioListRow(
                        title = stringResource(R.string.app_update_auto_check),
                        leading = { AboutRowIcon(Icons.Outlined.Refresh) },
                        showTopSeparator = true,
                        showDisclosure = false,
                        trailing = {
                            GlasmioSwitch(
                                checked = autoCheck,
                                onCheckedChange = { checked ->
                                    autoCheck = checked
                                    AppUpdater.setAutoCheckEnabled(context, checked)
                                },
                            )
                        },
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }

        item(key = "section-support") {
            val promoScope = rememberCoroutineScope()
            SecondaryPageSectionTitle(stringResource(R.string.copy_about_screens_support))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = stringResource(R.string.promo_download_notes_title),
                    subtitle = stringResource(R.string.promo_download_notes_subtitle),
                    leading = { NotesAndroidPromoIcon() },
                    leadingSpacing = 14.dp,
                    separatorUnderLeading = true,
                    showTopSeparator = false,
                    showDisclosure = true,
                    onClick = {
                        promoScope.launch {
                            openExternalUrl(context, resolveNotesReleasePageUrl())
                        }
                    },
                )
                GlasmioListRow(
                    title = stringResource(R.string.support_matrix_title),
                    leading = { AboutRowIcon(Icons.Outlined.Description) },
                    leadingSpacing = 14.dp,
                    separatorUnderLeading = true,
                    showTopSeparator = true,
                    showDisclosure = true,
                    onClick = onOpenSupportMatrix,
                )
                GlasmioListRow(
                    title = stringResource(R.string.about_label_created_by),
                    leading = { AboutRowIcon(Icons.Outlined.AccountCircle) },
                    detail = AppAboutConfig.developerName,
                    showTopSeparator = true,
                    showDisclosure = false,
                    onClick = null,
                )
                GlasmioListRow(
                    title = stringResource(R.string.about_label_contact),
                    leading = { AboutRowIcon(Icons.Outlined.Email) },
                    detail = AppAboutConfig.contactEmail,
                    showTopSeparator = true,
                    showDisclosure = false,
                    onClick = { openEmailIntent(context, AppAboutConfig.contactEmail, metadata.appName) },
                )
                AppAboutConfig.websiteUrl?.takeIf { it.isNotBlank() }?.let { url ->
                    GlasmioListRow(
                        title = stringResource(R.string.about_official_website),
                        leading = { AboutRowIcon(Icons.Outlined.Language) },
                        leadingSpacing = 14.dp,
                        separatorUnderLeading = true,
                        showTopSeparator = true,
                        showDisclosure = true,
                        onClick = { openExternalUrl(context, url) },
                    )
                }
                if (AppAboutConfig.isPublishedOnPlayStore) {
                    GlasmioListRow(
                        title = stringResource(R.string.about_rate_this_app),
                        leading = { AboutRowIcon(Icons.Outlined.StarOutline) },
                        leadingSpacing = 14.dp,
                        separatorUnderLeading = true,
                        showTopSeparator = true,
                        showDisclosure = true,
                        onClick = { openPlayStore(context, metadata.packageName) },
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }

        item(key = "section-legal") {
            SecondaryPageSectionTitle(stringResource(R.string.copy_about_screens_legal))
            GlasmioGroupedList {
                var isFirst = true
                AppAboutConfig.privacyPolicyUrl?.takeIf { it.isNotBlank() }?.let { url ->
                    val topSep = !isFirst
                    isFirst = false
                    GlasmioListRow(
                        title = stringResource(R.string.about_privacy_policy),
                        leading = { AboutRowIcon(Icons.Outlined.Policy) },
                        leadingSpacing = 14.dp,
                        separatorUnderLeading = true,
                        showTopSeparator = topSep,
                        showDisclosure = true,
                        onClick = { openExternalUrl(context, url) },
                    )
                }
                AppAboutConfig.termsOfServiceUrl?.takeIf { it.isNotBlank() }?.let { url ->
                    val topSep = !isFirst
                    isFirst = false
                    GlasmioListRow(
                        title = stringResource(R.string.about_terms_of_service),
                        leading = { AboutRowIcon(Icons.Outlined.Gavel) },
                        leadingSpacing = 14.dp,
                        separatorUnderLeading = true,
                        showTopSeparator = topSep,
                        showDisclosure = true,
                        onClick = { openExternalUrl(context, url) },
                    )
                }
                GlasmioListRow(
                    title = stringResource(R.string.about_open_source_licenses),
                    leading = { AboutRowIcon(Icons.Outlined.Description) },
                    leadingSpacing = 14.dp,
                    separatorUnderLeading = true,
                    showTopSeparator = !isFirst,
                    showDisclosure = true,
                    onClick = onOpenLicenses,
                )
            }
        }

        AppAboutConfig.copyrightNotice?.takeIf { it.isNotBlank() }?.let { copyright ->
            item(key = "about-footer") {
                Spacer(Modifier.height(8.dp))
                GlasmioGroupedTableFooter(copyright)
            }
        }
    }
}

@Composable
internal fun OpenSourceLicensesScreen(
    pageBackgroundColor: Color,
    onSelectLibrary: (String) -> Unit,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    var libraries by remember { mutableStateOf<List<LegalLibrary>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(context) {
        val result = LegalRepository.loadLibraries(context)
        result.onSuccess { list ->
            libraries = list
            loadError = null
        }.onFailure { err ->
            loadError = err.message ?: context.getString(R.string.license_missing_error)
        }
    }

    AboutPageShell(
        title = stringResource(R.string.open_source_licenses_title),
        pageBackgroundColor = pageBackgroundColor,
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

        val errorMsg = loadError
        val items = libraries
        if (errorMsg != null) {
            item(key = "licenses-error") {
                GlasmioGroupedList {
                    Text(
                        text = stringResource(R.string.license_load_error, errorMsg),
                        style = IosTypography.body,
                        color = colors.destructive,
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
}

@Composable
internal fun LicenseDetailScreen(
    libraryId: String,
    pageBackgroundColor: Color,
    menuOpen: Boolean,
    menuAnchor: GlasmioMenuAnchorState,
    onCloseMenu: () -> Unit,
    onOpenNotice: (String) -> Unit,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    var library by remember(libraryId) { mutableStateOf<LegalLibrary?>(null) }
    var licenseText by remember(libraryId) { mutableStateOf<String?>(null) }
    var attributionText by remember(libraryId) { mutableStateOf<String?>(null) }
    var errorMessage by remember(libraryId) { mutableStateOf<String?>(null) }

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

    AboutPageShell(
        title = currentLibrary?.name ?: stringResource(R.string.open_source_licenses_title),
        pageBackgroundColor = pageBackgroundColor,
        overlayContent = {
            GlasmioMenu(
                expanded = menuOpen,
                onExpandedChange = { if (!it) onCloseMenu() },
                itemCount = 1,
                menuAnchorState = menuAnchor,
                externalAnchorBounds = menuAnchor.bounds,
                morphFromAnchor = true,
                expandFromAnchor = Alignment.End,
                anchor = {},
            ) { menuBackdrop, close ->
                GlasmioMenuItem(
                    title = stringResource(R.string.license_copy_text),
                    enabled = fullCopyText.isNotBlank(),
                    onClick = {
                        close()
                        copyToClipboard(context, currentLibrary?.name ?: "License", fullCopyText)
                    },
                    icon = { SfIcon("doc.on.doc", null, size = 20.dp, tint = colors.content) },
                    backdrop = menuBackdrop,
                )
            }
        },
    ) {
        val err = errorMessage
        if (err != null) {
            item(key = "detail-error") {
                GlasmioGroupedList {
                    Text(
                        text = stringResource(R.string.license_load_error, err),
                        style = IosTypography.body,
                        color = colors.destructive,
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
                            color = colors.accent,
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
                                    .calendarChip(colors.accent.copy(alpha = 0.12f), ContinuousRoundedRectangle(10.dp))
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
                            leading = { AboutRowIcon(Icons.Outlined.Code) },
                            showTopSeparator = true,
                            showDisclosure = true,
                            onClick = { openExternalUrl(context, repoUrl) },
                        )
                    }

                    currentLibrary.noticeAssetPath?.let {
                        GlasmioListRow(
                            title = stringResource(R.string.license_third_party_notices),
                            leading = { AboutRowIcon(Icons.Outlined.Description) },
                            showTopSeparator = true,
                            showDisclosure = true,
                            onClick = { onOpenNotice(currentLibrary.id) },
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }

            licenseText?.let { body ->
                legalText(body, colors.content)
            }
        }
    }
}

@Composable
internal fun ThirdPartyNoticeScreen(
    libraryId: String,
    pageBackgroundColor: Color,
    menuOpen: Boolean,
    menuAnchor: GlasmioMenuAnchorState,
    onCloseMenu: () -> Unit,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    var noticeText by remember(libraryId) { mutableStateOf<String?>(null) }
    var errorMessage by remember(libraryId) { mutableStateOf<String?>(null) }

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

    AboutPageShell(
        title = stringResource(R.string.license_third_party_notices),
        pageBackgroundColor = pageBackgroundColor,
        overlayContent = {
            GlasmioMenu(
                expanded = menuOpen,
                onExpandedChange = { if (!it) onCloseMenu() },
                itemCount = 1,
                menuAnchorState = menuAnchor,
                externalAnchorBounds = menuAnchor.bounds,
                morphFromAnchor = true,
                expandFromAnchor = Alignment.End,
                anchor = {},
            ) { menuBackdrop, close ->
                GlasmioMenuItem(
                    title = stringResource(R.string.license_copy_text),
                    enabled = !noticeText.isNullOrBlank(),
                    onClick = {
                        close()
                        noticeText?.let { copyToClipboard(context, "Third-Party Notices", it) }
                    },
                    icon = { SfIcon("doc.on.doc", null, size = 20.dp, tint = colors.content) },
                    backdrop = menuBackdrop,
                )
            }
        },
    ) {
        val err = errorMessage
        if (err != null) {
            item(key = "notice-error") {
                GlasmioGroupedList {
                    Text(
                        text = stringResource(R.string.license_load_error, err),
                        style = IosTypography.body,
                        color = colors.destructive,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            noticeText?.let { body ->
                legalText(body, colors.content)
            }
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    if (text.isBlank()) return
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, context.getString(R.string.license_copied_notice), Toast.LENGTH_SHORT).show()
}

internal fun openExternalUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, context.getString(R.string.about_error_open_link), Toast.LENGTH_SHORT).show()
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
        Toast.makeText(context, context.getString(R.string.about_error_no_email_app), Toast.LENGTH_SHORT).show()
    } catch (_: Throwable) {
        Toast.makeText(context, context.getString(R.string.about_error_open_link), Toast.LENGTH_SHORT).show()
    }
}

private fun openPlayStore(context: Context, packageName: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")))
    } catch (_: Throwable) {
        openExternalUrl(context, "https://play.google.com/store/apps/details?id=$packageName")
    }
}

// Avoid measuring an entire multi-license document in one Compose text layout.
private fun androidx.compose.foundation.lazy.LazyListScope.legalText(body: String, color: Color) {
    val paragraphs = body.split("\n\n")
    items(paragraphs.size) { index ->
        SelectionContainer {
            Text(
                text = paragraphs[index],
                style = IosTypography.footnote.copy(fontSize = 13.sp, lineHeight = 20.sp),
                color = color,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
    }
}
