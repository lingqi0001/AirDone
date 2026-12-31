package com.todo.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonLayout
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioPopUpButton
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private enum class SyncBusy { Exporting, Reading, Applying }

private enum class ConfirmStep { ReplaceFirst, ReplaceSecond, Merge }

private data class LoadedBackup(
    val backup: TodoBackup,
    val replace: ImportPreview,
    val merge: ImportPreview,
)

@Composable
internal fun CloudSyncPage(
    pageBackgroundColor: Color,
    snapshotProvider: suspend () -> AppSnapshot,
    onOpenAccount: () -> Unit,
    onCloudApplied: (AppSnapshot) -> Unit,
) {
    val context = LocalContext.current
    remember(context) { CloudSyncManager.initialize(context) }
    val cloudSyncEnabled = CloudSyncManager.enabled
    val cloudSyncMode = CloudSyncManager.syncMode
    val cloudSyncLastAt = CloudSyncManager.lastSyncedAt
    val cloudSyncStatus = CloudSyncManager.status
    // Application scope: leaving the Sync page must not cancel a file transaction halfway.
    val scope = BackupOperationScope.scope
    val colors = GlasmioTheme.colors
    remember(context) { AccountSessionStore.initialize(context) }
    val account = AccountSessionStore.current
    var signOutConfirmVisible by remember { mutableStateOf(false) }
    var signingOut by remember { mutableStateOf(false) }
    AboutPageShell(
        title = stringResource(R.string.sync_cloud_title),
        pageBackgroundColor = pageBackgroundColor,
    ) {
        item(key = "sync-account") {
            SecondaryPageSectionTitle(stringResource(R.string.account_title))
            GlasmioGroupedList {
                if (account != null) {
                    GlasmioListRow(
                        title = stringResource(R.string.account_email),
                        detail = account.email,
                        showTopSeparator = false,
                        showDisclosure = false,
                    )
                    GlasmioListRow(
                        title = stringResource(R.string.account_sign_out),
                        titleColor = Color(0xFFFF3B30),
                        showDisclosure = false,
                        enabled = !signingOut,
                        onClick = { signOutConfirmVisible = true },
                        trailing = if (signingOut) {
                            { ProgressDot() }
                        } else null,
                    )
                } else {
                    GlasmioListRow(
                        title = stringResource(R.string.account_sign_in),
                        subtitle = stringResource(R.string.account_sign_in_subtitle),
                        showTopSeparator = false,
                        onClick = onOpenAccount,
                    )
                }
            }
            if (account == null) {
                GlasmioGroupedTableFooter(
                    stringResource(
                        if (CloudSyncManager.sessionExpired) R.string.sync_session_expired else R.string.sync_not_available,
                    ),
                )
            }
            Spacer(Modifier.height(16.dp))
        }
        if (account != null) {
            item(key = "sync-cloud") {
                SecondaryPageSectionTitle(stringResource(R.string.sync_cloud_title))
                GlasmioGroupedList {
                    GlasmioListRow(
                        title = stringResource(R.string.sync_cloud_title),
                        showTopSeparator = false,
                        showDisclosure = false,
                        trailing = {
                            GlasmioSwitch(
                                checked = cloudSyncEnabled,
                                onCheckedChange = { checked ->
                                    CloudSyncManager.setEnabled(context, checked)
                                    if (checked) {
                                        CloudSyncManager.syncNow(context, snapshotProvider, onCloudApplied)
                                    }
                                },
                            )
                        },
                    )
                    GlasmioListRow(
                        title = stringResource(R.string.sync_mode_title),
                        showDisclosure = false,
                        // Mode is editable even while Cloud Sync is off (matches iOS); it only
                        // triggers a sync when sync is enabled.
                        trailing = {
                            GlasmioPopUpButton(
                                selected = cloudSyncMode,
                                items = CloudSyncMode.entries,
                                onSelected = { selected ->
                                    CloudSyncManager.setSyncMode(context, selected)
                                    if (cloudSyncEnabled) {
                                        CloudSyncManager.syncNow(context, snapshotProvider, onCloudApplied)
                                    }
                                },
                                label = { mode ->
                                    when (mode) {
                                        CloudSyncMode.Bidirectional -> stringResource(R.string.sync_mode_bidirectional)
                                        CloudSyncMode.DownloadOnly -> stringResource(R.string.sync_mode_download_only)
                                        CloudSyncMode.UploadOnly -> stringResource(R.string.sync_mode_upload_only)
                                    }
                                },
                                tint = colors.secondaryContent,
                            )
                        },
                    )
                    GlasmioListRow(
                        title = stringResource(R.string.sync_last_synced),
                        detail = if (cloudSyncLastAt != null) {
                            formatExportTime(Instant.ofEpochMilli(cloudSyncLastAt).toString())
                        } else {
                            stringResource(R.string.sync_never)
                        },
                        showDisclosure = false,
                    )
                    when (cloudSyncStatus) {
                        is CloudSyncStatus.Pending -> GlasmioListRow(
                            title = stringResource(R.string.sync_status),
                            detail = stringResource(R.string.sync_status_pending),
                            showDisclosure = false,
                        )
                        is CloudSyncStatus.Syncing -> GlasmioListRow(
                            title = stringResource(R.string.sync_status),
                            detail = stringResource(R.string.sync_status_syncing),
                            showDisclosure = false,
                        )
                        is CloudSyncStatus.Error -> GlasmioListRow(
                            title = stringResource(R.string.sync_status),
                            trailing = {
                                Text(
                                    text = stringResource(R.string.sync_status_failed),
                                    color = Color(0xFFFF3B30),
                                    style = IosTypography.body,
                                    maxLines = 1,
                                )
                            },
                            showDisclosure = false,
                        )
                        is CloudSyncStatus.Idle -> GlasmioListRow(
                            title = stringResource(R.string.sync_status),
                            detail = stringResource(
                                when {
                                    !cloudSyncEnabled -> R.string.sync_c_off
                                    cloudSyncLastAt == null -> R.string.sync_never
                                    else -> R.string.sync_status_synced
                                },
                            ),
                            showDisclosure = false,
                        )
                    }
                    val canSyncNow = cloudSyncEnabled && cloudSyncStatus !is CloudSyncStatus.Syncing
                    GlasmioListRow(
                        title = stringResource(R.string.sync_now),
                        titleColor = if (canSyncNow) colors.accent else colors.secondaryContent,
                        showDisclosure = false,
                        enabled = canSyncNow,
                        onClick = { CloudSyncManager.syncNow(context, snapshotProvider, onCloudApplied) },
                    )
                }
                GlasmioGroupedTableFooter(
                    when (cloudSyncMode) {
                        CloudSyncMode.Bidirectional -> stringResource(R.string.sync_mode_footer_bidirectional)
                        CloudSyncMode.DownloadOnly -> stringResource(R.string.sync_mode_footer_download_only)
                        CloudSyncMode.UploadOnly -> stringResource(R.string.sync_mode_footer_upload_only)
                    },
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    GlasmioAlertDialog(
        visible = signOutConfirmVisible,
        onDismissRequest = { if (!signingOut) signOutConfirmVisible = false },
        title = stringResource(R.string.account_sign_out_confirm_title),
        message = stringResource(R.string.account_sign_out_confirm_message),
        messageColor = colors.secondaryContent,
        buttonLayout = GlasmioAlertButtonLayout.Stacked,
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.account_sign_out_keep),
                role = GlasmioAlertButtonRole.Default,
                enabled = !signingOut,
                onClick = {
                    signOutConfirmVisible = false
                    AccountSessionStore.clear(context)
                    AccountSessionStore.current = null
                },
            ),
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.account_sign_out_remove),
                role = GlasmioAlertButtonRole.Destructive,
                enabled = !signingOut,
                onClick = {
                    signOutConfirmVisible = false
                    signingOut = true
                    scope.launch {
                        try {
                            val cleared = CloudSyncManager.removeLocalSyncedReminders(context)
                            AccountSessionStore.clear(context)
                            onCloudApplied(cleared)
                            AccountSessionStore.current = null
                        } finally {
                            signingOut = false
                        }
                    }
                },
            ),
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.sync_cancel_action),
                role = GlasmioAlertButtonRole.Cancel,
                enabled = !signingOut,
                onClick = { signOutConfirmVisible = false },
            ),
        ),
    )
}

