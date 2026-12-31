package com.todo.app

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale

private data class SupportMatrixRow(
    val type: String,
    val feature: String,
    val supported: Boolean,
)

private data class SupportMatrixGroup(
    val title: String,
    val rows: List<SupportMatrixRow>,
)

private data class SupportMatrixSection(
    val title: String,
    val intro: String,
    val groups: List<SupportMatrixGroup>,
    val footer: String,
)

private data class SupportMatrixDocument(
    val android: SupportMatrixSection,
    val icloud: SupportMatrixSection,
)

private enum class SupportMatrixTab { Android, ICloud }

private fun resolveSupportAssetTag(locale: Locale): String {
    val lang = locale.language.lowercase(Locale.ROOT)
    val script = locale.script.lowercase(Locale.ROOT)
    val country = locale.country.lowercase(Locale.ROOT)
    return when (lang) {
        "zh" -> if (script == "hant" || country in setOf("tw", "hk", "mo")) "zh-Hant" else "zh-Hans"
        "ja", "es", "ko", "it", "fr", "ar", "nl", "de" -> lang
        else -> "en"
    }
}

private fun parseSupportSection(obj: JSONObject): SupportMatrixSection {
    val groupsArr = obj.optJSONArray("groups")
    val groups = buildList {
        if (groupsArr != null) {
            for (i in 0 until groupsArr.length()) {
                val g = groupsArr.optJSONObject(i) ?: continue
                val rowsArr = g.optJSONArray("rows")
                val rows = buildList {
                    if (rowsArr != null) {
                        for (j in 0 until rowsArr.length()) {
                            val r = rowsArr.optJSONObject(j) ?: continue
                            add(
                                SupportMatrixRow(
                                    type = r.optString("type"),
                                    feature = r.optString("feature"),
                                    supported = r.optBoolean("supported", false),
                                ),
                            )
                        }
                    }
                }
                if (rows.isNotEmpty()) {
                    add(SupportMatrixGroup(title = g.optString("title"), rows = rows))
                }
            }
        }
    }
    return SupportMatrixSection(
        title = obj.optString("title"),
        intro = obj.optString("intro"),
        groups = groups,
        footer = obj.optString("footer"),
    )
}

private fun loadSupportMatrix(context: Context, locale: Locale): SupportMatrixDocument? {
    val tag = resolveSupportAssetTag(locale)
    val candidates = listOf(tag, "en").distinct()
    for (candidate in candidates) {
        val raw = runCatching {
            context.assets.open("support_matrix/$candidate.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull() ?: continue
        val parsed = runCatching {
            val root = JSONObject(raw)
            SupportMatrixDocument(
                android = parseSupportSection(root.getJSONObject("android")),
                icloud = parseSupportSection(root.getJSONObject("icloud")),
            )
        }.getOrNull()
        if (parsed != null) return parsed
    }
    return null
}

private val SupportOkGreen = Color(0xFF34C759)
private val SupportNoRed = Color(0xFFFF3B30)

@Composable
internal fun SupportMatrixScreen(
    pageBackgroundColor: Color,
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val colors = GlasmioTheme.colors
    var doc by remember(locale) { mutableStateOf<SupportMatrixDocument?>(null) }
    var failed by remember(locale) { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(SupportMatrixTab.ICloud) }

    LaunchedEffect(context, locale) {
        val loaded = withContext(Dispatchers.IO) { loadSupportMatrix(context, locale) }
        doc = loaded
        failed = loaded == null
    }

    val tabAndroidLabel = stringResource(R.string.support_matrix_tab_android)
    val tabICloudLabel = stringResource(R.string.support_matrix_tab_icloud)

    AboutPageShell(
        title = stringResource(R.string.support_matrix_title),
        pageBackgroundColor = pageBackgroundColor,
    ) {
        item(key = "support-matrix-tabs") {
            GlasmioSegmentedControl(
                items = listOf(
                    SupportMatrixTab.ICloud to tabICloudLabel,
                    SupportMatrixTab.Android to tabAndroidLabel,
                ),
                selected = selectedTab,
                onSelected = { selectedTab = it },
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                height = 36.dp,
            )
        }

        val currentDoc = doc
        if (currentDoc == null) {
            if (failed) {
                item(key = "support-matrix-error") {
                    Text(
                        text = stringResource(R.string.support_matrix_load_error),
                        style = IosTypography.body,
                        color = colors.secondaryContent,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                    )
                }
            }
            return@AboutPageShell
        }

        val section = if (selectedTab == SupportMatrixTab.ICloud) currentDoc.icloud else currentDoc.android
        if (section.intro.isNotBlank()) {
            item(key = "support-intro-${selectedTab.name}") {
                Text(
                    text = section.intro,
                    style = IosTypography.footnote,
                    color = colors.secondaryContent,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                )
                Spacer(Modifier.height(10.dp))
            }
        }

        section.groups.forEachIndexed { groupIdx, group ->
            item(key = "support-group-${selectedTab.name}-$groupIdx") {
                if (group.title.isNotBlank()) {
                    SecondaryPageSectionTitle(group.title)
                }
                GlasmioGroupedList {
                    group.rows.forEachIndexed { rowIdx, row ->
                        GlasmioListRow(
                            title = row.feature,
                            subtitle = row.type,
                            showTopSeparator = rowIdx > 0,
                            showDisclosure = false,
                            trailing = {
                                Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                                    val tint = if (row.supported) SupportOkGreen else SupportNoRed
                                    val symbol = if (row.supported) "checkmark.circle.fill" else "xmark.circle.fill"
                                    if (reminderPixelOn()) {
                                        PixelSymbol(symbol, tint, rows = 11, cell = 1.75.dp)
                                    } else {
                                        SfIcon(symbol, contentDescription = null, tint = tint, size = 20.dp)
                                    }
                                }
                            },
                        )
                    }
                }
                Spacer(Modifier.height(if (groupIdx == section.groups.lastIndex && section.footer.isNotBlank()) 6.dp else 18.dp))
            }
        }

        if (section.footer.isNotBlank()) {
            item(key = "support-footer-${selectedTab.name}") {
                GlasmioGroupedTableFooter(text = section.footer)
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
