package com.luchangcs.swan.feature.lyrics

import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.luchangcs.swan.core.data.settings.LyricsDisplaySettings
import com.luchangcs.swan.core.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LyricsSettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    val desktop: DesktopLyricsController,
) : ViewModel() {
    val state: StateFlow<LyricsDisplaySettings> = settings.lyricsDisplay.stateIn(viewModelScope, SharingStarted.Eagerly, LyricsDisplaySettings())
    val folders: StateFlow<List<String>> = settings.lyricsFolders.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val preference: StateFlow<com.luchangcs.swan.core.data.settings.LyricsPreference> =
        settings.lyricsPreference.stateIn(viewModelScope, SharingStarted.Eagerly, com.luchangcs.swan.core.data.settings.LyricsPreference.AUTO)
    fun setPreference(p: com.luchangcs.swan.core.data.settings.LyricsPreference) = viewModelScope.launch { settings.setLyricsPreference(p) }
    fun update(t: (LyricsDisplaySettings) -> LyricsDisplaySettings) = viewModelScope.launch { settings.updateLyricsDisplay(t) }
    fun addFolder(path: String) = viewModelScope.launch { settings.setLyricsFolders((folders.value + path).distinct()) }
    fun removeFolder(path: String) = viewModelScope.launch { settings.setLyricsFolders(folders.value - path) }
}

private val Swatches = listOf(0xFFFFC857, 0xFFFF5C8A, 0xFF7DD3FC, 0xFF86EFAC, 0xFFC4B5FD, 0xFFFFFFFF, 0xFF111111)

