package com.luchangcs.swan.feature.settings

import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.luchangcs.swan.core.data.scan.LibraryScanner
import com.luchangcs.swan.core.data.settings.LibrarySettings
import com.luchangcs.swan.core.data.settings.NowPlayingStyle
import com.luchangcs.swan.core.data.settings.ScrollerBubble
import com.luchangcs.swan.core.data.settings.SettingsRepository
import com.luchangcs.swan.core.data.settings.ThemeMode
import com.luchangcs.swan.core.data.settings.UiSettings
import com.luchangcs.swan.core.data.settings.UiStyle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val scanner: LibraryScanner,
    private val backup: com.luchangcs.swan.core.data.backup.BackupManager,
) : ViewModel() {
    fun backup(context: android.content.Context, uri: android.net.Uri, version: String) = viewModelScope.launch {
        val msg = runCatching {
            context.contentResolver.openOutputStream(uri, "wt")!!.use { backup.export(it, version) }
        }.fold(
            { context.getString(R.string.settings_backup_done, it.favorites, it.playlists, it.events) },
            { context.getString(R.string.settings_backup_failed, it.message ?: it.javaClass.simpleName) },
        )
        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
    }

    fun restore(context: android.content.Context, uri: android.net.Uri) = viewModelScope.launch {
        val msg = runCatching {
            context.contentResolver.openInputStream(uri)!!.use { backup.restore(it) }
        }.fold(
            { context.getString(R.string.settings_restore_done, it.favorites, it.playlists, it.events, it.unmatched) },
            { context.getString(R.string.settings_backup_failed, it.message ?: it.javaClass.simpleName) },
        )
        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
    }

    val ui: StateFlow<UiSettings> = settings.ui.stateIn(viewModelScope, SharingStarted.Eagerly, UiSettings())
    val library: StateFlow<LibrarySettings> = settings.library.stateIn(viewModelScope, SharingStarted.Eagerly, LibrarySettings())
    val lastScan: StateFlow<Long?> = settings.lastScanAt.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val scanState = scanner.state

    fun updateUi(transform: (UiSettings) -> UiSettings) = viewModelScope.launch { settings.updateUi(transform) }

    /** Library changes that affect parsing trigger a full rebuild. */
    fun updateLibrary(rebuild: Boolean = true, transform: (LibrarySettings) -> LibrarySettings) = viewModelScope.launch {
        settings.updateLibrary(transform)
        if (rebuild) scanner.scan(force = true)
    }

    fun scan(force: Boolean) = viewModelScope.launch { scanner.scan(force) }
}

private enum class Picker { NONE, STYLE, THEME, BUBBLE, LANGUAGE, MIN_DURATION, SEPARATORS, EXCEPTIONS, EXCLUDED, PLAYER, SEEK, LYRICS_SIZE, NP_BACKGROUND, VISUALIZER }

