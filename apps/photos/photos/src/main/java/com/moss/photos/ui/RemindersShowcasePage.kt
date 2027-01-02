package com.moss.photos.ui

import android.content.Context
import android.content.Intent
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.ImageView
import androidx.annotation.DrawableRes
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.kyant.capsule.ContinuousRoundedRectangle
import com.moss.photos.R
import com.moss.photos.theme.PhotosPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.progressiveBlurBackdrop
import io.github.neoruaa.glasmio.glass.scrollEdgeContentFade
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdgeState
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private const val REPO_OWNER = "lingqi0001"
private const val REPO_NAME = "AirDone"
private val ALLOWED_UPDATE_HOSTS = setOf(
    "github.com",
    "api.github.com",
    "raw.githubusercontent.com",
    "objects.githubusercontent.com",
    "release-assets.githubusercontent.com",
)

enum class SiblingPromoApp(
    val title: String,
    @DrawableRes val iconRes: Int,
    val packageName: String,
    val tagline: String,
    val manifestPath: String,
    val apkPrefix: String,
    val tagPrefix: String?,
    val localApkFile: String,
    val mediaFolder: String,
    val legacyDemoFolder: String? = null,
    val legacyDemoPrefix: String? = null,
) {
    REMINDERS(
        title = "提醒事项",
        iconRes = R.drawable.ic_promo_reminders,
        packageName = "com.chronotask.reminders",
        tagline = "在 Android 上拥有与 Apple 提醒事项一致的界面与交互，并即时同步至你的 Apple 设备。",
        manifestPath = "update.json",
        apkPrefix = "chrono-reminders-",
        tagPrefix = null,
        localApkFile = "reminders-latest.apk",
        mediaFolder = "docs/images/reminders",
        legacyDemoFolder = "docs/images/chrono",
        legacyDemoPrefix = "demo-",
    ),
    NOTES(
        title = "备忘录",
        iconRes = R.drawable.ic_promo_notes,
        packageName = "com.moss.notes",
        tagline = "同系列原生 Android 应用，界面对齐 Apple 备忘录并直连 iCloud 备忘录实时同步。",
        manifestPath = "update-notes.json",
        apkPrefix = "notes-",
        tagPrefix = "notes-v",
        localApkFile = "notes-latest.apk",
        mediaFolder = "docs/images/notes",
        legacyDemoFolder = "docs/images/chrono",
        legacyDemoPrefix = "demo-notes-",
    ),
    CALENDAR(
        title = "日历",
        iconRes = R.drawable.ic_promo_calendar,
        packageName = "com.moss.calendar",
        tagline = "同系列原生 Android 应用，界面对齐 Apple 日历，支持农历、日程与 iCloud 同步。",
        manifestPath = "update-calendar.json",
        apkPrefix = "calendar-",
        tagPrefix = "calendar-v",
        localApkFile = "calendar-latest.apk",
        mediaFolder = "docs/images/calendar",
    ),
}

private fun isAllowedDownloadUrl(raw: String): Boolean {
    val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return false
    if (!uri.scheme.equals("https", ignoreCase = true)) return false
    val host = uri.host?.lowercase() ?: return false
    return host in ALLOWED_UPDATE_HOSTS || host.endsWith(".githubusercontent.com")
}

private fun appReleasesUri(tag: String? = null): Uri = Uri.Builder()
    .scheme("https")
    .authority("github.com")
    .appendPath(REPO_OWNER)
    .appendPath(REPO_NAME)
    .appendPath("releases")
    .apply {
        if (!tag.isNullOrBlank()) {
            appendPath("tag")
            appendPath(tag)
        }
    }
    .build()

private fun openExternalUri(context: Context, uri: Uri) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private data class ShowcaseData(
    val tagline: String,
    val mediaUrls: List<String>,
)

private sealed interface DownloadPhase {
    data object Idle : DownloadPhase
    data object Checking : DownloadPhase
    data class Downloading(val percent: Int) : DownloadPhase
    data object ReadyToInstall : DownloadPhase
    data class Error(val message: String) : DownloadPhase
}

/**
 * Shared sibling-app showcase & direct GitHub Releases APK downloader for
 * both **提醒事项** (`update.json` / `chrono-reminders-*.apk`) and **备忘录** (`update-notes.json` / `notes-*.apk`).
 */
