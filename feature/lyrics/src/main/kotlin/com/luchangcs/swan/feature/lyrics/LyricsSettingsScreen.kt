package com.luchangcs.swan.feature.lyrics

import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.luchangcs.swan.core.data.scan.StorageAccess
import com.luchangcs.swan.core.data.settings.LyricsDisplaySettings
import com.luchangcs.swan.core.data.settings.LyricsPreference
import com.luchangcs.swan.core.data.settings.SettingsRepository
import com.luchangcs.swan.core.designsystem.component.ProvideSettingsFocus
import com.luchangcs.swan.core.designsystem.component.SettingsBlock
import com.luchangcs.swan.core.designsystem.component.SettingsDependents
import com.luchangcs.swan.core.designsystem.component.SettingsDivider
import com.luchangcs.swan.core.designsystem.component.SettingsFocusScroll
import com.luchangcs.swan.core.designsystem.component.SettingsGroup
import com.luchangcs.swan.core.designsystem.component.SettingsItem
import com.luchangcs.swan.core.designsystem.component.SettingsMainSwitch
import com.luchangcs.swan.core.designsystem.component.SettingsPageScaffold
import com.luchangcs.swan.core.designsystem.component.SettingsSlider
import com.luchangcs.swan.core.designsystem.component.SettingsSwitch
import com.luchangcs.swan.core.designsystem.component.SettingsSwitchEntry
import com.luchangcs.swan.core.designsystem.component.rememberBlockedHint
import com.luchangcs.swan.core.designsystem.component.rememberSettingsMainSwitchState
import com.luchangcs.swan.core.designsystem.component.settingFocus
import com.luchangcs.swan.core.designsystem.component.stableStatusBars
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

@HiltViewModel
class LyricsSettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    val desktop: DesktopLyricsController,
) : ViewModel() {
    val state: StateFlow<LyricsDisplaySettings> = settings.lyricsDisplay.stateIn(viewModelScope, SharingStarted.Eagerly, LyricsDisplaySettings())
    val folders: StateFlow<List<String>> = settings.lyricsFolders.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val preference: StateFlow<LyricsPreference> =
        settings.lyricsPreference.stateIn(viewModelScope, SharingStarted.Eagerly, LyricsPreference.AUTO)
    fun setPreference(p: LyricsPreference) = viewModelScope.launch { settings.setLyricsPreference(p) }
    fun update(t: (LyricsDisplaySettings) -> LyricsDisplaySettings) = viewModelScope.launch { settings.updateLyricsDisplay(t) }
    val wordByWord: StateFlow<Boolean> = settings.ui.map { it.lyricsWordByWord }.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    fun setWordByWord(on: Boolean) = viewModelScope.launch { settings.updateUi { it.copy(lyricsWordByWord = on) } }
    fun addFolder(path: String) = viewModelScope.launch { settings.setLyricsFolders((folders.value + path).distinct()) }
    fun removeFolder(path: String) = viewModelScope.launch { settings.setLyricsFolders(folders.value - path) }
}

/** The colours the lyrics can be drawn in. */
internal val LyricsSwatches = listOf(0xFFFFC857, 0xFFFF5C8A, 0xFF7DD3FC, 0xFF86EFAC, 0xFFC4B5FD, 0xFFFFFFFF, 0xFF111111)

@Composable
fun LyricsSettingsScreen(viewModel: LyricsSettingsViewModel, onBack: () -> Unit, contentPadding: PaddingValues, focus: String? = null, onOpenDesktop: () -> Unit = {}) =
    ProvideSettingsFocus(focus) { LyricsSettingsContent(viewModel, onBack, contentPadding, onOpenDesktop) }

/** Turns floating lyrics on or off, asking first for the permission to draw over other apps. */
@Composable
private fun rememberDesktopToggle(viewModel: LyricsSettingsViewModel): (Boolean) -> Unit {
    val context = LocalContext.current
    return { v ->
        if (v && !Settings.canDrawOverlays(context)) viewModel.desktop.requestPermission(context)
        viewModel.update { it.copy(desktopEnabled = v) }
    }
}

