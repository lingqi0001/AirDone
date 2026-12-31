package com.todo.app

import androidx.compose.ui.draw.drawBehind
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.zIndex
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.glassBackdropSource
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCombinedBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonLayout
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioEditableText
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioSectionTitle
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import io.github.neoruaa.glasmio.ui.LocalGlasmioSheetContentPadding
import io.github.neoruaa.glasmio.ui.glasmioGroupedListBackground
import io.github.neoruaa.glasmio.ui.glasmioGroupedListSeparator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

internal fun copyImageToAppStorage(context: Context, uri: Uri): String? = runCatching {
    val dir = File(context.filesDir, "reminder_images").apply { mkdirs() }
    val mime = context.contentResolver.getType(uri)?.lowercase()
    val ext = when {
        mime == "image/png" -> "png"
        mime == "image/webp" -> "webp"
        mime == "image/heic" || mime == "image/heif" -> "heic"
        mime == "image/gif" -> "gif"
        else -> "jpg"
    }
    val dest = File(dir, "img_${System.currentTimeMillis()}_${uri.lastPathSegment?.hashCode() ?: 0}.$ext")
    context.contentResolver.openInputStream(uri)?.use { input ->
        FileOutputStream(dest).use { output ->
            input.copyTo(output)
        }
    } ?: return null
    dest.absolutePath
}.getOrNull()

internal fun saveCapturedBitmapToAppStorage(context: Context, bitmap: android.graphics.Bitmap): String? = runCatching {
    val dir = File(context.filesDir, "reminder_images").apply { mkdirs() }
    val dest = File(dir, "cam_${System.currentTimeMillis()}.jpg")
    FileOutputStream(dest).use { output ->
        bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, output)
    }
    dest.absolutePath
}.getOrNull()

private object ReminderImageCache {
    private val cache = object : android.util.LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            (value.width.toLong() * value.height.toLong() * 4L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }
    fun get(key: String): ImageBitmap? = cache.get(key)
    fun put(key: String, image: ImageBitmap) { cache.put(key, image) }
}

@Composable
internal fun rememberReminderImageBitmap(pathOrUri: String, maxSizePx: Int = 360): ImageBitmap? {
    val context = LocalContext.current
    val file = remember(pathOrUri) { File(pathOrUri) }
    val cacheKey = remember(pathOrUri, maxSizePx) {
        pathOrUri + "|" + maxSizePx + "|" + if (file.isFile) "${file.lastModified()}:${file.length()}" else "uri"
    }
    val state by androidx.compose.runtime.key(cacheKey) {
        produceState<ImageBitmap?>(initialValue = ReminderImageCache.get(cacheKey), cacheKey) {
        if (value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                val file = File(pathOrUri)
                if (file.exists()) {
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                    var sample = 1
                    val maxDim = maxOf(opts.outWidth, opts.outHeight)
                    while (maxDim / sample > maxSizePx) sample *= 2
                    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                    BitmapFactory.decodeFile(file.absolutePath, decodeOpts)?.asImageBitmap()
                } else {
                    val parsed = Uri.parse(pathOrUri)
                    context.contentResolver.openInputStream(parsed)?.use { s ->
                        BitmapFactory.decodeStream(s, null, opts)
                    }
                    var sample = 1
                    val maxDim = maxOf(opts.outWidth, opts.outHeight)
                    while (maxDim / sample > maxSizePx) sample *= 2
                    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                    context.contentResolver.openInputStream(parsed)?.use { s ->
                        BitmapFactory.decodeStream(s, null, decodeOpts)?.asImageBitmap()
                    }
                }
            }.getOrNull()?.also { ReminderImageCache.put(cacheKey, it) }
        }
        }
    }
    return state
}

@Composable
internal fun EarlyReminderRow(
    earlyMinutes: Int?,
    onSelectMinutes: (Int?) -> Unit,
    showTopSeparator: Boolean,
) {
    val colors = LocalGlassColors.current
    val secondaryText = NewReminderPalette.secondaryText()
    val separatorColor = NewReminderPalette.separatorColor()
    val isZh = Locale.getDefault().language == "zh"
    var menuExpanded by remember { mutableStateOf(false) }
    val anchorState = rememberGlasmioMenuAnchorState()
    val options = remember { earlyReminderOptions() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .glasmioGroupedListSeparator(separatorColor, visible = showTopSeparator, horizontalInset = 52.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { menuExpanded = true }
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ReminderBellIcon(tint = secondaryText, size = 20.dp)
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.label_early_reminder),
            fontSize = 17.sp,
            color = colors.content,
            modifier = Modifier.weight(1f),
        )
        Box {
            Row(
                modifier = Modifier
                    .glasmioMenuAnchor(anchorState, onOpenMenu = { menuExpanded = true })
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = earlyReminderLabel(earlyMinutes, isZh),
                    fontSize = 17.sp,
                    color = secondaryText,
                )
                ReminderUpDownChevronIcon(tint = secondaryText, size = 14.dp)
            }
            GlasmioMenu(
                expanded = menuExpanded,
                onExpandedChange = { menuExpanded = it },
                itemCount = options.size.coerceAtMost(8),
                backdrop = LocalBlurBackdrop.current,
                menuAnchorState = anchorState,
                externalAnchorBounds = anchorState.bounds,
                morphFromAnchor = true,
                expandFromAnchor = Alignment.End,
                menuWidth = 224.dp,
                anchor = {},
            ) { childBackdrop, close ->
                options.forEach { mins ->
                    GlasmioMenuItem(
                        title = earlyReminderLabel(mins, isZh),
                        systemName = if (mins == earlyMinutes) "checkmark" else null,
                        backdrop = childBackdrop,
                        onClick = {
                            onSelectMinutes(mins)
                            close()
                        },
                    )
                }
            }
        }
    }
}

internal val LocalSubtaskDetails = staticCompositionLocalOf { false }

@Composable
internal fun OrganizationSection(
    draft: NewReminderDraft,
    targetList: UserList?,
    onOpenList: () -> Unit,
    onOpenSection: () -> Unit,
    onOpenTags: () -> Unit,
    onOpenSubtasks: () -> Unit,
    cardShape: ContinuousRoundedRectangle,
) {
    val colors = LocalGlassColors.current
    val secondaryText = NewReminderPalette.secondaryText()
    val separatorColor = NewReminderPalette.separatorColor()
    val listColor = targetList?.color ?: Color(0xFFFF9500)
    val listIcon = targetList?.icon ?: "list.bullet"
    val sectionName = targetList?.sections?.firstOrNull { it.id == draft.sectionId }?.title
        ?: stringResource(R.string.section_others)
    val tagsSummary = if (draft.tags.isEmpty()) "" else draft.tags.joinToString(" ") { "#$it" }

    GlasmioSectionTitle(
        title = stringResource(R.string.section_organization),
        modifier = Modifier.padding(horizontal = 0.dp),
    )

    GlasmioGroupedList(
        modifier = Modifier
            .fillMaxWidth()
            .cardClip(cardShape)
            .glasmioGroupedListBackground(cardShape),
        framed = false,
    ) {
        // List
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onOpenList,
                )
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .calendarChip(listColor, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                SfIcon(listIcon, null, tint = Color.White, size = 15.dp)
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.label_list),
                fontSize = 17.sp,
                color = colors.content,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = targetList?.name ?: stringResource(R.string.app_name),
                fontSize = 17.sp,
                color = secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(6.dp))
            ReminderChevronIcon(tint = secondaryText.copy(alpha = 0.7f), size = 14.dp)
        }

        // Section
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .glasmioGroupedListSeparator(separatorColor, visible = true, horizontalInset = 52.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onOpenSection,
                )
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReminderSectionIcon(tint = secondaryText, size = 20.dp)
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.label_section),
                fontSize = 17.sp,
                color = colors.content,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = sectionName,
                fontSize = 17.sp,
                color = secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(6.dp))
            ReminderChevronIcon(tint = secondaryText.copy(alpha = 0.7f), size = 14.dp)
        }

        // Tags
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .glasmioGroupedListSeparator(separatorColor, visible = true, horizontalInset = 52.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onOpenTags,
                )
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReminderHashTagIcon(tint = secondaryText, size = 20.dp)
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.label_tags),
                fontSize = 17.sp,
                color = colors.content,
                modifier = Modifier.weight(1f),
            )
            if (tagsSummary.isNotEmpty()) {
                Text(
                    text = tagsSummary,
                    fontSize = 16.sp,
                    color = secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 6.dp),
                )
            }
            ReminderChevronIcon(tint = secondaryText.copy(alpha = 0.7f), size = 14.dp)
        }

        // Subtasks
        if (!LocalSubtaskDetails.current) Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .glasmioGroupedListSeparator(separatorColor, visible = true, horizontalInset = 52.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onOpenSubtasks,
                )
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReminderSubtasksIcon(tint = secondaryText, size = 20.dp)
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.label_subtasks),
                fontSize = 17.sp,
                color = colors.content,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = draft.subtasks.size.toString(),
                fontSize = 17.sp,
                color = secondaryText,
            )
            Spacer(Modifier.width(6.dp))
            ReminderChevronIcon(tint = secondaryText.copy(alpha = 0.7f), size = 14.dp)
        }
    }
}

