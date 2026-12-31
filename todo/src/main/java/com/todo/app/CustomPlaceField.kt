package com.todo.app

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.ui.GlasmioEditableText
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import io.github.neoruaa.glasmio.ui.glasmioGroupedListSeparator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
internal fun CustomPlaceField(
    value: String,
    onEdit: (String) -> Unit,
    onSelect: (PlaceCandidate) -> Unit,
) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val colors = LocalGlassColors.current
    val accent = NewReminderPalette.accentBlue()
    val secondary = NewReminderPalette.secondaryText()
    val separator = NewReminderPalette.separatorColor()
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(value) {
        if (field.text != value) {
            field = TextFieldValue(value, TextRange(value.length))
            editing = false
        }
    }
    val query = field.text.trim()
    val prefs = remember(context) { context.getSharedPreferences("place_search", Context.MODE_PRIVATE) }
    var access by remember(prefs) {
        mutableStateOf(NearbyPermission(
            granted = context.hasPlacePermission(),
            preferred = prefs.getBoolean("nearby", true),
            asked = prefs.getBoolean("permissionAsked", false),
        ))
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                access = access.copy(granted = context.hasPlacePermission())
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    var requesting by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        access = access.copy(granted = granted)
        requesting = false
    }
    fun requestNearby() {
        if (requesting) return
        if (context.hasPlacePermission()) {
            access = access.copy(granted = true)
            return
        }
        requesting = true
        access = access.copy(asked = true)
        prefs.edit().putBoolean("permissionAsked", true).apply()
        permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
    }
    val activeQuery = editing && query.isNotBlank()
    val firstRequest = activeQuery && access.shouldRequest
    LaunchedEffect(firstRequest) {
        if (firstRequest) requestNearby()
    }
    val locate = activeQuery && access.enabled
    var origin by remember(locate) { mutableStateOf<SearchOrigin?>(null) }
    var locating by remember(locate) { mutableStateOf(locate) }
    LaunchedEffect(locate) {
        if (locate) {
            try {
                origin = nearbyOrigin(context.applicationContext)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Provider failures must not block ordinary text search.
                origin = null
            } finally {
                locating = false
            }
        }
    }
    var search by remember(query) { mutableIntStateOf(0) }
    var system by remember(query, origin) { mutableStateOf(emptyList<PlaceCandidate>()) }
    var online by remember(query) { mutableStateOf(emptyList<PlaceCandidate>()) }
    var loading by remember(query) { mutableStateOf(false) }
    var error by remember(query) { mutableStateOf(false) }
    val composing = field.composition != null
    LaunchedEffect(query, editing, composing, search > 0, origin) {
        if (!editing || query.length < 2 || (composing && search == 0)) return@LaunchedEffect
        if (search == 0) delay(500)
        if (system.isEmpty()) {
            try {
                system = systemPlaces(context, query, origin)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Some devices have no working geocoder. Explicit online search stays available.
            }
        }
    }
    val waitingForLocation = firstRequest || requesting || locating
    LaunchedEffect(query, search, editing, waitingForLocation) {
        if (!activeQuery || search == 0 || waitingForLocation || !loading) return@LaunchedEffect
        try {
            online = searchPhoton(query, origin?.takeIf { context.hasPlacePermission() })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = true
        } finally {
            loading = false
        }
    }
    fun submit() {
        if (query.isBlank() || loading) return
        focus.clearFocus()
        editing = true
        error = false
        loading = true
        search++
    }

    Row(
        Modifier.fillMaxWidth()
            .glasmioGroupedListSeparator(separator, visible = true, horizontalInset = 20.dp)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).padding(vertical = 14.dp)) {
            if (field.text.isEmpty()) {
                CalendarText(stringResource(R.string.hint_custom_location), NewReminderPalette.placeholderText(), 16.sp)
            }
            GlasmioEditableText(
                value = field,
                onValueChange = { next ->
                    if (next.text != field.text) {
                        editing = true
                        onEdit(next.text)
                    }
                    field = next
                },
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit() }),
                textStyle = TextStyle(fontSize = 16.sp, color = colors.content),
                cursorBrush = SolidColor(accent),
            )
        }
        Spacer(Modifier.width(12.dp))
        CalendarText(
            text = stringResource(if (loading) R.string.place_searching else R.string.action_search),
            color = if (query.isEmpty() || loading) secondary else accent,
            fontSize = 16.sp,
            modifier = Modifier.clickable(enabled = query.isNotEmpty() && !loading) { submit() }
                .padding(vertical = 14.dp),
        )
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            CalendarText(stringResource(R.string.place_nearby), colors.content, 16.sp)
            val explanation = when {
                requesting || locating -> R.string.place_locating
                access.preferred && access.asked && !access.granted -> R.string.place_nearby_denied
                locate && origin == null -> R.string.place_no_location
                else -> R.string.place_nearby_info
            }
            CalendarText(stringResource(explanation), secondary, 13.sp)
        }
        GlasmioSwitch(checked = access.enabled, enabled = !loading && !requesting, onCheckedChange = { enabled ->
            access = access.copy(preferred = enabled, granted = context.hasPlacePermission())
            prefs.edit().putBoolean("nearby", enabled).apply()
            if (enabled && !access.granted) requestNearby()
        })
    }
    if (!editing || query.isEmpty()) return
    val choices = remember(query, system, online, origin) { placeChoices(system, online, query, origin) }
    var pageSize by remember(query, search) { mutableIntStateOf(PLACE_PAGE_SIZE) }
    val visibleCount = maxOf(pageSize, exactNameCount(choices, query))
    choices.take(visibleCount).forEach { place ->
        Row(
            Modifier.fillMaxWidth()
                .glasmioGroupedListSeparator(separator, visible = true, horizontalInset = 52.dp)
                .clickable {
                    focus.clearFocus()
                    editing = false
                    field = TextFieldValue(place.name, TextRange(place.name.length))
                    onSelect(place)
                }
                .heightIn(min = 52.dp)
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReminderPinStandIcon(tint = accent, size = 20.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                CalendarText(place.name, colors.content, 16.sp, fontWeight = FontWeight.Medium, maxLines = 2)
                val distance = origin?.let { stringResource(R.string.place_distance, it.distanceKm(place)) }
                val detail = listOfNotNull(distance, place.address.ifBlank { null }).joinToString(" · ")
                if (detail.isNotBlank()) CalendarText(detail, secondary, 13.sp, maxLines = 2)
            }
        }
    }
    if (choices.size > visibleCount) {
        CalendarText(
            stringResource(R.string.place_more, choices.size - visibleCount), accent, 16.sp,
            Modifier.fillMaxWidth().clickable { pageSize = visibleCount + PLACE_PAGE_SIZE }.padding(horizontal = 20.dp, vertical = 12.dp),
        )
    }
    val hint = when {
        error -> R.string.place_search_failed
        search == 0 -> R.string.place_search_hint
        !loading && choices.isEmpty() -> R.string.place_search_empty
        online.isNotEmpty() -> R.string.place_search_attribution
        else -> null
    }
    if (hint != null) {
        CalendarText(stringResource(hint), secondary, 13.sp, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp))
    }
}
