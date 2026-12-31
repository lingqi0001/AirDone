package com.todo.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import com.kyant.capsule.ContinuousRoundedRectangle
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.scaffold.navigation.GlasmioNavDisplay
import io.github.neoruaa.glasmio.scaffold.navigation.GlasmioNavHeaderMotion
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdge
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioSectionTitle
import io.github.neoruaa.glasmio.ui.GlasmioSheetToolbarButton
import io.github.neoruaa.glasmio.ui.GlasmioSheetTopToolbar
import io.github.neoruaa.glasmio.ui.GlasmioTextField
import io.github.neoruaa.glasmio.ui.glasmioGroupedListBackground
import io.github.neoruaa.glasmio.ui.rememberGlasmioSheetState

@Composable
internal fun NewGroupSheet(
    visible: Boolean,
    availableLists: List<UserList>,
    editingGroup: UserList? = null,
    initialIncludedListIds: List<String> = emptyList(),
    onDismissRequest: () -> Unit,
    onConfirm: (groupName: String, includedListIds: List<String>) -> Unit,
) {
    val colors = LocalGlassColors.current
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    val topBarBlurProgress = rememberGlasmioHeaderScrollEdge(listState)

    val backStack = remember { mutableStateListOf("new-group") }
    val motion = remember { GlasmioNavHeaderMotion(backStack.last()) }

    var groupName by remember { mutableStateOf("") }
    val includedIds = remember { mutableStateListOf<String>() }

    LaunchedEffect(visible, editingGroup, initialIncludedListIds) {
        if (visible && editingGroup != null) {
            backStack.clear()
            backStack.add("new-group")
            groupName = editingGroup.name
            includedIds.clear()
            includedIds.addAll(
                availableLists.filter { !it.isGroup && it.parentGroupId == editingGroup.id }.map { it.id }
            )
        } else if (visible) {
            includedIds.clear()
            includedIds.addAll(initialIncludedListIds)
        } else {
            backStack.clear()
            backStack.add("new-group")
            groupName = ""
            includedIds.clear()
        }
    }

    val currentRoute = backStack.lastOrNull() ?: "new-group"
    val isIncludePage = currentRoute == "include"
    val canConfirm = groupName.isNotBlank()
    var discardOpen by remember { mutableStateOf(false) }
    val initialIds = if (editingGroup != null) availableLists.filter { !it.isGroup && it.parentGroupId == editingGroup.id }.map { it.id } else initialIncludedListIds
    val hasChanges = groupName != (editingGroup?.name ?: "") || includedIds.toSet() != initialIds.toSet()
    LaunchedEffect(visible) { if (!visible) discardOpen = false }
    val mainTitle = stringResource(if (editingGroup != null) R.string.group_info_title else R.string.action_new_group)

    BackHandler(enabled = visible && isIncludePage) {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }

    GlasmioBottomSheet(
        visible = visible,
        onDismissRequest = onDismissRequest,
        onDismissAttempt = if (hasChanges) ({ discardOpen = true }) else null,
        sheetState = sheetState,
        title = if (isIncludePage) stringResource(R.string.group_include) else mainTitle,
        topBarBlurProgress = topBarBlurProgress,
        showGrabber = false,
        topBar = {
            val closeDesc = stringResource(R.string.action_close)
            val backDesc = stringResource(R.string.action_back)
            GlasmioSheetTopToolbar(
                title = when {
                    isIncludePage -> stringResource(R.string.group_include)
                    editingGroup != null -> ""
                    else -> mainTitle
                },
                navigation = {
                    if (isIncludePage) {
                        GlasmioSheetToolbarButton(
                            onClick = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                        ) {
                            SfIcon(SfSymbol.ChevronBack, backDesc, mirrored = true)
                        }
                    } else {
                        DiscardChangesNavigation(hasChanges, discardOpen, { discardOpen = it }, onDismissRequest)
                    }
                },
                actions = {
                    if (!isIncludePage) {
                        ConfirmationIconButton(
                            onClick = {
                                if (canConfirm) {
                                    onConfirm(groupName.trim(), includedIds.toList())
                                }
                            },
                            enabled = canConfirm) {
                            SfIcon(
                                systemName = "checkmark",
                                contentDescription = null,
                                tint = Color.White,
                            )
                        }
                    }
                },
            )
        },
    ) {
        val contentPadding = PaddingValues(top = 0.dp)
        GlasmioNavDisplay(
            backStack = backStack,
            motion = motion,
            modifier = Modifier.fillMaxSize(),
            onBack = {
                if (backStack.size > 1) {
                    backStack.removeAt(backStack.lastIndex)
                } else {
                    onDismissRequest()
                }
            },
            entryProvider = { route: String ->
                NavEntry(key = route, contentKey = route) {
                    // Each navigation entry carries its own opaque backplate. It moves
                    // with the page, covering the outgoing title/include form during push.
                    Box(Modifier.fillMaxSize()
                        .background(LocalGlassColors.current.groupedBackground.copy(alpha = 1f))) {
                    if (route == "new-group") {
                        NewGroupMainPage(
                            contentPadding = contentPadding,
                            title = mainTitle.takeIf { editingGroup != null },
                            groupName = groupName,
                            onGroupNameChange = { groupName = it },
                            includedCount = includedIds.size,
                            onOpenInclude = {
                                if (backStack.lastOrNull() != "include") {
                                    backStack.add("include")
                                }
                            },
                        )
                    } else {
                        NewGroupIncludePage(
                            contentPadding = contentPadding,
                            availableLists = availableLists,
                            includedIds = includedIds,
                            onAddList = { id ->
                                if (id !in includedIds) includedIds.add(id)
                            },
                            onRemoveList = { id ->
                                includedIds.remove(id)
                            },
                        )
                    }
                    }
                }
            },
        )
    }
}

