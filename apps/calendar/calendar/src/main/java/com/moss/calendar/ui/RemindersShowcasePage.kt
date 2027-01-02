package com.moss.calendar.ui

import android.content.Context
import android.content.Intent
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.ImageView
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.kyant.capsule.ContinuousRoundedRectangle
import com.moss.calendar.R
import com.moss.calendar.data.CalendarAboutConfig
import com.moss.calendar.theme.CalendarPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

private data class CalendarRemindersShowcaseData(
    val tagline: String,
    val mediaUrls: List<String>,
)

private sealed interface CalendarRemindersDownloadPhase {
    data object Idle : CalendarRemindersDownloadPhase
    data object Checking : CalendarRemindersDownloadPhase
    data class Downloading(val percent: Int) : CalendarRemindersDownloadPhase
    data object ReadyToInstall : CalendarRemindersDownloadPhase
    data class Error(val message: String) : CalendarRemindersDownloadPhase
}

@Composable
internal fun CalendarRemindersShowcasePage(
    onBack: () -> Unit,
) {
    val colors = GlasmioTheme.colors
    val context = LocalContext.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val pageBg = colors.groupedBackground
    val listState = rememberLazyListState()
    val blurDistPx = with(LocalDensity.current) { 24.dp.toPx() }
    val scrollEdgeProgress by remember(blurDistPx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / blurDistPx).coerceIn(0f, 1f)
        }
    }
    var showDownloadDrawer by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var showcase by remember { mutableStateOf<CalendarRemindersShowcaseData?>(null) }
    var loadError by remember { mutableStateOf(false) }

    LaunchedEffect(reloadKey) {
        loadError = false
        showcase = null
        val fetched = withContext(Dispatchers.IO) {
            fetchRemindersShowcaseData()
        }
        if (fetched == null) {
            loadError = true
        } else {
            showcase = fetched
        }
    }

    GlasmioBackdropHost(
        modifier = Modifier.fillMaxSize(),
        sampledContent = {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .background(pageBg)
                    .scrollEdgeContentFade(
                        progress = { scrollEdgeProgress },
                        headerHeight = statusTop + 62.dp,
                        headerTop = statusTop,
                        solidBackgroundColor = pageBg,
                    )
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(
                    top = statusTop + 72.dp,
                    bottom = navBottom + 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "reminders-hero") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ContinuousRoundedRectangle(22.dp))
                            .background(colors.elevatedBackground)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(R.drawable.ic_promo_reminders),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(ContinuousRoundedRectangle(13.dp)),
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.promo_download_reminders_title),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.content,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.promo_download_reminders_subtitle),
                                    fontSize = 14.sp,
                                    color = colors.secondaryContent,
                                )
                            }
                        }

                        val tagline = showcase?.tagline
                            ?: "Create & edit on Android with the same UI as Apple Reminders and view everything instantly on your Apple devices."
                        Text(
                            text = tagline,
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.content,
                        )
                    }
                }

                val currentShowcase = showcase
                when {
                    currentShowcase == null && !loadError -> {
                        item(key = "reminders-loading") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 2.5.dp,
                                    color = CalendarPalette.Red,
                                )
                                Text(
                                    text = stringResource(R.string.promo_reminders_loading_showcase),
                                    fontSize = 14.sp,
                                    color = colors.secondaryContent,
                                )
                            }
                        }
                    }
                    loadError -> {
                        item(key = "reminders-error") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(ContinuousRoundedRectangle(20.dp))
                                    .background(colors.elevatedBackground)
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.promo_reminders_showcase_error),
                                    fontSize = 15.sp,
                                    color = colors.secondaryContent,
                                    textAlign = TextAlign.Center,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(CalendarPalette.Red)
                                            .clickable { reloadKey++ }
                                            .padding(horizontal = 18.dp, vertical = 9.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.promo_reminders_retry),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.separator.copy(alpha = 0.4f))
                                            .clickable {
                                                openUriSafely(context, CalendarAboutConfig.remindersReleasesUri())
                                            }
                                            .padding(horizontal = 18.dp, vertical = 9.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.promo_reminders_view_web),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.content,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    currentShowcase != null -> {
                        items(currentShowcase.mediaUrls.size, key = { idx -> "showcase_media_$idx" }) { idx ->
                            GitHubAnimatedMediaCard(url = currentShowcase.mediaUrls[idx])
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
                        .height(statusTop + 92.dp)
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
                        .padding(top = statusTop + 8.dp, start = 16.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlasmioIconButton(
                        onClick = onBack,
                        style = GlassSurfaceStyle.Navigation,
                        size = 46.dp,
                    ) {
                        SfIcon("chevron.left", stringResource(R.string.action_back), tint = colors.content, size = 23.dp)
                    }
                    Text(
                        text = stringResource(R.string.promo_download_reminders_title),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.content,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp),
                    )
                    AccentDownloadGlassButton(
                        label = stringResource(R.string.promo_reminders_download_short),
                        onClick = { showDownloadDrawer = true },
                    )
                }
            }
            if (showDownloadDrawer) {
                CalendarRemindersDownloadDrawer(
                    onDismiss = { showDownloadDrawer = false },
                )
            }
        },
    )
}

