package com.todo.app

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
import java.security.MessageDigest
import java.util.Locale

internal sealed class NotesPromoUiState {
    data object Idle : NotesPromoUiState()
    data object Checking : NotesPromoUiState()
    data class Downloading(
        val info: AppUpdateInfo,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val verifying: Boolean = false,
    ) : NotesPromoUiState() {
        val fraction: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
        val percent: Int
            get() = (fraction * 100f).toInt().coerceIn(0, 100)
    }

    data class NeedsInstallPermission(val info: AppUpdateInfo, val apkFile: File) : NotesPromoUiState()
    data class ReadyToInstall(val info: AppUpdateInfo, val apkFile: File) : NotesPromoUiState()
    data class Failed(val message: String, val info: AppUpdateInfo? = null) : NotesPromoUiState()
}

internal enum class SuiteCompanionApp(
    val packageName: String,
    val titleRes: Int,
    val manifestPath: String,
    val tagPrefix: String,
    val apkPrefix: String,
    val accentColor: Color,
    val accentInk: Color,
) {
    NOTES(
        packageName = "com.moss.notes",
        titleRes = R.string.promo_download_notes_title,
        manifestPath = "update-notes.json",
        tagPrefix = "notes-v",
        apkPrefix = "notes-",
        accentColor = Color(0xFFD69F00),
        accentInk = Color(0xFF1F1A00),
    ),
    CALENDAR(
        packageName = "com.moss.calendar",
        titleRes = R.string.promo_download_calendar_title,
        manifestPath = "update-calendar.json",
        tagPrefix = "calendar-v",
        apkPrefix = "calendar-",
        accentColor = Color(0xFFD07252),
        accentInk = Color.White,
    ),
    PHOTOS(
        packageName = "com.moss.photos",
        titleRes = R.string.promo_download_photos_title,
        manifestPath = "update-photos.json",
        tagPrefix = "photos-v",
        apkPrefix = "photos-",
        accentColor = Color(0xFFD07252),
        accentInk = Color.White,
    ),
}

/**
 * Direct in-app downloader & installer for companion Android apps (Notes, Calendar, Photos).
 * Strictly reads each app's dedicated manifest (`update-notes.json`, `update-calendar.json`,
 * `update-photos.json`) and tag prefix without falling back to another app's APK.
 */
