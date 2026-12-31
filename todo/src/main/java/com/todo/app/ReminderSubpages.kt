package com.todo.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.glassBackdropSource
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCombinedBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioEditableText
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import io.github.neoruaa.glasmio.ui.LocalGlasmioSheetContentPadding
import io.github.neoruaa.glasmio.ui.glasmioGroupedListBackground
import io.github.neoruaa.glasmio.ui.glasmioGroupedListSeparator
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

private data class TimeZoneOption(
    val id: String,
    val city: String,
    val subtitle: String,
)

@Composable
internal fun TimeZoneSelectionPage(
    selectedZoneId: String,
    listState: LazyListState,
    onSelectZone: (String) -> Unit,
) {
    val colors = LocalGlassColors.current
    val accentBlue = NewReminderPalette.accentBlue()
    val secondaryText = NewReminderPalette.secondaryText()
    val placeholderText = NewReminderPalette.placeholderText()
    val separatorColor = NewReminderPalette.separatorColor()
    val safePadding = LocalGlasmioSheetContentPadding.current
    val locale = Locale.getDefault()

    var query by remember { mutableStateOf("") }
    val allZones = remember(locale) {
        val now = Instant.now()
        ZoneId.getAvailableZoneIds()
            .asSequence()
            .filter { '/' in it && !it.startsWith("Etc/") && !it.startsWith("SystemV/") }
            .map { id ->
                val zone = ZoneId.of(id)
                val offset = zone.rules.getOffset(now)
                val city = timeZoneCityDisplayName(id, locale)
                val region = id.substringBefore('/').replace('_', ' ')
                TimeZoneOption(
                    id = id,
                    city = city,
                    subtitle = "$region · GMT$offset",
                )
            }
            .sortedBy { it.city.lowercase(locale) }
            .toList()
    }
    val filtered = remember(allZones, query) {
        val q = query.trim()
        if (q.isEmpty()) allZones
        else allZones.filter {
            it.city.contains(q, ignoreCase = true) ||
                it.id.contains(q, ignoreCase = true) ||
                it.subtitle.contains(q, ignoreCase = true)
        }
    }

    val cardShape = remember { ContinuousRoundedRectangle(26.dp) }

    LazyColumn(
        state = listState,
        flingBehavior = rememberIosFlingBehavior(),
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = safePadding.calculateTopPadding() + 8.dp,
            bottom = safePadding.calculateBottomPadding() + 24.dp,
        ),
    ) {
        item(key = "tz-search") {
            val searchBg = if (colors.isDark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
                    .height(44.dp)
                    .calendarChip(searchBg, Capsule())
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SfIcon(
                    systemName = "magnifyingglass",
                    contentDescription = null,
                    tint = secondaryText,
                    size = 18.dp,
                )
                Spacer(Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.search_hint),
                            fontSize = 17.sp,
                            color = placeholderText,
                        )
                    }
                    GlasmioEditableText(
                        value = androidx.compose.ui.text.input.TextFieldValue(
                            text = query,
                            selection = androidx.compose.ui.text.TextRange(query.length),
                        ),
                        onValueChange = { query = it.text },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 17.sp, color = colors.content),
                        cursorBrush = SolidColor(accentBlue),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        item(key = "tz-list-card") {
            GlasmioGroupedList(
                modifier = Modifier
                    .fillMaxWidth()
                    .cardClip(cardShape)
                    .glasmioGroupedListBackground(cardShape),
                framed = false,
            ) {
                filtered.take(120).forEachIndexed { index, option ->
                    val isSelected = option.id == selectedZoneId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp)
                            .glasmioGroupedListSeparator(separatorColor, visible = index > 0, horizontalInset = 20.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onSelectZone(option.id) }
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.city,
                                fontSize = 17.sp,
                                color = colors.content,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = option.subtitle,
                                fontSize = 13.sp,
                                color = secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (isSelected) {
                            ReminderCheckmarkIcon(tint = accentBlue, size = 18.dp)
                        }
                    }
                }
                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.timezone_no_results),
                            fontSize = 15.sp,
                            color = secondaryText,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ListSelectionPage(
    userLists: List<UserList>,
    selectedListId: String,
    listState: LazyListState,
    onSelectList: (String) -> Unit,
    showDestinationBanner: Boolean = true,
    selectedListIds: Set<String>? = null,
    bannerOverride: String? = null,
) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val accentBlue = NewReminderPalette.accentBlue()
    val secondaryText = NewReminderPalette.secondaryText()
    val separatorColor = NewReminderPalette.separatorColor()
    val safePadding = LocalGlasmioSheetContentPadding.current

    val selectableLists = remember(userLists) { userLists.filter { !it.isGroup } }
    val groupsById = remember(userLists) { userLists.filter { it.isGroup }.associateBy { it.id } }
    val selectedList = remember(selectableLists, selectedListId) {
        selectableLists.firstOrNull { it.id == selectedListId } ?: selectableLists.firstOrNull()
    }
    val deviceLabel = remember(context) { ReminderAlarmScheduler.resolveDeviceName(context) }
    val cardShape = remember { ContinuousRoundedRectangle(26.dp) }

    LazyColumn(
        state = listState,
        flingBehavior = rememberIosFlingBehavior(),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = safePadding.calculateTopPadding() + 4.dp,
            bottom = safePadding.calculateBottomPadding() + 24.dp,
        ),
    ) {
        if (showDestinationBanner) {
            item(key = "list-destination-banner") {
                Text(
                    text = bannerOverride ?: stringResource(
                        R.string.new_reminder_will_be_created_in,
                        selectedList?.name.orEmpty(),
                    ),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.content,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }

        item(key = "list-account-header") {
            Text(
                text = stringResource(R.string.new_reminder_local_account_header, deviceLabel),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = colors.content,
                modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 10.dp),
            )
        }

        item(key = "lists-group-card") {
            GlasmioGroupedList(
                modifier = Modifier
                    .fillMaxWidth()
                    .cardClip(cardShape)
                    .glasmioGroupedListBackground(cardShape),
                framed = false,
            ) {
                selectableLists.forEachIndexed { index, list ->
                    val isSelected = if (selectedListIds != null) list.id in selectedListIds else list.id == selectedListId
                    val parentGroupName = list.parentGroupId?.let { groupsById[it]?.name }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (parentGroupName != null) 64.dp else 54.dp)
                            .drawBehind {
                                if (index > 0) {
                                    drawLine(
                                        color = separatorColor,
                                        start = Offset(64.dp.toPx(), 0f),
                                        end = Offset(size.width - 20.dp.toPx(), 0f),
                                        strokeWidth = 0.5.dp.toPx(),
                                    )
                                }
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onSelectList(list.id) }
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .calendarChip(list.color, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            val iconName = list.resolvedIcon()
                            ListBadgeIcon(
                                systemName = iconName,
                                badgeColor = list.color,
                                modifier = Modifier.size(if (iconName == SMART_LIST_ICON) 18.dp else 16.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = list.name,
                                fontSize = 17.sp,
                                color = colors.content,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (parentGroupName != null) {
                                Text(
                                    text = parentGroupName,
                                    fontSize = 13.sp,
                                    color = secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (isSelected) {
                            Spacer(Modifier.width(8.dp))
                            ReminderCheckmarkIcon(tint = accentBlue, size = 18.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DetailsSubpage(
    draft: NewReminderDraft,
    targetList: UserList?,
    allExistingTags: List<String>,
    showScheduleCards: Boolean,
    urgentStatus: UrgentCapabilityStatus,
    pendingLinkUrl: androidx.compose.ui.text.input.TextFieldValue,
    onPendingLinkUrlChange: (androidx.compose.ui.text.input.TextFieldValue) -> Unit,
    onOpenLinksSheet: (String) -> Unit,
    onUpdateDraft: (NewReminderDraft) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onToggleUrgent: (Boolean) -> Unit,
    onOpenCustomRepeat: () -> Unit,
    onOpenTimeZone: () -> Unit,
    onOpenList: () -> Unit,
    onOpenSection: () -> Unit,
    onOpenTags: () -> Unit,
    onOpenSubtasks: () -> Unit,
    onOpenContacts: () -> Unit,
    onOpenLearnMore: () -> Unit,
    scrollState: ScrollState = rememberScrollState(),
) {
    val safePadding = LocalGlasmioSheetContentPadding.current
    val cardShape = remember { ContinuousRoundedRectangle(26.dp) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .imePadding()
            .padding(
                start = 20.dp,
                end = 20.dp,
                top = safePadding.calculateTopPadding() + 12.dp,
                bottom = safePadding.calculateBottomPadding() + 24.dp,
            ),
    ) {
        if (showScheduleCards) {
            GlasmioGroupedList(
                modifier = Modifier
                    .fillMaxWidth()
                    .cardClip(cardShape)
                    .glasmioGroupedListBackground(cardShape),
                framed = false,
            ) {
                val colors = LocalGlassColors.current
                val secondaryText = NewReminderPalette.secondaryText()
                val separatorColor = NewReminderPalette.separatorColor()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (draft.title.isEmpty()) {
                        Text(
                            text = stringResource(R.string.copy_reminder_subpages_title),
                            fontSize = 17.sp,
                            color = secondaryText,
                        )
                    }
                    androidx.compose.foundation.text.BasicTextField(
                        value = draft.title,
                        onValueChange = { onUpdateDraft(draft.copy(title = it)) },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 17.sp, color = colors.content),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(Color(0xFFD07252)),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .glasmioGroupedListSeparator(separatorColor, visible = true, horizontalInset = 20.dp)
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (draft.notes.isEmpty()) {
                        Text(
                            text = stringResource(R.string.hint_notes),
                            fontSize = 17.sp,
                            color = secondaryText,
                        )
                    }
                    androidx.compose.foundation.text.BasicTextField(
                        value = draft.notes,
                        onValueChange = { onUpdateDraft(draft.copy(notes = it)) },
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 17.sp, color = colors.content),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(Color(0xFFD07252)),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                androidx.compose.material3.HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    thickness = 0.75.dp,
                    color = separatorColor,
                )
                ReminderWebLinksEditorBlock(
                    links = draft.webLinks,
                    editable = true,
                    pendingUrl = pendingLinkUrl,
                    onPendingUrlChange = onPendingLinkUrlChange,
                    onLinksChange = { next ->
                        onUpdateDraft(draft.copy(webLinks = next, url = next.firstOrNull()?.url.orEmpty()))
                    },
                    onOpenSheet = onOpenLinksSheet,
                )
            }

            Spacer(Modifier.height(14.dp))

            DateAndTimeSectionCard(
                draft = draft,
                onDraftChange = onUpdateDraft,
                urgentStatus = urgentStatus,
                onRequestNotificationPermission = onRequestNotificationPermission,
                onToggleUrgent = onToggleUrgent,
                onOpenTimeZone = onOpenTimeZone,
                onOpenLearnMore = onOpenLearnMore,
                showSectionTitle = true,
                cardShape = cardShape,
            )

            Spacer(Modifier.height(14.dp))

            if (draft.dateEnabled) {
                RepeatAndEarlySectionCard(
                    draft = draft,
                    onDraftChange = onUpdateDraft,
                    onOpenCustomRepeat = onOpenCustomRepeat,
                    alwaysShowEarlyReminder = true,
                    cardShape = cardShape,
                )

                Spacer(Modifier.height(14.dp))
            }
        } else if (draft.dateEnabled) {
            GlasmioGroupedList(
                modifier = Modifier
                    .fillMaxWidth()
                    .cardClip(cardShape)
                    .glasmioGroupedListBackground(cardShape),
                framed = false,
            ) {
                EarlyReminderRow(
                    earlyMinutes = draft.earlyReminderMinutes,
                    onSelectMinutes = { mins -> onUpdateDraft(draft.copy(earlyReminderMinutes = mins)) },
                    showTopSeparator = false,
                )
            }
            Spacer(Modifier.height(14.dp))
        }

        // Organization: List, Section, Tags, Subtasks
        OrganizationSection(
            draft = draft,
            targetList = targetList,
            onOpenList = onOpenList,
            onOpenSection = onOpenSection,
            onOpenTags = onOpenTags,
            onOpenSubtasks = onOpenSubtasks,
            cardShape = cardShape,
        )

        Spacer(Modifier.height(14.dp))

        // Flag & Priority card
        FlagAndPriorityCard(
            flagged = draft.flagged,
            priority = draft.priority,
            onFlaggedChange = { onUpdateDraft(draft.copy(flagged = it)) },
            onPriorityChange = { lvl -> onUpdateDraft(draft.copy(priority = lvl)) },
            cardShape = cardShape,
        )

        Spacer(Modifier.height(14.dp))

        // Places & People: Location, When Messaging, Add Image...
        PlacesAndPeopleSection(
            draft = draft,
            onUpdateDraft = onUpdateDraft,
            onOpenContacts = onOpenContacts,
            cardShape = cardShape,
        )
    }
}