@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onBack: () -> Unit, contentPadding: PaddingValues, versionName: String, onOpenLyrics: () -> Unit = {}, onOpenAudio: () -> Unit = {}) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val lib by viewModel.library.collectAsStateWithLifecycle()
    val lastScan by viewModel.lastScan.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var picker by rememberSaveable { mutableStateOf(Picker.NONE) }
    val languageTag = AppCompatDelegate.getApplicationLocales().toLanguageTags()
    val backupLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let { viewModel.backup(context, it, versionName) }
    }
    var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val restoreLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri -> restoreUri = uri }
    var crashes by remember { mutableStateOf(com.luchangcs.swan.core.data.backup.CrashLog.list(context)) }

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.settings_back)) }
                Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineSmall)
            }
        }
        item { Header(stringResource(R.string.settings_common)) }
        item { Entry(stringResource(R.string.settings_style), styleLabel(ui.style)) { picker = Picker.STYLE } }
        item { Entry(stringResource(R.string.settings_theme), themeLabel(ui.themeMode)) { picker = Picker.THEME } }
        item { Toggle(stringResource(R.string.settings_cover_colors), stringResource(R.string.settings_cover_colors_desc), ui.coverColors) { v -> viewModel.updateUi { it.copy(coverColors = v) } } }
        item { Entry(stringResource(R.string.settings_player_style), playerLabel(ui.nowPlayingStyle)) { picker = Picker.PLAYER } }
        item { Entry(stringResource(R.string.settings_seek_style), seekLabel(ui.seekBarStyle)) { picker = Picker.SEEK } }
        item { Entry(stringResource(R.string.settings_lyrics_size), lyricsSizeLabel(ui.lyricsSize)) { picker = Picker.LYRICS_SIZE } }
        item { Entry(stringResource(R.string.settings_np_background), npBackgroundLabel(ui.npBackground)) { picker = Picker.NP_BACKGROUND } }
        item { Entry(stringResource(R.string.settings_visualizer), visualizerLabel(ui.visualizerStyle)) { picker = Picker.VISUALIZER } }
        item { Entry(stringResource(R.string.settings_audio), stringResource(R.string.settings_audio_desc)) { onOpenAudio() } }
        item { Entry(stringResource(R.string.settings_lyrics), stringResource(R.string.settings_lyrics_desc)) { onOpenLyrics() } }
        item { Entry(stringResource(R.string.settings_language), languageLabel(languageTag)) { picker = Picker.LANGUAGE } }
        item {
            Entry(
                stringResource(R.string.settings_rescan),
                stringResource(R.string.settings_rescan_desc, lastScan?.let { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it)) } ?: stringResource(R.string.settings_never)),
            ) { viewModel.scan(false) }
        }
        item {
            val granted = Environment.isExternalStorageManager()
            Entry(stringResource(R.string.settings_all_files), stringResource(if (granted) R.string.settings_all_files_on else R.string.settings_all_files_off)) {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}")))
                }
            }
        }

        item { Header(stringResource(R.string.settings_advanced)) }
        item { Toggle(stringResource(R.string.settings_index_bar), stringResource(R.string.settings_index_bar_desc), ui.showIndexBar) { v -> viewModel.updateUi { it.copy(showIndexBar = v) } } }
        item { Entry(stringResource(R.string.settings_bubble), bubbleLabel(ui.scrollerBubble)) { picker = Picker.BUBBLE } }
        item { Toggle(stringResource(R.string.settings_ignore_articles), stringResource(R.string.settings_ignore_articles_desc), lib.ignoreArticles) { v -> viewModel.updateLibrary { it.copy(ignoreArticles = v) } } }
        item { Toggle(stringResource(R.string.settings_featured), stringResource(R.string.settings_featured_desc), lib.featuredFromTitle) { v -> viewModel.updateLibrary { it.copy(featuredFromTitle = v) } } }
        item { Entry(stringResource(R.string.settings_separators), lib.artistSeparators.joinToString("  ")) { picker = Picker.SEPARATORS } }
        item { Entry(stringResource(R.string.settings_exceptions), stringResource(R.string.settings_exceptions_desc) + " · ${lib.artistExceptions.size}") { picker = Picker.EXCEPTIONS } }
        item { Entry(stringResource(R.string.settings_min_duration), stringResource(R.string.settings_seconds, lib.minDurationSec)) { picker = Picker.MIN_DURATION } }
        item { Entry(stringResource(R.string.settings_excluded), lib.excludedFolders.joinToString().ifEmpty { "—" }) { picker = Picker.EXCLUDED } }
        item { Entry(stringResource(R.string.settings_full_rescan), stringResource(R.string.settings_full_rescan_desc)) { viewModel.scan(true) } }

        item { Header(stringResource(R.string.settings_data)) }
        item {
            Entry(stringResource(R.string.settings_backup), stringResource(R.string.settings_backup_desc)) {
                backupLauncher.launch("swan-backup-${java.time.LocalDate.now()}.zip")
            }
        }
        item { Entry(stringResource(R.string.settings_restore), stringResource(R.string.settings_restore_desc)) { restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream")) } }
        item {
            Entry(
                stringResource(R.string.settings_crash_logs),
                if (crashes.isEmpty()) stringResource(R.string.settings_crash_none) else stringResource(R.string.settings_crash_logs_desc, crashes.size),
            ) {
                crashes.firstOrNull()?.let { com.luchangcs.swan.core.designsystem.component.shareFile(context, it, "text/plain", context.getString(R.string.settings_crash_logs)) }
            }
        }
        if (crashes.isNotEmpty()) {
            item { Entry(stringResource(R.string.settings_crash_clear), "") { com.luchangcs.swan.core.data.backup.CrashLog.clear(context); crashes = emptyList() } }
        }

        item { Header(stringResource(R.string.settings_about)) }
        item { Entry("Swan", stringResource(R.string.settings_version, versionName) + " · " + stringResource(R.string.settings_license)) {} }
    }

    restoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { restoreUri = null },
            title = { Text(stringResource(R.string.settings_restore)) },
            text = { Text(stringResource(R.string.settings_restore_confirm)) },
            confirmButton = { TextButton(onClick = { restoreUri = null; viewModel.restore(context, uri) }) { Text(stringResource(R.string.settings_continue)) } },
            dismissButton = { TextButton(onClick = { restoreUri = null }) { Text(stringResource(R.string.settings_cancel)) } },
        )
    }

    when (picker) {
        Picker.STYLE -> Choice(stringResource(R.string.settings_style), UiStyle.entries, ui.style, { styleLabel(it) }, { picker = Picker.NONE }) { v -> viewModel.updateUi { it.copy(style = v) } }
        Picker.THEME -> Choice(stringResource(R.string.settings_theme), ThemeMode.entries, ui.themeMode, { themeLabel(it) }, { picker = Picker.NONE }) { v -> viewModel.updateUi { it.copy(themeMode = v) } }
        Picker.BUBBLE -> Choice(stringResource(R.string.settings_bubble), ScrollerBubble.entries, ui.scrollerBubble, { bubbleLabel(it) }, { picker = Picker.NONE }) { v -> viewModel.updateUi { it.copy(scrollerBubble = v) } }
        Picker.PLAYER -> Choice(stringResource(R.string.settings_player_style), NowPlayingStyle.entries, ui.nowPlayingStyle, { playerLabel(it) }, { picker = Picker.NONE }) { v -> viewModel.updateUi { it.copy(nowPlayingStyle = v) } }
        Picker.LANGUAGE -> Choice(stringResource(R.string.settings_language), listOf("", "zh-CN", "en"), languageTag, { languageLabel(it) }, { picker = Picker.NONE }) { tag ->
            AppCompatDelegate.setApplicationLocales(if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag))
        }
        Picker.MIN_DURATION -> Choice(stringResource(R.string.settings_min_duration), listOf(0, 10, 30, 60, 90), lib.minDurationSec, { stringResource(R.string.settings_seconds, it) }, { picker = Picker.NONE }) { v ->
            viewModel.updateLibrary(rebuild = false) { it.copy(minDurationSec = v) }
            viewModel.scan(false)
        }
        Picker.SEPARATORS -> ListEditor(stringResource(R.string.settings_separators), lib.artistSeparators, { picker = Picker.NONE }) { v -> viewModel.updateLibrary { it.copy(artistSeparators = v) } }
        Picker.EXCEPTIONS -> ListEditor(stringResource(R.string.settings_exceptions), lib.artistExceptions, { picker = Picker.NONE }) { v -> viewModel.updateLibrary { it.copy(artistExceptions = v) } }
        Picker.EXCLUDED -> ListEditor(stringResource(R.string.settings_excluded), lib.excludedFolders.toList(), { picker = Picker.NONE }) { v ->
            viewModel.updateLibrary(rebuild = false) { it.copy(excludedFolders = v.toSet()) }
            viewModel.scan(false)
        }
        Picker.SEEK -> Choice(stringResource(R.string.settings_seek_style), com.luchangcs.swan.core.data.settings.SeekBarStyle.entries, ui.seekBarStyle, { seekLabel(it) }, { picker = Picker.NONE }) { v -> viewModel.updateUi { it.copy(seekBarStyle = v) } }
        Picker.NP_BACKGROUND -> Choice(stringResource(R.string.settings_np_background), com.luchangcs.swan.core.data.settings.NpBackground.entries, ui.npBackground, { npBackgroundLabel(it) }, { picker = Picker.NONE }) { v -> viewModel.updateUi { it.copy(npBackground = v) } }
        Picker.VISUALIZER -> Choice(
            stringResource(R.string.settings_visualizer),
            com.luchangcs.swan.core.data.settings.VisualizerStyle.entries.filter { it != com.luchangcs.swan.core.data.settings.VisualizerStyle.NEBULA || com.luchangcs.swan.core.designsystem.component.shadersSupported },
            ui.visualizerStyle, { visualizerLabel(it) }, { picker = Picker.NONE },
        ) { v -> viewModel.updateUi { it.copy(visualizerStyle = v) } }
        Picker.LYRICS_SIZE -> Choice(stringResource(R.string.settings_lyrics_size), com.luchangcs.swan.core.data.settings.LyricsSize.entries, ui.lyricsSize, { lyricsSizeLabel(it) }, { picker = Picker.NONE }) { v -> viewModel.updateUi { it.copy(lyricsSize = v) } }
        Picker.NONE -> Unit
    }
}

