package com.todo.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButton
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioSheetGroupedListStyle
import io.github.neoruaa.glasmio.ui.GlasmioSheetToolbarButton
import io.github.neoruaa.glasmio.ui.GlasmioSheetTopToolbar
import io.github.neoruaa.glasmio.ui.LocalGlasmioSheetContentPadding
import io.github.neoruaa.glasmio.ui.LocalGlasmioSheetGroupedListStyle
import io.github.neoruaa.glasmio.ui.rememberGlasmioSheetState
import androidx.compose.foundation.background
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

internal data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val tag: String,
    val apkUrl: String,
    val sha256: String,
    val sizeBytes: Long,
    val notes: String,
    val notesByLocale: Map<String, String> = emptyMap(),
    val publishedAt: String = "",
) {
    fun notesForLocale(locale: Locale): String {
        if (notesByLocale.isEmpty()) return notes
        val normalized = notesByLocale.entries.associate { (k, v) ->
            k.trim().replace('_', '-').lowercase(Locale.ROOT) to v.trim()
        }.filterValues { it.isNotEmpty() }
        val lang = locale.language.lowercase(Locale.ROOT)
        val script = locale.script.lowercase(Locale.ROOT)
        val country = locale.country.lowercase(Locale.ROOT)
        val candidates = buildList {
            if (lang.isNotEmpty() && script.isNotEmpty() && country.isNotEmpty()) add("$lang-$script-$country")
            if (lang.isNotEmpty() && script.isNotEmpty()) add("$lang-$script")
            if (lang.isNotEmpty() && country.isNotEmpty()) add("$lang-$country")
            if (lang == "zh") {
                val isHant = script == "hant" || country in setOf("tw", "hk", "mo")
                add(if (isHant) "zh-hant" else "zh-hans")
            }
            if (lang.isNotEmpty()) add(lang)
            add("en")
        }
        for (key in candidates) {
            normalized[key]?.let { return it }
        }
        return notes.ifBlank { normalized.values.firstOrNull().orEmpty() }
    }
}

internal sealed class AppUpdateUiState {
    data object Idle : AppUpdateUiState()
    data object Checking : AppUpdateUiState()
    data class UpToDate(val versionName: String) : AppUpdateUiState()
    data class Available(val info: AppUpdateInfo) : AppUpdateUiState()
    data class Downloading(
        val info: AppUpdateInfo,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val verifying: Boolean = false,
    ) : AppUpdateUiState() {
        val fraction: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
        val percent: Int
            get() = (fraction * 100f).toInt().coerceIn(0, 100)
    }

    data class NeedsInstallPermission(val info: AppUpdateInfo, val apkFile: File) : AppUpdateUiState()
    data class ReadyToInstall(val info: AppUpdateInfo, val apkFile: File) : AppUpdateUiState()
    data class Failed(val message: String, val info: AppUpdateInfo? = null) : AppUpdateUiState()
}

internal object AppUpdater {
    private const val PREFS = "todo_app_updates"
    private const val KEY_AUTO_CHECK = "auto_check_enabled"
    private const val KEY_LAST_CHECK_MS = "last_check_ms"
    private const val KEY_IGNORED_CODE = "ignored_version_code"

    const val AUTO_CHECK_COOLDOWN_MS: Long = 12L * 60L * 60L * 1000L
    private const val MAX_REDIRECTS = 5
    internal const val MAX_APK_BYTES: Long = 250L * 1024L * 1024L
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000

    private val ALLOWED_UPDATE_HOSTS = setOf(
        "github.com",
        "raw.githubusercontent.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
    )
    internal val HEX_SHA256 = Regex("^[0-9a-f]{64}$")
    private val APK_VERSION_CODE_REGEX = Regex("""-(\d{5,})\.apk$""")
    private val BODY_VERSION_CODE_REGEX = Regex("""versionCode\s*[:=]\s*(\d{5,})""", RegexOption.IGNORE_CASE)