@Composable
fun SiblingAppShowcasePage(
    app: SiblingPromoApp,
    onBack: () -> Unit,
    onNotice: (String, Boolean) -> Unit,
) {
    val colors = GlasmioTheme.colors
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val pageBg = colors.groupedBackground
    val listState = rememberLazyListState()
    val scrollEdgeState = rememberGlasmioHeaderScrollEdgeState(listState)
    val topBlurActive by remember { derivedStateOf { scrollEdgeState.value > 0f } }
    val context = LocalContext.current

    var showDownloadSheet by remember(app) { mutableStateOf(false) }
    var reloadKey by remember(app) { mutableIntStateOf(0) }
    var showcase by remember(app) { mutableStateOf<ShowcaseData?>(null) }
    var loadError by remember(app) { mutableStateOf(false) }
    var latestVersion by remember(app) { mutableStateOf<String?>(null) }

    LaunchedEffect(app, reloadKey) {
        loadError = false
        showcase = null
        val fetched = withContext(Dispatchers.IO) { fetchShowcase(app) }
        val target = withContext(Dispatchers.IO) { resolveApkTarget(app) }
        latestVersion = target?.versionName
        if (fetched == null) loadError = true else showcase = fetched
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
                        progress = { scrollEdgeState.value },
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
                item(key = "hero") {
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
                                painter = painterResource(app.iconRes),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(ContinuousRoundedRectangle(13.dp)),
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.title,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.content,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (!latestVersion.isNullOrBlank()) {
                                        "原生 Android 应用 · v$latestVersion"
                                    } else {
                                        "原生 Android 应用"
                                    },
                                    fontSize = 14.sp,
                                    color = colors.secondaryContent,
                                )
                            }
                        }
                        Text(
                            text = showcase?.tagline ?: app.tagline,
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.content,
                        )
                    }
                }

                val current = showcase
                when {
                    current == null && !loadError -> {
                        item(key = "loading") {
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
                                    color = PhotosPalette.Terracotta,
                                )
                                Text("正在加载预览…", fontSize = 14.sp, color = colors.secondaryContent)
                            }
                        }
                    }
                    loadError -> {
                        item(key = "error") {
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
                                    text = "暂时无法加载展示内容，你可以重试或直接前往 GitHub 查看。",
                                    fontSize = 15.sp,
                                    color = colors.secondaryContent,
                                    textAlign = TextAlign.Center,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(PhotosPalette.Terracotta)
                                            .clickable { reloadKey++ }
                                            .padding(horizontal = 18.dp, vertical = 9.dp),
                                    ) {
                                        Text(
                                            text = "重试",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = PhotosPalette.TerracottaOnPrimary,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.separator.copy(alpha = 0.4f))
                                            .clickable { openExternalUri(context, appReleasesUri()) }
                                            .padding(horizontal = 18.dp, vertical = 9.dp),
                                    ) {
                                        Text("打开网页", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.content)
                                    }
                                }
                            }
                        }
                    }
                    current != null && current.mediaUrls.isEmpty() -> {
                        item(key = "empty_media") {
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
                                    text = "暂未上传「${app.title}」专属预览动图",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.content,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = "上传动图至 GitHub 的 ${app.mediaFolder}/ 目录后，此处将自动显示。你可以先直接点击右上角「下载」。",
                                    fontSize = 13.sp,
                                    color = colors.secondaryContent,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                    current != null -> {
                        items(current.mediaUrls.size, key = { idx -> "media_${app.name}_$idx" }) { idx ->
                            ShowcaseMediaCard(url = current.mediaUrls[idx])
                        }
                    }
                }
            }
        },
        overlayContent = {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(statusTop + 66.dp + 32.dp)
                    .progressiveBlurBackdrop(
                        backdrop = LocalGlassBackdrop.current,
                        active = topBlurActive,
                        alpha = { scrollEdgeState.value },
                        maxRadius = 11.dp,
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
                    size = 44.dp,
                    style = GlassSurfaceStyle.Navigation,
                ) {
                    SfIcon("chevron.left", "返回", size = 18.dp, tint = colors.content)
                }
                Text(
                    text = app.title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.content,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                val baseColors = LocalGlassColors.current
                CompositionLocalProvider(LocalGlassColors provides baseColors.copy(prominentContainer = PhotosPalette.Terracotta)) {
                    GlasmioButton(
                        onClick = { showDownloadSheet = true },
                        modifier = Modifier.height(40.dp),
                        style = GlassSurfaceStyle.Navigation,
                        emphasis = GlassEmphasis.Prominent,
                    ) {
                        Text("下载", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = PhotosPalette.TerracottaOnPrimary)
                    }
                }
            }

            if (showDownloadSheet) {
                SiblingAppDownloadSheet(
                    app = app,
                    onDismiss = { showDownloadSheet = false },
                    onNotice = onNotice,
                )
            }
        },
    )
}