@Composable
private fun seekLabel(s: com.luchangcs.swan.core.data.settings.SeekBarStyle) = stringResource(
    when (s) {
        com.luchangcs.swan.core.data.settings.SeekBarStyle.WAVEFORM -> R.string.settings_seek_waveform
        com.luchangcs.swan.core.data.settings.SeekBarStyle.CLASSIC -> R.string.settings_seek_classic
        com.luchangcs.swan.core.data.settings.SeekBarStyle.SQUIGGLE -> R.string.settings_seek_squiggle
        com.luchangcs.swan.core.data.settings.SeekBarStyle.PILL -> R.string.settings_seek_pill
        com.luchangcs.swan.core.data.settings.SeekBarStyle.DOTS -> R.string.settings_seek_dots
        com.luchangcs.swan.core.data.settings.SeekBarStyle.GLOW -> R.string.settings_seek_glow
    },
)

@Composable
private fun lyricsSizeLabel(s: com.luchangcs.swan.core.data.settings.LyricsSize) = stringResource(
    when (s) {
        com.luchangcs.swan.core.data.settings.LyricsSize.SMALL -> R.string.settings_lyrics_small
        com.luchangcs.swan.core.data.settings.LyricsSize.MEDIUM -> R.string.settings_lyrics_medium
        com.luchangcs.swan.core.data.settings.LyricsSize.LARGE -> R.string.settings_lyrics_large
    },
)