@Composable
internal fun FlagAndPriorityCard(
    flagged: Boolean,
    priority: Int,
    onFlaggedChange: (Boolean) -> Unit,
    onPriorityChange: (Int) -> Unit,
    cardShape: ContinuousRoundedRectangle,
) {
    val colors = LocalGlassColors.current
    val secondaryText = NewReminderPalette.secondaryText()
    val separatorColor = NewReminderPalette.separatorColor()
    var priorityMenuExpanded by remember { mutableStateOf(false) }
    val priorityAnchor = rememberGlasmioMenuAnchorState()

    val priorityOptions = listOf(
        0 to stringResource(R.string.priority_none),
        1 to stringResource(R.string.priority_low),
        2 to stringResource(R.string.priority_medium),
        3 to stringResource(R.string.priority_high),
    )
    val currentPriorityLabel = priorityOptions.firstOrNull { it.first == priority }?.second
        ?: stringResource(R.string.priority_none)

    val cardBackdrop = rememberLayerBackdrop()
    val switchBackdrop = rememberCombinedBackdrop(LocalGlassBackdrop.current, cardBackdrop)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .cardClip(cardShape),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .glassBackdropSource(cardBackdrop)
                .glasmioGroupedListBackground(cardShape),
        )
        CompositionLocalProvider(LocalGlassBackdrop provides switchBackdrop) {
            GlasmioGroupedList(
                modifier = Modifier.fillMaxWidth(),
                framed = false,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReminderFlagOutlineIcon(tint = secondaryText, size = 20.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.smart_list_flagged),
                        fontSize = 17.sp,
                        color = colors.content,
                        modifier = Modifier.weight(1f),
                    )
                    GlasmioSwitch(
                        checked = flagged,
                        onCheckedChange = onFlaggedChange,
                        backdrop = switchBackdrop,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .glasmioGroupedListSeparator(separatorColor, visible = true, horizontalInset = 52.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { priorityMenuExpanded = true }
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReminderPriorityBangIcon(tint = secondaryText, size = 20.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.label_priority),
                        fontSize = 17.sp,
                        color = colors.content,
                        modifier = Modifier.weight(1f),
                    )
                    Box {
                        Row(
                            modifier = Modifier
                                .glasmioMenuAnchor(priorityAnchor, onOpenMenu = { priorityMenuExpanded = true })
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = currentPriorityLabel,
                                fontSize = 17.sp,
                                color = secondaryText,
                            )
                            ReminderUpDownChevronIcon(tint = secondaryText, size = 14.dp)
                        }
                        GlasmioMenu(
                            expanded = priorityMenuExpanded,
                            onExpandedChange = { priorityMenuExpanded = it },
                            itemCount = priorityOptions.size,
                            backdrop = LocalBlurBackdrop.current,
                            menuAnchorState = priorityAnchor,
                            externalAnchorBounds = priorityAnchor.bounds,
                            morphFromAnchor = true,
                            expandFromAnchor = Alignment.End,
                            menuWidth = 176.dp,
                            anchor = {},
                        ) { childBackdrop, close ->
                            priorityOptions.forEach { (lvl, label) ->
                                GlasmioMenuItem(
                                    title = label,
                                    systemName = if (lvl == priority) "checkmark" else null,
                                    backdrop = childBackdrop,
                                    onClick = {
                                        onPriorityChange(lvl)
                                        close()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlacesAndPeopleSection(
    draft: NewReminderDraft,
    onUpdateDraft: (NewReminderDraft) -> Unit,
    onOpenContacts: () -> Unit,
    cardShape: ContinuousRoundedRectangle,
) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val accentBlue = NewReminderPalette.accentBlue()
    val secondaryText = NewReminderPalette.secondaryText()
    val placeholderText = NewReminderPalette.placeholderText()
    val separatorColor = NewReminderPalette.separatorColor()
    val isZh = Locale.getDefault().language == "zh"
    val layoutSpring = remember { spring<androidx.compose.ui.unit.IntSize>(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5),
    ) { uris ->
        if (uris.isNotEmpty()) {
            val saved = uris.mapNotNull { copyImageToAppStorage(context, it) }
            if (saved.isNotEmpty()) {
                onUpdateDraft(draft.copy(imageUris = (draft.imageUris + saved).distinct()))
            }
        }
    }

    GlasmioSectionTitle(
        title = stringResource(R.string.section_places_people),
        modifier = Modifier.padding(horizontal = 0.dp),
    )

    LocationCard(
        locationEnabled = draft.locationEnabled,
        locationPreset = draft.locationPreset,
        locationName = draft.locationName,
        locationTrigger = draft.locationTrigger,
        cardShape = cardShape,
        onPlaceSelected = { place -> onUpdateDraft(draft.withCustomPlace(place)) },
        onUpdate = { enabled, preset, name, trigger ->
            onUpdateDraft(
                draft.copy(
                    locationEnabled = enabled,
                    locationPreset = preset,
                    locationName = name,
                    locationTrigger = trigger,
                ),
            )
        },
    )

    Spacer(Modifier.height(12.dp))

    WhenMessagingCard(
        whenMessagingEnabled = draft.whenMessagingEnabled,
        messagingContactName = draft.messagingContactName,
        cardShape = cardShape,
        onToggle = { enabled -> onUpdateDraft(draft.copy(whenMessagingEnabled = enabled)) },
        onOpenContacts = onOpenContacts,
    )

    Text(
        text = stringResource(R.string.when_messaging_footer),
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = secondaryText,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp),
    )

    // 3. Add Image... card
    GlasmioGroupedList(
        modifier = Modifier
            .fillMaxWidth()
            .cardClip(cardShape)
            .glasmioGroupedListBackground(cardShape)
            .animateContentSize(animationSpec = layoutSpring),
        framed = false,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                }
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReminderPhotoIcon(tint = secondaryText, size = 20.dp)
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.label_add_image),
                fontSize = 17.sp,
                color = colors.content,
            )
        }

        if (draft.imageUris.isNotEmpty()) {
            var detailPreview by remember { mutableStateOf<String?>(null) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .glasmioGroupedListSeparator(separatorColor, visible = true, horizontalInset = 20.dp)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                draft.imageUris.forEach { path ->
                    val bmp = rememberReminderImageBitmap(path, maxSizePx = 280)
                    Box(
                        modifier = Modifier
                            .size(width = 44.dp, height = 34.dp)
                            .clip(ContinuousRoundedRectangle(9.dp))
                            .background(secondaryText.copy(alpha = 0.2f))
                            .clickable(interactionSource = null, indication = null) { detailPreview = path },
                    ) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(20.dp)
                                .calendarChip(Color.Black.copy(alpha = 0.65f), CircleShape)
                                .clickable(interactionSource = null, indication = null) {
                                    onUpdateDraft(draft.copy(imageUris = draft.imageUris - path))
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            ReminderXmarkIcon(tint = Color.White, size = 10.dp)
                        }
                    }
                }
            }
            detailPreview?.let { path -> ReminderImagePreview(path) { detailPreview = null } }
        }
    }
}

@Composable
internal fun SectionSelectionPage(
    sections: List<ListSection>,
    selectedSectionId: String?,
    onSelectSection: (String?) -> Unit,
    scrollState: ScrollState = rememberScrollState(),
) {
    val colors = LocalGlassColors.current
    val accentBlue = NewReminderPalette.accentBlue()
    val separatorColor = NewReminderPalette.separatorColor()
    val safePadding = LocalGlasmioSheetContentPadding.current
    val cardShape = remember { ContinuousRoundedRectangle(26.dp) }
    val choices: List<Pair<String?, String>> =
        listOf(null to stringResource(R.string.section_others)) + sections.map { it.id to it.title }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(
                start = 20.dp,
                end = 20.dp,
                top = safePadding.calculateTopPadding() + 12.dp,
                bottom = safePadding.calculateBottomPadding() + 24.dp,
            ),
    ) {
        GlasmioGroupedList(
            modifier = Modifier
                .fillMaxWidth()
                .cardClip(cardShape)
                .glasmioGroupedListBackground(cardShape),
            framed = false,
        ) {
            choices.forEachIndexed { index, (secId, title) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .glasmioGroupedListSeparator(separatorColor, visible = index > 0, horizontalInset = 20.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelectSection(secId) }
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        fontSize = 17.sp,
                        color = colors.content,
                        modifier = Modifier.weight(1f),
                    )
                    if (selectedSectionId == secId) {
                        ReminderCheckmarkIcon(tint = accentBlue, size = 18.dp)
                    }
                }
            }
        }
    }
}

