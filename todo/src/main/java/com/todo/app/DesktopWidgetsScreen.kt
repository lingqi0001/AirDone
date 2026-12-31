package com.todo.app


import android.app.Activity
import android.app.AppOpsManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.view.LayoutInflater
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.LayoutRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.graphics.TransformOrigin
import com.kyant.capsule.ContinuousRoundedRectangle
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.glass.GlassSurface
import com.kyant.shapes.Capsule
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.shape.CircleShape
import android.view.View
import kotlin.math.roundToInt
import io.github.neoruaa.glasmio.ui.GlasmioSwitch

/*
 * In-app widget library: a gallery of every home-screen widget (live thumbnails, grouped by category, searchable),
 */

private enum class WidgetCategory(@param:StringRes val titleRes: Int) {
    Reminders(R.string.wl_cat_reminders),
}

private data class DesktopWidgetSpec(
    val key: String,
    val category: WidgetCategory,
    @param:StringRes val nameRes: Int,
    @param:DrawableRes val previewRes: Int,
    @param:LayoutRes val previewLayout: Int?,
    val providerClass: Class<out AppWidgetProvider>,
    val configClass: Class<out Activity>? = null,
)

private val DesktopWidgetSpecs = listOf(
    DesktopWidgetSpec("reminders", WidgetCategory.Reminders, R.string.desktop_reminders_name, R.drawable.desktop_reminders_preview,
        null, DesktopRemindersWidget::class.java, DesktopRemindersConfiguration::class.java),
)

private val ThumbSize = 112.dp
private val LocalThumbSize = androidx.compose.runtime.compositionLocalOf { ThumbSize }
private val BrandClay = Color(0xFFD07252)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DesktopWidgetsScreen(pageBackgroundColor: Color) {
    val context = LocalContext.current
    val colors = GlasmioTheme.colors
    val manager = remember(context) { AppWidgetManager.getInstance(context) }

    var query by remember { mutableStateOf(TextFieldValue()) }
    var searchActive by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf<WidgetCategory?>(null) }
    val q = query.text.trim()
    val specNames = DesktopWidgetSpecs.associate { it.key to stringResource(it.nameRes) }
    val remindersOnlySpecs = DesktopWidgetSpecs.filter { it.category == WidgetCategory.Reminders }
    val shownSpecs = remindersOnlySpecs.filter {
        q.isEmpty() || specNames.getValue(it.key).contains(q, ignoreCase = true) ||
            context.getString(it.category.titleRes).contains(q, ignoreCase = true)
    }
    fun countOf(c: WidgetCategory) = remindersOnlySpecs.count { it.category == c }

    AboutPageShell(
        title = stringResource(R.string.desktop_widgets_title),
        pageBackgroundColor = pageBackgroundColor,
    ) {
        item(key = "search") {
            LibrarySearchField(
                query = query, onQueryChange = { query = it }, active = searchActive,
                onActiveChange = { searchActive = it },
                onClose = { query = TextFieldValue(); searchActive = false },
                placeholder = stringResource(R.string.wl_search),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp),
            )
        }
        item(key = "chips") {
            // Reminders-only build: only Reminders desktop widgets are available.
            val onlyCategory = WidgetCategory.Reminders
            if (category != onlyCategory) category = onlyCategory
        }
        item(key = "miui-tip") {
            val shortcutBlocked = remember(context) { isMiuiShortcutBlocked(context) }
            if (shortcutBlocked) MiuiBlockedCard(context)
        }
        val visible = listOf(WidgetCategory.Reminders)
        var any = false
        visible.forEach { c ->
            val specs = shownSpecs.filter { it.category == c }
            if (specs.isEmpty()) return@forEach
            any = true
            item(key = "sec-${c.name}") {
                Column(Modifier.fillMaxWidth().padding(top = 22.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                            SecondaryPageHeading(stringResource(c.titleRes), colors.content, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(8.dp))
                            Text(specs.size.toString(), color = colors.secondaryContent, fontSize = 14.sp)
                        Spacer(Modifier.weight(1f))
                        if (category == null) {
                            Text(
                                stringResource(R.string.wl_see_all) + " ›",
                                color = BrandClay, fontSize = 15.sp,
                                modifier = Modifier.clickable {
                                    category = c
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    val cells: List<@Composable () -> Unit> =
                        specs.map { spec ->
                            @Composable {
                                ThumbCell(specNames.getValue(spec.key), { requestPinWidget(context, manager, spec) }) {
                                    SpecPreview(spec, LocalThumbSize.current)
                                }
                            }
                        }
                    if (category == null) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(cells.size) { cells[it]() }
                        }
                    } else {
                        // Fill the row edge to edge: as many equal columns as fit (at least 3), no gap on the right.
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val gap = 12.dp
                            val cols = ((maxWidth + gap) / (96.dp + gap)).toInt().coerceAtLeast(3)
                            val cell = (maxWidth - gap * (cols - 1)) / cols
                            CompositionLocalProvider(LocalThumbSize provides cell) {
                                FlowRow(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(gap),
                                    verticalArrangement = Arrangement.spacedBy(18.dp),
                                    maxItemsInEachRow = cols,
                                ) { cells.forEach { it() } }
                            }
                        }
                    }
                }
            }
        }
        if (!any) item(key = "empty") {
            Text(
                stringResource(R.string.wl_no_results), color = colors.secondaryContent, fontSize = 15.sp,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(32.dp),
            )
        }
        item(key = "bottom-space") { Spacer(Modifier.height(32.dp)) }
    }
}

