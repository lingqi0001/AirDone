package com.moss.notes

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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

internal data class NotesUpdateInfo(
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

internal sealed class NotesUpdateUiState {
    data object Idle : NotesUpdateUiState()
    data object Checking : NotesUpdateUiState()
    data class UpToDate(val versionName: String) : NotesUpdateUiState()
    data class Available(val info: NotesUpdateInfo) : NotesUpdateUiState()
    data class Downloading(
        val info: NotesUpdateInfo,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val verifying: Boolean = false,
    ) : NotesUpdateUiState() {
        val fraction: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
        val percent: Int
            get() = (fraction * 100f).toInt().coerceIn(0, 100)
    }

    data class NeedsInstallPermission(val info: NotesUpdateInfo, val apkFile: File) : NotesUpdateUiState()
    data class ReadyToInstall(val info: NotesUpdateInfo, val apkFile: File) : NotesUpdateUiState()
    data class Failed(val message: String, val info: NotesUpdateInfo? = null) : NotesUpdateUiState()
}

/**
 * Self-updater for Notes co-hosted inside the AirDone releases repository.
 * Strictly reads `update-notes.json` and `notes-v*` releases; never reads Reminders' `update.json`
 * or `releases/latest`.
 */
internal object NotesAppUpdater {
    private const val PREFS = "notes_app_updates"
    private const val KEY_LAST_CHECK_MS = "last_check_ms"
    private const val KEY_IGNORED_CODE = "ignored_version_code"

    const val AUTO_CHECK_COOLDOWN_MS: Long = 12L * 60L * 60L * 1000L
    private const val MAX_REDIRECTS = 5
    private const val MAX_APK_BYTES: Long = 250L * 1024L * 1024L
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000

    private val ALLOWED_UPDATE_HOSTS = setOf(
        "github.com",
        "raw.githubusercontent.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
    )
    private val HEX_SHA256 = Regex("^[0-9a-f]{64}$")
    private val NOTES_APK_VERSION_CODE_REGEX = Regex("""^notes-.+-(\d+)\.apk$""", RegexOption.IGNORE_CASE)
    private val BODY_VERSION_CODE_REGEX = Regex("""versionCode\s*[:=]\s*(\d+)""", RegexOption.IGNORE_CASE)

    fun manifestUrl(repo: String): String =
        "https://raw.githubusercontent.com/$repo/main/${AppAboutConfig.notesManifestPath}"

    fun releasesApiUrl(repo: String): String =
        "https://api.github.com/repos/$repo/releases?per_page=20"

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

    internal fun isAllowedMetadataUrl(raw: String): Boolean =
        isAllowedUpdateUrl(raw) || raw == releasesApiUrl(BuildConfig.UPDATE_REPO)

    fun isNewerUpdate(
        info: NotesUpdateInfo,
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

    fun parseUpdateManifest(raw: String): NotesUpdateInfo? = runCatching {
        val obj = JSONObject(raw)
        val versionCode = obj.optInt("versionCode", 0)
        val versionName = obj.optString("versionName").trim()
        val tag = obj.optString("tag").trim().ifBlank { "${AppAboutConfig.notesReleaseTagPrefix}$versionName" }
        val apkUrl = obj.optString("apkUrl").trim()
        val sha256 = obj.optString("sha256").trim().lowercase(Locale.ROOT)
        val sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L)
        val notes = obj.optString("notes").trim()
        val notesByLocale = parseNotesByLocaleObject(obj.optJSONObject("notesByLocale"))
        val publishedAt = obj.optString("publishedAt").trim()
        if (versionCode <= 0 || versionName.isEmpty()) return null
        if (!tag.startsWith(AppAboutConfig.notesReleaseTagPrefix)) return null
        if (!isAllowedUpdateUrl(apkUrl)) return null
        if (!apkUrl.substringAfterLast('/').startsWith("notes-", ignoreCase = true)) return null
        if (!HEX_SHA256.matches(sha256)) return null
        if (sizeBytes > MAX_APK_BYTES) return null
        NotesUpdateInfo(versionCode, versionName, tag, apkUrl, sha256, sizeBytes, notes, notesByLocale, publishedAt)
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

    private fun parseReleaseBodyLocales(body: String): Map<String, String> {
        val pattern = Regex(
            """<!--\s*lang:([a-zA-Z0-9_-]+)\s*-->\s*(.*?)(?=<!--\s*lang:[a-zA-Z0-9_-]+\s*-->|\z)""",
            setOf(RegexOption.DOT_MATCHES_ALL),
        )
        val footerPattern = Regex("""(?m)^\s*(?:versionCode\s*[:=]\s*\d+|SHA-256\s*:).*$""")
        val out = linkedMapOf<String, String>()
        for (m in pattern.findAll(body)) {
            val tag = m.groupValues[1].trim()
            val cleaned = m.groupValues[2]
                .replace(footerPattern, "")
                .trim()
            if (tag.isNotEmpty() && cleaned.isNotEmpty()) out[tag] = cleaned
        }
        return out
    }

    fun parseGitHubReleasesFallback(raw: String): NotesUpdateInfo? = runCatching {
        val arr = JSONArray(raw)
        var best: NotesUpdateInfo? = null
        for (idx in 0 until arr.length()) {
            val obj = arr.optJSONObject(idx) ?: continue
            if (obj.optBoolean("draft", false) || obj.optBoolean("prerelease", false)) continue
            val tag = obj.optString("tag_name").trim()
            if (!tag.startsWith(AppAboutConfig.notesReleaseTagPrefix)) continue
            val versionName = tag.removePrefix(AppAboutConfig.notesReleaseTagPrefix).trim()
            val body = obj.optString("body").trim()
            val publishedAt = obj.optString("published_at").trim()
            val assets = obj.optJSONArray("assets") ?: continue
            var apkUrl = ""
            var apkName = ""
            var sizeBytes = 0L
            var sha256 = ""
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val name = a.optString("name").trim()
                if (!name.startsWith("notes-", ignoreCase = true) || !name.endsWith(".apk", ignoreCase = true)) continue
                apkName = name
                apkUrl = a.optString("browser_download_url").trim()
                sizeBytes = a.optLong("size", 0L).coerceAtLeast(0L)
                sha256 = a.optString("digest").trim().removePrefix("sha256:").lowercase(Locale.ROOT)
                break
            }
            val versionCode = NOTES_APK_VERSION_CODE_REGEX.find(apkName)?.groupValues?.get(1)?.toIntOrNull()
                ?: BODY_VERSION_CODE_REGEX.find(body)?.groupValues?.get(1)?.toIntOrNull()
                ?: continue
            if (versionName.isEmpty() || !isAllowedUpdateUrl(apkUrl) || !HEX_SHA256.matches(sha256)) continue
            if (sizeBytes > MAX_APK_BYTES) continue
            val candidate = NotesUpdateInfo(
                versionCode = versionCode,
                versionName = versionName,
                tag = tag,
                apkUrl = apkUrl,
                sha256 = sha256,
                sizeBytes = sizeBytes,
                notes = body,
                notesByLocale = parseReleaseBodyLocales(body),
                publishedAt = publishedAt,
            )
            if (best == null || candidate.versionCode > best.versionCode) {
                best = candidate
            }
        }
        best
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

    private fun openSafeConnection(startUrl: String, accept: String? = null, metadata: Boolean = false): HttpURLConnection {
        var current = startUrl
        repeat(MAX_REDIRECTS + 1) {
            val allowed = if (metadata) isAllowedMetadataUrl(current) else isAllowedUpdateUrl(current)
            if (!allowed) throw SecurityException("untrusted_url")
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Notes-Android/${BuildConfig.VERSION_NAME}")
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

    private fun fetchText(url: String, accept: String? = null): String {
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

    suspend fun fetchLatest(repo: String): NotesUpdateInfo? = withContext(Dispatchers.IO) {
        val freshManifestUrl = "${manifestUrl(repo)}?ts=${System.currentTimeMillis()}"
        val manifestResult = runCatching { fetchText(freshManifestUrl) }.getOrNull()
        val fromManifest = manifestResult?.let(::parseUpdateManifest)
        if (fromManifest != null) return@withContext fromManifest
        val apiRaw = fetchText(releasesApiUrl(repo), accept = "application/vnd.github+json")
        parseGitHubReleasesFallback(apiRaw)
    }

    suspend fun downloadApk(
        context: Context,
        info: NotesUpdateInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        if (!isAllowedUpdateUrl(info.apkUrl)) throw SecurityException("untrusted_url")
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val finalFile = File(dir, "notes-${info.versionCode}-${info.sha256.take(12)}.apk")
        if (finalFile.isFile && finalFile.length() > 0L) {
            if (sha256Hex(finalFile) == info.sha256) return@withContext finalFile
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
            if (headerTotal > MAX_APK_BYTES) throw IllegalStateException("size_limit")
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
                        if (downloaded > MAX_APK_BYTES) throw IllegalStateException("size_limit")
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

    private fun signerDigests(info: PackageInfo?): Set<String> {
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
        NotesAppUpdateController.ioScope.launch {
            runCatching {
                val dir = File(app.cacheDir, "updates")
                if (!dir.isDirectory) return@launch
                val now = System.currentTimeMillis()
                dir.listFiles()?.forEach { file ->
                    when {
                        file.name.endsWith(".part") && now - file.lastModified() > 3600_000L -> file.delete()
                        file.name.startsWith("notes-") && file.name.endsWith(".apk") -> {
                            val code = Regex("""^notes-(\d+)-""").find(file.name)?.groupValues?.get(1)?.toIntOrNull()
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
    fun lastCheckMs(context: Context): Long = prefs(context).getLong(KEY_LAST_CHECK_MS, 0L)
    fun setLastCheckMs(context: Context, nowMs: Long) {
        prefs(context).edit().putLong(KEY_LAST_CHECK_MS, nowMs).apply()
    }
    fun ignoredVersionCode(context: Context): Int = prefs(context).getInt(KEY_IGNORED_CODE, 0)
    fun setIgnoredVersionCode(context: Context, code: Int) {
        prefs(context).edit().putInt(KEY_IGNORED_CODE, code).apply()
    }
}

internal object NotesAppUpdateController {
    internal val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var state by mutableStateOf<NotesUpdateUiState>(NotesUpdateUiState.Idle)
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
        if (state is NotesUpdateUiState.Checking || state is NotesUpdateUiState.Downloading) return
        val now = System.currentTimeMillis()
        if (!manual && !NotesAppUpdater.shouldAutoCheck(
                AppLanguageStore.autoCheckUpdatesEnabled(app),
                NotesAppUpdater.lastCheckMs(app),
                now,
            )
        ) {
            return
        }
        checkJob?.cancel()
        state = NotesUpdateUiState.Checking
        checkJob = mainScope.launch {
            try {
                val info = NotesAppUpdater.fetchLatest(repo)
                NotesAppUpdater.setLastCheckMs(app, System.currentTimeMillis())
                if (info == null) {
                    state = if (manual) NotesUpdateUiState.Failed(app.getString(R.string.app_update_error_network)) else NotesUpdateUiState.Idle
                    if (manual) dialogVisible = true
                    return@launch
                }
                val isNewer = NotesAppUpdater.isNewerUpdate(
                    info = info,
                    currentVersionCode = BuildConfig.VERSION_CODE,
                    ignoredVersionCode = NotesAppUpdater.ignoredVersionCode(app),
                    respectIgnored = !manual,
                )
                if (isNewer) {
                    state = NotesUpdateUiState.Available(info)
                    dialogVisible = true
                } else {
                    state = NotesUpdateUiState.UpToDate(BuildConfig.VERSION_NAME)
                    if (manual) {
                        Toast.makeText(
                            app,
                            app.getString(R.string.app_update_toast_up_to_date, BuildConfig.VERSION_NAME),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            } catch (_: CancellationException) {
                state = NotesUpdateUiState.Idle
            } catch (_: Throwable) {
                state = if (manual) NotesUpdateUiState.Failed(app.getString(R.string.app_update_error_network)) else NotesUpdateUiState.Idle
                if (manual) dialogVisible = true
            }
        }
    }

    fun startDownload(context: Context, info: NotesUpdateInfo) {
        val app = context.applicationContext
        if (state is NotesUpdateUiState.Downloading) return
        downloadJob?.cancel()
        dialogVisible = true
        state = NotesUpdateUiState.Downloading(info, 0L, info.sizeBytes)
        downloadJob = mainScope.launch {
            try {
                val apkFile = NotesAppUpdater.downloadApk(app, info) { done, total ->
                    mainScope.launch {
                        if (state is NotesUpdateUiState.Downloading) {
                            state = NotesUpdateUiState.Downloading(info, done, total)
                        }
                    }
                }
                state = NotesUpdateUiState.Downloading(
                    info,
                    info.sizeBytes.coerceAtLeast(apkFile.length()),
                    info.sizeBytes.coerceAtLeast(apkFile.length()),
                    verifying = true,
                )
                val verify = withContext(Dispatchers.IO) {
                    NotesAppUpdater.verifyDownloadedApk(app, apkFile, info.versionCode)
                }
                when (verify) {
                    NotesAppUpdater.VerifyResult.Ok -> {
                        if (NotesAppUpdater.canInstallPackages(app)) {
                            state = NotesUpdateUiState.ReadyToInstall(info, apkFile)
                            NotesAppUpdater.launchInstaller(app, apkFile)
                        } else {
                            state = NotesUpdateUiState.NeedsInstallPermission(info, apkFile)
                        }
                    }
                    NotesAppUpdater.VerifyResult.SignatureMismatch -> {
                        apkFile.delete()
                        state = NotesUpdateUiState.Failed(app.getString(R.string.app_update_error_signature), info)
                    }
                    NotesAppUpdater.VerifyResult.PackageMismatch -> {
                        apkFile.delete()
                        state = NotesUpdateUiState.Failed(app.getString(R.string.app_update_error_package), info)
                    }
                }
            } catch (_: CancellationException) {
                state = NotesUpdateUiState.Available(info)
            } catch (t: Throwable) {
                val msg = when (t.message) {
                    "checksum_mismatch" -> app.getString(R.string.app_update_error_checksum)
                    "untrusted_url" -> app.getString(R.string.app_update_error_url)
                    "size_limit" -> app.getString(R.string.app_update_error_size)
                    else -> app.getString(R.string.app_update_error_network)
                }
                state = NotesUpdateUiState.Failed(msg, info)
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
    }

    fun installNow(context: Context, info: NotesUpdateInfo, apkFile: File) {
        val app = context.applicationContext
        if (!apkFile.isFile) {
            startDownload(app, info)
            return
        }
        if (NotesAppUpdater.canInstallPackages(app)) {
            state = NotesUpdateUiState.ReadyToInstall(info, apkFile)
            NotesAppUpdater.launchInstaller(app, apkFile)
        } else {
            state = NotesUpdateUiState.NeedsInstallPermission(info, apkFile)
            NotesAppUpdater.openInstallPermissionSettings(app)
        }
    }

    fun resumeInstallIfPermitted(context: Context) {
        val current = state
        if (current is NotesUpdateUiState.NeedsInstallPermission && NotesAppUpdater.canInstallPackages(context)) {
            state = NotesUpdateUiState.ReadyToInstall(current.info, current.apkFile)
            dialogVisible = true
        }
    }

    fun skipVersion(context: Context, info: NotesUpdateInfo) {
        NotesAppUpdater.setIgnoredVersionCode(context, info.versionCode)
        dialogVisible = false
        state = NotesUpdateUiState.Idle
    }

    fun openReleasePage(context: Context, info: NotesUpdateInfo? = null) {
        val repo = BuildConfig.UPDATE_REPO
        if (repo.isBlank()) return
        val url = NotesAppUpdater.releasesPageUrl(repo, info?.tag)
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, context.getString(R.string.about_error_open_link), Toast.LENGTH_SHORT).show()
        }
    }

    fun dismissDialog() {
        if (state !is NotesUpdateUiState.Downloading) {
            dialogVisible = false
        }
    }

    fun reopenDialog() {
        if (state is NotesUpdateUiState.Available ||
            state is NotesUpdateUiState.Downloading ||
            state is NotesUpdateUiState.ReadyToInstall ||
            state is NotesUpdateUiState.NeedsInstallPermission ||
            state is NotesUpdateUiState.Failed
        ) {
            dialogVisible = true
        }
    }
}

private val NotesUpdateAccentAmber = Color(0xFFD69F00)
private val NotesUpdateAccentInk = Color(0xFF1F1A00)

@Composable
private fun NotesUpdatePrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val base = LocalGlassColors.current
    CompositionLocalProvider(LocalGlassColors provides base.copy(prominentContainer = NotesUpdateAccentAmber)) {
        GlasmioButton(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            size = GlasmioButtonSize.Large,
            emphasis = GlassEmphasis.Prominent,
        ) {
            Text(text, color = NotesUpdateAccentInk, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun NotesUpdateProgressBar(
    fraction: Float?,
    trackColor: Color,
    fillColor: Color,
) {
    val shape = ContinuousRoundedRectangle(999.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(shape)
            .background(trackColor),
    ) {
        if (fraction == null) {
            val transition = rememberInfiniteTransition(label = "notes-update-progress")
            val offset by transition.animateFloat(
                initialValue = -0.35f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "notes-update-progress-offset",
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.35f)
                    .fillMaxHeight()
                    .graphicsLayer { translationX = offset * size.width * 2.85f }
                    .clip(shape)
                    .background(fillColor),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(shape)
                    .background(fillColor),
            )
        }
    }
}

@Composable
internal fun NotesAppUpdateDialog() {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val current = NotesAppUpdateController.state
    var retained by remember { mutableStateOf<NotesUpdateUiState>(NotesUpdateUiState.Idle) }
    if (current !is NotesUpdateUiState.Idle && current !is NotesUpdateUiState.Checking && current !is NotesUpdateUiState.UpToDate) {
        retained = current
    }
    val visible = NotesAppUpdateController.dialogVisible &&
        current !is NotesUpdateUiState.Idle &&
        current !is NotesUpdateUiState.Checking &&
        current !is NotesUpdateUiState.UpToDate
    val shown = if (visible) current else retained
    val colors = GlasmioTheme.colors
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    val scroll = rememberScrollState()
    val isDownloading = current is NotesUpdateUiState.Downloading
    val title = stringResource(R.string.app_update_dialog_title)
    val dismiss = { NotesAppUpdateController.dismissDialog() }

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
                    is NotesUpdateUiState.Available -> {
                        val info = shown.info
                        val sizeText = NotesAppUpdater.formatBytes(info.sizeBytes)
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
                        NotesUpdatePrimaryButton(
                            text = stringResource(R.string.app_update_action_update),
                            onClick = { NotesAppUpdateController.startDownload(context, info) },
                        )
                        GlasmioAlertButton(
                            text = stringResource(R.string.app_update_action_browser),
                            onClick = { NotesAppUpdateController.openReleasePage(context, info) },
                            modifier = Modifier.fillMaxWidth(),
                            role = GlasmioAlertButtonRole.Secondary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GlasmioAlertButton(
                                text = stringResource(R.string.app_update_action_skip),
                                onClick = { NotesAppUpdateController.skipVersion(context, info) },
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
                    is NotesUpdateUiState.Downloading -> {
                        val msg = if (shown.verifying) {
                            stringResource(R.string.app_update_dialog_verifying)
                        } else {
                            stringResource(
                                R.string.app_update_dialog_downloading,
                                NotesAppUpdater.formatBytes(shown.downloadedBytes),
                                NotesAppUpdater.formatBytes(shown.totalBytes.coerceAtLeast(shown.downloadedBytes)),
                                shown.percent,
                            )
                        }
                        Text(text = msg, style = IosTypography.body, color = colors.content)
                        NotesUpdateProgressBar(
                            fraction = if (shown.verifying || shown.totalBytes <= 0L) null else shown.fraction,
                            trackColor = colors.secondaryContent.copy(alpha = 0.2f),
                            fillColor = NotesUpdateAccentAmber,
                        )
                        Spacer(Modifier.height(4.dp))
                        GlasmioAlertButton(
                            text = stringResource(R.string.app_update_action_cancel),
                            onClick = { NotesAppUpdateController.cancelDownload() },
                            modifier = Modifier.fillMaxWidth(),
                            role = GlasmioAlertButtonRole.Cancel,
                        )
                    }
                    is NotesUpdateUiState.NeedsInstallPermission -> {
                        Text(
                            text = stringResource(R.string.app_update_dialog_permission),
                            style = IosTypography.body,
                            color = colors.content,
                        )
                        Spacer(Modifier.height(4.dp))
                        NotesUpdatePrimaryButton(
                            text = stringResource(R.string.app_update_action_open_settings),
                            onClick = { NotesAppUpdater.openInstallPermissionSettings(context) },
                        )
                        GlasmioAlertButton(
                            text = stringResource(R.string.app_update_action_later),
                            onClick = dismiss,
                            modifier = Modifier.fillMaxWidth(),
                            role = GlasmioAlertButtonRole.Cancel,
                        )
                    }
                    is NotesUpdateUiState.ReadyToInstall -> {
                        Text(
                            text = stringResource(R.string.app_update_dialog_ready),
                            style = IosTypography.body,
                            color = colors.content,
                        )
                        Spacer(Modifier.height(4.dp))
                        NotesUpdatePrimaryButton(
                            text = stringResource(R.string.app_update_action_install),
                            onClick = { NotesAppUpdateController.installNow(context, shown.info, shown.apkFile) },
                        )
                        GlasmioAlertButton(
                            text = stringResource(R.string.app_update_action_later),
                            onClick = dismiss,
                            modifier = Modifier.fillMaxWidth(),
                            role = GlasmioAlertButtonRole.Cancel,
                        )
                    }
                    is NotesUpdateUiState.Failed -> {
                        val info = shown.info
                        Text(text = shown.message, style = IosTypography.body, color = colors.content)
                        Spacer(Modifier.height(4.dp))
                        NotesUpdatePrimaryButton(
                            text = stringResource(R.string.app_update_action_retry),
                            onClick = {
                                if (info != null) NotesAppUpdateController.startDownload(context, info)
                                else NotesAppUpdateController.checkForUpdates(context, manual = true)
                            },
                        )
                        GlasmioAlertButton(
                            text = stringResource(R.string.app_update_action_browser),
                            onClick = { NotesAppUpdateController.openReleasePage(context, info) },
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
