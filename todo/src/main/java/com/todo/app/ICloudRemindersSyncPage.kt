package com.todo.app

import android.text.format.DateUtils
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonLayout
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioPopUpButton
import io.github.neoruaa.glasmio.ui.GlasmioSwitch

private val ICloudRed = Color(0xFFFF3B30)
private val ICloudAmber = Color(0xFFFF9500)
private val ICloudClay = Color(0xFFD07252)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ICloudRemindersSyncPage(
    pageBackgroundColor: Color,
) {
    // Controls within the scaffold capture must never sample their own RenderNode.
    GlasmioBackdropProvider(rememberCanvasBackdrop(pageBackgroundColor)) {
        ICloudSyncContent(pageBackgroundColor)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ICloudSyncContent(pageBackgroundColor: Color) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    remember(context) { ICloudRemindersController.initialize(context) }

    val account = ICloudRemindersController.account
    val enabled = ICloudRemindersController.enabled
    val syncMode = ICloudRemindersController.syncMode
    val lastSyncedAt = ICloudRemindersController.lastSyncedAt
    val status = ICloudRemindersController.status
    val currentStepLabel = ICloudRemindersController.currentStepLabel
    val pendingRows = ICloudRemindersController.pendingRows
    val cleaning = (status as? ICloudSyncStatus.Syncing)?.cleaning == true
    val listCount = ICloudRemindersController.listCount
    val reminderCount = ICloudRemindersController.reminderCount

    var showSignInSheet by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var pendingDupReport by remember { mutableStateOf<ICloudRemindersController.DuplicateReport?>(null) }
    var showNoDupDialog by remember { mutableStateOf(false) }
    var pendingMigrationReport by remember { mutableStateOf<ICloudRemindersController.LocalMigrationReport?>(null) }
    var showNoMigrationDialog by remember { mutableStateOf(false) }
    var dedupBanner by remember { mutableStateOf<String?>(null) }
    var showOnboarding by remember { mutableStateOf(false) }

    if (showOnboarding) {
        ICloudRemindersOnboardingScreen(onFinish = { showOnboarding = false })
        return
    }

    AboutPageShell(
        title = stringResource(R.string.icloud_reminders_title),
        pageBackgroundColor = pageBackgroundColor,
    ) {
        item(key = "icloud-account") {
            SecondaryPageSectionTitle(stringResource(R.string.icloud_account_section))
            GlasmioGroupedList {
                if (account != null) {
                    GlasmioListRow(
                        title = stringResource(R.string.account_email),
                        detail = account.email,
                        showTopSeparator = false,
                        showDisclosure = false,
                    )
                    GlasmioListRow(
                        title = stringResource(R.string.icloud_sign_out),
                        titleColor = ICloudRed,
                        showDisclosure = false,
                        onClick = { showSignOutDialog = true },
                    )
                } else {
                    GlasmioListRow(
                        title = stringResource(R.string.icloud_sign_in_title),
                        subtitle = stringResource(R.string.icloud_sign_in_subtitle),
                        titleColor = ICloudClay,
                        leading = {
                            SfIcon("icloud", null, tint = ICloudClay, size = 22.dp)
                        },
                        leadingSpacing = 14.dp,
                        separatorUnderLeading = true,
                        showTopSeparator = false,
                        onClick = { showSignInSheet = true },
                    )
                    GlasmioListRow(
                        title = "查看同步引导",
                        subtitle = "了解同步内容、隐私保护与双重认证步骤",
                        leading = {
                            SfIcon("sparkles", null, tint = colors.content, size = 20.dp)
                        },
                        leadingSpacing = 14.dp,
                        separatorUnderLeading = true,
                        onClick = { showOnboarding = true },
                    )
                }
            }
            if (account == null) {
                GlasmioGroupedTableFooter(stringResource(R.string.icloud_sign_in_footer))
            }
            Spacer(Modifier.height(16.dp))
        }

        if (status is ICloudSyncStatus.AdpBlocked) {
            item(key = "icloud-adp") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(2.dp, ICloudAmber, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SfIcon("exclamationmark.shield", null, tint = ICloudAmber, size = 20.dp)
                    androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.icloud_adp_title),
                            style = IosTypography.subheadline.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.content,
                        )
                        Text(
                            text = stringResource(R.string.icloud_adp_body),
                            style = IosTypography.footnote,
                            color = colors.secondaryContent,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }

        if (account != null) {
            item(key = "icloud-sync") {
                SecondaryPageSectionTitle(stringResource(R.string.icloud_sync_section))
                GlasmioGroupedList {
                    GlasmioListRow(
                        title = stringResource(R.string.icloud_sync_enable),
                        showTopSeparator = false,
                        showDisclosure = false,
                        trailing = {
                            GlasmioSwitch(
                                checked = enabled,
                                onCheckedChange = { checked ->
                                    ICloudRemindersController.setEnabled(context, checked)
                                    if (checked) ICloudRemindersController.syncNow(context)
                                },
                            )
                        },
                    )
                    GlasmioListRow(
                        title = stringResource(R.string.icloud_sync_mode),
                        showDisclosure = false,
                        trailing = {
                            GlasmioPopUpButton(
                                selected = syncMode,
                                items = ICloudSyncMode.entries,
                                onSelected = { mode ->
                                    ICloudRemindersController.setSyncMode(context, mode)
                                    if (enabled) ICloudRemindersController.syncNow(context)
                                },
                                label = { mode ->
                                    when (mode) {
                                        ICloudSyncMode.Bidirectional -> stringResource(R.string.icloud_mode_bidirectional)
                                        ICloudSyncMode.DownloadOnly -> stringResource(R.string.icloud_mode_download)
                                        ICloudSyncMode.UploadOnly -> stringResource(R.string.icloud_mode_upload)
                                    }
                                },
                                tint = colors.secondaryContent,
                            )
                        },
                    )
                    GlasmioListRow(
                        title = stringResource(R.string.icloud_last_synced),
                        detail = if (lastSyncedAt > 0L) {
                            DateUtils.getRelativeTimeSpanString(
                                lastSyncedAt,
                                System.currentTimeMillis(),
                                DateUtils.MINUTE_IN_MILLIS,
                            ).toString()
                        } else {
                            stringResource(R.string.sync_never)
                        },
                        showDisclosure = false,
                    )
                    GlasmioListRow(
                        title = stringResource(R.string.icloud_sync_status),
                        subtitle = if (status is ICloudSyncStatus.Syncing) currentStepLabel?.takeIf { it.isNotBlank() } else null,
                        showDisclosure = false,
                        trailing = {
                            when (status) {
                                is ICloudSyncStatus.Syncing -> {
                                    val animatedDone by animateIntAsState(
                                        targetValue = status.done,
                                        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
                                        label = "icloudSyncDone",
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = ICloudClay,
                                        )
                                        Text(
                                            text = if (cleaning) {
                                                stringResource(R.string.icloud_dedup_running, animatedDone, status.total)
                                            } else if (status.total > 0) {
                                                stringResource(R.string.icloud_sync_now_running, animatedDone, status.total)
                                            } else {
                                                stringResource(R.string.icloud_status_syncing)
                                            },
                                            style = IosTypography.body.copy(fontFeatureSettings = "tnum"),
                                            color = colors.secondaryContent,
                                        )
                                    }
                                }
                                is ICloudSyncStatus.Error -> Text(
                                    text = stringResource(R.string.icloud_status_error_short),
                                    style = IosTypography.body,
                                    color = ICloudRed,
                                )
                                is ICloudSyncStatus.Pending -> Text(
                                    text = stringResource(R.string.icloud_status_pending),
                                    style = IosTypography.body,
                                    color = colors.secondaryContent,
                                )
                                is ICloudSyncStatus.AdpBlocked -> Text(
                                    text = stringResource(R.string.icloud_status_adp_short),
                                    style = IosTypography.body,
                                    color = ICloudAmber,
                                )
                                is ICloudSyncStatus.Idle -> Text(
                                    text = when {
                                        !enabled -> stringResource(R.string.sync_c_off)
                                        lastSyncedAt == 0L -> stringResource(R.string.sync_never)
                                        ICloudRemindersController.hasPendingChanges -> stringResource(R.string.icloud_status_pending)
                                        else -> stringResource(R.string.icloud_status_synced)
                                    },
                                    style = IosTypography.body,
                                    color = if (enabled && lastSyncedAt > 0L && ICloudRemindersController.hasPendingChanges) ICloudAmber else colors.secondaryContent,
                                )
                            }
                        },
                    )
                    val isSyncing = status is ICloudSyncStatus.Syncing
                    val canSyncNow = enabled && !isSyncing
                    val canClean = enabled && syncMode.allowsUpload && !cleaning
                    GlasmioListRow(
                        title = stringResource(
                            if (status is ICloudSyncStatus.AdpBlocked) R.string.icloud_adp_retry
                            else R.string.icloud_sync_now,
                        ),
                        titleColor = if (canSyncNow) ICloudClay else colors.secondaryContent,
                        showDisclosure = false,
                        enabled = canSyncNow,
                        onClick = {
                            dedupBanner = null
                            ICloudRemindersController.syncNow(context)
                        },
                    )
                    val canMigrate = enabled && syncMode.allowsUpload && !isSyncing && !cleaning
                    GlasmioListRow(
                        title = stringResource(R.string.icloud_migrate_action),
                        titleColor = if (canMigrate) ICloudClay else colors.secondaryContent,
                        showDisclosure = false,
                        enabled = canMigrate,
                        onClick = {
                            dedupBanner = null
                            val rep = ICloudRemindersController.scanLocalListsToMigrate()
                            if (rep.localIds.isEmpty()) {
                                showNoMigrationDialog = true
                            } else {
                                pendingMigrationReport = rep
                            }
                        },
                    )
                    GlasmioListRow(
                        title = stringResource(R.string.icloud_dedup_action),
                        titleColor = if (canClean) ICloudRed else colors.secondaryContent,
                        showDisclosure = false,
                        enabled = canClean,
                        onClick = {
                            dedupBanner = null
                            val rep = ICloudRemindersController.scanDuplicateLists()
                            if (rep.listGuids.isEmpty()) {
                                showNoDupDialog = true
                            } else {
                                pendingDupReport = rep
                            }
                        },
                    )
                    val error = (status as? ICloudSyncStatus.Error)?.message
                    (dedupBanner ?: error)?.let { msg ->
                        Text(
                            text = msg,
                            style = IosTypography.footnote,
                            color = if (error != null) ICloudRed else ICloudClay,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
                if (status is ICloudSyncStatus.Syncing && status.total > 0) {
                    val animatedProgress by animateFloatAsState(
                        targetValue = (status.done.toFloat() / status.total.toFloat()).coerceIn(0f, 1f),
                        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
                        label = "icloudSyncProgress",
                    )
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
                        color = ICloudClay,
                        trackColor = colors.elevatedBackground,
                    )
                }
                GlasmioGroupedTableFooter(stringResource(R.string.icloud_sync_coexist_footer))
                Spacer(Modifier.height(16.dp))
            }

            if (pendingRows.isNotEmpty()) {
                item(key = "icloud-pending") {
                    val isSyncing = status is ICloudSyncStatus.Syncing
                    SecondaryPageSectionTitle(stringResource(R.string.icloud_pending_section))
                    GlasmioGroupedList {
                        pendingRows.forEachIndexed { index, row ->
                            val errorText = row.error?.takeIf { it.isNotBlank() }
                            val hasError = errorText != null
                            val canRetry = enabled && syncMode.allowsUpload && !isSyncing && status !is ICloudSyncStatus.AdpBlocked
                            val hasTitle = row.title.isNotBlank()
                            GlasmioListRow(
                                title = if (hasTitle) row.title else row.field,
                                subtitle = errorText ?: stringResource(R.string.icloud_pending_waiting),
                                subtitleColor = if (hasError) ICloudRed else colors.secondaryContent,
                                showTopSeparator = index > 0,
                                showDisclosure = false,
                                enabled = canRetry,
                                onClick = if (canRetry) {
                                    {
                                        val retryId = row.retry
                                        if (retryId != null) {
                                            ICloudRemindersController.retryRefused(context, retryId)
                                        } else {
                                            ICloudRemindersController.syncNow(context)
                                        }
                                    }
                                } else null,
                                trailing = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        if (hasTitle) {
                                            Text(
                                                text = row.field,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                softWrap = false,
                                                color = if (hasError) ICloudRed else ICloudAmber,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(
                                                        (if (hasError) ICloudRed else ICloudAmber).copy(alpha = 0.14f),
                                                    )
                                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                        if (canRetry) {
                                            Text(
                                                text = stringResource(R.string.icloud_pending_retry),
                                                style = IosTypography.footnote.copy(fontWeight = FontWeight.Medium),
                                                maxLines = 1,
                                                softWrap = false,
                                                color = ICloudClay,
                                            )
                                        }
                                    }
                                },
                            )
                        }
                    }
                    GlasmioGroupedTableFooter(stringResource(
                        if (syncMode.allowsUpload) R.string.icloud_pending_footer else R.string.icloud_download_only_pending
                    ))
                    Spacer(Modifier.height(16.dp))
                }
            }
        }

        item(key = "icloud-fields") {
            SecondaryPageSectionTitle(stringResource(R.string.icloud_fields_section))
            GlasmioGroupedList {
                if (account != null && (listCount > 0 || reminderCount > 0)) {
                    GlasmioListRow(
                        title = stringResource(R.string.icloud_reminders_title),
                        showTopSeparator = false,
                        showDisclosure = false,
                        trailing = {
                            Text(
                                text = stringResource(R.string.icloud_stats_summary, listCount, reminderCount),
                                style = IosTypography.body.copy(fontWeight = FontWeight.Medium),
                                color = ICloudClay,
                            )
                        },
                    )
                }
                val fields = listOf(
                    R.string.icloud_field_lists,
                    R.string.icloud_field_groups,
                    R.string.icloud_field_smart_lists,
                    R.string.icloud_field_priority,
                    R.string.icloud_field_flagged,
                    R.string.icloud_field_urgent,
                    R.string.icloud_field_notes,
                    R.string.icloud_field_due,
                    R.string.icloud_field_repeat,
                    R.string.icloud_field_location,
                    R.string.icloud_field_tags,
                    R.string.icloud_field_links,
                    R.string.icloud_field_images,
                    R.string.icloud_field_subtasks,
                    R.string.icloud_field_recently_deleted,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    fields.forEach { resId ->
                        Text(
                            text = stringResource(resId),
                            fontSize = 13.sp,
                            color = colors.content,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(colors.groupedBackground)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }

    ICloudSignInSheet(
        visible = showSignInSheet,
        onDismiss = { showSignInSheet = false },
    )

    GlasmioAlertDialog(
        visible = pendingMigrationReport != null,
        onDismissRequest = { pendingMigrationReport = null },
        title = stringResource(R.string.icloud_migrate_title),
        message = pendingMigrationReport?.let {
            stringResource(R.string.icloud_migrate_message, it.listCount, it.reminderCount)
        }.orEmpty(),
        messageColor = colors.secondaryContent,
        buttonLayout = GlasmioAlertButtonLayout.Stacked,
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.icloud_migrate_confirm),
                role = GlasmioAlertButtonRole.Default,
                onClick = {
                    val rep = pendingMigrationReport ?: return@GlasmioAlertButtonSpec
                    pendingMigrationReport = null
                    ICloudRemindersController.migrateLocalListsToICloud(context, rep) { queued, err ->
                        dedupBanner = err ?: context.getString(R.string.icloud_migrate_started, queued)
                    }
                },
            ),
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.action_cancel),
                role = GlasmioAlertButtonRole.Cancel,
                onClick = { pendingMigrationReport = null },
            ),
        ),
    )

    GlasmioAlertDialog(
        visible = showNoMigrationDialog,
        onDismissRequest = { showNoMigrationDialog = false },
        title = stringResource(R.string.icloud_migrate_empty_title),
        message = stringResource(R.string.icloud_migrate_empty_message),
        messageColor = colors.secondaryContent,
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = stringResource(android.R.string.ok),
                role = GlasmioAlertButtonRole.Default,
                onClick = { showNoMigrationDialog = false },
            ),
        ),
    )

    GlasmioAlertDialog(
        visible = pendingDupReport != null,
        onDismissRequest = { pendingDupReport = null },
        title = stringResource(R.string.icloud_dedup_title),
        message = pendingDupReport?.let {
            stringResource(R.string.icloud_dedup_message, it.listGuids.size, it.reminderCount) +
                it.candidates.joinToString(separator = "\n", prefix = "\n\n", limit = 8) { list ->
                    "• ${list.name} (${list.reminders.size})"
                }
        }.orEmpty(),
        messageColor = colors.secondaryContent,
        buttonLayout = GlasmioAlertButtonLayout.Stacked,
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.icloud_dedup_confirm),
                role = GlasmioAlertButtonRole.Destructive,
                onClick = {
                    val rep = pendingDupReport ?: return@GlasmioAlertButtonSpec
                    pendingDupReport = null
                    ICloudRemindersController.cleanDuplicateLists(context, rep) { dl, dr, err ->
                        dedupBanner = if (err == null) context.getString(R.string.icloud_dedup_done, dl, dr)
                        else context.getString(R.string.icloud_dedup_partial, dl, rep.listGuids.size, err)
                    }
                },
            ),
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.action_cancel),
                role = GlasmioAlertButtonRole.Cancel,
                onClick = { pendingDupReport = null },
            ),
        ),
    )

    GlasmioAlertDialog(
        visible = showNoDupDialog,
        onDismissRequest = { showNoDupDialog = false },
        title = stringResource(R.string.icloud_dedup_none_title),
        message = stringResource(R.string.icloud_dedup_none_message),
        messageColor = colors.secondaryContent,
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = stringResource(android.R.string.ok),
                role = GlasmioAlertButtonRole.Default,
                onClick = { showNoDupDialog = false },
            ),
        ),
    )

    GlasmioAlertDialog(
        visible = showSignOutDialog,
        onDismissRequest = { showSignOutDialog = false },
        title = stringResource(R.string.icloud_sign_out_title),
        message = stringResource(R.string.icloud_sign_out_message),
        messageColor = colors.secondaryContent,
        buttonLayout = GlasmioAlertButtonLayout.Stacked,
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.icloud_sign_out_keep),
                role = GlasmioAlertButtonRole.Default,
                onClick = {
                    showSignOutDialog = false
                    ICloudRemindersController.signOut(context, removeLocalSynced = false)
                },
            ),
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.icloud_sign_out_remove),
                role = GlasmioAlertButtonRole.Destructive,
                onClick = {
                    showSignOutDialog = false
                    ICloudRemindersController.signOut(context, removeLocalSynced = true)
                },
            ),
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.action_cancel),
                role = GlasmioAlertButtonRole.Cancel,
                onClick = { showSignOutDialog = false },
            ),
        ),
    )
}
