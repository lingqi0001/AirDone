package com.moss.calendar.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.kyant.capsule.ContinuousRoundedRectangle
import com.moss.calendar.R
import com.moss.calendar.data.CalendarAboutConfig
import com.moss.calendar.theme.CalendarPalette
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

internal enum class CalendarCompanionApp(
    @StringRes val titleRes: Int,
    @DrawableRes val iconRes: Int,
    val packageName: String,
    val manifestPath: String,
    val apkPrefix: String,
    val tagPrefix: String,
    val accent: Color,
    val accentInk: Color,
) {
    NOTES(
        titleRes = R.string.promo_download_notes_title,
        iconRes = R.drawable.ic_promo_notes,
        packageName = "com.moss.notes",
        manifestPath = "update-notes.json",
        apkPrefix = "notes-",
        tagPrefix = "notes-v",
        accent = Color(0xFFD69F00),
        accentInk = Color(0xFF1F1A00),
    ),
    PHOTOS(
        titleRes = R.string.promo_download_photos_title,
        iconRes = R.drawable.ic_promo_photos,
        packageName = "com.moss.photos",
        manifestPath = "update-photos.json",
        apkPrefix = "photos-",
        tagPrefix = "photos-v",
        accent = CalendarPalette.Red,
        accentInk = Color.White,
    ),
}

private data class CompanionApkTarget(
    val url: String,
    val sha256: String?,
    val versionName: String?,
    val tag: String?,
)

private sealed interface CompanionDownloadPhase {
    data object Idle : CompanionDownloadPhase
    data object Checking : CompanionDownloadPhase
    data class Downloading(val percent: Int) : CompanionDownloadPhase
    data object ReadyToInstall : CompanionDownloadPhase
    data class Error(val message: String) : CompanionDownloadPhase
}

private val ALLOWED_COMPANION_HOSTS = setOf(
    "github.com",
    "api.github.com",
    "raw.githubusercontent.com",
    "objects.githubusercontent.com",
    "release-assets.githubusercontent.com",
)
private val HEX_SHA256 = Regex("^[0-9a-f]{64}$")

private fun isAllowedCompanionUrl(raw: String): Boolean {
    val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return false
    if (!uri.scheme.equals("https", ignoreCase = true)) return false
    if (uri.userInfo != null) return false
    val host = uri.host?.lowercase(Locale.ROOT) ?: return false
    return host in ALLOWED_COMPANION_HOSTS
}