@Composable
private fun ShowcaseMediaCard(url: String) {
    val colors = GlasmioTheme.colors
    val context = LocalContext.current
    var drawable by remember(url) { mutableStateOf<Drawable?>(null) }
    var failed by remember(url) { mutableStateOf(false) }

    LaunchedEffect(url) {
        failed = false
        val decoded = withContext(Dispatchers.IO) { loadCachedDrawable(context, url) }
        if (decoded != null) drawable = decoded else failed = true
    }

    DisposableEffect(drawable) {
        val cur = drawable
        if (cur is AnimatedImageDrawable) {
            cur.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
            cur.start()
        }
        onDispose { if (cur is AnimatedImageDrawable) cur.stop() }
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
        val cur = drawable
        if (cur == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = PhotosPalette.Terracotta)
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
                    iv.setImageDrawable(cur)
                    if (cur is AnimatedImageDrawable && !cur.isRunning) {
                        cur.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                        cur.start()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SiblingAppDownloadSheet(
    app: SiblingPromoApp,
    onDismiss: () -> Unit,
    onNotice: (String, Boolean) -> Unit,
) {
    val colors = GlasmioTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var phase by remember(app) { mutableStateOf<DownloadPhase>(DownloadPhase.Idle) }
    var resolvedTag by remember(app) { mutableStateOf<String?>(null) }

    fun startDownload() {
        if (phase is DownloadPhase.Checking || phase is DownloadPhase.Downloading) return
        phase = DownloadPhase.Checking
        scope.launch {
            runCatching {
                val target = withContext(Dispatchers.IO) { resolveApkTarget(app) }
                    ?: error("「${app.title}」暂未在 GitHub Releases 发布安装包，可先前往网页查看")
                resolvedTag = target.tag
                downloadApk(context, target, app.localApkFile) { pct ->
                    phase = DownloadPhase.Downloading(pct)
                }
            }.onSuccess { file ->
                phase = DownloadPhase.ReadyToInstall
                launchInstaller(context, file, onNotice)
            }.onFailure { err ->
                phase = DownloadPhase.Error(err.message?.takeIf { it.isNotBlank() } ?: "下载失败，请稍后重试")
            }
        }
    }
    val installedLaunch = remember(app) { context.packageManager.getLaunchIntentForPackage(app.packageName) }

    GlasmioBottomSheet(
        onDismissRequest = onDismiss,
        visible = true,
        fitContent = true,
        title = app.title,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(app.iconRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(64.dp)
                    .clip(ContinuousRoundedRectangle(16.dp)),
            )
            Spacer(Modifier.height(14.dp))
            Text(app.title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.content)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "来自 GitHub Releases ($REPO_OWNER/$REPO_NAME) 的原生 Android 安装包。",
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = colors.secondaryContent,
                textAlign = TextAlign.Center,
            )

            when (val cur = phase) {
                is DownloadPhase.Downloading -> {
                    Spacer(Modifier.height(16.dp))
                    LinearProgressIndicator(
                        progress = { (cur.percent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = PhotosPalette.Terracotta,
                        trackColor = colors.separator,
                    )
                }
                is DownloadPhase.Error -> {
                    Spacer(Modifier.height(12.dp))
                    Text(cur.message, fontSize = 13.sp, color = PhotosPalette.DestructiveRed, textAlign = TextAlign.Center)
                }
                else -> Unit
            }

            Spacer(Modifier.height(20.dp))
            val isBusy = phase is DownloadPhase.Checking || phase is DownloadPhase.Downloading
            val label = when (val cur = phase) {
                DownloadPhase.Idle, is DownloadPhase.Error -> "立即下载安装"
                DownloadPhase.Checking -> "正在检查最新版本…"
                is DownloadPhase.Downloading -> "正在下载 ${cur.percent}%"
                DownloadPhase.ReadyToInstall -> "正在启动安装器…"
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(CircleShape)
                    .background(if (isBusy) PhotosPalette.Terracotta.copy(alpha = 0.7f) else PhotosPalette.Terracotta)
                    .clickable(enabled = !isBusy, onClick = ::startDownload),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = PhotosPalette.TerracottaOnPrimary)
            }
            if (installedLaunch != null) {
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(CircleShape)
                        .background(colors.separator.copy(alpha = 0.35f))
                        .clickable {
                            onDismiss()
                            runCatching {
                                context.startActivity(installedLaunch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("打开${app.title}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.content)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "前往 GitHub Releases 页面",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = colors.secondaryContent,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        onDismiss()
                        openExternalUri(context, appReleasesUri(resolvedTag))
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

private data class ApkTarget(
    val url: String,
    val sha256: String?,
    val versionName: String? = null,
    val tag: String? = null,
)

private fun resolveApkTarget(app: SiblingPromoApp): ApkTarget? {
    val hexSha = Regex("^[0-9a-f]{64}$")
    val manifestUrl = "https://raw.githubusercontent.com/$REPO_OWNER/$REPO_NAME/main/${app.manifestPath}"
    fetchJsonObject(manifestUrl)?.let { json ->
        val candidate = listOf("apkUrl", "apk_url", "downloadUrl", "download_url", "url")
            .firstNotNullOfOrNull { key ->
                json.optString(key).takeIf { isAllowedDownloadUrl(it) && it.endsWith(".apk", ignoreCase = true) }
            }
        val sha = json.optString("sha256").trim().lowercase().takeIf { hexSha.matches(it) }
        val ver = json.optString("versionName").trim().takeIf { it.isNotEmpty() }
        val tag = json.optString("tag").trim().takeIf { it.isNotEmpty() }
        if (candidate != null) return ApkTarget(candidate, sha, ver, tag)
    }

    if (app.tagPrefix != null) {
        val listApi = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases?per_page=20"
        val releases = fetchJsonArray(listApi) ?: return null
        for (i in 0 until releases.length()) {
            val rel = releases.optJSONObject(i) ?: continue
            val tag = rel.optString("tag_name").trim()
            if (!tag.startsWith(app.tagPrefix)) continue
            val assets = rel.optJSONArray("assets") ?: continue
            for (j in 0 until assets.length()) {
                val asset = assets.optJSONObject(j) ?: continue
                val name = asset.optString("name")
                val dl = asset.optString("browser_download_url")
                if (!name.endsWith(".apk", ignoreCase = true) || !name.startsWith(app.apkPrefix, ignoreCase = true)) continue
                if (!isAllowedDownloadUrl(dl)) continue
                val sha = asset.optString("digest").trim().removePrefix("sha256:").lowercase().takeIf { hexSha.matches(it) }
                return ApkTarget(dl, sha, tag.removePrefix(app.tagPrefix), tag)
            }
        }
        return null
    }

    val latestApi = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"
    fetchJsonObject(latestApi)?.let { json ->
        val tag = json.optString("tag_name").trim().takeIf { it.isNotEmpty() }
        val assets = json.optJSONArray("assets") ?: return null
        var fallback: ApkTarget? = null
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name")
            val dl = asset.optString("browser_download_url")
            if (!name.endsWith(".apk", ignoreCase = true) || !isAllowedDownloadUrl(dl)) continue
            val lower = name.lowercase()
            if (lower.startsWith("notes-") || lower.contains("wear")) continue
            val sha = asset.optString("digest").trim().removePrefix("sha256:").lowercase().takeIf { hexSha.matches(it) }
            if (lower.startsWith(app.apkPrefix)) return ApkTarget(dl, sha, tag?.removePrefix("v"), tag)
            if (fallback == null) fallback = ApkTarget(dl, sha, tag?.removePrefix("v"), tag)
        }
        return fallback
    }
    return null
}

private suspend fun downloadApk(
    context: Context,
    target: ApkTarget,
    fileName: String,
    onProgress: (Int) -> Unit,
): File = withContext(Dispatchers.IO) {
    val dir = File(context.cacheDir, "updates").apply { mkdirs() }
    val outFile = File(dir, fileName)
    val partFile = File(dir, "$fileName.part")
    partFile.delete()
    var url = target.url
    var conn: HttpURLConnection? = null
    for (hop in 0..5) {
        if (!isAllowedDownloadUrl(url)) error("不受信任的下载地址")
        val next = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "Photos-Android")
        }
        val code = next.responseCode
        if (code in 301..308 && code != 304) {
            val loc = next.getHeaderField("Location")?.trim().orEmpty()
            next.disconnect()
            if (loc.isEmpty()) error("重定向地址为空")
            url = URI(url).resolve(loc).toString()
        } else {
            conn = next
            break
        }
    }
    val active = conn ?: error("重定向次数过多")
    val digest = MessageDigest.getInstance("SHA-256")
    try {
        if (active.responseCode !in 200..299) error("下载失败 (HTTP ${active.responseCode})")
        val total = active.contentLengthLong
        var readTotal = 0L
        var lastPct = -1
        active.inputStream.use { input ->
            FileOutputStream(partFile).use { output ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    digest.update(buf, 0, n)
                    output.write(buf, 0, n)
                    readTotal += n
                    if (total > 0L) {
                        val pct = ((readTotal * 100L) / total).toInt().coerceIn(0, 100)
                        if (pct != lastPct) {
                            lastPct = pct
                            withContext(Dispatchers.Main) { onProgress(pct) }
                        }
                    }
                }
            }
        }
        val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
        if (target.sha256 != null && actualSha != target.sha256) {
            partFile.delete()
            error("安装包校验失败")
        }
        if (!partFile.renameTo(outFile)) {
            partFile.copyTo(outFile, overwrite = true)
            partFile.delete()
        }
        withContext(Dispatchers.Main) { onProgress(100) }
        outFile
    } catch (t: Throwable) {
        partFile.delete()
        throw t
    } finally {
        active.disconnect()
    }
}

private fun launchInstaller(context: Context, apk: File, onNotice: (String, Boolean) -> Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
        onNotice("请先允许安装未知来源应用", true)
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
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        onNotice("无法启动安装包，请前往 GitHub 页面下载", true)
    }
}

private val BLOCKED_ICON_NAMES = setOf(
    "reminders.png",
    "notes.png",
    "calendar.png",
    "photos.png",
    "download-android.svg",
    "download-wear-os.svg",
)

private val ALLOWED_MEDIA_EXTS = setOf(".gif", ".webp", ".png", ".jpg", ".jpeg")

private fun isValidShowcaseFile(name: String, requiredPrefix: String? = null): Boolean {
    val lower = name.lowercase()
    if (lower in BLOCKED_ICON_NAMES) return false
    if (lower.endsWith(".svg") || lower.contains("icon") || lower.contains("logo") || lower.contains("badge") || lower.contains("shields.io")) return false
    if (ALLOWED_MEDIA_EXTS.none { lower.endsWith(it) }) return false
    if (requiredPrefix != null && !lower.startsWith(requiredPrefix.lowercase())) return false
    return true
}

/**
 * Strict per-app GitHub media resolver preventing cross-app icon/GIF bleed:
 * 1) Explicit `showcaseMedia` URL list inside the app's update manifest (if present).
 * 2) Dedicated folder on GitHub (`docs/images/reminders/`, `docs/images/notes/`, ...).
 *    Any future GIF/WebP uploaded there appears ONLY inside that app's showcase.
 * 3) Legacy fallback strictly restricted to `demo-` (Reminders) / `demo-notes-` (Notes)
 *    animated files inside `docs/images/chrono/`, NEVER scraping all README `<img>` tags.
 */
private fun fetchShowcase(app: SiblingPromoApp): ShowcaseData? {
    // 1. Optional explicit manifest list (`showcaseMedia`)
    val manifestUrl = "https://raw.githubusercontent.com/$REPO_OWNER/$REPO_NAME/main/${app.manifestPath}"
    fetchJsonObject(manifestUrl)?.optJSONArray("showcaseMedia")?.let { arr ->
        val explicit = buildList {
            for (i in 0 until arr.length()) {
                val u = arr.optString(i).trim()
                if (u.startsWith("https://") && isAllowedDownloadUrl(u) && isValidShowcaseFile(u.substringAfterLast('/'))) {
                    add(u)
                }
            }
        }
        if (explicit.isNotEmpty()) {
            return ShowcaseData(tagline = app.tagline, mediaUrls = explicit.take(12))
        }
    }

    // 2. Dedicated app folder on GitHub (`docs/images/reminders/`, `docs/images/notes/`, etc.)
    fetchJsonArray("https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/contents/${app.mediaFolder}")?.let { files ->
        val folderUrls = buildList {
            for (i in 0 until files.length()) {
                val obj = files.optJSONObject(i) ?: continue
                if (obj.optString("type") != "file") continue
                val name = obj.optString("name")
                val dl = obj.optString("download_url")
                if (isValidShowcaseFile(name) && dl.startsWith("https://")) {
                    add(dl)
                }
            }
        }
        if (folderUrls.isNotEmpty()) {
            return ShowcaseData(tagline = app.tagline, mediaUrls = folderUrls.sorted().take(12))
        }
    }

    // 3. Strict legacy folder fallback (only `demo-*.webp/gif` for Reminders; `demo-notes-*.webp/gif` for Notes)
    val legacyFolder = app.legacyDemoFolder
    val legacyPrefix = app.legacyDemoPrefix
    if (legacyFolder != null && legacyPrefix != null) {
        val files = fetchJsonArray("https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/contents/$legacyFolder")
            ?: return null
        val demoUrls = buildList {
            for (i in 0 until files.length()) {
                val obj = files.optJSONObject(i) ?: continue
                if (obj.optString("type") != "file") continue
                val name = obj.optString("name")
                val dl = obj.optString("download_url")
                val lower = name.lowercase()
                if (!isValidShowcaseFile(name, requiredPrefix = legacyPrefix)) continue
                if (app == SiblingPromoApp.REMINDERS && (lower.contains("note") || lower.contains("calendar") || lower.contains("photo"))) continue
                if (dl.startsWith("https://") && (lower.endsWith(".gif") || lower.endsWith(".webp"))) {
                    add(dl)
                }
            }
        }
        return ShowcaseData(tagline = app.tagline, mediaUrls = demoUrls.sorted().take(12))
    }

    return ShowcaseData(tagline = app.tagline, mediaUrls = emptyList())
}

private fun fetchText(urlString: String): String? = runCatching {
    val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 15_000
        setRequestProperty("User-Agent", "Photos-Android")
    }
    try {
        if (conn.responseCode !in 200..299) return@runCatching null
        conn.inputStream.bufferedReader().use { it.readText() }
    } finally {
        conn.disconnect()
    }
}.getOrNull()

private fun fetchJsonObject(urlString: String): JSONObject? = fetchText(urlString)?.let { runCatching { JSONObject(it) }.getOrNull() }

private fun fetchJsonArray(urlString: String): JSONArray? = fetchText(urlString)?.let { runCatching { JSONArray(it) }.getOrNull() }

private fun loadCachedDrawable(context: Context, urlString: String): Drawable? = runCatching {
    val cacheDir = File(context.cacheDir, "sibling_showcase").apply { mkdirs() }
    val file = File(cacheDir, "media_${urlString.hashCode().toUInt().toString(16)}.bin")
    if (!file.exists() || file.length() == 0L) {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "Photos-Android")
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            val tmp = File(cacheDir, "${file.name}.tmp")
            conn.inputStream.use { input -> FileOutputStream(tmp).use { output -> input.copyTo(output) } }
            if (tmp.length() > 0L) tmp.renameTo(file)
        } finally {
            conn.disconnect()
        }
    }
    if (!file.exists() || file.length() == 0L) return@runCatching null
    ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
        val maxW = 1080
        if (info.size.width > maxW) {
            decoder.setTargetSize(maxW, (info.size.height.toLong() * maxW / info.size.width).toInt().coerceAtLeast(1))
        }
    }
}.getOrNull()
