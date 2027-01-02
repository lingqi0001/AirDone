package com.moss.notes

import android.content.Context
import android.content.pm.PackageInfo
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Release configuration for About links, cross-promotion, and attribution.
 */
object AppAboutConfig {
    const val developerName: String = "Lingqi Mo"
    const val contactEmail: String = "moss932888@gmail.com"
    const val remindersRepoOwner: String = "lingqi0001"
    const val remindersRepoName: String = "AirDone"
    const val notesRepoOwner: String = "lingqi0001"
    const val notesRepoName: String = "AirDone"
    const val notesManifestPath: String = "update-notes.json"
    const val notesReleaseTagPrefix: String = "notes-v"

    fun remindersReleasesUri(): Uri = Uri.Builder()
        .scheme("https")
        .authority("github.com")
        .appendPath(remindersRepoOwner)
        .appendPath(remindersRepoName)
        .appendPath("releases")
        .build()

    fun notesReleasesUri(tag: String? = null): Uri = Uri.Builder()
        .scheme("https")
        .authority("github.com")
        .appendPath(notesRepoOwner)
        .appendPath(notesRepoName)
        .appendPath("releases")
        .apply {
            if (!tag.isNullOrBlank()) {
                appendPath("tag")
                appendPath(tag)
            }
        }
        .build()
}

data class AppBuildMetadata(
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val packageName: String,
)

data class LegalLibrary(
    val id: String,
    val name: String,
    val version: String? = null,
    val copyright: String,
    val authors: String,
    val licenseName: String,
    val licenseIdentifier: String,
    val licenseAssetPath: String,
    val noticeAssetPath: String? = null,
    val attributionAssetPath: String? = null,
    val repositoryUrl: String? = null,
    val description: String? = null,
    val isModified: Boolean = false,
)

object LegalRepository {
    private const val LIBRARIES_ASSET_PATH = "legal/libraries.json"

    fun readAppBuildMetadata(context: Context): AppBuildMetadata {
        val pm = context.packageManager
        val pkgName = context.packageName
        val appName = context.applicationInfo.loadLabel(pm).toString()
        val packageInfo: PackageInfo? = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkgName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkgName, 0)
            }
        }.getOrNull()
        val versionName = packageInfo?.versionName?.takeIf { it.isNotBlank() } ?: "—"
        val versionCode = packageInfo?.longVersionCode ?: 0L
        return AppBuildMetadata(
            appName = appName,
            versionName = versionName,
            versionCode = versionCode,
            packageName = pkgName,
        )
    }

    suspend fun loadLibraries(context: Context): Result<List<LegalLibrary>> = withContext(Dispatchers.IO) {
        runCatching {
            val jsonText = context.assets.open(LIBRARIES_ASSET_PATH).bufferedReader().use { it.readText() }
            parseLibrariesJson(jsonText)
        }
    }

    suspend fun loadAssetText(context: Context, assetPath: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(assetPath.isNotBlank()) { "Asset path is blank" }
            context.assets.open(assetPath).bufferedReader().use { it.readText() }
        }
    }

    private fun parseLibrariesJson(jsonText: String): List<LegalLibrary> {
        val objects = parseJsonObjectArray(jsonText)
        return objects.mapIndexed { i, obj ->
            val id = (obj["id"] as? String)?.trim().orEmpty()
            val name = (obj["name"] as? String)?.trim().orEmpty()
            val copyright = (obj["copyright"] as? String)?.trim().orEmpty()
            val authors = (obj["authors"] as? String)?.trim().orEmpty()
            val licenseName = (obj["licenseName"] as? String)?.trim().orEmpty()
            val licenseIdentifier = (obj["licenseIdentifier"] as? String)?.trim().orEmpty()
            val licenseAssetPath = (obj["licenseAssetPath"] as? String)?.trim().orEmpty()
            require(id.isNotEmpty() && name.isNotEmpty() && licenseAssetPath.isNotEmpty()) {
                "Invalid legal library entry at index $i"
            }
            LegalLibrary(
                id = id,
                name = name,
                version = (obj["version"] as? String)?.trim()?.takeIf { it.isNotEmpty() },
                copyright = copyright,
                authors = authors,
                licenseName = licenseName,
                licenseIdentifier = licenseIdentifier,
                licenseAssetPath = licenseAssetPath,
                noticeAssetPath = (obj["noticeAssetPath"] as? String)?.trim()?.takeIf { it.isNotEmpty() },
                attributionAssetPath = (obj["attributionAssetPath"] as? String)?.trim()?.takeIf { it.isNotEmpty() },
                repositoryUrl = (obj["repositoryUrl"] as? String)?.trim()?.takeIf { it.isNotEmpty() },
                description = (obj["description"] as? String)?.trim()?.takeIf { it.isNotEmpty() },
                isModified = (obj["isModified"] as? Boolean) ?: false,
            )
        }
    }

    private fun parseJsonObjectArray(text: String): List<Map<String, Any?>> {
        var idx = 0
        fun skipWs() {
            while (idx < text.length && text[idx].isWhitespace()) idx++
        }
        fun expect(ch: Char) {
            skipWs()
            require(idx < text.length && text[idx] == ch) { "Expected '$ch' at $idx" }
            idx++
        }
        fun readString(): String {
            expect('"')
            val sb = StringBuilder()
            while (idx < text.length) {
                val c = text[idx++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        require(idx < text.length) { "Unterminated escape at $idx" }
                        when (val esc = text[idx++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                val hex = text.substring(idx, idx + 4)
                                sb.append(hex.toInt(16).toChar())
                                idx += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            error("Unterminated string")
        }
        fun readValue(): Any? {
            skipWs()
            require(idx < text.length) { "Unexpected EOF" }
            return when (text[idx]) {
                '"' -> readString()
                't' -> { require(text.startsWith("true", idx)); idx += 4; true }
                'f' -> { require(text.startsWith("false", idx)); idx += 5; false }
                'n' -> { require(text.startsWith("null", idx)); idx += 4; null }
                else -> error("Unsupported JSON value at $idx")
            }
        }
        fun readObject(): Map<String, Any?> {
            expect('{')
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (idx < text.length && text[idx] == '}') {
                idx++
                return map
            }
            while (true) {
                val key = readString()
                expect(':')
                map[key] = readValue()
                skipWs()
                if (idx < text.length && text[idx] == ',') {
                    idx++
                } else {
                    expect('}')
                    break
                }
            }
            return map
        }

        val result = mutableListOf<Map<String, Any?>>()
        expect('[')
        skipWs()
        if (idx < text.length && text[idx] == ']') {
            idx++
            return result
        }
        while (true) {
            result.add(readObject())
            skipWs()
            if (idx < text.length && text[idx] == ',') {
                idx++
            } else {
                expect(']')
                break
            }
        }
        return result
    }
}