/** Thumbnail + name below it. */
@Composable
private fun ThumbCell(name: String, onClick: () -> Unit, thumb: @Composable () -> Unit) {
    val size = LocalThumbSize.current
    Column(Modifier.width(size).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) { thumb() }
        Spacer(Modifier.height(6.dp))
        Text(
            name, color = GlasmioTheme.colors.content, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
    }
}

/** Same liquid-glass pill as the home edit mode's "Add Widget" button and hidden smart-list chips. */
@Composable
private fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    GlasmioButton(
        onClick = onClick, sampleBackdrop = false,
        emphasis = if (selected) GlassEmphasis.Prominent else GlassEmphasis.Regular,
        navigationSurfaceColor = BrandClay.takeIf { selected },
    ) {
        Text(label, color = if (selected) Color.White else GlasmioTheme.colors.content, maxLines = 1)
    }
}

/**
 * In-page search: the same light glass capsule as the app's list search (GlasmioBottomSearchBar), following the
 * theme, with its close button springing in the same way.
 */
@Composable
private fun LibrarySearchField(
    query: TextFieldValue,
    onQueryChange: (TextFieldValue) -> Unit,
    active: Boolean,
    onActiveChange: (Boolean) -> Unit,
    onClose: () -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val colors = GlasmioTheme.colors
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(active) { if (active) runCatching { focusRequester.requestFocus() } else focusManager.clearFocus() }
    BackHandler(enabled = active, onBack = onClose)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        GlassSurface(
            modifier = Modifier.weight(1f).height(48.dp),
            shape = Capsule(), sampleBackdrop = false,
            onClick = { onActiveChange(true); runCatching { focusRequester.requestFocus() } },
        ) {
            Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                SfIcon("magnifyingglass", null, tint = colors.secondaryContent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.text.isEmpty()) Text(placeholder, style = TextStyle(fontSize = 17.sp), color = colors.tertiaryContent, maxLines = 1)
                    BasicTextField(
                        value = query, onValueChange = onQueryChange, singleLine = true,
                        textStyle = TextStyle(fontSize = 17.sp, color = colors.content),
                        cursorBrush = SolidColor(BrandClay),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
                            .onFocusChanged { if (it.isFocused && !active) onActiveChange(true) },
                    )
                }
                if (query.text.isNotEmpty()) {
                    Box(
                        Modifier.size(22.dp).clip(CircleShape).background(colors.tertiaryContent.copy(alpha = 0.35f))
                            .clickable { onQueryChange(TextFieldValue()) },
                        contentAlignment = Alignment.Center,
                    ) { SfIcon("xmark", stringResource(R.string.action_clear), tint = Color.White, modifier = Modifier.size(12.dp)) }
                }
            }
        }
        AnimatedVisibility(
            visible = active,
            enter = expandHorizontally(spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow), expandFrom = Alignment.Start) + fadeIn(tween(180)),
            exit = shrinkHorizontally(tween(200), shrinkTowards = Alignment.Start) + fadeOut(tween(150)),
        ) {
            Row {
                Spacer(Modifier.width(10.dp))
                GlasmioIconButton(onClick = { focusManager.clearFocus(); onClose() }, size = 48.dp, sampleBackdrop = false) {
                    SfIcon("xmark", stringResource(R.string.search_close), tint = colors.content, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun MiuiBlockedCard(context: Context) {
    val colors = GlasmioTheme.colors
    val cardColor = if (colors.isDark) Color(0xFF1C1C1E) else Color.White
    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp)
            .reminderGroupedCard(Modifier.clip(ContinuousRoundedRectangle(18.dp)).background(cardColor))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SfIcon(
                systemName = "exclamationmark.triangle", contentDescription = null, tint = Color(0xFFFF9500),
                modifier = Modifier.padding(top = 2.dp).size(18.dp),
            )
            Text(stringResource(R.string.desktop_widgets_miui_shortcut_blocked), color = colors.secondaryContent, fontSize = 13.sp, lineHeight = 19.sp)
        }
        Box(
            Modifier.calendarChip(Color(0xFFFF9500), RoundedCornerShape(999.dp))
                .clickable { openAppPermissionSettings(context) }
                .padding(horizontal = 14.dp, vertical = 7.dp),
        ) {
            Text(stringResource(R.string.desktop_widgets_open_perm_settings), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** The provider's own preview layout (what the launcher's picker shows), else its preview image. */
@Composable
private fun SpecPreview(spec: DesktopWidgetSpec, size: Dp) {
    val shape = ContinuousRoundedRectangle(size * 0.2f)
    val layout = spec.previewLayout
    if (layout == null) {
        Image(
            painterResource(spec.previewRes), contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(shape),
        )
    } else {
        InflatedPreview(layout, size, size, Modifier.clip(shape))
    }
}

/**
 * Inflates a RemoteViews-style layout at launcher size (170dp tall per 2 cells), draws it once into a bitmap and
 * scales that uniformly into the box, so nothing is offset or clipped.
 */
@Composable
private fun InflatedPreview(@LayoutRes layout: Int, width: Dp, height: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val configuration = LocalConfiguration.current
    val bitmap = remember(layout, width, height, density, configuration) {
        runCatching {
            val hPx = (170f * density).roundToInt()
            val wPx = (hPx * (width.value / height.value)).roundToInt()
            val root = FrameLayout(context)
            LayoutInflater.from(context).inflate(layout, root, true)
            root.measure(View.MeasureSpec.makeMeasureSpec(wPx, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(hPx, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, wPx, hPx)
            Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888).also { root.draw(android.graphics.Canvas(it)) }.asImageBitmap()
        }.getOrNull()
    }
    Box(modifier.size(width, height)) {
        if (bitmap != null) Image(bitmap, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
    }
}

private fun isMiuiShortcutBlocked(context: Context): Boolean {
    val isXiaomi = Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true) ||
        Build.BRAND.equals("Xiaomi", ignoreCase = true) ||
        Build.BRAND.equals("Redmi", ignoreCase = true) ||
        Build.BRAND.equals("POCO", ignoreCase = true)
    if (!isXiaomi) return false
    return runCatching {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val method = AppOpsManager::class.java.getMethod(
            "checkOpNoThrow",
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
            String::class.java,
        )
        val mode = method.invoke(ops, 10017, Process.myUid(), context.packageName) as Int
        mode != AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)
}

private fun openAppPermissionSettings(context: Context) {
    val miuiIntent = Intent("miui.intent.action.APP_PERM_EDITOR").apply {
        putExtra("extra_pkgname", context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(miuiIntent) }
        .onFailure { runCatching { context.startActivity(fallback) } }
}

private fun requestPinWidget(
    context: Context,
    manager: AppWidgetManager,
    spec: DesktopWidgetSpec,
) {
    if (isMiuiShortcutBlocked(context)) {
        Toast.makeText(
            context,
            context.getString(R.string.desktop_widgets_miui_shortcut_blocked),
            Toast.LENGTH_LONG,
        ).show()
        openAppPermissionSettings(context)
        return
    }
    val provider = ComponentName(context, spec.providerClass)
    if (manager.isRequestPinAppWidgetSupported) {
        val requested = manager.requestPinAppWidget(provider, null, null)
        Toast.makeText(
            context,
            context.getString(
                if (requested) R.string.desktop_widgets_pinned_hint
                else R.string.desktop_widgets_pin_unsupported
            ),
            Toast.LENGTH_SHORT,
        ).show()
    } else {
        Toast.makeText(
            context,
            context.getString(R.string.desktop_widgets_pin_unsupported),
            Toast.LENGTH_LONG,
        ).show()
    }
}
