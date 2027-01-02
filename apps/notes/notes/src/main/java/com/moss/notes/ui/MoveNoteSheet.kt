package com.moss.notes.ui
import com.moss.notes.R
import androidx.compose.ui.res.stringResource

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.moss.notes.data.NoteAccountType
import com.moss.notes.data.NoteFolderModel
import com.moss.notes.data.SampleNotesFixtures
import com.moss.notes.theme.NotesPalette
import com.moss.notes.theme.NotesTheme
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import io.github.neoruaa.glasmio.icons.GlasmioIconProvider
import io.github.neoruaa.glasmio.icons.SfIcon

/**
 * Liquid Glass modal sheet for moving one or more notes to a chosen iCloud or local folder,
 * matching IMG_5116.PNG ("选择文件夹" pinned floating header + collapsible account sections).
 */
@Composable
fun MoveNoteSheet(
    noteCount: Int,
    currentFolderGuid: String?,
    icloudFolders: List<NoteFolderModel>,
    localFolders: List<NoteFolderModel>,
    onSelectFolder: (NoteFolderModel) -> Unit,
    onDismiss: () -> Unit,
    skipEnterAnimation: Boolean = false,
) {
    val colors = GlasmioTheme.colors
    val eligibleICloud = icloudFolders.filter { !it.isSmart && !it.isTrash && !it.isVirtualAll }
    val eligibleLocal = localFolders.filter { !it.isSmart && !it.isTrash && !it.isVirtualAll }

    NotesAnimatedSheet(
        heightFraction = 0.88f,
        onDismiss = onDismiss,
        skipEnterAnimation = skipEnterAnimation,
    ) { dismiss ->
        val scrollState = rememberScrollState()
        val blurDistPx = with(LocalDensity.current) { 24.dp.toPx() }
        val scrollEdgeProgress by remember(scrollState, blurDistPx) {
            derivedStateOf { (scrollState.value / blurDistPx).coerceIn(0f, 1f) }
        }
        GlasmioBackdropHost(
            modifier = Modifier.fillMaxSize(),
            sampledContent = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.groupedBackground),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .scrollEdgeContentFade(
                                progress = { scrollEdgeProgress },
                                headerHeight = 72.dp,
                                headerTop = 0.dp,
                                solidBackgroundColor = colors.groupedBackground,
                            )
                            .verticalScroll(scrollState)
                            .padding(top = 74.dp, bottom = 28.dp, start = 16.dp, end = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                if (noteCount > 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NotesBadgeIcon(
                            systemName = "note.text",
                            backgroundColor = NotesPalette.Yellow,
                            size = 36.dp,
                            cornerRadius = 9.dp,
                            iconSize = 19.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (noteCount > 1) stringResource(R.string.move_notes_title, noteCount) else stringResource(R.string.move_note_title),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.content,
                            )
                            Text(
                                text = stringResource(R.string.list_notes_count, noteCount),
                                fontSize = 13.sp,
                                color = colors.secondaryContent,
                            )
                        }
                    }
                }

                if (eligibleICloud.isNotEmpty()) {
                    MoveFolderSection("iCloud", eligibleICloud, currentFolderGuid, onSelectFolder)
                }
                        if (eligibleLocal.isNotEmpty()) {
                            MoveFolderSection(stringResource(R.string.folder_on_my_iphone), eligibleLocal, currentFolderGuid, onSelectFolder)
                        }
                    }
                }
            },
            overlayContent = {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(72.dp + 30.dp)
                            .progressiveBlurBackdrop(
                                backdrop = LocalGlassBackdrop.current,
                                active = scrollEdgeProgress > 0f,
                                alpha = { scrollEdgeProgress },
                            ),
                    )

                    // Pinned floating top bar (X + 选择文件夹)
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NotesCircularGlassButton(onClick = dismiss, size = 44.dp) {
                            SfIcon("xmark", stringResource(R.string.action_cancel), tint = colors.content, modifier = Modifier.size(20.dp))
                        }
                        Text(
                            text = stringResource(R.string.move_choose_folder),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.content,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.size(44.dp))
                    }
                }
            },
        )
    }
}

