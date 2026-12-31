package com.luchangcs.swan.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.designsystem.component.SettingsGroup
import com.luchangcs.swan.core.designsystem.component.SettingsItem
import com.luchangcs.swan.core.designsystem.component.stableStatusBars

/** Open-source projects Swan ships with (or, for FFmpeg, the optional decoder pack does). */
private data class Credit(val name: String, val by: String, val license: String, val url: String)

private val Credits = listOf(
    Credit("Kotlin · kotlinx.coroutines · kotlinx.serialization", "JetBrains", "Apache-2.0", "https://kotlinlang.org"),
    Credit("Jetpack Compose · Material 3", "Google / AOSP", "Apache-2.0", "https://developer.android.com/jetpack/compose"),
    Credit("AndroidX Media3 (ExoPlayer)", "Google / AOSP", "Apache-2.0", "https://github.com/androidx/media"),
    Credit("AndroidX Room · DataStore · Navigation · Lifecycle · Palette", "Google / AOSP", "Apache-2.0", "https://developer.android.com/jetpack/androidx"),
    Credit("Dagger Hilt", "Google", "Apache-2.0", "https://dagger.dev/hilt"),
    Credit("Coil", "Coil contributors", "Apache-2.0", "https://coil-kt.github.io/coil"),
    Credit("Reorderable", "Calvin Liang", "Apache-2.0", "https://github.com/Calvin-LL/Reorderable"),
    Credit("MaterialKolor", "Jordon de Hoog", "MIT", "https://github.com/jordond/MaterialKolor"),
    Credit("Material Symbols", "Google", "Apache-2.0", "https://fonts.google.com/icons"),
    Credit("ICU (pinyin / transliteration)", "Unicode, Inc.", "Unicode-3.0", "https://icu.unicode.org"),
    Credit("FFmpeg (Swan Decoder Pack)", "FFmpeg developers", "LGPL-2.1+", "https://ffmpeg.org"),
)

/** The open-source projects Swan builds on, with their licenses; each opens its home page. */
@Composable
fun ThanksScreen(onBack: () -> Unit, contentPadding: PaddingValues) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().windowInsetsPadding(stableStatusBars())) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.settings_back)) }
            Text(stringResource(R.string.settings_thanks), style = MaterialTheme.typography.headlineSmall)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(bottom = contentPadding.calculateBottomPadding())
                .verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        ) {
            SettingsGroup(null, footer = stringResource(R.string.settings_thanks_footer)) {
                Credits.forEach { c ->
                    SettingsItem(
                        c.name, "${c.by} · ${c.license}",
                        onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(c.url))) } },
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
                    }
                }
            }
        }
    }
}
