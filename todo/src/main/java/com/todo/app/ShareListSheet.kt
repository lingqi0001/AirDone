package com.todo.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Patterns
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
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioSectionTitle
import io.github.neoruaa.glasmio.ui.GlasmioSheetToolbarButton
import io.github.neoruaa.glasmio.ui.GlasmioSheetTopToolbar
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import io.github.neoruaa.glasmio.ui.GlasmioTextField
import io.github.neoruaa.glasmio.ui.LocalGlasmioSheetContentPadding
import io.github.neoruaa.glasmio.ui.glasmioGroupedListSeparator
import io.github.neoruaa.glasmio.ui.rememberGlasmioSheetState
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private enum class ShareSheetPage {
    Main,
    SharingOptions,
    AddParticipant,
}

@Composable
internal fun ShareListSheet(
    visible: Boolean,
    list: UserList?,
    account: AccountSession?,
    onDismiss: () -> Unit,
    onOpenAccountSheet: () -> Unit,
) {
    var retainedList by remember { mutableStateOf(list) }
    if (list != null) retainedList = list
    val activeList = list ?: retainedList

    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    remember(context) { ShareListStore.initialize(context) }

    val listId = activeList?.id.orEmpty()
    var page by remember(listId) { mutableStateOf(ShareSheetPage.Main) }
    var busy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showStopConfirm by remember { mutableStateOf(false) }
    var pendingRemoveParticipant by remember { mutableStateOf<ShareParticipant?>(null) }
    var participantEmailInput by remember { mutableStateOf("") }

    val mainScrollState = rememberScrollState()
    val optionsScrollState = rememberScrollState()
    val addScrollState = rememberScrollState()
    val currentScrollState = when (page) {
        ShareSheetPage.Main -> mainScrollState
        ShareSheetPage.SharingOptions -> optionsScrollState
        ShareSheetPage.AddParticipant -> addScrollState
    }
    val blurDistPx = with(density) { 24.dp.toPx() }
    val topBarBlurProgress by remember(currentScrollState, blurDistPx) {
        derivedStateOf { (currentScrollState.value / blurDistPx).coerceIn(0f, 1f) }
    }

    val shareState = if (listId.isNotEmpty()) {
        ShareListStore.states[listId] ?: ShareListStore.stateFor(context, listId, account)
    } else {
        ListShareState(listId = "")
    }
    val effectiveOwnerEmail = shareState.ownerEmail.ifBlank { account?.email.orEmpty() }
    val accentBlue = Color(0xFFD07252)
    val destructiveRed = if (colors.isDark) Color(0xFFFF453A) else Color(0xFFFF3B30)

    LaunchedEffect(visible, listId) {
        if (visible && activeList != null) {
            page = ShareSheetPage.Main
            errorMessage = null
            participantEmailInput = ""
            if (account != null && (shareState.isShared || !shareState.remoteRecordId.isNullOrBlank())) {
                runCatching {
                    PocketBaseShareApi.refreshShareState(
                        context = context,
                        rawSession = account,
                        listId = activeList.id,
                        currentState = shareState,
                    )
                }
            }
        }
    }

    fun persistAndSync(updated: ListShareState) {
        val targetList = activeList ?: return
        ShareListStore.saveState(context, updated)
        if (account != null && updated.isShared) {
            scope.launch {
                runCatching {
                    PocketBaseShareApi.upsertSharedList(context, account, targetList, updated)
                }
            }
        }
    }

    fun copyToClipboard(url: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Share Link", url))
        Toast.makeText(
            context,
            context.getString(R.string.share_link_copied),
            Toast.LENGTH_SHORT,
        ).show()
    }

    fun submitParticipant() {
        val cleanEmail = participantEmailInput.trim().lowercase()
        if (!Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            errorMessage = context.getString(R.string.share_invalid_email)
            return
        }
        if (cleanEmail.equals(effectiveOwnerEmail, ignoreCase = true)) {
            errorMessage = context.getString(R.string.share_cannot_add_self)
            return
        }
        val alreadyExists = shareState.participants.any {
            it.email.equals(cleanEmail, ignoreCase = true)
        }
        val nextParticipants = if (alreadyExists) {
            shareState.participants
        } else {
            shareState.participants + ShareParticipant(email = cleanEmail)
        }
        val updated = shareState.copy(
            isShared = true,
            ownerEmail = effectiveOwnerEmail,
            ownerUserId = account?.userId.orEmpty(),
            participants = nextParticipants,
        )
        persistAndSync(updated)
        participantEmailInput = ""
        errorMessage = null
        page = ShareSheetPage.Main
    }

    GlasmioBottomSheet(
        visible = visible && activeList != null,
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        skipPartiallyExpanded = true,
        topBarBlurProgress = topBarBlurProgress,
        showGrabber = false,
        title = activeList?.name.orEmpty(),
        topBar = {
            when (page) {
                ShareSheetPage.Main -> {
                    GlasmioSheetTopToolbar(
                        title = if (topBarBlurProgress > 0.5f) activeList?.name.orEmpty() else "",
                        collapseProgress = topBarBlurProgress,
                        navigation = {
                            GlasmioSheetToolbarButton(
                                onClick = { scope.launch { sheetState.hide() } },
                            ) {
                                SfIcon(
                                    systemName = "xmark",
                                    contentDescription = stringResource(R.string.action_close),
                                    tint = colors.content,
                                )
                            }
                        },
                        actions = {
                            if (busy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = accentBlue,
                                )
                            }
                        },
                    )
                }

                ShareSheetPage.SharingOptions -> {
                    GlasmioSheetTopToolbar(
                        title = stringResource(R.string.share_options_title),
                        collapseProgress = topBarBlurProgress,
                        navigation = {
                            GlasmioSheetToolbarButton(
                                onClick = { page = ShareSheetPage.Main },
                            ) {
                                SfIcon(
                                    systemName = "chevron.backward",
                                    contentDescription = stringResource(R.string.action_back),
                                    tint = colors.content,
                                )
                            }
                        },
                    )
                }

                ShareSheetPage.AddParticipant -> {
                    val validEmail = Patterns.EMAIL_ADDRESS.matcher(participantEmailInput.trim()).matches()
                    GlasmioSheetTopToolbar(
                        title = stringResource(R.string.share_add_participant),
                        collapseProgress = topBarBlurProgress,
                        navigation = {
                            GlasmioSheetToolbarButton(
                                onClick = { page = ShareSheetPage.Main },
                            ) {
                                SfIcon(
                                    systemName = "chevron.backward",
                                    contentDescription = stringResource(R.string.action_back),
                                    tint = colors.content,
                                )
                            }
                        },
                        actions = {
                            ConfirmationIconButton(
                                onClick = ::submitParticipant) {
                                SfIcon(
                                    systemName = "checkmark",
                                    contentDescription = stringResource(R.string.action_done),
                                    tint = Color.White,
                                )
                            }
                        },
                    )
                }
            }
        },
    ) {
        val currentList = activeList ?: return@GlasmioBottomSheet
        val sheetPadding = LocalGlasmioSheetContentPadding.current

        AnimatedContent(
            targetState = page,
            transitionSpec = {
                if (targetState == ShareSheetPage.Main) {
                    (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith
                        (slideOutHorizontally { it / 3 } + fadeOut())
                } else {
                    (slideInHorizontally { it / 3 } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it / 3 } + fadeOut())
                }
            },
            label = "shareSheetBody",
        ) { currentPage ->
            when (currentPage) {
                ShareSheetPage.Main -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(mainScrollState)
                            .padding(
                                start = 16.dp,
                                end = 16.dp,
                                top = sheetPadding.calculateTopPadding() + 4.dp,
                                bottom = sheetPadding.calculateBottomPadding() + 24.dp,
                            ),
                    ) {
                        // List badge + title + Reminders subtitle (scrolls cleanly below the topBar)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 18.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .calendarChip(currentList.color, RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                ListBadgeIcon(
                                    systemName = currentList.resolvedIcon(),
                                    badgeColor = currentList.color,
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = currentList.name,
                                style = IosTypography.title3,
                                fontWeight = FontWeight.Bold,
                                color = colors.content,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(R.string.default_list_reminders),
                                style = IosTypography.footnote,
                                color = colors.secondaryContent,
                            )
                        }

                        if (errorMessage != null) {
                            Text(
                                text = errorMessage.orEmpty(),
                                style = IosTypography.footnote,
                                color = destructiveRed,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }

                        // Participants section
                        GlasmioSectionTitle(stringResource(R.string.share_participants_section))
                        GlasmioGroupedList {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (account == null) {
                                            onDismiss()
                                            onOpenAccountSheet()
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                EmailAvatarCircle(
                                    email = effectiveOwnerEmail.ifBlank { "?" },
                                    backgroundColor = Color(0xFF5E5CE6),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = effectiveOwnerEmail.ifBlank {
                                            stringResource(R.string.share_not_signed_in)
                                        },
                                        style = IosTypography.body,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.content,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = stringResource(R.string.share_role_owner),
                                        style = IosTypography.footnote,
                                        color = colors.secondaryContent,
                                    )
                                }
                                SfIcon(
                                    systemName = "chevron.forward",
                                    contentDescription = null,
                                    tint = colors.secondaryContent.copy(alpha = 0.6f),
                                    modifier = Modifier.size(14.dp),
                                )
                            }

                            shareState.participants.forEach { participant ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 64.dp)
                                        .glasmioGroupedListSeparator(colors.separator),
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = shareState.isOwner) {
                                            pendingRemoveParticipant = participant
                                        }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    EmailAvatarCircle(
                                        email = participant.email,
                                        backgroundColor = Color(0xFF32ADE6),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = participant.email,
                                            style = IosTypography.body,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.content,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = if (participant.status == "joined") {
                                                stringResource(R.string.share_status_joined)
                                            } else {
                                                stringResource(R.string.share_status_invited)
                                            },
                                            style = IosTypography.footnote,
                                            color = colors.secondaryContent,
                                        )
                                    }
                                    if (shareState.isOwner) {
                                        SfIcon(
                                            systemName = "chevron.forward",
                                            contentDescription = null,
                                            tint = colors.secondaryContent.copy(alpha = 0.6f),
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                            }

                            if (shareState.isOwner) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp)
                                        .glasmioGroupedListSeparator(colors.separator),
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            errorMessage = null
                                            page = ShareSheetPage.AddParticipant
                                        }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier.size(36.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        SfIcon(
                                            systemName = "plus",
                                            contentDescription = null,
                                            tint = accentBlue,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = stringResource(R.string.share_add_participant),
                                        style = IosTypography.body,
                                        color = accentBlue,
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        // Notify When section
                        GlasmioSectionTitle(stringResource(R.string.share_notify_when_section))
                        GlasmioGroupedList {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.share_notify_adding),
                                    style = IosTypography.body,
                                    color = colors.content,
                                )
                                GlasmioSwitch(
                                    checked = shareState.notifyAdding,
                                    onCheckedChange = { checked ->
                                        persistAndSync(shareState.copy(notifyAdding = checked))
                                    },
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp)
                                    .glasmioGroupedListSeparator(colors.separator),
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.share_notify_completing),
                                    style = IosTypography.body,
                                    color = colors.content,
                                )
                                GlasmioSwitch(
                                    checked = shareState.notifyCompleting,
                                    onCheckedChange = { checked ->
                                        persistAndSync(shareState.copy(notifyCompleting = checked))
                                    },
                                )
                            }
                        }

                        Spacer(Modifier.height(18.dp))

                        // Sharing Options card
                        GlasmioGroupedList {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = shareState.isOwner) {
                                        page = ShareSheetPage.SharingOptions
                                    }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.share_options_title),
                                        style = IosTypography.body,
                                        color = colors.content,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = if (shareState.accessMode == ShareAccessMode.AnyoneWithLink) {
                                            stringResource(R.string.share_options_summary_anyone)
                                        } else {
                                            stringResource(R.string.share_options_summary_invited)
                                        },
                                        style = IosTypography.footnote,
                                        color = colors.secondaryContent,
                                    )
                                }
                                if (shareState.isOwner) {
                                    Spacer(Modifier.width(8.dp))
                                    SfIcon(
                                        systemName = "chevron.forward",
                                        contentDescription = null,
                                        tint = colors.secondaryContent.copy(alpha = 0.6f),
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(18.dp))

                        // Copy Link card
                        GlasmioGroupedList {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !busy) {
                                        if (account == null) {
                                            errorMessage = context.getString(R.string.share_sign_in_required)
                                            return@clickable
                                        }
                                        busy = true
                                        errorMessage = null
                                        scope.launch {
                                            try {
                                                val (_, link) = PocketBaseShareApi.createShareLink(
                                                    context = context,
                                                    rawSession = account,
                                                    list = currentList,
                                                    state = shareState,
                                                )
                                                copyToClipboard(link.url)
                                            } catch (e: Exception) {
                                                errorMessage = e.message ?: context.getString(R.string.share_action_failed)
                                            } finally {
                                                busy = false
                                            }
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 15.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.share_copy_link),
                                    style = IosTypography.body,
                                    color = accentBlue,
                                )
                            }
                        }

                        if (shareState.isOwner) {
                            Spacer(Modifier.height(18.dp))

                            // Remove Unused Shared Links card + footer
                            GlasmioGroupedList {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !busy) {
                                            busy = true
                                            errorMessage = null
                                            scope.launch {
                                                try {
                                                    PocketBaseShareApi.removeUnusedLinks(
                                                        context = context,
                                                        rawSession = account,
                                                        state = shareState,
                                                    )
                                                    Toast.makeText(
                                                        context,
                                                        context.getString(R.string.share_unused_links_removed),
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                } catch (e: Exception) {
                                                    errorMessage = e.message ?: context.getString(R.string.share_action_failed)
                                                } finally {
                                                    busy = false
                                                }
                                            }
                                        }
                                        .padding(horizontal = 16.dp, vertical = 15.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.share_remove_unused_links),
                                        style = IosTypography.body,
                                        color = accentBlue,
                                    )
                                }
                            }
                            val lastCreatedText = shareState.lastLinkCreatedAtMillis?.let { millis ->
                                val formatted = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)
                                    .withZone(ZoneId.systemDefault())
                                    .format(Instant.ofEpochMilli(millis))
                                stringResource(R.string.share_unused_links_footer_with_date, formatted)
                            } ?: stringResource(R.string.share_unused_links_footer_empty)
                            GlasmioGroupedTableFooter(lastCreatedText)
                        }

                        Spacer(Modifier.height(18.dp))

                        // Stop Sharing / Leave Shared List card
                        GlasmioGroupedList {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !busy) { showStopConfirm = true }
                                    .padding(horizontal = 16.dp, vertical = 15.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(
                                        if (shareState.isOwner) R.string.share_stop_sharing else R.string.share_leave_list,
                                    ),
                                    style = IosTypography.body,
                                    color = destructiveRed,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }

                ShareSheetPage.SharingOptions -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(optionsScrollState)
                            .padding(
                                start = 16.dp,
                                end = 16.dp,
                                top = sheetPadding.calculateTopPadding() + 8.dp,
                                bottom = sheetPadding.calculateBottomPadding() + 24.dp,
                            ),
                    ) {
                        GlasmioSectionTitle(stringResource(R.string.share_who_can_access))
                        GlasmioGroupedList {
                            AccessOptionRow(
                                icon = "link",
                                title = stringResource(R.string.share_access_anyone),
                                subtitle = stringResource(R.string.share_access_anyone_desc),
                                selected = shareState.accessMode == ShareAccessMode.AnyoneWithLink,
                                onClick = {
                                    persistAndSync(
                                        shareState.copy(
                                            isShared = true,
                                            accessMode = ShareAccessMode.AnyoneWithLink,
                                        ),
                                    )
                                },
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 52.dp)
                                    .glasmioGroupedListSeparator(colors.separator),
                            )
                            AccessOptionRow(
                                icon = "person.badge.plus",
                                title = stringResource(R.string.share_access_invited),
                                subtitle = stringResource(R.string.share_access_invited_desc),
                                selected = shareState.accessMode == ShareAccessMode.PeopleYouChoose,
                                onClick = {
                                    persistAndSync(
                                        shareState.copy(
                                            isShared = true,
                                            accessMode = ShareAccessMode.PeopleYouChoose,
                                        ),
                                    )
                                },
                            )
                        }
                    }
                }

                ShareSheetPage.AddParticipant -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(addScrollState)
                            .padding(
                                start = 16.dp,
                                end = 16.dp,
                                top = sheetPadding.calculateTopPadding() + 8.dp,
                                bottom = sheetPadding.calculateBottomPadding() + 24.dp,
                            ),
                    ) {
                        GlasmioGroupedList {
                            GlasmioTextField(
                                value = participantEmailInput,
                                onValueChange = {
                                    participantEmailInput = it
                                    errorMessage = null
                                },
                                placeholder = "name@example.com",
                                showTopSeparator = false,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            )
                        }
                        GlasmioGroupedTableFooter(stringResource(R.string.share_participant_email_hint))
                        if (errorMessage != null) {
                            Text(
                                text = errorMessage.orEmpty(),
                                style = IosTypography.footnote,
                                color = destructiveRed,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    GlasmioAlertDialog(
        visible = showStopConfirm,
        onDismissRequest = { showStopConfirm = false },
        title = stringResource(
            if (shareState.isOwner) R.string.share_stop_confirm_title else R.string.share_leave_confirm_title,
        ),
        message = stringResource(
            if (shareState.isOwner) R.string.share_stop_confirm_message else R.string.share_leave_confirm_message,
        ),
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.action_cancel),
                role = GlasmioAlertButtonRole.Cancel,
                onClick = { showStopConfirm = false },
            ),
            GlasmioAlertButtonSpec(
                label = stringResource(
                    if (shareState.isOwner) R.string.share_stop_sharing else R.string.share_leave_list,
                ),
                role = GlasmioAlertButtonRole.Destructive,
                onClick = {
                    showStopConfirm = false
                    busy = true
                    scope.launch {
                        try {
                            PocketBaseShareApi.stopSharing(context, account, shareState)
                            onDismiss()
                        } catch (e: Exception) {
                            errorMessage = e.message ?: context.getString(R.string.share_action_failed)
                        } finally {
                            busy = false
                        }
                    }
                },
            ),
        ),
    )

    GlasmioAlertDialog(
        visible = pendingRemoveParticipant != null,
        onDismissRequest = { pendingRemoveParticipant = null },
        title = pendingRemoveParticipant?.email.orEmpty(),
        message = stringResource(R.string.share_remove_participant_message),
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.action_cancel),
                role = GlasmioAlertButtonRole.Cancel,
                onClick = { pendingRemoveParticipant = null },
            ),
            GlasmioAlertButtonSpec(
                label = stringResource(R.string.share_remove_participant_action),
                role = GlasmioAlertButtonRole.Destructive,
                onClick = {
                    val target = pendingRemoveParticipant
                    if (target != null) {
                        val updated = shareState.copy(
                            participants = shareState.participants.filterNot {
                                it.email.equals(target.email, ignoreCase = true)
                            },
                        )
                        persistAndSync(updated)
                    }
                    pendingRemoveParticipant = null
                },
            ),
        ),
    )
}