    fun manifestUrl(repo: String): String =
        "https://raw.githubusercontent.com/$repo/main/update.json"

    fun latestReleaseApiUrl(repo: String): String =
        "https://api.github.com/repos/$repo/releases/latest"

    fun releasesPageUrl(repo: String, tag: String? = null): String =
        if (!tag.isNullOrBlank()) "https://github.com/$repo/releases/tag/$tag"
        else "https://github.com/$repo/releases"

    fun isAllowedUpdateUrl(raw: String): Boolean {
        val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (uri.userInfo != null) return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        return host in ALLOWED_UPDATE_HOSTS
    }

    // The releases API serves metadata only. Never use it as an APK source.
    internal fun isAllowedMetadataUrl(raw: String): Boolean =
        isAllowedUpdateUrl(raw) ||
            raw == latestReleaseApiUrl(BuildConfig.UPDATE_REPO) ||
            raw == notesReleasesApiUrl(BuildConfig.UPDATE_REPO)

    internal fun notesReleasesApiUrl(repo: String): String =
        "https://api.github.com/repos/$repo/releases?per_page=20"

    fun isNewerUpdate(
        info: AppUpdateInfo,
        currentVersionCode: Int,
        ignoredVersionCode: Int,
        respectIgnored: Boolean,
    ): Boolean {
        if (info.versionCode <= currentVersionCode) return false
        if (respectIgnored && info.versionCode == ignoredVersionCode) return false
        return true
    }

    fun shouldAutoCheck(
        autoEnabled: Boolean,
        lastCheckMs: Long,
        nowMs: Long,
        cooldownMs: Long = AUTO_CHECK_COOLDOWN_MS,
    ): Boolean {
        if (!autoEnabled) return false
        if (lastCheckMs <= 0L) return true
        return nowMs - lastCheckMs >= cooldownMs
    }