@Composable
private fun AccentDownloadGlassButton(
    label: String,
    onClick: () -> Unit,
) {
    val baseColors = LocalGlassColors.current
    CompositionLocalProvider(
        LocalGlassColors provides baseColors.copy(
            prominentContainer = CalendarPalette.Red,
        ),
    ) {
        GlasmioButton(
            onClick = onClick,
            modifier = Modifier.height(44.dp),
            style = GlassSurfaceStyle.Navigation,
            emphasis = GlassEmphasis.Prominent,
        ) {
            Text(
                text = label,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun GitHubAnimatedMediaCard(url: String) {
    val colors = GlasmioTheme.colors
    val context = LocalContext.current
    var drawable by remember(url) { mutableStateOf<Drawable?>(null) }
    var failed by remember(url) { mutableStateOf(false) }

    LaunchedEffect(url) {
        failed = false
        val decoded = withContext(Dispatchers.IO) {
            loadCachedAnimatedDrawable(context, url)
        }
        if (decoded != null) {
            drawable = decoded
        } else {
            failed = true
        }
    }

    DisposableEffect(drawable) {
        val current = drawable
        if (current is AnimatedImageDrawable) {
            current.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
            current.start()
        }
        onDispose {
            if (current is AnimatedImageDrawable) { current.stop() }
        }
    }

    if (failed) return

    val shape = ContinuousRoundedRectangle(20.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.elevatedBackground)
            .border(0.5.dp, colors.separator.copy(alpha = 0.5f), shape),
    ) {
        val currentDrawable = drawable
        if (currentDrawable == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                    color = CalendarPalette.Red,
                )
            }
        } else {
            AndroidView(
                factory = { ctx ->
                    ImageView(ctx).apply {
                        adjustViewBounds = true
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                },
                update = { iv ->
                    iv.setImageDrawable(currentDrawable)
                    if (currentDrawable is AnimatedImageDrawable && !currentDrawable.isRunning) {
                        currentDrawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                        currentDrawable.start()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CalendarRemindersDownloadDrawer(onDismiss: () -> Unit) {
    val colors = GlasmioTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf<CalendarRemindersDownloadPhase>(CalendarRemindersDownloadPhase.Idle) }
    val errorFallback = stringResource(R.string.promo_reminders_download_error)
    val permissionHint = stringResource(R.string.promo_reminders_install_permission)

    fun startDirectDownload() {
        if (phase is CalendarRemindersDownloadPhase.Checking || phase is CalendarRemindersDownloadPhase.Downloading) return
        phase = CalendarRemindersDownloadPhase.Checking
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val apkUrl = resolveRemindersApkUrl() ?: error(errorFallback)
                    downloadRemindersApk(context, apkUrl) { pct ->
                        phase = CalendarRemindersDownloadPhase.Downloading(pct)
                    }
                }
            }
            result.onSuccess { apkFile ->
                phase = CalendarRemindersDownloadPhase.ReadyToInstall
                launchApkInstaller(context, apkFile, permissionHint)
            }.onFailure { err ->
                phase = CalendarRemindersDownloadPhase.Error(
                    err.message?.takeIf { it.isNotBlank() } ?: errorFallback,
                )
            }
        }
    }

    GlasmioBottomSheet(
        onDismissRequest = onDismiss,
        visible = true,
        fitContent = true,
        title = stringResource(R.string.promo_download_reminders_title),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_promo_reminders),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(64.dp)
                    .clip(ContinuousRoundedRectangle(16.dp)),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.promo_download_reminders_title),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = colors.content,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.promo_download_reminders_subtitle),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = colors.secondaryContent,
                textAlign = TextAlign.Center,
            )

            when (val current = phase) {
                is CalendarRemindersDownloadPhase.Downloading -> {
                    Spacer(Modifier.height(16.dp))
                    LinearProgressIndicator(
                        progress = { (current.percent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = CalendarPalette.Red,
                        trackColor = colors.separator,
                    )
                }
                is CalendarRemindersDownloadPhase.Error -> {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = current.message,
                        fontSize = 13.sp,
                        color = CalendarPalette.Red,
                        textAlign = TextAlign.Center,
                    )
                }
                else -> Unit
            }

            Spacer(Modifier.height(20.dp))
            val isBusy = phase is CalendarRemindersDownloadPhase.Checking || phase is CalendarRemindersDownloadPhase.Downloading
            val buttonLabel = when (val current = phase) {
                CalendarRemindersDownloadPhase.Idle,
                is CalendarRemindersDownloadPhase.Error,
                -> stringResource(R.string.promo_reminders_download_button)
                CalendarRemindersDownloadPhase.Checking -> stringResource(R.string.promo_reminders_checking)
                is CalendarRemindersDownloadPhase.Downloading -> stringResource(R.string.promo_reminders_downloading, current.percent)
                CalendarRemindersDownloadPhase.ReadyToInstall -> stringResource(R.string.promo_reminders_installing)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(CircleShape)
                    .background(
                        if (isBusy) CalendarPalette.Red.copy(alpha = 0.72f)
                        else CalendarPalette.Red,
                    )
                    .clickable(enabled = !isBusy, onClick = ::startDirectDownload),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = buttonLabel,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.promo_reminders_view_web),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = colors.secondaryContent,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        onDismiss()
                        openUriSafely(context, CalendarAboutConfig.remindersReleasesUri())
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun openUriSafely(context: Context, uri: Uri) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    }.onFailure {
        Toast.makeText(context, context.getString(R.string.settings_open_link_error), Toast.LENGTH_SHORT).show()
    }
}

private fun fetchRemindersShowcaseData(): CalendarRemindersShowcaseData? {
    val owner = CalendarAboutConfig.remindersRepoOwner
    val repo = CalendarAboutConfig.remindersRepoName
    var rawBranch = "main"
    var markdown: String? = null

    for (branch in listOf("main", "master")) {
        val readmeUrl = Uri.Builder()
            .scheme("https")
            .authority("raw.githubusercontent.com")
            .appendPath(owner)
            .appendPath(repo)
            .appendPath(branch)
            .appendPath("README.md")
            .build()
            .toString()
        val text = fetchPlainText(readmeUrl)
        if (!text.isNullOrBlank()) {
            rawBranch = branch
            markdown = text
            break
        }
    }

    if (markdown.isNullOrBlank()) {
        val apiUrl = Uri.Builder()
            .scheme("https")
            .authority("api.github.com")
            .appendPath("repos")
            .appendPath(owner)
            .appendPath(repo)
            .appendPath("readme")
            .build()
            .toString()
        val json = fetchJsonObject(apiUrl)
        val dlUrl = json?.optString("download_url")?.takeIf { it.startsWith("http") }
        if (dlUrl != null) { markdown = fetchPlainText(dlUrl) }
    }

    val content = markdown ?: return null
    return parseReadmeToShowcase(content, owner, repo, rawBranch)
}

private fun fetchPlainText(urlString: String): String? = runCatching {
    val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = true
        connectTimeout = 10_000
        readTimeout = 15_000
        requestMethod = "GET"
        setRequestProperty("User-Agent", "Calendar-Android")
    }
    try {
        if (conn.responseCode !in 200..299) return@runCatching null
        conn.inputStream.bufferedReader().use { it.readText() }
    } finally {
        conn.disconnect()
    }
}.getOrNull()