@Composable
private fun NewGroupMainPage(
    contentPadding: PaddingValues,
    title: String?,
    groupName: String,
    onGroupNameChange: (String) -> Unit,
    includedCount: Int,
    onOpenInclude: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val groupShape = remember { ContinuousRoundedRectangle(26.dp) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .padding(horizontal = 20.dp),
    ) {
        if (title == null) {
            Spacer(Modifier.height(108.dp))
        } else {
            Box(
                modifier = Modifier.fillMaxWidth().height(108.dp)
                    .padding(start = 20.dp, bottom = 10.dp),
                contentAlignment = Alignment.BottomStart,
            ) {
                Text(title, style = IosTypography.headline, color = colors.content)
            }
        }

        GlasmioGroupedList(
            modifier = Modifier
                .fillMaxWidth()
                .cardClip(groupShape)
                .glasmioGroupedListBackground(groupShape),
            framed = false,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                GlasmioTextField(
                    value = groupName,
                    onValueChange = onGroupNameChange,
                    placeholder = stringResource(R.string.group_untitled),
                    showTopSeparator = false,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                )
            }

            GlasmioListRow(
                title = stringResource(R.string.group_include),
                trailing = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (includedCount > 0) {
                            Text(
                                text = includedCount.toString(),
                                style = IosTypography.body,
                                color = colors.secondaryContent,
                            )
                        }
                        SfIcon(
                            systemName = "chevron.forward",
                            contentDescription = null,
                            tint = colors.tertiaryContent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                },
                onClick = onOpenInclude,
                showTopSeparator = true,
            )
        }
    }
}

@Composable
private fun NewGroupIncludePage(
    contentPadding: PaddingValues,
    availableLists: List<UserList>,
    includedIds: List<String>,
    onAddList: (String) -> Unit,
    onRemoveList: (String) -> Unit,
) {
    val groupShape = remember { ContinuousRoundedRectangle(26.dp) }
    val includedLists = remember(availableLists, includedIds.toList()) {
        availableLists.filter { !it.isGroup && it.id in includedIds }
    }
    val moreLists = remember(availableLists, includedIds.toList()) {
        availableLists.filter { !it.isGroup && it.id !in includedIds }
    }
    var lastIncludedLists by remember { mutableStateOf(emptyList<UserList>()) }
    var lastMoreLists by remember { mutableStateOf(emptyList<UserList>()) }
    androidx.compose.runtime.SideEffect {
        if (includedLists.isNotEmpty()) lastIncludedLists = includedLists
        if (moreLists.isNotEmpty()) lastMoreLists = moreLists
    }
    val springSpec = remember {
        spring<androidx.compose.ui.unit.IntSize>(
            dampingRatio = 0.75f,
            stiffness = 228.125102f,
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize(),
        flingBehavior = rememberIosFlingBehavior(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 76.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
    ) {
        item(key = "included-section") {
          AnimatedVisibility(
              visible = includedLists.isNotEmpty(),
              enter = expandVertically() + fadeIn(),
              exit = shrinkVertically() + fadeOut(),
          ) {
            Column {
                GlasmioSectionTitle(
                    title = stringResource(R.string.group_included),
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                GlasmioGroupedList(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .cardClip(groupShape)
                        .glasmioGroupedListBackground(groupShape)
                        .animateContentSize(animationSpec = springSpec),
                    framed = false,
                ) {
                    (includedLists.ifEmpty { lastIncludedLists }).forEachIndexed { index, item ->
                        GlasmioListRow(
                            title = item.name,
                            leading = {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .calendarChip(Color(0xFFFF3B30), CircleShape)
                                        .clickable { onRemoveList(item.id) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    SfIcon(
                                        systemName = "minus",
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                            },
                            onClick = { onRemoveList(item.id) },
                            showTopSeparator = index > 0,
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
          }
        }

        item(key = "more-lists-section") {
          AnimatedVisibility(
              visible = moreLists.isNotEmpty(),
              modifier = Modifier.animateItem(),
              enter = expandVertically() + fadeIn(),
              exit = shrinkVertically() + fadeOut(),
          ) {
            Column {
            GlasmioSectionTitle(
                title = stringResource(R.string.group_more_lists),
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            GlasmioGroupedList(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .cardClip(groupShape)
                    .glasmioGroupedListBackground(groupShape)
                    .animateContentSize(animationSpec = springSpec),
                framed = false,
            ) {
                (moreLists.ifEmpty { lastMoreLists }).forEachIndexed { index, item ->
                    GlasmioListRow(
                        title = item.name,
                        leading = {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .calendarChip(Color(0xFF34C759), CircleShape)
                                    .clickable { onAddList(item.id) },
                                contentAlignment = Alignment.Center,
                            ) {
                                SfIcon(
                                    systemName = "plus",
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        },
                        onClick = { onAddList(item.id) },
                        showTopSeparator = index > 0,
                    )
                }
            }
            }
          }
        }
    }
}