@Composable
private fun MoveFolderSection(
    title: String,
    folders: List<NoteFolderModel>,
    currentFolderGuid: String?,
    onSelectFolder: (NoteFolderModel) -> Unit,
) {
    val colors = GlasmioTheme.colors
    var expanded by remember { mutableStateOf(true) }
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 0f else -90f,
        label = "moveSectionChevron",
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { expanded = !expanded }
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                color = colors.content,
                modifier = Modifier.weight(1f),
            )
            SfIcon(
                systemName = "chevron.down",
                contentDescription = if (expanded) stringResource(R.string.action_collapse) else stringResource(R.string.action_expand),
                tint = colors.secondaryContent,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = rotation },
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ContinuousRoundedRectangle(26.dp))
                        .background(colors.elevatedBackground),
                ) {
                    folders.forEachIndexed { index, folder ->
                        val isCurrent = folder.guid == currentFolderGuid
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .clickable(enabled = !isCurrent) { onSelectFolder(folder) }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SfIcon(
                                systemName = "folder",
                                contentDescription = null,
                                tint = if (isCurrent) NotesPalette.DimmedText else NotesPalette.Yellow,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(14.dp))
                            Text(
                                text = folder.localizedTitle(),
                                fontSize = 17.sp,
                                color = if (isCurrent) NotesPalette.DimmedText else colors.content,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (index < folders.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 52.dp),
                                thickness = 0.5.dp,
                                color = colors.separator,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Liquid Glass modal sheet for moving a folder to top-level or inside another eligible folder
 * in the same account, filtering out self and descendants to prevent cycles.
 */
@Composable
fun MoveFolderSheet(
    folder: NoteFolderModel,
    icloudFolders: List<NoteFolderModel>,
    localFolders: List<NoteFolderModel>,
    onSelectParent: (String?) -> Unit,
    onDismiss: () -> Unit,
    skipEnterAnimation: Boolean = false,
) {
    val colors = GlasmioTheme.colors
    val accountFolders = if (folder.account == NoteAccountType.ICLOUD) icloudFolders else localFolders
    val accountTitle = if (folder.account == NoteAccountType.ICLOUD) "iCloud" else stringResource(R.string.folder_on_my_iphone)
    val eligibleTargets = remember(folder, accountFolders) {
        accountFolders.filter { candidate ->
            !candidate.isSmart &&
                !candidate.isTrash &&
                !candidate.isVirtualAll &&
                !candidate.isDefault &&
                !candidate.isRecovered &&
                candidate.guid != folder.guid &&
                !com.moss.notes.data.SmartFilterEngine.wouldCreateFolderCycle(
                    accountFolders,
                    folder.guid,
                    candidate.guid,
                )
        }
    }

    NotesAnimatedSheet(
        heightFraction = 0.88f,
        onDismiss = onDismiss,
        skipEnterAnimation = skipEnterAnimation,
    ) { dismiss ->
        val scrollState = rememberScrollState()
        val blurDistPx = with(LocalDensity.current) { 24.dp.toPx() }
        val scrollEdgeProgress by remember(scrollState, blurDistPx) {
            derivedStateOf { (scrollState.value / blurDistPx).coerceIn(0f, 1f) }
        }
        GlasmioBackdropHost(
            modifier = Modifier.fillMaxSize(),
            sampledContent = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.groupedBackground),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .scrollEdgeContentFade(
                                progress = { scrollEdgeProgress },
                                headerHeight = 72.dp,
                                headerTop = 0.dp,
                                solidBackgroundColor = colors.groupedBackground,
                            )
                            .verticalScroll(scrollState)
                            .padding(top = 74.dp, bottom = 28.dp, start = 16.dp, end = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            NotesBadgeIcon(
                                systemName = if (folder.isSmart) "folder.badge.gearshape" else "folder",
                                backgroundColor = NotesPalette.Yellow,
                                size = 36.dp,
                                cornerRadius = 9.dp,
                                iconSize = 19.dp,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = folder.localizedTitle(),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.content,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stringResource(R.string.list_notes_count, folder.count),
                                    fontSize = 13.sp,
                                    color = colors.secondaryContent,
                                )
                            }
                        }

                        // Account top-level + eligible sub-folder targets
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = accountTitle,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.content,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            )
                            Spacer(Modifier.height(10.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(ContinuousRoundedRectangle(26.dp))
                                    .background(colors.elevatedBackground),
                            ) {
                                val isAlreadyTopLevel = folder.parentGuid == null
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .clickable(enabled = !isAlreadyTopLevel) { onSelectParent(null) }
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    SfIcon(
                                        systemName = if (folder.account == NoteAccountType.ICLOUD) "icloud" else "folder",
                                        contentDescription = null,
                                        tint = if (isAlreadyTopLevel) NotesPalette.DimmedText else NotesPalette.Yellow,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Spacer(Modifier.width(14.dp))
                                    Text(
                                        text = stringResource(R.string.move_folder_top_level, accountTitle),
                                        fontSize = 17.sp,
                                        color = if (isAlreadyTopLevel) NotesPalette.DimmedText else colors.content,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                eligibleTargets.forEach { target ->
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 52.dp),
                                        thickness = 0.5.dp,
                                        color = colors.separator,
                                    )
                                    val isCurrentParent = folder.parentGuid == target.guid
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(54.dp)
                                            .clickable(enabled = !isCurrentParent) { onSelectParent(target.guid) }
                                            .padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        SfIcon(
                                            systemName = "folder",
                                            contentDescription = null,
                                            tint = if (isCurrentParent) NotesPalette.DimmedText else NotesPalette.Yellow,
                                            modifier = Modifier.size(22.dp),
                                        )
                                        Spacer(Modifier.width(14.dp))
                                        Text(
                                            text = target.localizedTitle(),
                                            fontSize = 17.sp,
                                            color = if (isCurrentParent) NotesPalette.DimmedText else colors.content,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            overlayContent = {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(72.dp + 30.dp)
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
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NotesCircularGlassButton(onClick = dismiss, size = 44.dp) {
                            SfIcon("xmark", stringResource(R.string.action_cancel), tint = colors.content, modifier = Modifier.size(20.dp))
                        }
                        Text(
                            text = stringResource(R.string.move_folder_title),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.content,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.size(44.dp))
                    }
                }
            },
        )
    }
}

@Preview(name = "移动备忘录弹窗", widthDp = 440, heightDp = 956, showBackground = true)
@Composable
fun PreviewMoveNoteSheet() {
    NotesTheme(darkTheme = false) {
        GlasmioIconProvider(resolver = NotesIconResolver) {
            GlasmioBackdropHost(
                modifier = Modifier.fillMaxSize(),
                sampledContent = { Box(Modifier.fillMaxSize().background(NotesPalette.GroupedBackground)) },
                overlayContent = {
                    MoveNoteSheet(
                        noteCount = 3,
                        currentFolderGuid = SampleNotesFixtures.folders[1].guid,
                        icloudFolders = SampleNotesFixtures.folders.filter { it.account == NoteAccountType.ICLOUD },
                        localFolders = SampleNotesFixtures.folders.filter { it.account == NoteAccountType.LOCAL },
                        onSelectFolder = {},
                        onDismiss = {},
                        skipEnterAnimation = true,
                    )
                },
            )
        }
    }
}