internal val LocalTagRenameHandler = staticCompositionLocalOf<((tag: String, onRenamed: (String) -> Unit) -> Unit)?> { null }

internal fun mergePendingTag(tags: List<String>, pendingText: String): List<String> {
    val cleaned = pendingText.trim().removePrefix("#").trim()
    if (cleaned.isEmpty()) return tags
    return if (tags.any { it.equals(cleaned, ignoreCase = true) }) tags else tags + cleaned
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun TagsEditorPage(
    tags: List<String>,
    allExistingTags: List<String>,
    onUpdateTags: (List<String>) -> Unit,
    scrollState: ScrollState = rememberScrollState(),
    pendingInput: TextFieldValue? = null,
    onPendingInputChange: ((TextFieldValue) -> Unit)? = null,
) {
    val colors = LocalGlassColors.current
    val accentBlue = NewReminderPalette.accentBlue()
    val secondaryText = NewReminderPalette.secondaryText()
    val placeholderText = NewReminderPalette.placeholderText()
    val separatorColor = NewReminderPalette.separatorColor()
    val safePadding = LocalGlasmioSheetContentPadding.current
    val cardShape = remember { ContinuousRoundedRectangle(26.dp) }
    var internalTagField by remember { mutableStateOf(TextFieldValue()) }
    val newTagField = pendingInput ?: internalTagField
    val setNewTagField: (TextFieldValue) -> Unit = { next ->
        if (onPendingInputChange != null) onPendingInputChange(next)
        else internalTagField = next
    }
    val renameHandler = LocalTagRenameHandler.current

    fun addCurrentTag() {
        val next = mergePendingTag(tags, newTagField.text)
        if (next != tags) {
            onUpdateTags(next)
        }
        setNewTagField(TextFieldValue())
    }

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
        GlasmioGroupedList(
            modifier = Modifier
                .fillMaxWidth()
                .cardClip(cardShape)
                .glasmioGroupedListBackground(cardShape),
            framed = false,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReminderHashTagIcon(tint = accentBlue, size = 18.dp)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (newTagField.text.isEmpty()) {
                        Text(
                            text = stringResource(R.string.hint_add_tag),
                            fontSize = 17.sp,
                            color = placeholderText,
                        )
                    }
                    GlasmioEditableText(
                        value = newTagField,
                        onValueChange = setNewTagField,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 17.sp, color = colors.content),
                        cursorBrush = SolidColor(accentBlue),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { addCurrentTag() }),
                    )
                }
                if (newTagField.text.isNotBlank()) {
                    Text(
                        text = "+",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Medium,
                        color = accentBlue,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(interactionSource = null, indication = null) { addCurrentTag() }
                            .padding(horizontal = 8.dp),
                    )
                }
            }

            if (tags.isNotEmpty() || allExistingTags.isNotEmpty()) {
                val combined = (tags + allExistingTags).distinctBy { it.lowercase() }
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glasmioGroupedListSeparator(separatorColor, visible = true, horizontalInset = 20.dp)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    combined.forEach { tag ->
                        val active = tags.any { it.equals(tag, ignoreCase = true) }
                        Box(
                            modifier = Modifier
                                .calendarChip(if (active) accentBlue
                                    else secondaryText.copy(alpha = 0.22f), Capsule())
                                .combinedClickable(
                                    interactionSource = null,
                                    indication = null,
                                    onClick = {
                                        onUpdateTags(
                                            if (active) tags.filterNot { it.equals(tag, ignoreCase = true) }
                                            else tags + tag,
                                        )
                                    },
                                    onLongClick = renameHandler?.let { handler ->
                                        {
                                            handler(tag) { renamed ->
                                                onUpdateTags(
                                                    tags.map {
                                                        if (it.equals(tag, ignoreCase = true)) renamed else it
                                                    }.distinctBy { it.lowercase() },
                                                )
                                            }
                                        }
                                    },
                                )
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = "#$tag",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (active) Color.White else colors.content,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SubtasksEditorPage(
    subtasks: List<ReminderSubtask>,
    onUpdateSubtasks: (List<ReminderSubtask>) -> Unit,
    scrollState: ScrollState = rememberScrollState(),
) {
    val colors = LocalGlassColors.current
    val accentBlue = NewReminderPalette.accentBlue()
    val secondaryText = NewReminderPalette.secondaryText()
    val placeholderText = NewReminderPalette.placeholderText()
    val separatorColor = NewReminderPalette.separatorColor()
    val safePadding = LocalGlasmioSheetContentPadding.current
    val cardShape = remember { ContinuousRoundedRectangle(26.dp) }
    var newTitleField by remember { mutableStateOf(TextFieldValue()) }

    fun addSubtask() {
        val cleaned = newTitleField.text.trim()
        if (cleaned.isNotEmpty()) {
            onUpdateSubtasks(subtasks + ReminderSubtask(title = cleaned))
            newTitleField = TextFieldValue()
        }
    }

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
        GlasmioGroupedList(
            modifier = Modifier
                .fillMaxWidth()
                .cardClip(cardShape)
                .glasmioGroupedListBackground(cardShape),
            framed = false,
        ) {
            subtasks.forEachIndexed { index, sub ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .glasmioGroupedListSeparator(separatorColor, visible = index > 0, horizontalInset = 20.dp)
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .calendarChip(if (sub.completed) accentBlue else secondaryText.copy(alpha = 0.35f), CircleShape)
                            .clickable(interactionSource = null, indication = null) {
                                onUpdateSubtasks(
                                    subtasks.map {
                                        if (it.id == sub.id) it.copy(completed = !it.completed) else it
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (sub.completed) {
                            ReminderCheckmarkIcon(tint = Color.White, size = 12.dp)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = sub.title,
                        fontSize = 17.sp,
                        color = if (sub.completed) secondaryText else colors.content,
                        modifier = Modifier.weight(1f),
                    )
                    ReminderXmarkIcon(
                        tint = secondaryText,
                        size = 14.dp,
                        modifier = Modifier
                            .clickable(interactionSource = null, indication = null) { onUpdateSubtasks(subtasks.filterNot { it.id == sub.id }) }
                            .padding(4.dp),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .glasmioGroupedListSeparator(separatorColor, visible = subtasks.isNotEmpty(), horizontalInset = 20.dp)
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    if (newTitleField.text.isEmpty()) {
                        Text(
                            text = stringResource(R.string.hint_add_subtask),
                            fontSize = 17.sp,
                            color = placeholderText,
                        )
                    }
                    GlasmioEditableText(
                        value = newTitleField,
                        onValueChange = { newTitleField = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 17.sp, color = colors.content),
                        cursorBrush = SolidColor(accentBlue),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { addSubtask() }),
                    )
                }
                if (newTitleField.text.isNotBlank()) {
                    Text(
                        text = "+",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Medium,
                        color = accentBlue,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(interactionSource = null, indication = null) { addSubtask() }
                            .padding(horizontal = 8.dp),
                    )
                }
            }
        }
    }
}

private data class DeviceContactItem(
    val id: String,
    val name: String,
    val initials: String,
    val sectionLetter: Char,
)

private fun queryDeviceContacts(context: Context): List<DeviceContactItem> = runCatching {
    val result = mutableListOf<DeviceContactItem>()
    val seen = mutableSetOf<String>()
    context.contentResolver.query(
        ContactsContract.Contacts.CONTENT_URI,
        arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY),
        null,
        null,
        "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} ASC",
    )?.use { cursor ->
        val idCol = cursor.getColumnIndex(ContactsContract.Contacts._ID)
        val nameCol = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
        while (cursor.moveToNext()) {
            val id = if (idCol >= 0) cursor.getString(idCol).orEmpty() else ""
            val name = if (nameCol >= 0) cursor.getString(nameCol)?.trim().orEmpty() else ""
            if (name.isNotEmpty() && seen.add(name)) {
                val parts = name.split(' ').filter { it.isNotEmpty() }
                val initials = when {
                    parts.size >= 2 -> "${parts.first().first().uppercaseChar()}${parts.last().first().uppercaseChar()}"
                    else -> name.take(1).uppercase()
                }
                val first = name.first().uppercaseChar()
                val section = if (first in 'A'..'Z') first else '#'
                result += DeviceContactItem(id.ifEmpty { name }, name, initials, section)
            }
        }
    }
    result
}.getOrDefault(emptyList())

@Composable
internal fun ContactsSelectionPage(
    selectedContactName: String,
    listState: LazyListState = rememberLazyListState(),
    onSelectContact: (String) -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val pixelContacts = LocalReminderPixel.current
    val accentBlue = pixelContacts?.accent ?: NewReminderPalette.accentBlue()
    val secondaryText = NewReminderPalette.secondaryText()
    val placeholderText = NewReminderPalette.placeholderText()
    val separatorColor = pixelContacts?.inkDim ?: NewReminderPalette.separatorColor()
    val safePadding = LocalGlasmioSheetContentPadding.current
    val scope = rememberCoroutineScope()

    var hasContactsPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var showContactsPermissionAlert by remember { mutableStateOf(!hasContactsPermission) }
    var contacts by remember { mutableStateOf<List<DeviceContactItem>>(emptyList()) }
    fun openContactsAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
                    PackageManager.PERMISSION_GRANTED
                hasContactsPermission = granted
                if (granted) {
                    showContactsPermissionAlert = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasContactsPermission = granted
        if (granted) {
            showContactsPermissionAlert = false
            scope.launch {
                contacts = withContext(Dispatchers.IO) { queryDeviceContacts(context) }
            }
        } else {
            val activity = context.findHostActivity()
            val canShowRationale = activity != null &&
                ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.READ_CONTACTS)
            if (!canShowRationale) {
                openContactsAppSettings()
            }
        }
    }

    LaunchedEffect(hasContactsPermission) {
        if (hasContactsPermission) {
            contacts = withContext(Dispatchers.IO) { queryDeviceContacts(context) }
        }
    }

    var searchQueryField by remember { mutableStateOf(TextFieldValue()) }
    val searchQuery = searchQueryField.text
    val filtered = remember(contacts, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) contacts else contacts.filter { it.name.contains(q, ignoreCase = true) }
    }
    val grouped = remember(filtered) {
        filtered.groupBy { it.sectionLetter }
    }
    val sectionPositions = remember(grouped) {
        val map = mutableMapOf<Char, Int>()
        var idx = 0
        grouped.forEach { (letter, list) ->
            map[letter] = idx
            idx += 1 + list.size
        }
        map
    }
    val indexLetters = remember { ('A'..'Z').toList() + '#' }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            flingBehavior = rememberIosFlingBehavior(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 28.dp,
                top = safePadding.calculateTopPadding() + 8.dp,
                bottom = safePadding.calculateBottomPadding() + 86.dp,
            ),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (searchQuery.trim().isNotEmpty() && filtered.none { it.name.equals(searchQuery.trim(), ignoreCase = true) }) {
                item(key = "manual-contact") {
                    val typed = searchQuery.trim()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clickable(interactionSource = null, indication = null) { onSelectContact(typed) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .calendarChip(accentBlue, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            CalendarText(
                                text = typed.take(1).uppercase(),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = pixelContacts?.onAccent ?: Color.White,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        CalendarText(
                            text = typed,
                            fontSize = 17.sp,
                            color = colors.content,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            grouped.forEach { (letter, list) ->
                item(key = "header-$letter") {
                    Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                        CalendarText(
                            text = letter.toString(),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = secondaryText,
                        )
                        Spacer(Modifier.height(4.dp))
                        if (pixelContacts != null) PixelDottedRule(pixelContacts.inkDim)
                        else Box(Modifier.fillMaxWidth().height(0.7.dp).background(separatorColor))
                    }
                }
                itemsIndexed(list, key = { _, contact -> contact.id }) { index, contact ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .glasmioGroupedListSeparator(
                                separatorColor,
                                visible = index > 0,
                                horizontalInset = 50.dp,
                            )
                            .clickable(interactionSource = null, indication = null) { onSelectContact(contact.name) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .calendarChip(
                                    pixelContacts?.panelShade ?: if (colors.isDark) Color(0xFF4A4866) else Color(0xFFDCDCE6),
                                    CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            CalendarText(
                                text = contact.initials,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = pixelContacts?.ink ?: Color.White,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        CalendarText(
                            text = contact.name,
                            fontSize = 17.sp,
                            color = colors.content,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                        if (contact.name == selectedContactName) {
                            ReminderCheckmarkIcon(tint = accentBlue, size = 18.dp)
                        }
                    }
                }
            }
        }

        // Right-side A-Z index scrubber rail (Screenshot 4)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 4.dp, top = safePadding.calculateTopPadding(), bottom = safePadding.calculateBottomPadding() + 72.dp)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            indexLetters.forEach { ch ->
                CalendarText(
                    text = ch.toString(),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accentBlue,
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            val idx = sectionPositions[ch]
                            if (idx != null) {
                                scope.launch { listState.scrollToItem(idx) }
                            }
                        }
                        .padding(horizontal = 4.dp),
                )
            }
        }

        // Bottom liquid search pill matching Screenshot 4
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .imePadding()
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    bottom = safePadding.calculateBottomPadding() + 14.dp,
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .calendarChip(
                        pixelContacts?.panel ?: if (colors.isDark) Color(0xFF2C2C2E).copy(alpha = 0.94f)
                        else Color(0xFFE5E5EA).copy(alpha = 0.94f),
                        Capsule(),
                    )
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (pixelContacts != null) PixelSymbol("magnifyingglass", secondaryText, rows = 9, cell = 2.dp)
                else SfIcon("magnifyingglass", null, size = 18.dp, tint = secondaryText)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (searchQueryField.text.isEmpty()) {
                        CalendarText(
                            text = stringResource(R.string.hint_search_contacts),
                            fontSize = 17.sp,
                            color = placeholderText,
                        )
                    }
                    GlasmioEditableText(
                        value = searchQueryField,
                        onValueChange = { searchQueryField = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 17.sp, color = colors.content),
                        cursorBrush = SolidColor(accentBlue),
                    )
                }
                if (searchQueryField.text.isNotEmpty()) {
                    ReminderXmarkIcon(
                        tint = secondaryText,
                        size = 14.dp,
                        modifier = Modifier.clickable(interactionSource = null, indication = null) { searchQueryField = TextFieldValue() },
                    )
                }
            }
        }

        GlasmioAlertDialog(
            visible = showContactsPermissionAlert && !hasContactsPermission,
            onDismissRequest = { showContactsPermissionAlert = false },
            title = stringResource(R.string.contacts_permission_dialog_title),
            message = stringResource(R.string.contacts_permission_prompt),
            buttonLayout = GlasmioAlertButtonLayout.Stacked,
            buttons = listOf(
                GlasmioAlertButtonSpec(
                    label = stringResource(R.string.action_allow_contacts),
                    onClick = {
                        showContactsPermissionAlert = false
                        val alreadyGranted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.READ_CONTACTS,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (alreadyGranted) {
                            hasContactsPermission = true
                        } else {
                            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                        }
                    },
                    role = GlasmioAlertButtonRole.Default,
                ),
                GlasmioAlertButtonSpec(
                    label = stringResource(R.string.action_not_now),
                    onClick = { showContactsPermissionAlert = false },
                    role = GlasmioAlertButtonRole.Cancel,
                ),
            ),
        )
    }
}

internal fun openReminderUrl(context: Context, rawUrl: String) {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return
    val full = if (trimmed.contains("://")) trimmed else "https://$trimmed"
    runCatching {
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(full))
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}

@Composable
internal fun ReminderUrlPillChip(
    url: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val host = remember(url) { extractUrlHostLabel(url).ifBlank { url.trim() } }
    val chipBg = if (colors.isDark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)

    Row(
        modifier = modifier
            .calendarChip(chipBg, ContinuousRoundedRectangle(12.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { openReminderUrl(context, url) }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ReminderWebsiteIcon(url)
        Spacer(Modifier.width(6.dp))
        Text(
            text = host,
            fontSize = 14.sp,
            color = colors.content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun ReminderImageStrip(images: List<String>, modifier: Modifier = Modifier) {
    var preview by remember { mutableStateOf<String?>(null) }
    val colors = LocalGlassColors.current
    if (images.isNotEmpty()) {
        Row(modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            images.forEach { path ->
                val bitmap = rememberReminderImageBitmap(path, maxSizePx = 180)
                Box(Modifier.size(width = 44.dp, height = 34.dp)
                    .clip(ContinuousRoundedRectangle(9.dp))
                    .background(colors.secondaryContent.copy(alpha = 0.2f))
                    .clickable(interactionSource = null, indication = null) { preview = path }) {
                    if (bitmap != null) Image(bitmap = bitmap, contentDescription = null,
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
        }
    }
    preview?.let { path -> ReminderImagePreview(path) { preview = null } }
}

@Composable
internal fun ReminderImagePreview(path: String, onDismiss: () -> Unit) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { onDismiss() },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            val image = rememberReminderImageBitmap(path, maxSizePx = 2048)
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                if (image != null) Image(bitmap = image, contentDescription = null,
                    contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                io.github.neoruaa.glasmio.ui.GlasmioIconButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(16.dp),
                    style = io.github.neoruaa.glasmio.glass.GlassSurfaceStyle.Navigation,
                    navigationSurfaceColor = Color(0xFF333336),
                    sampleBackdrop = false,
                ) { ReminderXmarkIcon(tint = Color.White, size = 18.dp) }
            }
        }

}

@Composable
internal fun LocationChipBox(
    locationEnabled: Boolean,
    locationPreset: ReminderLocationPreset,
    locationName: String,
    locationTrigger: LocationTriggerType,
) {
    if (!locationEnabled) return
    val colors = LocalGlassColors.current
    val isZh = Locale.getDefault().language == "zh"
    val displayPreset = if (locationPreset == ReminderLocationPreset.Current) quickLocationPreset(locationName) else locationPreset
    val locTitle = locationName.ifBlank { locationDefaultTitle(locationPreset, isZh) }
    if (locTitle.isBlank()) return
    val label = when (displayPreset) {
        ReminderLocationPreset.GettingIn, ReminderLocationPreset.GettingOut -> locationDefaultTitle(displayPreset, isZh)
        ReminderLocationPreset.Home -> if (locationTrigger == LocationTriggerType.Leaving) {
            SharedText.stringForLanguage(R.string.copy_reminder_details_content_leaving_home, isZh)
        } else SharedText.stringForLanguage(R.string.copy_reminder_details_content_arriving_home, isZh)
        ReminderLocationPreset.Current -> locationDefaultTitle(ReminderLocationPreset.Current, isZh)
        else -> locationTriggerLabel(locationTrigger, isZh) + ": " + locTitle
    }
    Row(
        modifier = Modifier.padding(top = 3.dp)
            .calendarChip(if (colors.isDark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA), ContinuousRoundedRectangle(12.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier.size(22.dp).calendarChip(Color(0xFF0A84FF), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            when (displayPreset) {
                ReminderLocationPreset.GettingIn, ReminderLocationPreset.GettingOut -> ReminderCarIcon(tint = Color.White, size = 15.dp)
                ReminderLocationPreset.Home -> ReminderHomeIcon(tint = Color.White, size = 15.dp)
                else -> ReminderLocationArrowIcon(tint = Color.White, size = 14.dp, filled = true)
            }
        }
        Text(label, fontSize = 14.sp, color = colors.content, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun MessagingChipBox(
    whenMessagingEnabled: Boolean,
    messagingContactName: String,
) {
    if (!whenMessagingEnabled || messagingContactName.isBlank()) return
    val colors = LocalGlassColors.current
    val isZh = Locale.getDefault().language == "zh"
    Row(
        modifier = Modifier.padding(top = 3.dp).calendarChip(if (colors.isDark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA), ContinuousRoundedRectangle(12.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(22.dp).calendarChip(Color(0xFFFF453A), CircleShape), contentAlignment = Alignment.Center) {
            ReminderMessageBubbleIcon(tint = Color.White, size = 13.dp)
        }
        Text(
            text = (SharedText.stringForLanguage(R.string.copy_reminder_details_content_messaging, isZh)) + messagingContactName,
            color = colors.content,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun ReminderContextChips(reminder: ListReminder, showLocation: Boolean = true) {
    if (showLocation) {
        LocationChipBox(
            locationEnabled = reminder.locationEnabled,
            locationPreset = reminder.locationPreset,
            locationName = reminder.locationName,
            locationTrigger = reminder.locationTrigger,
        )
    }
    MessagingChipBox(
        whenMessagingEnabled = reminder.whenMessagingEnabled,
        messagingContactName = reminder.messagingContactName,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReminderMetadataDisplay(
    reminder: ListReminder,
    done: Boolean = reminder.completed,
    showUrlChip: Boolean = true,
    listName: String? = null,
    completedLine: String? = null,
    hideDateWhenScheduledToday: Boolean = false,
    subtaskCount: Int = 0,
    onSubtasksClick: (() -> Unit)? = null,
) {
    val colors = LocalGlassColors.current
    val secondaryText = NewReminderPalette.secondaryText()
    val tagColor = Color(0xFF174A7E)
    val locale = Locale.getDefault()
    val isZh = locale.language == "zh"
    val context = LocalContext.current
    val is24Hour = remember(context) { android.text.format.DateFormat.is24HourFormat(context) }

    val hasDue = reminder.dateEnabled && reminder.dueAt != null
    val dueZone = reminder.timeZoneId?.let { runCatching { java.time.ZoneId.of(it) }.getOrNull() }
        ?: java.time.ZoneId.systemDefault()
    val nowMillis by androidx.compose.runtime.produceState(System.currentTimeMillis(), reminder.dueAt, reminder.dateEnabled, reminder.timeEnabled, done, dueZone) {
        if (reminder.dateEnabled && reminder.dueAt != null && !done) {
            while (true) {
                value = System.currentTimeMillis()
                kotlinx.coroutines.delay(60_000L)
            }
        }
    }
    val isOverdue = hasDue && !done && reminder.dueAt?.let { due ->
        if (reminder.timeEnabled) due < nowMillis
        else java.time.Instant.ofEpochMilli(due).atZone(dueZone).toLocalDate()
            .isBefore(java.time.Instant.ofEpochMilli(nowMillis).atZone(dueZone).toLocalDate())
    } == true
    val metaColor = if (isOverdue) Color(0xFFFF453A) else secondaryText
    val showListInline = !listName.isNullOrBlank()

    if (hasDue || reminder.repeatRule?.isActive == true || reminder.urgent || showListInline || subtaskCount > 0) {
        val zone = reminder.timeZoneId?.let { runCatching { java.time.ZoneId.of(it) }.getOrNull() }
            ?: java.time.ZoneId.systemDefault()
        val zoned = reminder.dueAt?.let { java.time.Instant.ofEpochMilli(it).atZone(zone) }
        val today = java.time.LocalDate.now(zone)
        val dateText = if (hasDue && zoned != null) {
            val dueDate = zoned.toLocalDate()
            val omitDate = hideDateWhenScheduledToday && !dueDate.isAfter(today)
            when {
                omitDate && reminder.timeEnabled -> formatTimeSubtitle(zoned.toLocalTime(), is24Hour = is24Hour, locale = locale)
                omitDate -> null
                reminder.timeEnabled -> "${formatDateSubtitle(dueDate, locale = locale)}, ${formatTimeSubtitle(zoned.toLocalTime(), is24Hour = is24Hour, locale = locale)}"
                else -> formatDateSubtitle(dueDate, locale = locale)
            }
        } else null
        val repeatLabel = reminder.repeatRule?.takeIf { it.isActive }?.let { rule ->
            if (rule.preset == RepeatPreset.Custom) {
                buildCustomRepeatCompactSummary(
                    frequency = rule.frequency,
                    interval = rule.interval,
                    weekdays = rule.weekdays,
                    monthDays = rule.monthDays,
                    yearMonths = rule.yearMonths,
                    yearDays = rule.yearDays,
                    patternMode = rule.patternMode,
                    ordinal = rule.ordinal,
                    weekdayOption = rule.weekdayOption,
                    locale = locale,
                )
            } else repeatPresetLabel(rule.preset, isZh)
        }

        FlowRow(
            modifier = Modifier.padding(top = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (showListInline) {
                Text(
                    text = listName!!,
                    fontSize = 14.sp,
                    color = secondaryText,
                )
            }
            if (dateText != null) {
                Text(
                    text = dateText,
                    fontSize = 14.sp,
                    color = metaColor,
                )
            }
            if (repeatLabel != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ReminderRepeatIcon(tint = metaColor, size = 14.dp)
                    Text(
                        text = repeatLabel,
                        fontSize = 14.sp,
                        color = metaColor,
                    )
                }
            }
            if (reminder.urgent) {
                ReminderUrgentAlarmIcon(tint = metaColor, size = 15.dp)
            }
            if (subtaskCount > 0) {
                val subtaskLabel = SharedText.quantityForLanguage(R.plurals.reminder_subtask_count_chip, subtaskCount, isZh, subtaskCount)
                Text(
                    text = subtaskLabel,
                    fontSize = 14.sp,
                    color = Color(0xFF0A84FF),
                    modifier = if (onSubtasksClick != null) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onSubtasksClick,
                        )
                    } else {
                        Modifier
                    },
                )
            }
        }
    }

    if (!completedLine.isNullOrBlank()) {
        Text(
            text = completedLine,
            fontSize = 14.sp,
            color = secondaryText,
            modifier = Modifier.padding(top = 3.dp),
        )
    }

    if (reminder.tags.isNotEmpty()) {
        FlowRow(
            modifier = Modifier.padding(top = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            reminder.tags.forEach { tag ->
                Text(
                    text = "#$tag",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = tagColor,
                )
            }
        }
    }

    ReminderContextChips(reminder)

    val resolvedLinks = remember(reminder.url, reminder.webLinks) { resolveWebLinks(reminder.url, reminder.webLinks) }
    if (showUrlChip && resolvedLinks.isNotEmpty()) {
        Spacer(Modifier.height(3.dp))
        ReminderWebLinksPillRow(links = resolvedLinks)
    }

    ReminderImageStrip(reminder.imageUris)
}

internal class ListDetailCenterController {
    var activeKey by mutableStateOf<Any?>(null)
        private set
    var activeCoords by mutableStateOf<LayoutCoordinates?>(null)
        private set

    fun reportActiveCard(key: Any, coords: LayoutCoordinates) {
        if (coords.isAttached) {
            activeKey = key
            activeCoords = coords
        }
    }

    fun clearActiveCard(key: Any) {
        if (activeKey == key) {
            activeKey = null
            activeCoords = null
        }
    }
}

internal val LocalListDetailCenterController =
    staticCompositionLocalOf<ListDetailCenterController?> { null }

internal class InlineEditCoordinator {
    var activeCardKey by mutableStateOf<String?>(null)
        private set

    fun requestOpen(key: String) {
        activeCardKey = key
    }

    fun clearIfActive(key: String) {
        if (activeCardKey == key) {
            activeCardKey = null
        }
    }
}

internal val LocalInlineEditCoordinator =
    staticCompositionLocalOf<InlineEditCoordinator?> { null }

internal val LocalDetailLazyListState =
    staticCompositionLocalOf<androidx.compose.foundation.lazy.LazyListState?> { null }

internal fun uniqueRowKeys(ids: List<String>): List<String> {
    val counts = HashMap<String, Int>(ids.size)
    return ids.map { id ->
        val n = counts.getOrDefault(id, 0)
        counts[id] = n + 1
        if (n == 0) id else "$id#$n"
    }
}

@Composable
internal fun rememberProgressiveRenderLimit(
    totalCount: Int,
    initialBatch: Int = 10,
    step: Int = 20,
): Int {
    val listState = LocalDetailLazyListState.current
    var limit by remember { mutableStateOf(initialBatch) }
    LaunchedEffect(totalCount) {
        if (totalCount <= initialBatch) limit = initialBatch
        else if (limit < initialBatch) limit = initialBatch
    }
    LaunchedEffect(listState, totalCount) {
        if (listState == null) return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            val scrolled = listState.isScrollInProgress ||
                listState.firstVisibleItemIndex > 0 ||
                listState.firstVisibleItemScrollOffset > 0
            val remainingPx = if (last == null) Int.MAX_VALUE else (last.offset + last.size) - info.viewportEndOffset
            scrolled to remainingPx
        }.collect { (scrolled, remainingPx) ->
            if (scrolled && remainingPx < 700 && limit < totalCount) {
                limit = (limit + step).coerceAtMost(totalCount)
            }
        }
    }
    return limit.coerceAtMost(totalCount)
}

// Editors fill the list. Resting rows keep the additional inset on both sides.
internal val reminderRowInset = 10.dp
internal val reminderEditorPageInset = 16.dp - reminderRowInset

internal fun inlineEditCardColor(isDark: Boolean): Color =
    if (isDark) Color(0xFF232326) else Color(0xFFF3F3F8)

@Composable
internal fun AnimatedInlineExpandCard(
    animKey: Any,
    modifier: Modifier = Modifier,
    exiting: Boolean = false,
    backgroundColor: Color? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val colors = LocalGlassColors.current
    val calPx = LocalReminderPixel.current
    val calU = cellPx(2.dp)
    val centerController = LocalListDetailCenterController.current
    val expandProgress = remember(animKey) { Animatable(0f) }
    LaunchedEffect(animKey, exiting) {
        expandProgress.animateTo(
            targetValue = if (exiting) 0f else 1f,
            animationSpec = if (exiting) tween(200) else spring(dampingRatio = 0.85f, stiffness = 430f),
        )
    }
    DisposableEffect(centerController, animKey) {
        onDispose { centerController?.clearActiveCard(animKey) }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                centerController?.reportActiveCard(animKey, coords)
            }
            .padding(vertical = 4.dp)
            .graphicsLayer {
                val p = expandProgress.value.coerceIn(0f, 1f)
                if (calPx != null) {
                    // Pixel calendar: no scaling (it would smear the cells); fade in three hard steps.
                    alpha = kotlin.math.ceil((0.55f + 0.45f * p) * 3f) / 3f
                    return@graphicsLayer
                }
                transformOrigin = TransformOrigin.Center
                scaleX = 0.91f + 0.09f * p
                scaleY = 0.85f + 0.15f * p
                alpha = 0.55f + 0.45f * p
            }
            .then(
                if (calPx != null) {
                    val cardFill = backgroundColor ?: inlineEditCardColor(colors.isDark)
                    Modifier.drawBehind {
                        val uf = calU.toFloat()
                        val w = kotlin.math.floor(size.width / uf).toInt()
                        val h = kotlin.math.floor(size.height / uf).toInt()
                        drawRect(calPx.shadow.copy(alpha = 0.25f), androidx.compose.ui.geometry.Offset(uf, 2 * uf), androidx.compose.ui.geometry.Size((w - 1) * uf, (h - 1) * uf))
                        drawPixelPanel(
                            uf, 0f, 0f, w, h - 1, cardFill,
                            androidx.compose.ui.graphics.lerp(cardFill, Color.White, 0.35f),
                            androidx.compose.ui.graphics.lerp(cardFill, Color.Black, 0.12f),
                            calPx.outline,
                        )
                    }.clip(pixelCardInnerShape(calU))
                } else Modifier.clip(ContinuousRoundedRectangle(16.dp))
                    .background(backgroundColor ?: inlineEditCardColor(colors.isDark)),
            )
            .animateContentSize(animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f))
            .padding(top = 10.dp, bottom = 10.dp, start = 14.dp, end = 16.dp),
        content = content,
    )
}

/**
 * Active inline editing toolbar matching iOS Reminders screenshots:
 * - Always offers the unified 5 circular quick buttons ([Calendar] [Location] [#] [Flag] [Image])
 * - When date/time/urgent/repeat are already configured, displays those extra blue pill chips
 *   ([Calendar Today] [Clock 3:00 AM] [Alarm Urgent] [Repeat Monthly]) followed by the remaining
 *   circular quick buttons on horizontal scroll.
 * - Each button animates outward from its own left-center toward top-right & bottom-right.
 */
@Composable
internal fun ReminderInlineActionBar(
    dateEnabled: Boolean,
    dateLabel: String?,
    timeEnabled: Boolean,
    timeLabel: String?,
    urgent: Boolean,
    repeatLabel: String?,
    locationEnabled: Boolean,
    hasTags: Boolean,
    flagged: Boolean,
    menuAnchors: Map<InlineQuickMenuType, GlasmioMenuAnchorState>,
    onDateClick: () -> Unit,
    onTimeClick: () -> Unit,
    onUrgentClick: () -> Unit,
    onRepeatClick: () -> Unit,
    onLocationClick: () -> Unit,
    onTagsClick: () -> Unit,
    onFlagClick: () -> Unit,
    onImageClick: () -> Unit,
    showTagsButton: Boolean = true,
    showFlagButton: Boolean = true,
    useAlertBellInsteadOfUrgent: Boolean = false,
    urgentOrAlertLabel: String? = null,
) {
    val colors = LocalGlassColors.current
    val accentBlue = NewReminderPalette.accentBlue()
    val chipBg = if (colors.isDark) Color(0xFF333336) else Color(0xFFE4E4EA)
    val hasSchedulePills = dateEnabled || timeEnabled || urgent || repeatLabel != null
    val actionScroll = rememberScrollState()
    val actionScope = rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current
    var actionViewport by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var openingMenu by remember { mutableStateOf(false) }
    fun openFromVisibleButton(type: InlineQuickMenuType?, action: () -> Unit) {
        if (type == null) { action(); return }
        if (openingMenu) return
        openingMenu = true
        actionScope.launch {
            try {
                val viewport = actionViewport
                val bounds = menuAnchors[type]?.liveBounds
                if (viewport != null && bounds != null) {
                    val inset = with(density) { 2.dp.toPx() }
                    val delta = when {
                        bounds.left < viewport.left + inset -> bounds.left - viewport.left - inset
                        bounds.right > viewport.right - inset -> bounds.right - viewport.right + inset
                        else -> 0f
                    }
                    if (delta != 0f) actionScroll.animateScrollTo((actionScroll.value + delta.toInt()).coerceIn(0, actionScroll.maxValue))
                }
                action()
            } finally { openingMenu = false }
        }
    }
    val revealProgress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        revealProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.82f, stiffness = 440f),
        )
    }

    fun Modifier.buttonBloomFromLeftCenter(): Modifier = graphicsLayer {
        val p = revealProgress.value.coerceIn(0f, 1f)
        transformOrigin = TransformOrigin(0f, 0.5f)
        val s = 0.35f + 0.65f * p
        scaleX = s
        scaleY = s
        alpha = p
    }

    @Composable
    fun QuickCircleButton(
        onClick: () -> Unit,
        menuType: InlineQuickMenuType? = null,
        icon: @Composable () -> Unit,
    ) {
        Box(
            modifier = Modifier
                .buttonBloomFromLeftCenter()
                .size(34.dp)
                .then(
                    if (menuType != null) {
                        Modifier.glasmioMenuAnchor(
                            menuAnchors.getValue(menuType),
                            onOpenMenu = { openFromVisibleButton(menuType, onClick) },
                            clipAnchorBounds = false,
                        )
                    } else Modifier,
                )
                .calendarChip(chipBg, CircleShape)
                .clickable(interactionSource = null, indication = null) { openFromVisibleButton(menuType, onClick) },
            contentAlignment = Alignment.Center,
        ) {
            icon()
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val left = 14.dp.roundToPx()
                val right = 16.dp.roundToPx()
                val width = constraints.maxWidth
                val placeable = measurable.measure(constraints.copy(minWidth = width + left + right, maxWidth = width + left + right))
                layout(width, placeable.height) { placeable.placeRelative(-left, 0) }
            }
            .onGloballyPositioned { actionViewport = it.boundsInWindow() }
            .horizontalScroll(actionScroll)
            .padding(start = 14.dp, end = 16.dp, top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hasSchedulePills) {
            if (dateLabel != null) {
                Row(
                    modifier = Modifier
                        .buttonBloomFromLeftCenter()
                        .height(32.dp)
                        .glasmioMenuAnchor(menuAnchors.getValue(InlineQuickMenuType.Date), onOpenMenu = { openFromVisibleButton(InlineQuickMenuType.Date, onDateClick) }, clipAnchorBounds = false)
                        .calendarChip(chipBg, Capsule())
                        .clickable(interactionSource = null, indication = null) { openFromVisibleButton(InlineQuickMenuType.Date, onDateClick) }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ReminderCalendarIcon(tint = accentBlue, size = 15.dp)
                    CalendarText(dateLabel, accentBlue, 14.sp)
                }
            } else {
                QuickCircleButton(onClick = onDateClick, menuType = InlineQuickMenuType.Date) {
                    ReminderCalendarIcon(tint = colors.content, size = 16.dp)
                }
            }
            if (timeEnabled && timeLabel != null) {
                Row(
                    modifier = Modifier
                        .buttonBloomFromLeftCenter()
                        .height(32.dp)
                        .glasmioMenuAnchor(menuAnchors.getValue(InlineQuickMenuType.Time), onOpenMenu = { openFromVisibleButton(InlineQuickMenuType.Time, onTimeClick) }, clipAnchorBounds = false)
                        .calendarChip(chipBg, Capsule())
                        .clickable(interactionSource = null, indication = null) { openFromVisibleButton(InlineQuickMenuType.Time, onTimeClick) }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ReminderClockIcon(tint = accentBlue, size = 15.dp)
                    CalendarText(timeLabel, accentBlue, 14.sp)
                }
            } else {
                QuickCircleButton(onClick = onTimeClick, menuType = InlineQuickMenuType.Time) {
                    ReminderClockIcon(tint = colors.content, size = 16.dp)
                }
            }
            if (urgent) {
                Row(
                    modifier = Modifier
                        .buttonBloomFromLeftCenter()
                        .height(32.dp)
                        .glasmioMenuAnchor(menuAnchors.getValue(InlineQuickMenuType.Urgent), onOpenMenu = { openFromVisibleButton(InlineQuickMenuType.Urgent, onUrgentClick) }, clipAnchorBounds = false)
                        .calendarChip(chipBg, Capsule())
                        .clickable(interactionSource = null, indication = null) { openFromVisibleButton(InlineQuickMenuType.Urgent, onUrgentClick) }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (useAlertBellInsteadOfUrgent) {
                        ReminderBellIcon(tint = accentBlue, size = 16.dp)
                    } else {
                        ReminderUrgentAlarmIcon(tint = accentBlue, size = 16.dp)
                    }
                    Text(
                        text = urgentOrAlertLabel ?: stringResource(R.string.label_urgent),
                        fontSize = 14.sp,
                        color = accentBlue,
                    )
                }
            } else {
                QuickCircleButton(onClick = onUrgentClick, menuType = InlineQuickMenuType.Urgent) {
                    if (useAlertBellInsteadOfUrgent) {
                        ReminderBellIcon(tint = colors.content, size = 16.dp)
                    } else {
                        ReminderUrgentAlarmIcon(tint = colors.content, size = 16.dp)
                    }
                }
            }
            if (repeatLabel != null) {
                Row(
                    modifier = Modifier
                        .buttonBloomFromLeftCenter()
                        .height(32.dp)
                        .glasmioMenuAnchor(menuAnchors.getValue(InlineQuickMenuType.Repeat), onOpenMenu = { openFromVisibleButton(InlineQuickMenuType.Repeat, onRepeatClick) }, clipAnchorBounds = false)
                        .calendarChip(chipBg, Capsule())
                        .clickable(interactionSource = null, indication = null) { openFromVisibleButton(InlineQuickMenuType.Repeat, onRepeatClick) }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ReminderRepeatIcon(tint = accentBlue, size = 15.dp)
                    CalendarText(repeatLabel, accentBlue, 14.sp)
                }
            } else {
                QuickCircleButton(onClick = onRepeatClick, menuType = InlineQuickMenuType.Repeat) {
                    ReminderRepeatIcon(tint = colors.content, size = 16.dp)
                }
            }
        } else {
            QuickCircleButton(onClick = onDateClick, menuType = InlineQuickMenuType.Date) {
                ReminderCalendarIcon(
                    tint = if (dateEnabled) accentBlue else colors.content,
                    size = 16.dp,
                )
            }
        }

        QuickCircleButton(onClick = onLocationClick, menuType = InlineQuickMenuType.Location) {
            ReminderLocationArrowIcon(
                tint = if (locationEnabled) accentBlue else colors.content,
                size = 16.dp,
                filled = locationEnabled,
            )
        }
        if (showTagsButton) {
            QuickCircleButton(onClick = onTagsClick, menuType = InlineQuickMenuType.Tags) {
                ReminderHashTagIcon(
                    tint = if (hasTags) accentBlue else colors.content,
                    size = 16.dp,
                )
            }
        }
        if (showFlagButton) {
            QuickCircleButton(onClick = onFlagClick) {
                if (flagged) {
                    ReminderFlagFillIcon(tint = Color(0xFFFF9500), size = 16.dp)
                } else {
                    ReminderFlagOutlineIcon(tint = colors.content, size = 16.dp)
                }
            }
        }
        QuickCircleButton(onClick = onImageClick, menuType = InlineQuickMenuType.Photo) {
            ReminderPhotoIcon(tint = colors.content, size = 16.dp)
        }
    }
}

@Composable
internal fun LocationCard(
    locationEnabled: Boolean,
    locationPreset: ReminderLocationPreset,
    locationName: String,
    locationTrigger: LocationTriggerType,
    cardShape: ContinuousRoundedRectangle,
    onUpdate: (Boolean, ReminderLocationPreset, String, LocationTriggerType) -> Unit,
    onPlaceSelected: ((PlaceCandidate) -> Unit)? = null,
) {
    val colors = LocalGlassColors.current
    val secondaryText = NewReminderPalette.secondaryText()
    val separatorColor = NewReminderPalette.separatorColor()
    val isZh = Locale.getDefault().language == "zh"
    val layoutSpring = remember { spring<androidx.compose.ui.unit.IntSize>(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow) }
    val locationCardBackdrop = rememberLayerBackdrop()
    val locationSwitchBackdrop = rememberCombinedBackdrop(LocalGlassBackdrop.current, locationCardBackdrop)
    var triggerMenuExpanded by remember { mutableStateOf(false) }
    val triggerAnchor = rememberGlasmioMenuAnchorState()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .cardClip(cardShape)
            .animateContentSize(animationSpec = layoutSpring),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .glassBackdropSource(locationCardBackdrop)
                .glasmioGroupedListBackground(cardShape),
        )
        CompositionLocalProvider(LocalGlassBackdrop provides locationSwitchBackdrop) {
            GlasmioGroupedList(
                modifier = Modifier.fillMaxWidth(),
                framed = false,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReminderLocationArrowIcon(tint = secondaryText, size = 20.dp)
                    Spacer(Modifier.width(12.dp))
                    CalendarText(
                        text = stringResource(R.string.label_location),
                        fontSize = 17.sp,
                        color = colors.content,
                        modifier = Modifier.weight(1f),
                    )
                    GlasmioSwitch(
                        checked = locationEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                val preset = if (locationPreset == ReminderLocationPreset.None) {
                                    ReminderLocationPreset.Current
                                } else locationPreset
                                val name = locationName.ifBlank { locationDefaultTitle(preset, isZh) }
                                onUpdate(true, preset, name, locationTrigger)
                            } else {
                                onUpdate(false, locationPreset, locationName, locationTrigger)
                            }
                        },
                        backdrop = locationSwitchBackdrop,
                    )
                }

                AnimatedVisibility(
                    visible = locationEnabled,
                    enter = expandVertically(expandFrom = Alignment.Top, animationSpec = tween(240, easing = FastOutSlowInEasing)) + fadeIn(tween(200)),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top, animationSpec = tween(200, easing = FastOutSlowInEasing)) + fadeOut(tween(150)),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        LocationPresetCirclesRow(
                            selectedPreset = locationPreset,
                            onSelectPreset = { preset ->
                                val defaultTitle = locationDefaultTitle(preset, isZh)
                                onUpdate(
                                    true,
                                    preset,
                                    if (preset == ReminderLocationPreset.Custom) "" else defaultTitle,
                                    locationTrigger,
                                )
                            },
                        )

                        if (locationPreset == ReminderLocationPreset.Custom) {
                            CustomPlaceField(
                                value = locationName,
                                onEdit = { onUpdate(true, locationPreset, it, locationTrigger) },
                                onSelect = onPlaceSelected ?: { place ->
                                    // Calendar events store their location as text.
                                    val label = listOf(place.name, place.address).filter { it.isNotBlank() }.joinToString(", ")
                                    onUpdate(true, locationPreset, label, locationTrigger)
                                },
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .glasmioGroupedListSeparator(separatorColor, visible = true, horizontalInset = 52.dp)
                                .padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ReminderPinStandIcon(tint = secondaryText, size = 20.dp)
                            Spacer(Modifier.width(12.dp))
                            CalendarText(
                                text = locationName.ifBlank { locationDefaultTitle(locationPreset, isZh) },
                                fontSize = 17.sp,
                                color = colors.content,
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                            )
                            Box {
                                Row(
                                    modifier = Modifier
                                        .glasmioMenuAnchor(triggerAnchor, onOpenMenu = { triggerMenuExpanded = true })
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) { triggerMenuExpanded = true }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    CalendarText(
                                        text = locationTriggerLabel(locationTrigger, isZh),
                                        fontSize = 17.sp,
                                        color = secondaryText,
                                    )
                                    ReminderUpDownChevronIcon(tint = secondaryText, size = 14.dp)
                                }
                                GlasmioMenu(
                                    expanded = triggerMenuExpanded,
                                    onExpandedChange = { triggerMenuExpanded = it },
                                    itemCount = 2,
                                    backdrop = LocalBlurBackdrop.current,
                                    menuAnchorState = triggerAnchor,
                                    externalAnchorBounds = triggerAnchor.bounds,
                                    morphFromAnchor = true,
                                    expandFromAnchor = Alignment.End,
                                    menuWidth = 172.dp,
                                    anchor = {},
                                ) { childBackdrop, close ->
                                    LocationTriggerType.entries.forEach { trig ->
                                        GlasmioMenuItem(
                                            title = locationTriggerLabel(trig, isZh),
                                            systemName = if (trig == locationTrigger) "checkmark" else null,
                                            backdrop = childBackdrop,
                                            onClick = {
                                                onUpdate(locationEnabled, locationPreset, locationName, trig)
                                                close()
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun WhenMessagingCard(
    whenMessagingEnabled: Boolean,
    messagingContactName: String,
    cardShape: ContinuousRoundedRectangle,
    onToggle: (Boolean) -> Unit,
    onOpenContacts: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val accentBlue = NewReminderPalette.accentBlue()
    val secondaryText = NewReminderPalette.secondaryText()
    val separatorColor = NewReminderPalette.separatorColor()
    val layoutSpring = remember { spring<androidx.compose.ui.unit.IntSize>(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow) }
    val msgCardBackdrop = rememberLayerBackdrop()
    val msgSwitchBackdrop = rememberCombinedBackdrop(LocalGlassBackdrop.current, msgCardBackdrop)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .cardClip(cardShape)
            .animateContentSize(animationSpec = layoutSpring),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .glassBackdropSource(msgCardBackdrop)
                .glasmioGroupedListBackground(cardShape),
        )
        CompositionLocalProvider(LocalGlassBackdrop provides msgSwitchBackdrop) {
            GlasmioGroupedList(
                modifier = Modifier.fillMaxWidth(),
                framed = false,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReminderMessageBubbleIcon(tint = secondaryText, size = 20.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.label_when_messaging),
                        fontSize = 17.sp,
                        color = colors.content,
                        modifier = Modifier.weight(1f),
                    )
                    GlasmioSwitch(
                        checked = whenMessagingEnabled,
                        onCheckedChange = onToggle,
                        backdrop = msgSwitchBackdrop,
                    )
                }

                AnimatedVisibility(
                    visible = whenMessagingEnabled,
                    enter = expandVertically(expandFrom = Alignment.Top, animationSpec = tween(220)) + fadeIn(tween(180)),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top, animationSpec = tween(180)) + fadeOut(tween(140)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .glasmioGroupedListSeparator(separatorColor, visible = true, horizontalInset = 52.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onOpenContacts,
                            )
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ReminderPersonCircleIcon(tint = secondaryText, size = 20.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = messagingContactName.ifBlank {
                                stringResource(R.string.label_select_contact)
                            },
                            fontSize = 17.sp,
                            color = if (messagingContactName.isBlank()) colors.content else accentBlue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        ReminderChevronIcon(tint = secondaryText.copy(alpha = 0.7f), size = 14.dp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun LocationPresetCirclesRow(
    selectedPreset: ReminderLocationPreset,
    onSelectPreset: (ReminderLocationPreset) -> Unit,
) {
    val colors = LocalGlassColors.current
    val px = LocalReminderPixel.current
    val presets = listOf(
        ReminderLocationPreset.Current to stringResource(R.string.loc_current),
        ReminderLocationPreset.Home to stringResource(R.string.loc_home),
        ReminderLocationPreset.GettingIn to stringResource(R.string.loc_getting_in),
        ReminderLocationPreset.GettingOut to stringResource(R.string.loc_getting_out),
        ReminderLocationPreset.Custom to stringResource(R.string.loc_custom),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        presets.forEach { (preset, label) ->
            val selected = selectedPreset == preset
            val circleBg = when {
                px != null -> if (selected) px.accent else px.panelShade
                selected && preset == ReminderLocationPreset.Home -> Color(0xFF32ADE6)
                selected -> Color(0xFF0A84FF)
                preset == ReminderLocationPreset.GettingIn || preset == ReminderLocationPreset.GettingOut ->
                    Color(0xFF0A84FF)
                colors.isDark -> Color(0xFF636366)
                else -> Color(0xFFD1D1D6)
            }
            val iconTint = if (px != null) (if (selected) px.onAccent else px.ink) else if (selected || preset == ReminderLocationPreset.GettingIn || preset == ReminderLocationPreset.GettingOut || colors.isDark) {
                Color.White
            } else Color(0xFF1C1C1E)
            Column(
                modifier = Modifier
                    .widthIn(min = 64.dp)
                    .zIndex(if (selected) 1f else 0f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onSelectPreset(preset) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .calendarChip(circleBg, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    when (preset) {
                        ReminderLocationPreset.Current ->
                            ReminderLocationArrowIcon(tint = iconTint, size = 24.dp, filled = true)
                        ReminderLocationPreset.Home ->
                            ReminderHomeIcon(tint = iconTint, size = 26.dp)
                        ReminderLocationPreset.GettingIn,
                        ReminderLocationPreset.GettingOut ->
                            ReminderCarIcon(tint = iconTint, size = 26.dp)
                        ReminderLocationPreset.Custom ->
                            ReminderEllipsisIcon(tint = iconTint, size = 24.dp)
                        ReminderLocationPreset.None -> Unit
                    }
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .calendarChip(if (selected) (px?.accent ?: Color(0xFF0A84FF)) else Color.Transparent, Capsule())
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    CalendarText(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) (px?.onAccent ?: Color.White) else colors.content,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