private fun parseReadmeToShowcase(
    markdown: String,
    owner: String,
    repo: String,
    branch: String,
): CalendarRemindersShowcaseData {
    val mediaUrls = mutableListOf<String>()
    val seenUrls = mutableSetOf<String>()
    val mdImageRegex = Regex("!\\[([^\\]]*)\\]\\(([^)\\s]+)(?:\\s+\"[^\"]*\")?\\)")
    val htmlImgRegex = Regex("<img[^>]*src=\"([^\"]+)\"[^>]*>", RegexOption.IGNORE_CASE)
    val htmlAltRegex = Regex("alt=\"([^\"]*)\"", RegexOption.IGNORE_CASE)
    val htmlWidthRegex = Regex("width=\"?(\\d+)\"?", RegexOption.IGNORE_CASE)
    val linkRegex = Regex("\\[([^\\]]+)\\]\\([^)]+\\)")
    val htmlTagRegex = Regex("<[^>]+>")

    fun isIconOrBadge(url: String, alt: String, widthPx: Int?): Boolean {
        val lowerUrl = url.lowercase()
        val lowerAlt = alt.lowercase()
        if (lowerUrl.contains("shields.io") || lowerUrl.contains("badge") || lowerUrl.endsWith(".svg")) return true
        val fileName = lowerUrl.substringAfterLast('/').substringBefore('?')
        if (
            fileName.contains("icon") ||
            fileName.contains("logo") ||
            fileName.contains("ic_launcher") ||
            fileName.contains("favicon") ||
            lowerAlt.contains("app icon") ||
            lowerAlt == "icon" ||
            lowerAlt == "logo"
        ) return true
        if (widthPx != null && widthPx <= 200 && !lowerUrl.endsWith(".gif")) return true
        return false
    }

    fun addMedia(rawSrc: String, alt: String, widthPx: Int? = null) {
        val resolved = resolveGitHubMediaUrl(rawSrc.trim(), owner, repo, branch) ?: return
        if (isIconOrBadge(resolved, alt, widthPx)) return
        if (seenUrls.add(resolved)) {
            mediaUrls.add(resolved)
        }
    }

    var tagline: String? = null
    var inCodeBlock = false
    for (rawLine in markdown.lines()) {
        val line = rawLine.trim()
        if (line.startsWith("```")) {
            inCodeBlock = !inCodeBlock
            continue
        }
        if (inCodeBlock || line.isEmpty()) continue

        mdImageRegex.findAll(line).forEach { m ->
            addMedia(m.groupValues[2], m.groupValues[1])
        }
        htmlImgRegex.findAll(line).forEach { m ->
            val tag = m.value
            val alt = htmlAltRegex.find(tag)?.groupValues?.getOrNull(1).orEmpty()
            val widthPx = htmlWidthRegex.find(tag)?.groupValues?.getOrNull(1)?.toIntOrNull()
            addMedia(m.groupValues[1], alt, widthPx)
        }

        if (tagline == null && !line.startsWith("#") && !line.startsWith("|") && !line.startsWith("---") && !line.startsWith("<!--")) {
            val cleaned = line
                .replace(mdImageRegex, "")
                .replace(linkRegex, "$1")
                .replace(htmlTagRegex, "")
                .replace("**", "")
                .replace("__", "")
                .replace("`", "")
                .trim()
            val lower = cleaned.lowercase()
            if (
                cleaned.length >= 35 &&
                (lower.contains("apple reminders") || lower.contains("apple device")) &&
                !lower.contains("android 10") &&
                !lower.contains("wear os")
            ) {
                tagline = cleaned
            }
        }
    }

    return CalendarRemindersShowcaseData(
        tagline = tagline
            ?: "Create & edit on Android with the same UI as Apple Reminders and view everything instantly on your Apple devices.",
        mediaUrls = mediaUrls,
    )
}

