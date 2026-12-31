package com.todo.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioSheetToolbarButton
import io.github.neoruaa.glasmio.ui.GlasmioSheetTopToolbar
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import io.github.neoruaa.glasmio.ui.LocalGlasmioSheetContentPadding
import io.github.neoruaa.glasmio.ui.glasmioGroupedListSeparator
import io.github.neoruaa.glasmio.ui.rememberGlasmioSheetState
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private enum class ShareTemplatePage {
    Options,
    Preview,
}

@Composable
internal fun ShareTemplateSheet(
    visible: Boolean,
    template: ListTemplate?,
    account: AccountSession?,
    onDismiss: () -> Unit,
    onOpenAccountSheet: () -> Unit,
) {
    var retainedTemplate by remember { mutableStateOf(template) }
    if (template != null) retainedTemplate = template
    val activeTemplate = template ?: retainedTemplate

    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    remember(context) { SharedTemplateStore.initialize(context) }

    val templateId = activeTemplate?.id.orEmpty()
    val existingState = if (templateId.isNotEmpty()) SharedTemplateStore.states[templateId] else null
    var page by remember(templateId) { mutableStateOf(ShareTemplatePage.Options) }
    var config by remember(templateId) {
        mutableStateOf(existingState?.config ?: TemplateShareConfig())
    }
    var showLocationConfirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val optionsScrollState = rememberScrollState()
    val previewScrollState = rememberScrollState()
    val activeScroll = if (page == ShareTemplatePage.Options) optionsScrollState else previewScrollState
    val blurDistPx = with(density) { 24.dp.toPx() }
    val topBarBlurProgress by remember(activeScroll, blurDistPx) {
        derivedStateOf { (activeScroll.value / blurDistPx).coerceIn(0f, 1f) }
    }

    val accentBlue = Color(0xFFD07252)
    val destructiveRed = if (colors.isDark) Color(0xFFFF453A) else Color(0xFFFF3B30)

    LaunchedEffect(visible, templateId) {
        if (visible && activeTemplate != null) {
            page = ShareTemplatePage.Options
            config = SharedTemplateStore.states[activeTemplate.id]?.config ?: TemplateShareConfig()
            errorMessage = null
        }
    }

    fun submitShare() {
        val target = activeTemplate ?: return
        if (account == null) {
            onDismiss()
            onOpenAccountSheet()
            return
        }
        if (busy) return
        busy = true
        errorMessage = null
        scope.launch {
            try {
                val state = PocketBaseTemplateShareApi.shareOrUpdateTemplate(
                    context = context,
                    rawSession = account,
                    template = target,
                    config = config,
                    existingState = existingState,
                )
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Template Link", state.url))
                Toast.makeText(
                    context,
                    context.getString(R.string.share_template_link_copied),
                    Toast.LENGTH_SHORT,
                ).show()
                sheetState.hide()
            } catch (e: Exception) {
                errorMessage = e.message ?: context.getString(R.string.share_action_failed)
            } finally {
                busy = false
            }
        }
    }

    GlasmioBottomSheet(
        visible = visible && activeTemplate != null,
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        skipPartiallyExpanded = true,
        topBarBlurProgress = topBarBlurProgress,
        showGrabber = false,
        title = stringResource(R.string.share_template_title),
        topBar = {
            GlasmioSheetTopToolbar(
                title = when {
                    page == ShareTemplatePage.Options -> stringResource(R.string.share_template_title)
                    topBarBlurProgress > 0.5f -> activeTemplate?.name.orEmpty()
                    else -> ""
                },
                collapseProgress = topBarBlurProgress,
                navigation = {
                    GlasmioSheetToolbarButton(
                        onClick = {
                            if (page == ShareTemplatePage.Preview) {
                                page = ShareTemplatePage.Options
                            } else {
                                scope.launch { sheetState.hide() }
                            }
                        },
                        enabled = !busy,
                    ) {
                        SfIcon(
                            systemName = if (page == ShareTemplatePage.Preview) "chevron.backward" else "xmark",
                            contentDescription = stringResource(
                                if (page == ShareTemplatePage.Preview) R.string.action_back else R.string.action_close,
                            ),
                            tint = colors.content,
                        )
                    }
                },
                actions = {
                    ConfirmationIconButton(
                        onClick = ::submitShare) {
                        if (busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                        } else {
                            SfIcon(
                                systemName = "checkmark",
                                contentDescription = stringResource(R.string.action_done),
                                tint = Color.White,
                            )
                        }
                    }
                },
            )
        },
    ) {
        val currentTemplate = activeTemplate ?: return@GlasmioBottomSheet
        val sheetPadding = LocalGlasmioSheetContentPadding.current

        AnimatedContent(
            targetState = page,
            transitionSpec = {
                if (targetState == ShareTemplatePage.Preview) {
                    (slideInHorizontally { it / 3 } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it / 3 } + fadeOut())
                } else {
                    (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith
                        (slideOutHorizontally { it / 3 } + fadeOut())
                }
            },
            label = "shareTemplateBody",
        ) { currentPage ->
            when (currentPage) {
                ShareTemplatePage.Options -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(optionsScrollState)
                                .padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = sheetPadding.calculateTopPadding() + 8.dp,
                                    bottom = sheetPadding.calculateBottomPadding() + 92.dp,
                                ),
                        ) {
                            Text(
                                text = stringResource(R.string.share_template_no_images_note),
                                style = IosTypography.footnote,
                                color = colors.secondaryContent,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            )

                            if (errorMessage != null) {
                                Text(
                                    text = errorMessage.orEmpty(),
                                    style = IosTypography.footnote,
                                    color = destructiveRed,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                )
                            }

                            Spacer(Modifier.height(12.dp))
                            SecondaryPageSectionTitle(stringResource(R.string.share_template_include_section))

                            // Date & Time
                            TemplateIncludeToggleCard(
                                title = stringResource(R.string.share_template_date_time),
                                caption = stringResource(R.string.share_template_date_time_desc),
                                checked = config.includeDateAndTime,
                                onCheckedChange = {
                                    config = config.copy(includeDateAndTime = it)
                                },
                            )

                            Spacer(Modifier.height(16.dp))

                            // Tags
                            TemplateIncludeToggleCard(
                                title = stringResource(R.string.share_template_tags),
                                caption = stringResource(R.string.share_template_tags_desc),
                                checked = config.includeTags,
                                onCheckedChange = {
                                    config = config.copy(includeTags = it)
                                },
                            )

                            Spacer(Modifier.height(16.dp))

                            // Locations (shows confirmation alert when turning ON)
                            TemplateIncludeToggleCard(
                                title = stringResource(R.string.share_template_locations),
                                caption = stringResource(R.string.share_template_locations_desc),
                                checked = config.includeLocations,
                                onCheckedChange = { checked ->
                                    if (checked && !config.includeLocations) {
                                        showLocationConfirm = true
                                    } else {
                                        config = config.copy(includeLocations = false)
                                    }
                                },
                            )
                        }

                        // Bottom-right "Show Preview" pill button
                        GlassSurface(
                            onClick = { page = ShareTemplatePage.Preview },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(
                                    end = 20.dp,
                                    bottom = sheetPadding.calculateBottomPadding() + 20.dp,
                                ),
                            shape = CircleShape,
                            style = GlassSurfaceStyle.Navigation,
                        ) {
                            Text(
                                text = stringResource(R.string.share_template_show_preview),
                                style = IosTypography.body,
                                fontWeight = FontWeight.Medium,
                                color = colors.content,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                            )
                        }
                    }
                }

                ShareTemplatePage.Preview -> {
                    val previewTemplate = remember(currentTemplate, config) {
                        sanitizeTemplateForSharing(currentTemplate, config)
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(previewScrollState)
                            .padding(
                                start = 20.dp,
                                end = 20.dp,
                                top = sheetPadding.calculateTopPadding() + 4.dp,
                                bottom = sheetPadding.calculateBottomPadding() + 32.dp,
                            ),
                    ) {
                        SecondaryPageHeading(
                            text = previewTemplate.name,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = previewTemplate.color,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.share_template_preview_subtitle),
                            style = IosTypography.subheadline,
                            color = colors.secondaryContent,
                        )
                        Spacer(Modifier.height(16.dp))

                        val sectionsById = previewTemplate.sections.associateBy { it.id }
                        val grouped = previewTemplate.reminders.groupBy { it.sectionId }

                        grouped[null].orEmpty().forEach { reminder ->
                            TemplatePreviewReminderRow(
                                reminder = reminder,
                                accentColor = previewTemplate.color,
                            )
                        }

                        previewTemplate.sections.forEach { section ->
                            val items = grouped[section.id].orEmpty()
                            if (items.isNotEmpty()) {
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    text = section.title,
                                    style = IosTypography.headline,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.content,
                                    modifier = Modifier.padding(vertical = 6.dp),
                                )
                                items.forEach { reminder ->
                                    TemplatePreviewReminderRow(
                                        reminder = reminder,
                                        accentColor = previewTemplate.color,
                                    )
                                }
                            }
                        }

                        grouped.keys.filterNotNull().filter { it !in sectionsById }.forEach { orphanSec ->
                            grouped[orphanSec].orEmpty().forEach { reminder ->
                                TemplatePreviewReminderRow(
                                    reminder = reminder,
                                    accentColor = previewTemplate.color,
                                )
                            }
                        }

                        if (previewTemplate.reminders.isEmpty()) {
                            Text(
                                text = stringResource(R.string.share_template_preview_empty),
                                style = IosTypography.body,
                                color = colors.secondaryContent,
                                modifier = Modifier.padding(vertical = 32.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    GlasmioAlertDialog(
        visible = showLocationConfirm,
        onDismissRequest = { showLocationConfirm = false },
        title = stringResource(R.string.share_template_locations_alert_title),
        message = stringResource(R.string.share_template_locations_desc),
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.action_cancel),
                role = GlasmioAlertButtonRole.Cancel,
                onClick = { showLocationConfirm = false },
            ),
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.share_template_continue),
                role = GlasmioAlertButtonRole.Default,
                onClick = {
                    config = config.copy(includeLocations = true)
                    showLocationConfirm = false
                },
            ),
        ),
    )
}