@Composable
fun LyricsSettingsScreen(viewModel: LyricsSettingsViewModel, onBack: () -> Unit, contentPadding: PaddingValues) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val folderPicker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { treePath(it) }?.let(viewModel::addFolder)
    }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, androidx.compose.ui.res.stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_back)) }
                Text(stringResource(R.string.lyrics_settings_title), style = MaterialTheme.typography.headlineSmall)
            }
        }
        item { Preview(s) }
        item {
            Toggle(stringResource(R.string.lyrics_desktop), stringResource(R.string.lyrics_desktop_desc), s.desktopEnabled) { v ->
                if (v && !Settings.canDrawOverlays(context)) viewModel.desktop.requestPermission(context)
                viewModel.update { it.copy(desktopEnabled = v) }
            }
        }
        item { Toggle(stringResource(R.string.lyrics_lock), stringResource(R.string.lyrics_unlock_hint), s.desktopLocked) { v -> viewModel.update { it.copy(desktopLocked = v) } } }
        item { Toggle(stringResource(R.string.lyrics_hide_paused), stringResource(R.string.lyrics_hide_paused_desc), s.desktopHideWhenPaused) { v -> viewModel.update { it.copy(desktopHideWhenPaused = v) } } }
        item { Toggle(stringResource(R.string.lyrics_two_lines), "", s.twoLines) { v -> viewModel.update { it.copy(twoLines = v) } } }
        item { Toggle(stringResource(R.string.lyrics_translation), "", s.showTranslation) { v -> viewModel.update { it.copy(showTranslation = v) } } }
        item { Toggle(stringResource(R.string.lyrics_karaoke), "", s.karaoke) { v -> viewModel.update { it.copy(karaoke = v) } } }
        item { Toggle(stringResource(R.string.lyrics_stroke), "", s.stroke) { v -> viewModel.update { it.copy(stroke = v) } } }
        item {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(stringResource(R.string.lyrics_font_size, s.fontSizeSp))
                Slider(value = s.fontSizeSp.toFloat(), onValueChange = { v -> viewModel.update { it.copy(fontSizeSp = v.toInt()) } }, valueRange = 12f..40f)
                Text(stringResource(R.string.lyrics_background))
                Slider(value = s.backgroundAlpha, onValueChange = { v -> viewModel.update { it.copy(backgroundAlpha = v) } }, valueRange = 0f..0.9f)
                Text(stringResource(R.string.lyrics_played_color), modifier = Modifier.padding(top = 8.dp))
                ColorRow(s.playedColor) { c -> viewModel.update { it.copy(playedColor = c) } }
                Text(stringResource(R.string.lyrics_unplayed_color), modifier = Modifier.padding(top = 8.dp))
                ColorRow(s.unplayedColor) { c -> viewModel.update { it.copy(unplayedColor = c) } }
            }
        }
        item { Toggle(stringResource(R.string.lyrics_status_bar), stringResource(R.string.lyrics_status_bar_desc), s.statusBarEnabled) { v -> viewModel.update { it.copy(statusBarEnabled = v) } } }
        item { Toggle(stringResource(R.string.lyrics_car), stringResource(R.string.lyrics_car_desc), s.carLyrics) { v -> viewModel.update { it.copy(carLyrics = v) } } }
        item {
            val pref by viewModel.preference.collectAsStateWithLifecycle()
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(stringResource(R.string.lyrics_source_title), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.lyrics_source_desc), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                listOf(
                    com.luchangcs.swan.core.data.settings.LyricsPreference.AUTO to R.string.lyrics_source_auto,
                    com.luchangcs.swan.core.data.settings.LyricsPreference.FILE to R.string.lyrics_source_file,
                    com.luchangcs.swan.core.data.settings.LyricsPreference.EMBEDDED to R.string.lyrics_source_embedded,
                ).forEach { (p, label) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { viewModel.setPreference(p) }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.RadioButton(selected = pref == p, onClick = { viewModel.setPreference(p) })
                        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        item {
            ListItem(
                headlineContent = { Text(stringResource(R.string.lyrics_folders)) },
                supportingContent = {
                    Text(
                        stringResource(R.string.lyrics_folders_desc) +
                            if (!com.luchangcs.swan.core.data.scan.StorageAccess.hasAllFiles()) "\n" + stringResource(R.string.lyrics_folders_permission) else "",
                    )
                },
                trailingContent = { androidx.compose.material3.TextButton(onClick = { folderPicker.launch(null) }) { Text(stringResource(R.string.lyrics_folders_add)) } },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        folders.forEach { f ->
            item(key = f) {
                ListItem(
                    headlineContent = { Text(f, style = MaterialTheme.typography.bodyMedium) },
                    trailingContent = { IconButton(onClick = { viewModel.removeFolder(f) }) { Icon(androidx.compose.material.icons.Icons.Rounded.Close, stringResource(R.string.lyrics_folders_remove)) } },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun Preview(s: LyricsDisplaySettings) {
    val played = Color(s.playedColor.toInt())
    val unplayed = Color(s.unplayedColor.toInt())
    Box(
        Modifier.padding(16.dp).fillMaxWidth()
            .background(Brush.linearGradient(listOf(Color(0xFF3A3F5C), Color(0xFF1B1B21))), RoundedCornerShape(20.dp))
            .padding(20.dp),
    ) {
        Column(Modifier.background(Color.Black.copy(alpha = s.backgroundAlpha), RoundedCornerShape(12.dp)).padding(8.dp)) {
            Text(
                stringResource(R.string.lyrics_preview_line2),
                fontSize = s.fontSizeSp.sp, fontWeight = FontWeight.Bold,
                style = androidx.compose.ui.text.TextStyle(brush = Brush.horizontalGradient(0f to played, 0.55f to played, 0.55f to unplayed, 1f to unplayed)),
            )
            if (s.twoLines) Text(stringResource(R.string.lyrics_preview_line1), fontSize = s.fontSizeSp.sp, fontWeight = FontWeight.Bold, color = unplayed.copy(alpha = 0.75f), modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
    }
}

@Composable
private fun ColorRow(selected: Long, onPick: (Long) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
        Swatches.forEach { c ->
            Box(
                Modifier.size(32.dp).background(Color(c.toInt()), CircleShape)
                    .border(if (c == selected) 3.dp else 1.dp, if (c == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .clickable { onPick(Color(c.toInt()).toArgb().toLong() and 0xFFFFFFFFL) },
            )
        }
    }
}

@Composable
private fun Toggle(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = if (subtitle.isNotEmpty()) ({ Text(subtitle) }) else null,
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable { onChange(!checked) }.padding(horizontal = 4.dp),
    )
}

/** File system path of a folder picked with the system picker (primary storage and SD cards). */
private fun treePath(uri: android.net.Uri): String? {
    val id = runCatching { android.provider.DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return null
    if (id.startsWith("raw:")) return id.removePrefix("raw:")
    val volume = id.substringBefore(':')
    val relative = id.substringAfter(':', "")
    val root = if (volume.equals("primary", ignoreCase = true)) "/storage/emulated/0" else "/storage/$volume"
    return if (relative.isEmpty()) root else "$root/$relative"
}