@Composable
private fun styleLabel(s: UiStyle) = stringResource(
    when (s) {
        UiStyle.EXPRESSIVE -> R.string.settings_style_expressive
        UiStyle.MINIMAL -> R.string.settings_style_minimal
        UiStyle.VIVID -> R.string.settings_style_vivid
    },
)

@Composable
private fun themeLabel(t: ThemeMode) = stringResource(
    when (t) {
        ThemeMode.SYSTEM -> R.string.settings_theme_system
        ThemeMode.LIGHT -> R.string.settings_theme_light
        ThemeMode.DARK -> R.string.settings_theme_dark
        ThemeMode.BLACK -> R.string.settings_theme_black
    },
)

@Composable
private fun bubbleLabel(b: ScrollerBubble) = stringResource(
    when (b) {
        ScrollerBubble.FOLLOW_STYLE -> R.string.settings_bubble_follow
        ScrollerBubble.TEARDROP -> R.string.settings_bubble_teardrop
        ScrollerBubble.CIRCLE -> R.string.settings_bubble_circle
        ScrollerBubble.SQUIRCLE -> R.string.settings_bubble_squircle
    },
)

@Composable
private fun playerLabel(p: NowPlayingStyle) = when (p) {
    NowPlayingStyle.CARD -> "①"
    NowPlayingStyle.VINYL -> "②"
    NowPlayingStyle.FULLBLEED -> "③"
    NowPlayingStyle.VISUALIZER -> "④"
    NowPlayingStyle.LYRICS -> "⑤"
} + " " + p.name.lowercase().replaceFirstChar { it.uppercase() }

@Composable
private fun languageLabel(tag: String) = when {
    tag.isEmpty() -> stringResource(R.string.settings_language_system)
    tag.startsWith("zh") -> "简体中文"
    else -> "English"
}

@Composable
private fun Header(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 4.dp))
}

@Composable
private fun Entry(title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle, maxLines = 2) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 4.dp),
    )
}

@Composable
private fun Toggle(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable { onChange(!checked) }.padding(horizontal = 4.dp),
    )
}

@Composable
private fun <T> Choice(title: String, options: List<T>, selected: T, label: @Composable (T) -> String, onDismiss: () -> Unit, onSelect: (T) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { o ->
                    Row(Modifier.fillMaxWidth().clickable { onSelect(o); onDismiss() }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = o == selected, onClick = { onSelect(o); onDismiss() })
                        Text(label(o))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) } },
    )
}

@Composable
private fun ListEditor(title: String, values: List<String>, onDismiss: () -> Unit, onSave: (List<String>) -> Unit) {
    var text by remember { mutableStateOf(values.joinToString("\n")) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth().height(260.dp),
                supportingText = { Text(stringResource(R.string.settings_edit_hint)) },
            )
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(text.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct())
                onDismiss()
            }) { Text(stringResource(R.string.settings_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) } },
    )
}

@Composable
private fun npBackgroundLabel(b: com.luchangcs.swan.core.data.settings.NpBackground) = stringResource(
    when (b) {
        com.luchangcs.swan.core.data.settings.NpBackground.FLOW -> R.string.settings_bg_flow
        com.luchangcs.swan.core.data.settings.NpBackground.BLUR -> R.string.settings_bg_blur
        com.luchangcs.swan.core.data.settings.NpBackground.SOLID -> R.string.settings_bg_solid
    },
)

@Composable
private fun visualizerLabel(v: com.luchangcs.swan.core.data.settings.VisualizerStyle) = stringResource(
    when (v) {
        com.luchangcs.swan.core.data.settings.VisualizerStyle.RING -> R.string.settings_vis_ring
        com.luchangcs.swan.core.data.settings.VisualizerStyle.BARS -> R.string.settings_vis_bars
        com.luchangcs.swan.core.data.settings.VisualizerStyle.SCOPE -> R.string.settings_vis_scope
        com.luchangcs.swan.core.data.settings.VisualizerStyle.PARTICLES -> R.string.settings_vis_particles
        com.luchangcs.swan.core.data.settings.VisualizerStyle.NEBULA -> R.string.settings_vis_nebula
    },
)