@Composable
private fun EmailAvatarCircle(
    email: String,
    backgroundColor: Color,
) {
    val initials = remember(email) {
        val local = email.substringBefore('@').trim()
        when {
            local.isEmpty() || local == "?" -> "?"
            local.length == 1 -> local.uppercase()
            else -> local.take(2).uppercase()
        }
    }
    Box(
        modifier = Modifier
            .size(36.dp)
            .calendarChip(backgroundColor, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun AccessOptionRow(
    icon: String,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SfIcon(
            systemName = icon,
            contentDescription = null,
            tint = colors.content,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = IosTypography.body,
                fontWeight = FontWeight.Medium,
                color = colors.content,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = IosTypography.footnote,
                color = colors.secondaryContent,
            )
        }
        if (selected) {
            Spacer(Modifier.width(12.dp))
            SfIcon(
                systemName = "checkmark",
                contentDescription = null,
                tint = Color(0xFFD07252),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
internal fun JoinSharedListSheet(
    visible: Boolean,
    account: AccountSession?,
    onDismiss: () -> Unit,
    onJoined: (UserList) -> Unit,
    onImportedTemplate: (ListTemplate) -> Unit = {},
    onOpenAccountSheet: () -> Unit,
) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    var linkInput by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val scrollState = rememberScrollState()
    val blurDistPx = with(density) { 24.dp.toPx() }
    val topBarBlurProgress by remember(scrollState, blurDistPx) {
        derivedStateOf { (scrollState.value / blurDistPx).coerceIn(0f, 1f) }
    }
    val accentBlue = Color(0xFFD07252)

    LaunchedEffect(visible) {
        if (!visible) {
            errorMessage = null
        }
    }

    GlasmioBottomSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        skipPartiallyExpanded = true,
        topBarBlurProgress = topBarBlurProgress,
        showGrabber = false,
        title = stringResource(R.string.share_join_title),
        topBar = {
            GlasmioSheetTopToolbar(
                title = stringResource(R.string.share_join_title),
                collapseProgress = topBarBlurProgress,
                navigation = {
                    GlasmioSheetToolbarButton(
                        onClick = { scope.launch { sheetState.hide() } },
                        enabled = !busy,
                    ) {
                        SfIcon("xmark", stringResource(R.string.action_close), tint = colors.content)
                    }
                },
                actions = {
                    val canSubmit = linkInput.isNotBlank() && !busy
                    ConfirmationIconButton(
                        onClick = {
                            if (linkInput.isBlank() || busy) return@ConfirmationIconButton
                            val isTemplate = PocketBaseTemplateShareApi.isTemplateLink(linkInput)
                            if (!isTemplate && account == null) {
                                onDismiss()
                                onOpenAccountSheet()
                                return@ConfirmationIconButton
                            }
                            busy = true
                            errorMessage = null
                            scope.launch {
                                try {
                                    if (isTemplate) {
                                        val imported = PocketBaseTemplateShareApi.importTemplateByLinkOrToken(
                                            context = context,
                                            rawSession = account,
                                            input = linkInput,
                                        )
                                        onImportedTemplate(imported)
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.share_template_imported),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    } else {
                                        val (joinedList, _) = PocketBaseShareApi.joinByLinkOrToken(
                                            context = context,
                                            rawSession = account!!,
                                            input = linkInput,
                                        )
                                        onJoined(joinedList)
                                    }
                                    linkInput = ""
                                    sheetState.hide()
                                } catch (e: Exception) {
                                    errorMessage = e.message ?: context.getString(R.string.share_action_failed)
                                } finally {
                                    busy = false
                                }
                            }
                        }) {
                        if (busy) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            SfIcon(
                                "checkmark",
                                stringResource(R.string.action_done),
                                tint = Color.White,
                            )
                        }
                    }
                },
            )
        },
    ) {
        val sheetPadding = LocalGlasmioSheetContentPadding.current
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = sheetPadding.calculateTopPadding() + 8.dp,
                    bottom = sheetPadding.calculateBottomPadding() + 24.dp,
                ),
        ) {
            GlasmioGroupedList {
                GlasmioTextField(
                    value = linkInput,
                    onValueChange = {
                        linkInput = it
                        errorMessage = null
                    },
                    placeholder = "https://.../share/...",
                    enabled = !busy,
                    showTopSeparator = false,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
            }
            GlasmioGroupedTableFooter(stringResource(R.string.share_join_hint))
            if (errorMessage != null) {
                Text(
                    text = errorMessage.orEmpty(),
                    style = IosTypography.footnote,
                    color = if (colors.isDark) Color(0xFFFF453A) else Color(0xFFFF3B30),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}