@Composable
internal fun BackupToolsPage(
    pageBackgroundColor: Color,
    onBusyChange: (Boolean) -> Unit,
    snapshotProvider: suspend () -> AppSnapshot,
    onApplied: (AppSnapshot) -> Unit,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val scope = BackupOperationScope.scope

    var busy by remember { mutableStateOf<SyncBusy?>(null) }
    var exportUri by remember { mutableStateOf<String?>(null) }
    var importUri by remember { mutableStateOf<String?>(null) }
    var exportRequest by remember { mutableIntStateOf(0) }
    var importRequest by remember { mutableIntStateOf(0) }
    var loaded by remember { mutableStateOf<LoadedBackup?>(null) }
    var selectedMode by remember { mutableStateOf(ImportMode.Merge) }
    var previewMode by remember { mutableStateOf<ImportMode?>(null) }
    var confirmStep by remember { mutableStateOf<ConfirmStep?>(null) }
    var queuedSecondReplace by remember { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var messageIsError by rememberSaveable { mutableStateOf(false) }

    val createDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            message = null
            messageIsError = false
            exportUri = uri.toString()
            exportRequest++
        }
    }
    val openDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            message = null
            messageIsError = false
            loaded = null
            previewMode = null
            importUri = uri.toString()
            importRequest++
        }
    }

    fun applyImport(loadedBackup: LoadedBackup, mode: ImportMode) {
        if (busy != null) return
        scope.launch {
            busy = SyncBusy.Applying
            try {
                val current = snapshotProvider()
                // Recompute against the state at confirmation time so a merge plan cannot become
                // stale while the dialog is open.
                val preview = withContext(Dispatchers.IO) {
                    BackupStore.preview(context, current, loadedBackup.backup, mode)
                }
                val outcome = withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
                    val result = BackupStore.apply(context, current, preview)
                    withContext(Dispatchers.Main.immediate) {
                        onApplied(result.snapshot)
                    }
                    result
                }
                loaded = null
                previewMode = null
                message = context.getString(
                    R.string.sync_import_success,
                    outcome.counts.newLists,
                    outcome.counts.newReminders,
                )
                messageIsError = false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                message = error.userFacingMessage()
                    ?: context.getString(R.string.sync_error_generic)
                messageIsError = true
            } finally {
                busy = null
            }
        }
    }

    LaunchedEffect(queuedSecondReplace) {
        if (!queuedSecondReplace) return@LaunchedEffect
        delay(420L)
        queuedSecondReplace = false
        if (loaded != null && busy == null) {
            confirmStep = ConfirmStep.ReplaceSecond
        }
    }

    LaunchedEffect(exportRequest) {
        if (exportRequest == 0) return@LaunchedEffect
        val raw = exportUri ?: return@LaunchedEffect
        busy = SyncBusy.Exporting
        try {
            val snapshot = snapshotProvider()
            withContext(Dispatchers.IO) {
                BackupStore.export(context, snapshot, android.net.Uri.parse(raw), includeMedia = true)
            }
            context.getSharedPreferences("backup_history", android.content.Context.MODE_PRIVATE)
                .edit().putLong("last_export", System.currentTimeMillis()).apply()
            message = context.getString(R.string.sync_export_success)
            messageIsError = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            message = error.userFacingMessage()
                ?: context.getString(R.string.sync_error_generic)
            messageIsError = true
        } finally {
            busy = null
        }
    }

    LaunchedEffect(importRequest) {
        if (importRequest == 0) return@LaunchedEffect
        val raw = importUri ?: return@LaunchedEffect
        busy = SyncBusy.Reading
        try {
            val current = snapshotProvider()
            val backup = withContext(Dispatchers.IO) {
                BackupStore.read(context, android.net.Uri.parse(raw))
            }
            val replace = withContext(Dispatchers.IO) {
                BackupStore.preview(context, current, backup, ImportMode.Replace)
            }
            val merge = withContext(Dispatchers.IO) {
                BackupStore.preview(context, current, backup, ImportMode.Merge)
            }
            loaded = LoadedBackup(backup = backup, replace = replace, merge = merge)
            previewMode = null
            message = null
            messageIsError = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            loaded = null
            previewMode = null
            message = error.userFacingMessage()
                ?: context.getString(R.string.sync_error_generic)
            messageIsError = true
        } finally {
            busy = null
        }
    }

    DisposableEffect(busy) {
        onBusyChange(busy != null)
        onDispose { onBusyChange(false) }
    }
    AboutPageShell(stringResource(R.string.sync_section_backup), pageBackgroundColor) {
        item {
            if (BackupStore.recoveryWarning != null) {
                GlasmioGroupedTableFooter(stringResource(R.string.sync_recovery_warning))
            }
            SecondaryPageSectionTitle(stringResource(R.string.backup_export_section))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = stringResource(R.string.backup_export_button),
                    systemName = "square.and.arrow.up",
                    titleColor = colors.accent,
                    showTopSeparator = false,
                    showDisclosure = false,
                    enabled = busy == null,
                    onClick = {
                        createDocument.launch(
                            "Todo-Backup-${java.time.LocalDate.now()}.json",
                        )
                    },
                    trailing = if (busy == SyncBusy.Exporting) {
                        { ProgressDot() }
                    } else null,
                )
            }
            GlasmioGroupedTableFooter(stringResource(R.string.backup_export_footer))

            Spacer(Modifier.height(16.dp))

            SecondaryPageSectionTitle(stringResource(R.string.backup_restore_section))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = stringResource(R.string.backup_choose_file),
                    systemName = "doc.badge.plus",
                    titleColor = colors.accent,
                    showTopSeparator = false,
                    showDisclosure = false,
                    enabled = busy == null,
                    onClick = {
                        openDocument.launch(
                            arrayOf(
                                "application/json",
                                "text/plain",
                                "application/octet-stream",
                                "*/*",
                            ),
                        )
                    },
                    trailing = if (busy == SyncBusy.Reading) {
                        { ProgressDot() }
                    } else null,
                )
                loaded?.let { loadedBackup ->
                    GlasmioListRow(
                        title = stringResource(R.string.backup_source),
                        showTopSeparator = true,
                        showDisclosure = false,
                        trailing = {
                            Text(
                                text = loadedBackup.backup.sourceId,
                                style = IosTypography.body,
                                color = colors.secondaryContent,
                                maxLines = 1,
                                overflow = TextOverflow.MiddleEllipsis,
                                modifier = Modifier.widthIn(max = 190.dp),
                            )
                        },
                    )
                    GlasmioListRow(
                        title = stringResource(R.string.backup_exported),
                        detail = formatExportTime(loadedBackup.backup.exportedAt),
                        showTopSeparator = true,
                        showDisclosure = false,
                    )
                    GlasmioListRow(
                        title = stringResource(R.string.backup_import_mode),
                        showTopSeparator = true,
                        showDisclosure = false,
                        enabled = busy == null,
                        trailing = {
                            GlasmioPopUpButton(
                                selected = selectedMode,
                                items = ImportMode.entries,
                                enabled = busy == null,
                                onSelected = { mode ->
                                    selectedMode = mode
                                    previewMode = null
                                },
                                label = { mode ->
                                    when (mode) {
                                        ImportMode.Replace -> stringResource(R.string.backup_mode_replace)
                                        ImportMode.Merge -> stringResource(R.string.backup_mode_merge)
                                    }
                                },
                                tint = colors.secondaryContent,
                            )
                        },
                    )
                }
            }
            if (loaded != null) {
                Spacer(Modifier.height(12.dp))
                GlasmioButton(
                    onClick = { previewMode = selectedMode },
                    modifier = Modifier.fillMaxWidth(),
                    size = GlasmioButtonSize.Large,
                    emphasis = GlassEmphasis.Prominent,
                    enabled = busy == null,
                ) {
                    Text(stringResource(R.string.backup_preview_import))
                }
            }

            val activeLoaded = loaded
            val activeMode = previewMode
            if (activeLoaded != null && activeMode != null) {
                val activePreview = if (activeMode == ImportMode.Replace) {
                    activeLoaded.replace
                } else {
                    activeLoaded.merge
                }
                Spacer(Modifier.height(16.dp))
                SecondaryPageSectionTitle(stringResource(R.string.backup_import_preview_section))
                GlasmioGroupedList {
                    GlasmioListRow(
                        title = stringResource(R.string.backup_preview_new_lists),
                        detail = activePreview.counts.newLists.toString(),
                        showTopSeparator = false,
                        showDisclosure = false,
                    )
                    GlasmioListRow(
                        title = stringResource(R.string.backup_preview_new_reminders),
                        detail = activePreview.counts.newReminders.toString(),
                        showTopSeparator = true,
                        showDisclosure = false,
                    )
                    GlasmioListRow(
                        title = stringResource(R.string.backup_preview_new_templates),
                        detail = activePreview.counts.newTemplates.toString(),
                        showTopSeparator = true,
                        showDisclosure = false,
                    )
                    GlasmioListRow(
                        title = stringResource(R.string.backup_preview_duplicates_skipped),
                        detail = activePreview.counts.duplicatesSkipped.toString(),
                        showTopSeparator = true,
                        showDisclosure = false,
                    )
                    GlasmioListRow(
                        title = stringResource(R.string.backup_preview_conflict_copies),
                        detail = activePreview.counts.conflictCopies.toString(),
                        showTopSeparator = true,
                        showDisclosure = false,
                    )
                }
                val footerLines = buildList {
                    if (activeMode == ImportMode.Replace) {
                        add(stringResource(R.string.backup_replace_note))
                    }
                    if (!activeLoaded.backup.mediaIncluded) {
                        add(stringResource(R.string.sync_images_note))
                    }
                    activePreview.warnings.forEach { warning ->
                        add(
                            when (warning) {
                                ImportWarning.SettingConflicts -> stringResource(R.string.sync_preview_warning_settings)
                                ImportWarning.ExpiredDeleted -> stringResource(R.string.sync_preview_warning_expired)
                                ImportWarning.EditedCopies -> stringResource(R.string.sync_preview_warning_edited)
                                ImportWarning.DuplicateIdsRepaired -> stringResource(R.string.sync_preview_warning_duplicate_ids)
                            },
                        )
                    }
                }
                if (footerLines.isNotEmpty()) {
                    GlasmioGroupedTableFooter(footerLines.joinToString("\n"))
                }
                Spacer(Modifier.height(12.dp))
                GlasmioButton(
                    onClick = {
                        queuedSecondReplace = false
                        confirmStep = if (activeMode == ImportMode.Replace) {
                            ConfirmStep.ReplaceFirst
                        } else {
                            ConfirmStep.Merge
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    size = GlasmioButtonSize.Large,
                    emphasis = GlassEmphasis.Prominent,
                    destructive = true,
                    enabled = busy == null,
                ) {
                    if (busy == SyncBusy.Applying) {
                        ProgressDot()
                    } else {
                        Text(stringResource(R.string.backup_apply_import))
                    }
                }
            }

            message?.takeIf { !messageIsError }?.let { text ->
                Spacer(Modifier.height(8.dp))
                GlasmioGroupedTableFooter(text)
            }
        }
    }

    val pending = loaded
    val step = confirmStep
    GlasmioAlertDialog(
        visible = pending != null && (step == ConfirmStep.ReplaceFirst || step == ConfirmStep.Merge),
        onDismissRequest = { confirmStep = null },
        title = if (step == ConfirmStep.ReplaceFirst) {
            stringResource(R.string.sync_replace_confirm_title)
        } else {
            stringResource(R.string.sync_merge_confirm_title)
        },
        message = when {
            pending == null || (step != ConfirmStep.ReplaceFirst && step != ConfirmStep.Merge) -> null
            step == ConfirmStep.ReplaceFirst -> stringResource(R.string.sync_replace_confirm_message)
            else -> stringResource(
                R.string.sync_merge_confirm_message,
                pending.merge.counts.newLists,
                pending.merge.counts.conflictCopies,
                pending.merge.counts.duplicatesSkipped,
            )
        },
        messageColor = colors.secondaryContent,
        buttons = listOf(
            GlasmioAlertButtonSpec(
                stringResource(R.string.sync_cancel_action),
                { confirmStep = null },
                GlasmioAlertButtonRole.Cancel,
            ),
            GlasmioAlertButtonSpec(
                stringResource(
                    if (step == ConfirmStep.ReplaceFirst) R.string.sync_replace_action else R.string.sync_merge_action,
                ),
                {
                    val target = pending
                    val currentStep = step
                    confirmStep = null
                    if (target != null) {
                        if (currentStep == ConfirmStep.ReplaceFirst) {
                            queuedSecondReplace = true
                        } else if (currentStep == ConfirmStep.Merge) {
                            applyImport(target, ImportMode.Merge)
                        }
                    }
                },
                if (step == ConfirmStep.ReplaceFirst) GlasmioAlertButtonRole.Destructive else GlasmioAlertButtonRole.Default,
            ),
        ),
    )

    GlasmioAlertDialog(
        visible = pending != null && step == ConfirmStep.ReplaceSecond,
        onDismissRequest = { confirmStep = null },
        title = stringResource(R.string.sync_replace_second_confirm_title),
        message = stringResource(R.string.sync_replace_second_confirm_message),
        messageColor = colors.secondaryContent,
        buttons = listOf(
            GlasmioAlertButtonSpec(
                stringResource(R.string.sync_replace_second_confirm_action),
                {
                    val target = pending
                    confirmStep = null
                    if (target != null) applyImport(target, ImportMode.Replace)
                },
                GlasmioAlertButtonRole.Destructive,
            ),
            GlasmioAlertButtonSpec(
                stringResource(R.string.sync_cancel_action),
                { confirmStep = null },
                GlasmioAlertButtonRole.Cancel,
            ),
        ),
    )

    GlasmioAlertDialog(
        visible = message != null && messageIsError,
        onDismissRequest = {
            message = null
            messageIsError = false
        },
        title = stringResource(R.string.sync_error_title),
        message = message,
        messageColor = colors.secondaryContent,
        buttons = listOf(
            GlasmioAlertButtonSpec(
                stringResource(R.string.sync_ok),
                {
                    message = null
                    messageIsError = false
                },
                GlasmioAlertButtonRole.Cancel,
            ),
        ),
    )
}

@Composable
internal fun ProgressDot() {
    Box(Modifier.padding(end = 4.dp)) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = GlasmioTheme.colors.secondaryContent,
        )
    }
}

internal fun formatExportTime(raw: String): String = runCatching {
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
        .withZone(ZoneId.systemDefault())
        .format(Instant.parse(raw))
}.getOrDefault(raw)