@Composable
private fun TemplateIncludeToggleCard(
    title: String,
    caption: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = GlasmioTheme.colors
    Column {
        GlasmioGroupedList {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    style = IosTypography.body,
                    color = colors.content,
                )
                GlasmioSwitch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                )
            }
        }
        GlasmioGroupedTableFooter(caption)
    }
}

@Composable
private fun TemplatePreviewReminderRow(
    reminder: ListReminder,
    accentColor: Color,
) {
    val colors = GlasmioTheme.colors
    val pillBg = if (colors.isDark) Color(0xFF2C2C2E) else Color(0xFFF2F2F7)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(22.dp)
                    .templatePreviewCheck(),
            )
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (reminder.priority > 0) {
                        val bangs = "!".repeat(reminder.priority.coerceIn(1, 3))
                        Text(
                            text = bangs,
                            style = IosTypography.body,
                            fontWeight = FontWeight.Bold,
                            color = accentColor,
                        )
                    }
                    Text(
                        text = reminder.title,
                        style = IosTypography.body,
                        color = colors.content,
                        modifier = Modifier.weight(1f),
                    )
                    if (reminder.flagged) {
                        SfIcon(
                            systemName = "star.fill",
                            contentDescription = null,
                            tint = Color(0xFFFF9F0A),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }

                if (reminder.notes.isNotBlank()) {
                    Text(
                        text = reminder.notes,
                        style = IosTypography.subheadline,
                        color = colors.secondaryContent,
                    )
                }

                val hasDateOrTags = reminder.dueAt != null || reminder.repeatRule?.isActive == true || reminder.tags.isNotEmpty()
                if (hasDateOrTags) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        reminder.dueAt?.let { millis ->
                            val formatted = remember(millis, reminder.timeEnabled) {
                                val fmt = if (reminder.timeEnabled) {
                                    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                                } else {
                                    DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
                                }
                                fmt.withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(millis))
                            }
                            Text(
                                text = formatted,
                                style = IosTypography.footnote,
                                color = Color(0xFFFF453A),
                            )
                        }
                        if (reminder.repeatRule?.isActive == true) {
                            Text(
                                text = reminder.repeatRule.preset.name,
                                style = IosTypography.footnote,
                                color = colors.secondaryContent,
                            )
                        }
                        if (reminder.tags.isNotEmpty()) {
                            Text(
                                text = reminder.tags.joinToString(" ") { "#$it" },
                                style = IosTypography.footnote,
                                color = Color(0xFFD07252),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (reminder.locationEnabled && (reminder.locationName.isNotBlank() || reminder.locationPreset != ReminderLocationPreset.None)) {
                    val locText = reminder.locationName.ifBlank { reminder.locationPreset.name }
                    Row(
                        modifier = Modifier
                            .calendarChip(pillBg, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SfIcon(
                            systemName = "location.fill",
                            contentDescription = null,
                            tint = Color(0xFFFF453A),
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = "${reminder.locationTrigger.name}: $locText",
                            style = IosTypography.footnote,
                            fontWeight = FontWeight.Medium,
                            color = colors.content,
                        )
                    }
                }

                if (reminder.url.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .calendarChip(pillBg, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SfIcon(
                            systemName = "safari",
                            contentDescription = null,
                            tint = colors.secondaryContent,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = reminder.url,
                            style = IosTypography.footnote,
                            color = colors.content,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (reminder.subtasks.isNotEmpty()) {
                    Column(
                        modifier = Modifier.padding(top = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        reminder.subtasks.forEach { sub ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .templatePreviewCheck(),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = sub.title,
                                    style = IosTypography.subheadline,
                                    color = colors.content,
                                )
                            }
                        }
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 34.dp)
                .glasmioGroupedListSeparator(colors.separator),
        )
    }
}