    fun parseUpdateManifest(raw: String): AppUpdateInfo? = runCatching {
        val obj = JSONObject(raw)
        val versionCode = obj.optInt("versionCode", 0)
        val versionName = obj.optString("versionName").trim()
        val tag = obj.optString("tag").trim().ifBlank { "v$versionName" }
        val apkUrl = obj.optString("apkUrl").trim()
        val sha256 = obj.optString("sha256").trim().lowercase(Locale.ROOT)
        val sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L)
        val notes = obj.optString("notes").trim()
        val notesByLocale = parseNotesByLocaleObject(obj.optJSONObject("notesByLocale"))
        val publishedAt = obj.optString("publishedAt").trim()
        if (versionCode <= 0 || versionName.isEmpty()) return null
        if (!isAllowedUpdateUrl(apkUrl)) return null
        if (!HEX_SHA256.matches(sha256)) return null
        if (sizeBytes > MAX_APK_BYTES) return null
        AppUpdateInfo(versionCode, versionName, tag, apkUrl, sha256, sizeBytes, notes, notesByLocale, publishedAt)
    }.getOrNull()

    private fun parseNotesByLocaleObject(obj: JSONObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        val out = linkedMapOf<String, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.optString(k).trim()
            if (k.isNotBlank() && v.isNotEmpty()) out[k.trim()] = v
        }
        return out
    }

    internal fun parseReleaseBodyLocales(body: String): Map<String, String> {
        val pattern = Regex("""<!--\s*lang:([a-zA-Z0-9_-]+)\s*-->\s*(.*?)(?=<!--\s*lang:[a-zA-Z0-9_-]+\s*-->|\z)""", setOf(RegexOption.DOT_MATCHES_ALL))
        val out = linkedMapOf<String, String>()
        for (m in pattern.findAll(body)) {
            val tag = m.groupValues[1].trim()
            val text = m.groupValues[2].trim()
            if (tag.isNotEmpty() && text.isNotEmpty()) out[tag] = text
        }
        return out
    }

    fun parseGitHubReleaseFallback(raw: String): AppUpdateInfo? = runCatching {
        val obj = JSONObject(raw)
        val tag = obj.optString("tag_name").trim()
        val versionName = tag.removePrefix("v").removePrefix("V").trim()
        val body = obj.optString("body").trim()
        val publishedAt = obj.optString("published_at").trim()
        val assets = obj.optJSONArray("assets") ?: return null
        var apkUrl = ""
        var apkName = ""
        var sizeBytes = 0L
        var sha256 = ""
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            val name = a.optString("name").trim()
            if (!name.endsWith(".apk", ignoreCase = true)) continue
            val lower = name.lowercase(Locale.ROOT)
            if (lower.startsWith("notes-") || lower.contains("wear")) continue
            val candidateUrl = a.optString("browser_download_url").trim()
            val candidateSize = a.optLong("size", 0L).coerceAtLeast(0L)
            val candidateSha = a.optString("digest").trim().removePrefix("sha256:").lowercase(Locale.ROOT)
            if (lower.startsWith("chrono-reminders-")) {
                apkName = name
                apkUrl = candidateUrl
                sizeBytes = candidateSize
                sha256 = candidateSha
                break
            }
            if (apkName.isEmpty()) {
                apkName = name
                apkUrl = candidateUrl
                sizeBytes = candidateSize
                sha256 = candidateSha
            }
        }
        val versionCode = APK_VERSION_CODE_REGEX.find(apkName)?.groupValues?.get(1)?.toIntOrNull()
            ?: BODY_VERSION_CODE_REGEX.find(body)?.groupValues?.get(1)?.toIntOrNull()
            ?: return null
        if (versionName.isEmpty() || !isAllowedUpdateUrl(apkUrl) || !HEX_SHA256.matches(sha256)) return null
        if (sizeBytes > MAX_APK_BYTES) return null
        val notesByLocale = parseReleaseBodyLocales(body)
        AppUpdateInfo(versionCode, versionName, tag, apkUrl, sha256, sizeBytes, body, notesByLocale, publishedAt)
    }.getOrNull()

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
        else String.format(Locale.US, "%.0f KB", (bytes.toDouble() / 1024.0).coerceAtLeast(1.0))
    }

    internal fun openSafeConnection(startUrl: String, accept: String? = null, metadata: Boolean = false): HttpURLConnection {
        var current = startUrl
        repeat(MAX_REDIRECTS + 1) {
            val allowed = if (metadata) isAllowedMetadataUrl(current) else isAllowedUpdateUrl(current)
            if (!allowed) {
                throw SecurityException("untrusted_url")
            }
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", "ChronoReminders-Android/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Cache-Control", "no-cache")
                if (accept != null) setRequestProperty("Accept", accept)
            }
            val code = conn.responseCode
            if (code in 301..308 && code != 304) {
                val location = conn.getHeaderField("Location")?.trim().orEmpty()
                conn.disconnect()
                if (location.isEmpty()) throw IllegalStateException("empty_redirect")
                current = URI(current).resolve(location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("too_many_redirects")
    }

    fun fetchText(url: String, accept: String? = null): String {
        val conn = openSafeConnection(url, accept, metadata = true)
        try {
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("http_${conn.responseCode}")
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val sb = StringBuilder()
                val buf = CharArray(4096)
                while (sb.length < 512 * 1024) {
                    val n = reader.read(buf)
                    if (n <= 0) break
                    sb.append(buf, 0, n)
                }
                sb.toString()
            }
        } finally {
            conn.disconnect()
        }
    }

    suspend fun fetchLatest(repo: String): AppUpdateInfo? = withContext(Dispatchers.IO) {
        val freshManifestUrl = "${manifestUrl(repo)}?ts=${System.currentTimeMillis()}"
        val manifestResult = runCatching { fetchText(freshManifestUrl) }.getOrNull()
        val fromManifest = manifestResult?.let(::parseUpdateManifest)
        if (fromManifest != null) return@withContext fromManifest
        val apiRaw = fetchText(latestReleaseApiUrl(repo), accept = "application/vnd.github+json")
        parseGitHubReleaseFallback(apiRaw)
    }

    suspend fun downloadApk(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        if (!isAllowedUpdateUrl(info.apkUrl)) throw SecurityException("untrusted_url")
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val finalFile = File(dir, "chrono-reminders-${info.versionCode}-${info.sha256.take(12)}.apk")
        if (finalFile.isFile && finalFile.length() > 0L) {
            if (sha256Hex(finalFile) == info.sha256) {
                return@withContext finalFile
            }
            finalFile.delete()
        }
        val partFile = File(dir, "${finalFile.name}.part")
        partFile.delete()
        val conn = openSafeConnection(info.apkUrl)
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("http_${conn.responseCode}")
            }
            val headerTotal = conn.contentLengthLong.takeIf { it > 0L } ?: info.sizeBytes
            if (headerTotal > MAX_APK_BYTES) {
                throw IllegalStateException("size_limit")
            }
            var downloaded = 0L
            var lastNotify = 0L
            conn.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n <= 0) break
                        downloaded += n
                        if (downloaded > MAX_APK_BYTES) {
                            throw IllegalStateException("size_limit")
                        }
                        digest.update(buf, 0, n)
                        output.write(buf, 0, n)
                        val now = System.currentTimeMillis()
                        if (now - lastNotify >= 100L) {
                            lastNotify = now
                            onProgress(downloaded, headerTotal.coerceAtLeast(downloaded))
                        }
                    }
                    output.flush()
                }
            }
            onProgress(downloaded, headerTotal.coerceAtLeast(downloaded))
            val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
            if (actualHash != info.sha256) {
                partFile.delete()
                throw IllegalStateException("checksum_mismatch")
            }
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            finalFile
        } catch (t: Throwable) {
            partFile.delete()
            throw t
        } finally {
            conn.disconnect()
        }
    }

    sealed class VerifyResult {
        data object Ok : VerifyResult()
        data object PackageMismatch : VerifyResult()
        data object SignatureMismatch : VerifyResult()
    }

    internal fun signerDigests(info: android.content.pm.PackageInfo?): Set<String> {
        val signers = info?.signingInfo?.apkContentsSigners ?: return emptySet()
        return signers.mapTo(mutableSetOf()) { sig ->
            MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
                .joinToString("") { "%02x".format(it) }
        }
    }

    fun verifyDownloadedApk(context: Context, apkFile: File, expectedVersionCode: Int): VerifyResult {
        val pm = context.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val archive = pm.getPackageArchiveInfo(apkFile.absolutePath, flags) ?: return VerifyResult.PackageMismatch
        if (archive.packageName != context.packageName) return VerifyResult.PackageMismatch
        if (archive.longVersionCode < BuildConfig.VERSION_CODE.toLong() ||
            archive.longVersionCode != expectedVersionCode.toLong()
        ) {
            return VerifyResult.PackageMismatch
        }
        val installed = runCatching { pm.getPackageInfo(context.packageName, flags) }.getOrNull()
            ?: return VerifyResult.SignatureMismatch
        val installedDigests = signerDigests(installed)
        val archiveDigests = signerDigests(archive)
        if (installedDigests.isEmpty() || installedDigests != archiveDigests) {
            return VerifyResult.SignatureMismatch
        }
        return VerifyResult.Ok
    }

    fun canInstallPackages(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun launchInstaller(context: Context, apkFile: File): Boolean {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    fun cleanupOldApksAsync(context: Context) {
        val app = context.applicationContext
        AppUpdateController.ioScope.launch {
            runCatching {
                val dir = File(app.cacheDir, "updates")
                if (!dir.isDirectory) return@launch
                val now = System.currentTimeMillis()
                dir.listFiles()?.forEach { file ->
                    when {
                        file.name.endsWith(".part") && now - file.lastModified() > 3600_000L -> file.delete()
                        file.name.startsWith("chrono-reminders-") && file.name.endsWith(".apk") -> {
                            val code = Regex("""chrono-reminders-(\d+)-""").find(file.name)?.groupValues?.get(1)?.toIntOrNull()
                            if (code == null || code <= BuildConfig.VERSION_CODE) {
                                file.delete()
                            }
                        }
                    }
                }
            }
        }
    }

    internal fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun autoCheckEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_AUTO_CHECK, true)
    fun setAutoCheckEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_CHECK, enabled).apply()
    }
    fun lastCheckMs(context: Context): Long = prefs(context).getLong(KEY_LAST_CHECK_MS, 0L)
    fun setLastCheckMs(context: Context, nowMs: Long) {
        prefs(context).edit().putLong(KEY_LAST_CHECK_MS, nowMs).apply()
    }
    fun ignoredVersionCode(context: Context): Int = prefs(context).getInt(KEY_IGNORED_CODE, 0)
    fun setIgnoredVersionCode(context: Context, code: Int) {
        prefs(context).edit().putInt(KEY_IGNORED_CODE, code).apply()
    }
}

