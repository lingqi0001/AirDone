package com.moss.calendar.data

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal object CalendarAboutConfig {
    const val developerName: String = "Lingqi Mo"
    const val contactEmail: String = "moss932888@gmail.com"
    const val remindersRepoOwner: String = "lingqi0001"
    const val remindersRepoName: String = "AirDone"

    fun remindersReleasesUri(): Uri = Uri.Builder()
        .scheme("https")
        .authority("github.com")
        .appendPath(remindersRepoOwner)
        .appendPath(remindersRepoName)
        .appendPath("releases")
        .build()
}

internal data class CalendarAppBuildMetadata(
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val packageName: String,
)

@Serializable
internal data class CalendarLegalLibrary(
    val id: String,
    val name: String,
    val version: String? = null,
    val copyright: String = "",
    val authors: String = "",
    val licenseName: String = "",
    val licenseIdentifier: String = "",
    val licenseAssetPath: String = "",
    val noticeAssetPath: String? = null,
    val attributionAssetPath: String? = null,
    val repositoryUrl: String? = null,
    val description: String? = null,
    val isModified: Boolean = false,
)

internal object CalendarLegalRepository {
    private const val LIBRARIES_ASSET_PATH = "legal/libraries.json"
    private val json = Json { ignoreUnknownKeys = true }

    fun readAppBuildMetadata(context: Context): CalendarAppBuildMetadata {
        val pm = context.packageManager
        val pkgName = context.packageName
        val appName = context.applicationInfo.loadLabel(pm).toString()
        val packageInfo: PackageInfo? = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkgName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkgName, 0)
            }
        }.getOrNull()
        val versionName = packageInfo?.versionName?.takeIf { it.isNotBlank() } ?: "1.0.0"
        val versionCode = packageInfo?.longVersionCode ?: 1L
        return CalendarAppBuildMetadata(
            appName = appName,
            versionName = versionName,
            versionCode = versionCode,
            packageName = pkgName,
        )
    }

    suspend fun loadLibraries(context: Context): Result<List<CalendarLegalLibrary>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val jsonText = context.assets.open(LIBRARIES_ASSET_PATH).bufferedReader().use { it.readText() }
                json.decodeFromString<List<CalendarLegalLibrary>>(jsonText)
            }
        }

    suspend fun loadAssetText(context: Context, assetPath: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(assetPath.isNotBlank()) { "Asset path is blank" }
                context.assets.open(assetPath).bufferedReader().use { it.readText() }
            }
        }
}