/** Settings › Lyrics › Floating lyrics: its main switch, a preview, and its settings (greyed out while it's off). */
@Composable
fun DesktopLyricsSettingsScreen(viewModel: LyricsSettingsViewModel, onBack: () -> Unit, contentPadding: PaddingValues, focus: String? = null) = ProvideSettingsFocus(focus) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val toggle = rememberDesktopToggle(viewModel)
    val main = rememberSettingsMainSwitchState()
    val mainTitle = stringResource(R.string.lyrics_desktop_show)
    val blocked = rememberBlockedHint(mainTitle, main)
    SettingsPageScaffold(stringResource(R.string.lyrics_desktop), onBack, contentPadding) {
        SettingsMainSwitch(mainTitle, s.desktopEnabled, toggle, Modifier.settingFocus("lyrics_desktop"), main)
        SettingsDependents(s.desktopEnabled, blocked) {
            Preview(s)
            SettingsGroup(stringResource(R.string.lyrics_group_behavior)) {
                Toggle(stringResource(R.string.lyrics_lock), stringResource(R.string.lyrics_unlock_hint), s.desktopLocked) { v -> viewModel.update { it.copy(desktopLocked = v) } }
                Toggle(stringResource(R.string.lyrics_hide_paused), stringResource(R.string.lyrics_hide_paused_desc), s.desktopHideWhenPaused) { v -> viewModel.update { it.copy(desktopHideWhenPaused = v) } }
            }
            SettingsGroup(stringResource(R.string.lyrics_group_style), Modifier.settingFocus("lyrics_style")) {
                Toggle(stringResource(R.string.lyrics_two_lines), "", s.twoLines) { v -> viewModel.update { it.copy(twoLines = v) } }
                Toggle(stringResource(R.string.lyrics_translation), "", s.showTranslation) { v -> viewModel.update { it.copy(showTranslation = v) } }
                Toggle(stringResource(R.string.lyrics_karaoke), "", s.karaoke) { v -> viewModel.update { it.copy(karaoke = v) } }
                Toggle(stringResource(R.string.lyrics_stroke), "", s.stroke) { v -> viewModel.update { it.copy(stroke = v) } }
                SettingsSlider(stringResource(R.string.lyrics_size), s.fontSizeSp.toFloat(), 12f..40f, "${s.fontSizeSp} sp") { v -> viewModel.update { it.copy(fontSizeSp = v.toInt()) } }
                SettingsSlider(stringResource(R.string.lyrics_background), s.backgroundAlpha, 0f..0.9f, "${(s.backgroundAlpha * 100).roundToInt()}%") { v -> viewModel.update { it.copy(backgroundAlpha = v) } }
                SettingsBlock(stringResource(R.string.lyrics_played_color)) { ColorRow(s.playedColor) { c -> viewModel.update { it.copy(playedColor = c) } } }
                SettingsBlock(stringResource(R.string.lyrics_unplayed_color)) { ColorRow(s.unplayedColor) { c -> viewModel.update { it.copy(unplayedColor = c) } } }
            }
        }
        Text(
            stringResource(R.string.lyrics_desktop_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 32.dp, vertical = 16.dp),
        )
    }
}

/** What the floating lyrics row says: off, or how they look. */
@Composable
private fun desktopSummary(s: LyricsDisplaySettings): String = if (!s.desktopEnabled) stringResource(R.string.lyrics_state_off) else listOfNotNull(
    stringResource(R.string.lyrics_state_on),
    stringResource(R.string.lyrics_locked_short).takeIf { s.desktopLocked },
    stringResource(R.string.lyrics_two_lines_short).takeIf { s.twoLines },
    "${s.fontSizeSp} sp",
).joinToString(" · ")

