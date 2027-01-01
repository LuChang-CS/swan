package com.luchangcs.swan.feature.settings

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.designsystem.component.SettingsGroup
import com.luchangcs.swan.core.designsystem.component.SettingsPageScaffold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One released version and what it changed. */
internal data class Release(val code: Int, val name: String, val changes: List<String>)

/**
 * Settings › Help & About › What's new: every version's changes, newest first, as the store shows them (the app
 * bundles the store changelogs when it's built).
 */
@Composable
fun ChangelogScreen(onBack: () -> Unit, contentPadding: PaddingValues, versionName: String) {
    val context = LocalContext.current
    val chinese = LocalConfiguration.current.locales[0].language == "zh"
    val releases by produceState<List<Release>?>(null, chinese) { value = withContext(Dispatchers.IO) { readReleases(context, if (chinese) "zh-CN" else "en-US") } }
    SettingsPageScaffold(stringResource(R.string.changelog_title), onBack, contentPadding) {
        releases?.forEach { release ->
            val current = versionName.substringBefore('-') == release.name
            SettingsGroup(null) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(release.name, style = MaterialTheme.typography.titleLarge)
                        if (current) {
                            Text(
                                stringResource(R.string.changelog_current), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(start = 10.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primaryContainer)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    release.changes.forEach { change ->
                        Row(Modifier.padding(top = 6.dp)) {
                            Text("•", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 8.dp))
                            Text(change, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

/** The bundled changelogs in [locale] (English where a version has none), newest first. */
internal fun readReleases(context: Context, locale: String): List<Release> {
    val assets = context.assets
    val names = runCatching { assets.open("changelogs/versions.txt").bufferedReader().use { it.readLines() } }.getOrDefault(emptyList())
        .mapNotNull { line -> line.substringBefore('=').trim().toIntOrNull()?.let { it to line.substringAfter('=').trim() } }.toMap()
    fun text(locale: String, code: Int) = runCatching { assets.open("changelogs/$locale/$code.txt").bufferedReader().use { it.readText() } }.getOrNull()
    fun files(locale: String): List<String> = runCatching { assets.list("changelogs/$locale")?.toList() }.getOrNull().orEmpty()
    val codes = (files("en-US") + files(locale)).mapNotNull { it.removeSuffix(".txt").toIntOrNull() }.distinct().sortedDescending()
    return codes.mapNotNull { code ->
        val body = text(locale, code) ?: text("en-US", code) ?: return@mapNotNull null
        Release(code, names[code] ?: "#$code", changes(body))
    }
}

/** The changelog's lines as separate changes: "- " bullets, or the whole text when it has none. */
internal fun changes(text: String): List<String> {
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    return if (lines.any { it.startsWith("- ") || it.startsWith("• ") }) lines.map { it.removePrefix("- ").removePrefix("• ").trim() } else listOf(lines.joinToString(" "))
}