private fun resolveGitHubMediaUrl(src: String, owner: String, repo: String, branch: String): String? {
    if (src.isBlank()) return null
    if (src.startsWith("http://") || src.startsWith("https://")) {
        val uri = runCatching { Uri.parse(src) }.getOrNull() ?: return src
        if (uri.host.equals("github.com", ignoreCase = true)) {
            val segs = uri.pathSegments
            if (segs.size >= 5 && segs[2] == "blob") {
                val builder = Uri.Builder()
                    .scheme("https")
                    .authority("raw.githubusercontent.com")
                    .appendPath(segs[0])
                    .appendPath(segs[1])
                for (i in 3 until segs.size) { builder.appendPath(segs[i]) }
                return builder.build().toString()
            }
        }
        return src
    }
    val cleanPath = src.removePrefix("./").removePrefix("/")
    val builder = Uri.Builder()
        .scheme("https")
        .authority("raw.githubusercontent.com")
        .appendPath(owner)
        .appendPath(repo)
        .appendPath(branch)
    cleanPath.split("/").filter { it.isNotBlank() }.forEach { builder.appendPath(it) }
    return builder.build().toString()
}

private fun loadCachedAnimatedDrawable(context: Context, urlString: String): Drawable? = runCatching {
    val cacheDir = File(context.cacheDir, "reminders_showcase").apply { mkdirs() }
    val file = File(cacheDir, "media_${urlString.hashCode().toUInt().toString(16)}.bin")
    if (!file.exists() || file.length() == 0L) {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 30_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Calendar-Android")
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            val tmp = File(cacheDir, "${file.name}.tmp")
            conn.inputStream.use { input ->
                FileOutputStream(tmp).use { output -> input.copyTo(output) }
            }
            if (tmp.length() > 0L) tmp.renameTo(file)
        } finally {
            conn.disconnect()
        }
    }
    if (!file.exists() || file.length() == 0L) return@runCatching null
    val source = ImageDecoder.createSource(file)
    ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
        val maxW = 1080
        if (info.size.width > maxW) {
            val targetH = (info.size.height.toLong() * maxW / info.size.width).toInt().coerceAtLeast(1)
            decoder.setTargetSize(maxW, targetH)
        }
    }
}.getOrNull()