@Composable
private fun LyricsSettingsContent(viewModel: LyricsSettingsViewModel, onBack: () -> Unit, contentPadding: PaddingValues, onOpenDesktop: () -> Unit) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { treePath(it) }?.let(viewModel::addFolder)
    }
    // Status bar lyrics are a notification: without the permission nothing would ever show.
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            // Nothing could show without it: leave the switch off rather than on and silent.
            viewModel.update { it.copy(statusBarEnabled = false) }
            Toast.makeText(context, R.string.lyrics_status_bar_needs_notifications, Toast.LENGTH_LONG).show()
        }
    }
    Column(Modifier.fillMaxSize().windowInsetsPadding(stableStatusBars())) {
    // The title bar stays put, like on the other settings pages.
    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_back)) }
        Text(stringResource(R.string.lyrics_settings_title), style = MaterialTheme.typography.headlineSmall)
    }
    val listState = rememberLazyListState()
    // Settings search points here by a setting's title.
    val folderTitle = stringResource(R.string.lyrics_folders)
    SettingsFocusScroll(listState) { f ->
        when (f) {
            folderTitle -> 2
            else -> null
        }
    }
    val toggleDesktop = rememberDesktopToggle(viewModel)
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 24.dp)) {
        item {
            SettingsGroup(stringResource(R.string.lyrics_group_where)) {
                // Floating lyrics have a page of their own; the switch beside the row turns them on or off from here.
                SettingsSwitchEntry(stringResource(R.string.lyrics_desktop), desktopSummary(s), s.desktopEnabled, toggleDesktop, onClick = onOpenDesktop)
                Toggle(stringResource(R.string.lyrics_status_bar), stringResource(R.string.lyrics_status_bar_desc), s.statusBarEnabled) { v ->
                    val needsPermission = Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    if (v && needsPermission) runCatching { notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
                    viewModel.update { it.copy(statusBarEnabled = v) }
                }
                Toggle(stringResource(R.string.lyrics_car), stringResource(R.string.lyrics_car_desc), s.carLyrics) { v -> viewModel.update { it.copy(carLyrics = v) } }
            }
        }
        item {
            // The lyrics in the app itself (the lyrics page, and the lines under the title); floating lyrics have their own.
            val wordByWord by viewModel.wordByWord.collectAsStateWithLifecycle()
            SettingsGroup(stringResource(R.string.lyrics_group_in_app)) {
                Toggle(stringResource(R.string.lyrics_karaoke), stringResource(R.string.lyrics_in_app_karaoke_desc), wordByWord, viewModel::setWordByWord)
            }
        }
        item {
            val pref by viewModel.preference.collectAsStateWithLifecycle()
            SettingsGroup(stringResource(R.string.lyrics_group_source)) {
                SettingsBlock(stringResource(R.string.lyrics_source_title), summary = stringResource(R.string.lyrics_source_desc)) {
                    listOf(
                        LyricsPreference.AUTO to R.string.lyrics_source_auto,
                        LyricsPreference.FILE to R.string.lyrics_source_file,
                        LyricsPreference.EMBEDDED to R.string.lyrics_source_embedded,
                    ).forEach { (p, label) ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { viewModel.setPreference(p) }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = pref == p, onClick = { viewModel.setPreference(p) })
                            Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                SettingsDivider()
                SettingsItem(
                    stringResource(R.string.lyrics_folders),
                    stringResource(R.string.lyrics_folders_desc) +
                        if (!StorageAccess.hasAllFiles()) "\n" + stringResource(R.string.lyrics_folders_permission) else "",
                ) {
                    TextButton(onClick = { folderPicker.launch(null) }) { Text(stringResource(R.string.lyrics_folders_add)) }
                }
                folders.forEach { f ->
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Folder, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(f, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                        IconButton(onClick = { viewModel.removeFolder(f) }) { Icon(Icons.Rounded.Close, stringResource(R.string.lyrics_folders_remove)) }
                    }
                }
            }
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
                style = TextStyle(brush = Brush.horizontalGradient(0f to played, 0.55f to played, 0.55f to unplayed, 1f to unplayed)),
            )
            if (s.twoLines) Text(stringResource(R.string.lyrics_preview_line1), fontSize = s.fontSizeSp.sp, fontWeight = FontWeight.Bold, color = unplayed.copy(alpha = 0.75f), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End)
        }
    }
}

@Composable
private fun ColorRow(selected: Long, onPick: (Long) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LyricsSwatches.forEach { c ->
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
    SettingsSwitch(title, subtitle.ifEmpty { null }, checked, onChange = onChange)
}

/** File system path of a folder picked with the system picker (primary storage and SD cards). */
private fun treePath(uri: Uri): String? {
    val id = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return null
    if (id.startsWith("raw:")) return id.removePrefix("raw:")
    val volume = id.substringBefore(':')
    val relative = id.substringAfter(':', "")
    val root = if (volume.equals("primary", ignoreCase = true)) "/storage/emulated/0" else "/storage/$volume"
    return if (relative.isEmpty()) root else "$root/$relative"
}