internal object AppUpdateController {
    internal val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var state by mutableStateOf<AppUpdateUiState>(AppUpdateUiState.Idle)
        private set
    var dialogVisible by mutableStateOf(false)
        private set

    private var downloadJob: Job? = null
    private var checkJob: Job? = null

    val isEnabled: Boolean
        get() = BuildConfig.UPDATE_REPO.isNotBlank()

    fun checkForUpdates(context: Context, manual: Boolean) {
        val app = context.applicationContext
        val repo = BuildConfig.UPDATE_REPO
        if (repo.isBlank()) return
        if (state is AppUpdateUiState.Checking || state is AppUpdateUiState.Downloading) return
        val now = System.currentTimeMillis()
        if (!manual && !AppUpdater.shouldAutoCheck(AppUpdater.autoCheckEnabled(app), AppUpdater.lastCheckMs(app), now)) {
            return
        }
        checkJob?.cancel()
        state = AppUpdateUiState.Checking
        checkJob = mainScope.launch {
            try {
                val info = AppUpdater.fetchLatest(repo)
                AppUpdater.setLastCheckMs(app, System.currentTimeMillis())
                if (info == null) {
                    state = if (manual) AppUpdateUiState.Failed(app.getString(R.string.app_update_error_network)) else AppUpdateUiState.Idle
                    if (manual) dialogVisible = true
                    return@launch
                }
                val isNewer = AppUpdater.isNewerUpdate(
                    info = info,
                    currentVersionCode = BuildConfig.VERSION_CODE,
                    ignoredVersionCode = AppUpdater.ignoredVersionCode(app),
                    respectIgnored = !manual,
                )
                if (isNewer) {
                    state = AppUpdateUiState.Available(info)
                    dialogVisible = true
                } else {
                    state = AppUpdateUiState.UpToDate(BuildConfig.VERSION_NAME)
                    if (manual) {
                        Toast.makeText(
                            app,
                            app.getString(R.string.app_update_toast_up_to_date, BuildConfig.VERSION_NAME),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            } catch (_: CancellationException) {
                state = AppUpdateUiState.Idle
            } catch (_: Throwable) {
                state = if (manual) AppUpdateUiState.Failed(app.getString(R.string.app_update_error_network)) else AppUpdateUiState.Idle
                if (manual) dialogVisible = true
            }
        }
    }

    fun startDownload(context: Context, info: AppUpdateInfo) {
        val app = context.applicationContext
        if (state is AppUpdateUiState.Downloading) return
        downloadJob?.cancel()
        dialogVisible = true
        state = AppUpdateUiState.Downloading(info, 0L, info.sizeBytes)
        downloadJob = mainScope.launch {
            try {
                val apkFile = AppUpdater.downloadApk(app, info) { done, total ->
                    mainScope.launch {
                        if (state is AppUpdateUiState.Downloading) {
                            state = AppUpdateUiState.Downloading(info, done, total)
                        }
                    }
                }
                state = AppUpdateUiState.Downloading(info, info.sizeBytes.coerceAtLeast(apkFile.length()), info.sizeBytes.coerceAtLeast(apkFile.length()), verifying = true)
                val verify = withContext(Dispatchers.IO) {
                    AppUpdater.verifyDownloadedApk(app, apkFile, info.versionCode)
                }
                when (verify) {
                    AppUpdater.VerifyResult.Ok -> {
                        if (AppUpdater.canInstallPackages(app)) {
                            state = AppUpdateUiState.ReadyToInstall(info, apkFile)
                            AppUpdater.launchInstaller(app, apkFile)
                        } else {
                            state = AppUpdateUiState.NeedsInstallPermission(info, apkFile)
                        }
                    }
                    AppUpdater.VerifyResult.SignatureMismatch -> {
                        apkFile.delete()
                        state = AppUpdateUiState.Failed(app.getString(R.string.app_update_error_signature), info)
                    }
                    AppUpdater.VerifyResult.PackageMismatch -> {
                        apkFile.delete()
                        state = AppUpdateUiState.Failed(app.getString(R.string.app_update_error_package), info)
                    }
                }
            } catch (_: CancellationException) {
                state = AppUpdateUiState.Available(info)
            } catch (t: Throwable) {
                val msg = when (t.message) {
                    "checksum_mismatch" -> app.getString(R.string.app_update_error_checksum)
                    "untrusted_url" -> app.getString(R.string.app_update_error_url)
                    "size_limit" -> app.getString(R.string.app_update_error_size)
                    else -> app.getString(R.string.app_update_error_network)
                }
                state = AppUpdateUiState.Failed(msg, info)
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
    }

    fun installNow(context: Context, info: AppUpdateInfo, apkFile: File) {
        val app = context.applicationContext
        if (!apkFile.isFile) {
            startDownload(app, info)
            return
        }
        if (AppUpdater.canInstallPackages(app)) {
            state = AppUpdateUiState.ReadyToInstall(info, apkFile)
            AppUpdater.launchInstaller(app, apkFile)
        } else {
            state = AppUpdateUiState.NeedsInstallPermission(info, apkFile)
            AppUpdater.openInstallPermissionSettings(app)
        }
    }

    fun resumeInstallIfPermitted(context: Context) {
        val current = state
        if (current is AppUpdateUiState.NeedsInstallPermission && AppUpdater.canInstallPackages(context)) {
            state = AppUpdateUiState.ReadyToInstall(current.info, current.apkFile)
            dialogVisible = true
        }
    }

    fun skipVersion(context: Context, info: AppUpdateInfo) {
        AppUpdater.setIgnoredVersionCode(context, info.versionCode)
        dialogVisible = false
        state = AppUpdateUiState.Idle
    }

    fun openReleasePage(context: Context, info: AppUpdateInfo? = null) {
        val repo = BuildConfig.UPDATE_REPO
        if (repo.isBlank()) return
        val url = AppUpdater.releasesPageUrl(repo, info?.tag)
        openExternalUrl(context, url)
    }

    fun dismissDialog() {
        if (state !is AppUpdateUiState.Downloading) {
            dialogVisible = false
        }
    }

    fun reopenDialog() {
        if (state is AppUpdateUiState.Available ||
            state is AppUpdateUiState.Downloading ||
            state is AppUpdateUiState.ReadyToInstall ||
            state is AppUpdateUiState.NeedsInstallPermission ||
            state is AppUpdateUiState.Failed
        ) {
            dialogVisible = true
        }
    }
}

private val UpdateAccentClay = Color(0xFFD07252)
private val UpdateAccentCream = Color(0xFFF5F1E3)

@Composable
private fun UpdatePrimaryGlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val base = LocalGlassColors.current
    CompositionLocalProvider(LocalGlassColors provides base.copy(prominentContainer = UpdateAccentClay)) {
        GlasmioButton(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            size = GlasmioButtonSize.Large,
            emphasis = GlassEmphasis.Prominent,
        ) {
            Text(text, color = UpdateAccentCream, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun AppUpdateDialog() {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val current = AppUpdateController.state
    var retained by remember { mutableStateOf<AppUpdateUiState>(AppUpdateUiState.Idle) }
    if (current !is AppUpdateUiState.Idle && current !is AppUpdateUiState.Checking && current !is AppUpdateUiState.UpToDate) {
        retained = current
    }
    val visible = AppUpdateController.dialogVisible &&
        current !is AppUpdateUiState.Idle &&
        current !is AppUpdateUiState.Checking &&
        current !is AppUpdateUiState.UpToDate
    val shown = if (visible) current else retained
    val colors = GlasmioTheme.colors
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    val scroll = rememberScrollState()
    val isDownloading = current is AppUpdateUiState.Downloading
    val title = stringResource(R.string.app_update_dialog_title)
    val dismiss = { AppUpdateController.dismissDialog() }

    CompositionLocalProvider(
        LocalGlasmioSheetGroupedListStyle provides GlasmioSheetGroupedListStyle.ToolbarTint,
    ) {
        GlasmioBottomSheet(
            visible = visible,
            sheetState = sheetState,
            onDismissRequest = { if (!isDownloading) dismiss() },
            onDismissAttempt = if (isDownloading) ({}) else null,
            dismissOnBackPress = !isDownloading,
            dismissOnClickOutside = !isDownloading,
            fitContent = true,
            showGrabber = true,
            title = title,
            topBarBlurProgress = sheetScrollBlurProgress(scroll),
            topBar = {
                GlasmioSheetTopToolbar(
                    title = title,
                    actions = {
                        GlasmioSheetToolbarButton(
                            onClick = dismiss,
                            enabled = !isDownloading,
                        ) {
                            SfIcon("xmark", stringResource(R.string.action_close), tint = colors.content)
                        }
                    },
                )
            },
        ) {
            val pad = LocalGlasmioSheetContentPadding.current
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(scroll)
                    .padding(
                        start = 20.dp,
                        end = 20.dp,
                        top = pad.calculateTopPadding() + 8.dp,
                        bottom = pad.calculateBottomPadding() + 20.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (shown) {
                    is AppUpdateUiState.Available -> {
                        val info = shown.info
                        val sizeText = AppUpdater.formatBytes(info.sizeBytes)
                        val notes = info.notesForLocale(locale).ifBlank {
                            stringResource(R.string.app_update_dialog_default_notes)
                        }
                        Text(
                            text = stringResource(R.string.app_update_dialog_version, info.versionName, info.versionCode, sizeText),
                            style = IosTypography.subheadline,
                            color = colors.secondaryContent,
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(ContinuousRoundedRectangle(20.dp))
                                .background(colors.content.copy(alpha = if (colors.isDark) 0.08f else 0.05f))
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.app_update_notes_title),
                                style = IosTypography.footnote.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.secondaryContent,
                            )
                            Text(
                                text = notes,
                                style = IosTypography.body,
                                color = colors.content,
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        UpdatePrimaryGlassButton(
                            text = stringResource(R.string.app_update_action_update),
                            onClick = { AppUpdateController.startDownload(context, info) },
                        )
                        GlasmioAlertButton(
                            text = stringResource(R.string.app_update_action_browser),
                            onClick = { AppUpdateController.openReleasePage(context, info) },
                            modifier = Modifier.fillMaxWidth(),
                            role = GlasmioAlertButtonRole.Secondary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GlasmioAlertButton(
                                text = stringResource(R.string.app_update_action_skip),
                                onClick = { AppUpdateController.skipVersion(context, info) },
                                modifier = Modifier.weight(1f),
                                role = GlasmioAlertButtonRole.Cancel,
                            )
                            GlasmioAlertButton(
                                text = stringResource(R.string.app_update_action_later),
                                onClick = dismiss,
                                modifier = Modifier.weight(1f),
                                role = GlasmioAlertButtonRole.Cancel,
                            )
                        }
                    }
                    is AppUpdateUiState.Downloading -> {
                        val msg = if (shown.verifying) {
                            stringResource(R.string.app_update_dialog_verifying)
                        } else {
                            stringResource(
                                R.string.app_update_dialog_downloading,
                                AppUpdater.formatBytes(shown.downloadedBytes),
                                AppUpdater.formatBytes(shown.totalBytes.coerceAtLeast(shown.downloadedBytes)),
                                shown.percent,
                            )
                        }
                        Text(text = msg, style = IosTypography.body, color = colors.content)
                        if (shown.verifying || shown.totalBytes <= 0L) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = UpdateAccentClay,
                                trackColor = colors.secondaryContent.copy(alpha = 0.2f),
                            )
                        } else {
                            LinearProgressIndicator(
                                progress = { shown.fraction },
                                modifier = Modifier.fillMaxWidth(),
                                color = UpdateAccentClay,
                                trackColor = colors.secondaryContent.copy(alpha = 0.2f),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        GlasmioAlertButton(
                            text = stringResource(R.string.app_update_action_cancel),
                            onClick = { AppUpdateController.cancelDownload() },
                            modifier = Modifier.fillMaxWidth(),
                            role = GlasmioAlertButtonRole.Cancel,
                        )
                    }
                    is AppUpdateUiState.NeedsInstallPermission -> {
                        Text(
                            text = stringResource(R.string.app_update_dialog_permission),
                            style = IosTypography.body,
                            color = colors.content,
                        )
                        Spacer(Modifier.height(4.dp))
                        UpdatePrimaryGlassButton(
                            text = stringResource(R.string.app_update_action_open_settings),
                            onClick = { AppUpdater.openInstallPermissionSettings(context) },
                        )
                        GlasmioAlertButton(
                            text = stringResource(R.string.app_update_action_later),
                            onClick = dismiss,
                            modifier = Modifier.fillMaxWidth(),
                            role = GlasmioAlertButtonRole.Cancel,
                        )
                    }
                    is AppUpdateUiState.ReadyToInstall -> {
                        Text(
                            text = stringResource(R.string.app_update_dialog_ready),
                            style = IosTypography.body,
                            color = colors.content,
                        )
                        Spacer(Modifier.height(4.dp))
                        UpdatePrimaryGlassButton(
                            text = stringResource(R.string.app_update_action_install),
                            onClick = { AppUpdateController.installNow(context, shown.info, shown.apkFile) },
                        )
                        GlasmioAlertButton(
                            text = stringResource(R.string.app_update_action_later),
                            onClick = dismiss,
                            modifier = Modifier.fillMaxWidth(),
                            role = GlasmioAlertButtonRole.Cancel,
                        )
                    }
                    is AppUpdateUiState.Failed -> {
                        val info = shown.info
                        Text(text = shown.message, style = IosTypography.body, color = colors.content)
                        Spacer(Modifier.height(4.dp))
                        UpdatePrimaryGlassButton(
                            text = stringResource(R.string.app_update_action_retry),
                            onClick = {
                                if (info != null) AppUpdateController.startDownload(context, info)
                                else AppUpdateController.checkForUpdates(context, manual = true)
                            },
                        )
                        GlasmioAlertButton(
                            text = stringResource(R.string.app_update_action_browser),
                            onClick = { AppUpdateController.openReleasePage(context, info) },
                            modifier = Modifier.fillMaxWidth(),
                            role = GlasmioAlertButtonRole.Secondary,
                        )
                        GlasmioAlertButton(
                            text = stringResource(R.string.app_update_action_later),
                            onClick = dismiss,
                            modifier = Modifier.fillMaxWidth(),
                            role = GlasmioAlertButtonRole.Cancel,
                        )
                    }
                    else -> Unit
                }
            }
        }
    }
}