@Composable
internal fun CalendarCompanionDownloadSheet(
    app: CalendarCompanionApp?,
    onDismiss: () -> Unit,
) {
    val active = app ?: return
    val colors = GlasmioTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val title = stringResource(active.titleRes)
    val repoOwner = CalendarAboutConfig.remindersRepoOwner
    val repoName = CalendarAboutConfig.remindersRepoName
    var phase by remember(active) { mutableStateOf<CompanionDownloadPhase>(CompanionDownloadPhase.Idle) }
    var resolvedTag by remember(active) { mutableStateOf<String?>(null) }
    val installedLaunch = remember(active) { context.packageManager.getLaunchIntentForPackage(active.packageName) }

    fun startDownload() {
        if (phase is CompanionDownloadPhase.Checking || phase is CompanionDownloadPhase.Downloading) return
        phase = CompanionDownloadPhase.Checking
        scope.launch {
            runCatching {
                val target = withContext(Dispatchers.IO) { resolveCompanionApk(repoOwner, repoName, active) }
                    ?: error("「$title」暂未在 GitHub Releases 发布安装包，可先前往网页查看")
                resolvedTag = target.tag
                downloadCompanionApkFile(context, active, target) { pct ->
                    phase = CompanionDownloadPhase.Downloading(pct)
                }
            }.onSuccess { apk ->
                phase = CompanionDownloadPhase.ReadyToInstall
                launchCompanionApkInstaller(context, apk)
            }.onFailure { err ->
                phase = CompanionDownloadPhase.Error(err.message?.takeIf { it.isNotBlank() } ?: "下载失败，请稍后重试")
            }
        }
    }

    GlasmioBottomSheet(
        visible = true,
        onDismissRequest = onDismiss,
        fitContent = true,
        title = title,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(active.iconRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(64.dp)
                    .clip(ContinuousRoundedRectangle(16.dp)),
            )
            Spacer(Modifier.height(14.dp))
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.content)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "来自 GitHub Releases ($repoOwner/$repoName) 的原生 Android 安装包。",
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = colors.secondaryContent,
                textAlign = TextAlign.Center,
            )

            when (val cur = phase) {
                is CompanionDownloadPhase.Downloading -> {
                    Spacer(Modifier.height(16.dp))
                    LinearProgressIndicator(
                        progress = { (cur.percent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = active.accent,
                        trackColor = colors.separator,
                    )
                }
                is CompanionDownloadPhase.Error -> {
                    Spacer(Modifier.height(12.dp))
                    Text(cur.message, fontSize = 13.sp, color = CalendarPalette.Red, textAlign = TextAlign.Center)
                }
                else -> Unit
            }

            Spacer(Modifier.height(20.dp))
            val isBusy = phase is CompanionDownloadPhase.Checking || phase is CompanionDownloadPhase.Downloading
            val label = when (val cur = phase) {
                CompanionDownloadPhase.Idle, is CompanionDownloadPhase.Error -> "立即下载安装"
                CompanionDownloadPhase.Checking -> "正在检查最新版本…"
                is CompanionDownloadPhase.Downloading -> "正在下载 ${cur.percent}%"
                CompanionDownloadPhase.ReadyToInstall -> "正在启动安装器…"
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(CircleShape)
                    .background(if (isBusy) active.accent.copy(alpha = 0.72f) else active.accent)
                    .clickable(enabled = !isBusy, onClick = ::startDownload),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = active.accentInk)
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
                            runCatching { context.startActivity(installedLaunch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("打开$title", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.content)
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
                        val url = if (!resolvedTag.isNullOrBlank()) {
                            "https://github.com/$repoOwner/$repoName/releases/tag/$resolvedTag"
                        } else {
                            "https://github.com/$repoOwner/$repoName/releases"
                        }
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun resolveCompanionApk(owner: String, repo: String, app: CalendarCompanionApp): CompanionApkTarget? {
    val manifestUrl = "https://raw.githubusercontent.com/$owner/$repo/main/${app.manifestPath}?ts=${System.currentTimeMillis()}"
    companionHttpGet(manifestUrl)?.let { raw ->
        runCatching {
            val obj = JSONObject(raw)
            val tag = obj.optString("tag").trim()
            val apkUrl = obj.optString("apkUrl").trim()
            val sha = obj.optString("sha256").trim().lowercase(Locale.ROOT).takeIf { HEX_SHA256.matches(it) }
            val ver = obj.optString("versionName").trim().takeIf { it.isNotEmpty() }
            if (tag.startsWith(app.tagPrefix) &&
                isAllowedCompanionUrl(apkUrl) &&
                apkUrl.substringAfterLast('/').startsWith(app.apkPrefix, ignoreCase = true)
            ) {
                return CompanionApkTarget(apkUrl, sha, ver, tag)
            }
        }
    }
    val apiRaw = companionHttpGet("https://api.github.com/repos/$owner/$repo/releases?per_page=20") ?: return null
    return runCatching {
        val arr = JSONArray(apiRaw)
        for (i in 0 until arr.length()) {
            val rel = arr.optJSONObject(i) ?: continue
            if (rel.optBoolean("draft", false) || rel.optBoolean("prerelease", false)) continue
            val tag = rel.optString("tag_name").trim()
            if (!tag.startsWith(app.tagPrefix)) continue
            val assets = rel.optJSONArray("assets") ?: continue
            for (j in 0 until assets.length()) {
                val a = assets.optJSONObject(j) ?: continue
                val name = a.optString("name").trim()
                val dl = a.optString("browser_download_url").trim()
                if (!name.startsWith(app.apkPrefix, ignoreCase = true) || !name.endsWith(".apk", ignoreCase = true)) continue
                if (!isAllowedCompanionUrl(dl)) continue
                val sha = a.optString("digest").trim().removePrefix("sha256:").lowercase(Locale.ROOT).takeIf { HEX_SHA256.matches(it) }
                return@runCatching CompanionApkTarget(dl, sha, tag.removePrefix(app.tagPrefix), tag)
            }
        }
        null
    }.getOrNull()
}

private fun companionHttpGet(url: String): String? = runCatching {
    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 10_000
        requestMethod = "GET"
        setRequestProperty("Accept", "application/json")
        setRequestProperty("User-Agent", "Calendar-Android")
    }
    try {
        if (conn.responseCode !in 200..299) null else conn.inputStream.bufferedReader().use { it.readText() }
    } finally {
        conn.disconnect()
    }
}.getOrNull()

private suspend fun downloadCompanionApkFile(
    context: Context,
    app: CalendarCompanionApp,
    target: CompanionApkTarget,
    onProgress: (Int) -> Unit,
): File = withContext(Dispatchers.IO) {
    if (!isAllowedCompanionUrl(target.url)) error("下载链接不受信任")
    val dir = File(context.cacheDir, "updates").apply { mkdirs() }
    val outFile = File(dir, "${app.apkPrefix}companion.apk")
    val partFile = File(dir, "${outFile.name}.part")
    partFile.delete()
    var current = target.url
    var conn: HttpURLConnection? = null
    repeat(5) {
        val next = (URL(current).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 12_000
            readTimeout = 20_000
            setRequestProperty("User-Agent", "Calendar-Android")
        }
        val code = next.responseCode
        if (code in setOf(301, 302, 303, 307, 308)) {
            val loc = next.getHeaderField("Location").orEmpty()
            next.disconnect()
            if (!isAllowedCompanionUrl(loc)) error("重定向地址不受信任")
            current = loc
        } else {
            conn = next
            return@repeat
        }
    }
    val active = conn ?: error("重定向次数过多")
    val digest = MessageDigest.getInstance("SHA-256")
    try {
        if (active.responseCode !in 200..299) error("下载失败 (HTTP ${active.responseCode})")
        val total = active.contentLengthLong.coerceAtLeast(1L)
        var done = 0L
        var lastPct = -1
        active.inputStream.use { input ->
            FileOutputStream(partFile).use { output ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    done += n
                    digest.update(buf, 0, n)
                    output.write(buf, 0, n)
                    val pct = ((done * 100L) / total.coerceAtLeast(done)).toInt().coerceIn(0, 100)
                    if (pct != lastPct) {
                        lastPct = pct
                        withContext(Dispatchers.Main) { onProgress(pct) }
                    }
                }
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (target.sha256 != null && actual != target.sha256) {
            partFile.delete()
            error("安装包校验失败")
        }
        if (!partFile.renameTo(outFile)) {
            partFile.copyTo(outFile, overwrite = true)
            partFile.delete()
        }
        outFile
    } catch (t: Throwable) {
        partFile.delete()
        throw t
    } finally {
        active.disconnect()
    }
}

private fun launchCompanionApkInstaller(context: Context, apk: File) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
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
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