private fun resolveRemindersApkUrl(): String? {
    val manifestUrl = Uri.Builder()
        .scheme("https")
        .authority("raw.githubusercontent.com")
        .appendPath(CalendarAboutConfig.remindersRepoOwner)
        .appendPath(CalendarAboutConfig.remindersRepoName)
        .appendPath("main")
        .appendPath("update.json")
        .build()
        .toString()

    fetchJsonObject(manifestUrl)?.let { json ->
        val candidate = listOf("apkUrl", "apk_url", "downloadUrl", "download_url", "url")
            .firstNotNullOfOrNull { key -> json.optString(key).takeIf { it.startsWith("http") && it.endsWith(".apk", ignoreCase = true) } }
        if (candidate != null) return candidate
    }

    val latestReleaseApiUrl = Uri.Builder()
        .scheme("https")
        .authority("api.github.com")
        .appendPath("repos")
        .appendPath(CalendarAboutConfig.remindersRepoOwner)
        .appendPath(CalendarAboutConfig.remindersRepoName)
        .appendPath("releases")
        .appendPath("latest")
        .build()
        .toString()

    fetchJsonObject(latestReleaseApiUrl)?.let { json ->
        val assets = json.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name")
            val dl = asset.optString("browser_download_url")
            if (name.endsWith(".apk", ignoreCase = true) && dl.startsWith("http")) {
                return dl
            }
        }
    }
    return null
}

private fun fetchJsonObject(urlString: String): JSONObject? = runCatching {
    val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 10_000
        requestMethod = "GET"
        setRequestProperty("Accept", "application/json")
        setRequestProperty("User-Agent", "Calendar-Android")
    }
    try {
        if (conn.responseCode !in 200..299) return@runCatching null
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        JSONObject(text)
    } finally {
        conn.disconnect()
    }
}.getOrNull()

private fun downloadRemindersApk(
    context: Context,
    apkUrl: String,
    onProgress: (Int) -> Unit,
): File {
    val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
    val targetFile = File(updatesDir, "reminders-latest.apk")
    val conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = true
        connectTimeout = 15_000
        readTimeout = 30_000
        requestMethod = "GET"
        setRequestProperty("User-Agent", "Calendar-Android")
    }
    try {
        if (conn.responseCode !in 200..299) {
            error("HTTP ${conn.responseCode}")
        }
        val total = conn.contentLengthLong
        var downloaded = 0L
        var lastPct = -1
        conn.inputStream.use { input ->
            FileOutputStream(targetFile).use { output ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    downloaded += read
                    if (total > 0L) {
                        val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                        if (pct != lastPct) {
                            lastPct = pct
                            onProgress(pct)
                        }
                    }
                }
            }
        }
        onProgress(100)
        return targetFile
    } finally {
        conn.disconnect()
    }
}

private fun launchApkInstaller(context: Context, apkFile: File, permissionHint: String) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
        Toast.makeText(context, permissionHint, Toast.LENGTH_LONG).show()
        runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, context.getString(R.string.promo_reminders_download_error), Toast.LENGTH_SHORT).show()
    }
}