internal object NotesPromoInstaller {
    private const val NOTES_PACKAGE = "com.moss.notes"
    private const val NOTES_TAG_PREFIX = "notes-v"
    private const val NOTES_MANIFEST_URL = "https://raw.githubusercontent.com/lingqi0001/AirDone/main/update-notes.json"
    private val NOTES_APK_CODE_REGEX = Regex("""^notes-.+-(\d+)\.apk$""", RegexOption.IGNORE_CASE)
    private val BODY_CODE_REGEX = Regex("""versionCode\s*[:=]\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val FOOTER_LINE_REGEX = Regex("""(?m)^\s*(?:versionCode\s*[:=]\s*\d+|SHA-256\s*:).*$""")

    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    var currentApp by mutableStateOf(SuiteCompanionApp.NOTES)
        private set
    var state by mutableStateOf<NotesPromoUiState>(NotesPromoUiState.Idle)
        private set
    var dialogVisible by mutableStateOf(false)
        private set

    internal fun parseNotesManifest(raw: String): AppUpdateInfo? = parseCompanionManifest(raw, SuiteCompanionApp.NOTES)

    internal fun parseNotesReleasesFallback(raw: String): AppUpdateInfo? = parseCompanionReleasesFallback(raw, SuiteCompanionApp.NOTES)

    internal fun parseCompanionManifest(raw: String, app: SuiteCompanionApp): AppUpdateInfo? = runCatching {
        val obj = JSONObject(raw)
        val versionCode = obj.optInt("versionCode", 0)
        val versionName = obj.optString("versionName").trim()
        val tag = obj.optString("tag").trim()
        val apkUrl = obj.optString("apkUrl").trim()
        val sha256 = obj.optString("sha256").trim().lowercase(Locale.ROOT)
        val sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L)
        val notes = obj.optString("notes").trim()
        if (versionCode <= 0 || versionName.isEmpty()) return null
        if (!tag.startsWith(app.tagPrefix)) return null
        if (!AppUpdater.isAllowedUpdateUrl(apkUrl)) return null
        val fileName = apkUrl.substringAfterLast('/')
        if (!fileName.startsWith(app.apkPrefix, ignoreCase = true) || !fileName.endsWith(".apk", ignoreCase = true)) return null
        if (!AppUpdater.HEX_SHA256.matches(sha256)) return null
        if (sizeBytes > AppUpdater.MAX_APK_BYTES) return null
        AppUpdateInfo(versionCode, versionName, tag, apkUrl, sha256, sizeBytes, notes)
    }.getOrNull()

    internal fun parseCompanionReleasesFallback(raw: String, app: SuiteCompanionApp): AppUpdateInfo? = runCatching {
        val apkCodeRegex = Regex("""^${Regex.escape(app.apkPrefix)}.+-(\d+)\.apk$""", RegexOption.IGNORE_CASE)
        val arr = JSONArray(raw)
        var best: AppUpdateInfo? = null
        for (idx in 0 until arr.length()) {
            val obj = arr.optJSONObject(idx) ?: continue
            if (obj.optBoolean("draft", false) || obj.optBoolean("prerelease", false)) continue
            val tag = obj.optString("tag_name").trim()
            if (!tag.startsWith(app.tagPrefix)) continue
            val versionName = tag.removePrefix(app.tagPrefix).trim()
            val body = obj.optString("body").replace(FOOTER_LINE_REGEX, "").trim()
            val assets = obj.optJSONArray("assets") ?: continue
            var apkUrl = ""
            var apkName = ""
            var sizeBytes = 0L
            var sha256 = ""
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val name = a.optString("name").trim()
                if (!name.startsWith(app.apkPrefix, ignoreCase = true) || !name.endsWith(".apk", ignoreCase = true)) continue
                apkName = name
                apkUrl = a.optString("browser_download_url").trim()
                sizeBytes = a.optLong("size", 0L).coerceAtLeast(0L)
                sha256 = a.optString("digest").trim().removePrefix("sha256:").lowercase(Locale.ROOT)
                break
            }
            val code = apkCodeRegex.find(apkName)?.groupValues?.get(1)?.toIntOrNull()
                ?: BODY_CODE_REGEX.find(obj.optString("body"))?.groupValues?.get(1)?.toIntOrNull()
                ?: continue
            if (versionName.isEmpty() || !AppUpdater.isAllowedUpdateUrl(apkUrl) || !AppUpdater.HEX_SHA256.matches(sha256)) continue
            if (sizeBytes > AppUpdater.MAX_APK_BYTES) continue
            val candidate = AppUpdateInfo(code, versionName, tag, apkUrl, sha256, sizeBytes, body)
            if (best == null || candidate.versionCode > best.versionCode) best = candidate
        }
        best
    }.getOrNull()

    private suspend fun fetchLatestCompanion(app: SuiteCompanionApp): AppUpdateInfo? = withContext(Dispatchers.IO) {
        val manifestUrl = "https://raw.githubusercontent.com/${BuildConfig.UPDATE_REPO}/main/${app.manifestPath}"
        val manifestRaw = runCatching { AppUpdater.fetchText("$manifestUrl?ts=${System.currentTimeMillis()}") }.getOrNull()
        val fromManifest = manifestRaw?.let { parseCompanionManifest(it, app) }
        if (fromManifest != null) return@withContext fromManifest
        val apiRaw = runCatching {
            AppUpdater.fetchText(
                AppUpdater.notesReleasesApiUrl(BuildConfig.UPDATE_REPO),
                accept = "application/vnd.github+json",
            )
        }.getOrNull() ?: return@withContext null
        parseCompanionReleasesFallback(apiRaw, app)
    }

    private suspend fun downloadCompanionApk(
        context: Context,
        targetApp: SuiteCompanionApp,
        info: AppUpdateInfo,
        onProgress: (Long, Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        if (!AppUpdater.isAllowedUpdateUrl(info.apkUrl)) throw SecurityException("untrusted_url")
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val finalFile = File(dir, "${targetApp.apkPrefix}promo-${info.versionCode}-${info.sha256.take(12)}.apk")
        if (finalFile.isFile && finalFile.length() > 0L) {
            if (AppUpdater.sha256Hex(finalFile) == info.sha256) return@withContext finalFile
            finalFile.delete()
        }
        val partFile = File(dir, "${finalFile.name}.part")
        partFile.delete()
        val conn = AppUpdater.openSafeConnection(info.apkUrl)
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            if (conn.responseCode !in 200..299) throw IllegalStateException("http_${conn.responseCode}")
            val headerTotal = conn.contentLengthLong.takeIf { it > 0L } ?: info.sizeBytes
            if (headerTotal > AppUpdater.MAX_APK_BYTES) throw IllegalStateException("size_limit")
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
                        if (downloaded > AppUpdater.MAX_APK_BYTES) throw IllegalStateException("size_limit")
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

    private fun verifyCompanionApk(context: Context, targetApp: SuiteCompanionApp, apkFile: File, expectedVersionCode: Int): AppUpdater.VerifyResult {
        val pm = context.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val archive = pm.getPackageArchiveInfo(apkFile.absolutePath, flags) ?: return AppUpdater.VerifyResult.PackageMismatch
        if (archive.packageName != targetApp.packageName || archive.longVersionCode != expectedVersionCode.toLong()) {
            return AppUpdater.VerifyResult.PackageMismatch
        }
        val installed = runCatching { pm.getPackageInfo(targetApp.packageName, flags) }.getOrNull()
        if (installed != null) {
            val installedDigests = AppUpdater.signerDigests(installed)
            val archiveDigests = AppUpdater.signerDigests(archive)
            if (installedDigests.isNotEmpty() && installedDigests != archiveDigests) {
                return AppUpdater.VerifyResult.SignatureMismatch
            }
        }
        return AppUpdater.VerifyResult.Ok
    }

    fun isInstalled(context: Context, targetApp: SuiteCompanionApp): Boolean =
        context.packageManager.getLaunchIntentForPackage(targetApp.packageName) != null

    fun openInstalled(context: Context, targetApp: SuiteCompanionApp): Boolean {
        val launch = context.packageManager.getLaunchIntentForPackage(targetApp.packageName) ?: return false
        launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(launch); true }.getOrDefault(false)
    }

    fun startDownload(context: Context, targetApp: SuiteCompanionApp = SuiteCompanionApp.NOTES) {
        val app = context.applicationContext
        if (currentApp == targetApp && (state is NotesPromoUiState.Checking || state is NotesPromoUiState.Downloading)) {
            dialogVisible = true
            return
        }
        job?.cancel()
        currentApp = targetApp
        dialogVisible = true
        state = NotesPromoUiState.Checking
        job = mainScope.launch {
            var resolvedInfo: AppUpdateInfo? = null
            try {
                val info = fetchLatestCompanion(targetApp)
                if (info == null) {
                    val label = app.getString(targetApp.titleRes)
                    state = NotesPromoUiState.Failed("$label APK has not been published on GitHub Releases yet.")
                    return@launch
                }
                resolvedInfo = info
                state = NotesPromoUiState.Downloading(info, 0L, info.sizeBytes)
                val apkFile = downloadCompanionApk(app, targetApp, info) { done, total ->
                    mainScope.launch {
                        if (state is NotesPromoUiState.Downloading) {
                            state = NotesPromoUiState.Downloading(info, done, total)
                        }
                    }
                }
                val totalSize = info.sizeBytes.coerceAtLeast(apkFile.length())
                state = NotesPromoUiState.Downloading(info, totalSize, totalSize, verifying = true)
                val verify = withContext(Dispatchers.IO) { verifyCompanionApk(app, targetApp, apkFile, info.versionCode) }
                when (verify) {
                    AppUpdater.VerifyResult.Ok -> {
                        if (AppUpdater.canInstallPackages(app)) {
                            state = NotesPromoUiState.ReadyToInstall(info, apkFile)
                            AppUpdater.launchInstaller(app, apkFile)
                        } else {
                            state = NotesPromoUiState.NeedsInstallPermission(info, apkFile)
                        }
                    }
                    AppUpdater.VerifyResult.SignatureMismatch -> {
                        apkFile.delete()
                        state = NotesPromoUiState.Failed(app.getString(R.string.app_update_error_signature), info)
                    }
                    AppUpdater.VerifyResult.PackageMismatch -> {
                        apkFile.delete()
                        state = NotesPromoUiState.Failed(app.getString(R.string.app_update_error_package), info)
                    }
                }
            } catch (_: CancellationException) {
                state = NotesPromoUiState.Idle
                dialogVisible = false
            } catch (t: Throwable) {
                val msg = when (t.message) {
                    "checksum_mismatch" -> app.getString(R.string.app_update_error_checksum)
                    "untrusted_url" -> app.getString(R.string.app_update_error_url)
                    "size_limit" -> app.getString(R.string.app_update_error_size)
                    else -> app.getString(R.string.app_update_error_network)
                }
                state = NotesPromoUiState.Failed(msg, resolvedInfo)
            }
        }
    }

    fun cancel() {
        job?.cancel()
    }

    fun installNow(context: Context, info: AppUpdateInfo, apkFile: File) {
        val app = context.applicationContext
        if (!apkFile.isFile) {
            startDownload(app, currentApp)
            return
        }
        if (AppUpdater.canInstallPackages(app)) {
            state = NotesPromoUiState.ReadyToInstall(info, apkFile)
            AppUpdater.launchInstaller(app, apkFile)
        } else {
            state = NotesPromoUiState.NeedsInstallPermission(info, apkFile)
            AppUpdater.openInstallPermissionSettings(app)
        }
    }

    fun resumeInstallIfPermitted(context: Context) {
        val current = state
        if (current is NotesPromoUiState.NeedsInstallPermission && AppUpdater.canInstallPackages(context)) {
            state = NotesPromoUiState.ReadyToInstall(current.info, current.apkFile)
            dialogVisible = true
        }
    }

    fun openReleasePage(context: Context, info: AppUpdateInfo? = null) {
        val tag = info?.tag?.takeIf { it.startsWith(currentApp.tagPrefix) }
        openExternalUrl(context, AppUpdater.releasesPageUrl(BuildConfig.UPDATE_REPO, tag))
    }

    fun dismissDialog() {
        if (state !is NotesPromoUiState.Downloading && state !is NotesPromoUiState.Checking) {
            dialogVisible = false
        }
    }
}

private val NotesPromoAmber = Color(0xFFD69F00)
private val NotesPromoInk = Color(0xFF1F1A00)

@Composable
private fun NotesPromoPrimaryButton(
    text: String,
    app: SuiteCompanionApp = NotesPromoInstaller.currentApp,
    onClick: () -> Unit,
) {
    val base = LocalGlassColors.current
    CompositionLocalProvider(LocalGlassColors provides base.copy(prominentContainer = app.accentColor)) {
        GlasmioButton(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            size = GlasmioButtonSize.Large,
            emphasis = GlassEmphasis.Prominent,
        ) {
            Text(text, color = app.accentInk, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun NotesPromoDownloadDialog() {
    val context = LocalContext.current
    val targetApp = NotesPromoInstaller.currentApp
    val installed = NotesPromoInstaller.isInstalled(context, targetApp)
    val current = NotesPromoInstaller.state
    var retained by remember { mutableStateOf<NotesPromoUiState>(NotesPromoUiState.Idle) }
    if (current !is NotesPromoUiState.Idle) retained = current
    val visible = NotesPromoInstaller.dialogVisible && current !is NotesPromoUiState.Idle
    val shown = if (visible) current else retained
    val colors = GlasmioTheme.colors
    val sheetState = rememberGlasmioSheetState(skipPartiallyExpanded = true)
    val scroll = rememberScrollState()
    val isBusy = current is NotesPromoUiState.Checking || current is NotesPromoUiState.Downloading
    val title = stringResource(targetApp.titleRes)
    val dismiss = { NotesPromoInstaller.dismissDialog() }

    CompositionLocalProvider(
        LocalGlasmioSheetGroupedListStyle provides GlasmioSheetGroupedListStyle.ToolbarTint,
    ) {
        GlasmioBottomSheet(
            visible = visible,
            sheetState = sheetState,
            onDismissRequest = { if (!isBusy) dismiss() },
            onDismissAttempt = if (isBusy) ({}) else null,
            dismissOnBackPress = !isBusy,
            dismissOnClickOutside = !isBusy,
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
                            enabled = !isBusy,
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
                    .heightIn(max = 440.dp)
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
                    is NotesPromoUiState.Checking -> {
                        Text(
                            text = stringResource(R.string.app_update_status_checking),
                            style = IosTypography.body,
                            color = colors.content,
                        )
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().clip(ContinuousRoundedRectangle(999.dp)),
                            color = NotesPromoAmber,
                            trackColor = colors.secondaryContent.copy(alpha = 0.2f),
                        )
                        Spacer(Modifier.height(4.dp))
                        GlasmioAlertButton(
                            text = stringResource(R.string.app_update_action_cancel),
                            onClick = { NotesPromoInstaller.cancel() },
                            modifier = Modifier.fillMaxWidth(),
                            role = GlasmioAlertButtonRole.Cancel,
                        )
                    }
                    is NotesPromoUiState.Downloading -> {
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
                                modifier = Modifier.fillMaxWidth().clip(ContinuousRoundedRectangle(999.dp)),
                                color = NotesPromoAmber,
                                trackColor = colors.secondaryContent.copy(alpha = 0.2f),
                            )
                        } else {
                            LinearProgressIndicator(
                                progress = { shown.fraction },
                                modifier = Modifier.fillMaxWidth().clip(ContinuousRoundedRectangle(999.dp)),
                                color = NotesPromoAmber,
                                trackColor = colors.secondaryContent.copy(alpha = 0.2f),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        GlasmioAlertButton(
                            text = stringResource(R.string.app_update_action_cancel),
                            onClick = { NotesPromoInstaller.cancel() },
                            modifier = Modifier.fillMaxWidth(),
                            role = GlasmioAlertButtonRole.Cancel,
                        )
                    }
                    is NotesPromoUiState.NeedsInstallPermission -> {
                        Text(
                            text = stringResource(R.string.app_update_dialog_permission),
                            style = IosTypography.body,
                            color = colors.content,
                        )
                        Spacer(Modifier.height(4.dp))
                        NotesPromoPrimaryButton(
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
                    is NotesPromoUiState.ReadyToInstall -> {
                        Text(
                            text = stringResource(R.string.app_update_dialog_ready),
                            style = IosTypography.body,
                            color = colors.content,
                        )
                        Spacer(Modifier.height(4.dp))
                        NotesPromoPrimaryButton(
                            text = stringResource(R.string.app_update_action_install),
                            onClick = { NotesPromoInstaller.installNow(context, shown.info, shown.apkFile) },
                        )
                        GlasmioAlertButton(
                            text = stringResource(R.string.app_update_action_later),
                            onClick = dismiss,
                            modifier = Modifier.fillMaxWidth(),
                            role = GlasmioAlertButtonRole.Cancel,
                        )
                    }
                    is NotesPromoUiState.Failed -> {
                        Text(text = shown.message, style = IosTypography.body, color = colors.content)
                        Spacer(Modifier.height(4.dp))
                        if (installed) {
                            NotesPromoPrimaryButton(
                                text = "Open ${stringResource(targetApp.titleRes)}",
                                app = targetApp,
                                onClick = {
                                    dismiss()
                                    NotesPromoInstaller.openInstalled(context, targetApp)
                                },
                            )
                        }
                        NotesPromoPrimaryButton(
                            text = stringResource(R.string.app_update_action_retry),
                            app = targetApp,
                            onClick = { NotesPromoInstaller.startDownload(context, targetApp) },
                        )
                        GlasmioAlertButton(
                            text = stringResource(R.string.app_update_action_browser),
                            onClick = { NotesPromoInstaller.openReleasePage(context, shown.info) },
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
