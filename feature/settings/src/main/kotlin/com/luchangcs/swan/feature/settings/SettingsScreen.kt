package com.luchangcs.swan.feature.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import com.luchangcs.swan.core.designsystem.component.LocalSettingsFocus
import com.luchangcs.swan.core.designsystem.component.SettingsGroup
import com.luchangcs.swan.core.designsystem.component.settingFocus
import com.luchangcs.swan.core.designsystem.component.SettingsItem
import com.luchangcs.swan.core.designsystem.component.SettingsSwitch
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
import com.luchangcs.swan.core.designsystem.component.stableStatusBars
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
    private val decoderPack: com.luchangcs.swan.core.playback.pack.DecoderPack,
    private val skinRepository: com.luchangcs.swan.core.data.skin.SkinRepository,
    private val stats: com.luchangcs.swan.core.data.repository.StatsRepository,
    private val songFiles: com.luchangcs.swan.core.data.files.SongFiles,
) : ViewModel() {
    fun unhide(paths: List<String>) = viewModelScope.launch { songFiles.unhide(paths) }
    /** Titles of hidden songs by path (files hidden by older versions may have none yet). */
    val hiddenTitles: kotlinx.coroutines.flow.StateFlow<Map<String, Pair<String, String>>> = songFiles.hiddenSongTitles()
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Forgets listening history and statistics; favorites and playlists stay. */
    fun clearHistory(context: android.content.Context) = viewModelScope.launch {
        stats.clearHistory()
        settings.clearRecentContexts()
        android.widget.Toast.makeText(context, R.string.settings_clear_history_done, android.widget.Toast.LENGTH_SHORT).show()
    }

    val builtInSkins = skinRepository.builtIn
    val importedSkins: StateFlow<List<com.luchangcs.swan.core.data.skin.Skin>> =
        skinRepository.imported.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun applySkin(skin: com.luchangcs.swan.core.data.skin.Skin) = updateUi { skin.applyTo(it) }

    fun importSkin(context: android.content.Context, uri: android.net.Uri, onImported: (com.luchangcs.swan.core.data.skin.Skin) -> Unit) = viewModelScope.launch {
        skinRepository.import(uri).fold(
            onSuccess = onImported,
            onFailure = { android.widget.Toast.makeText(context, R.string.skin_import_failed, android.widget.Toast.LENGTH_LONG).show() },
        )
    }

    fun exportSkin(context: android.content.Context, uri: android.net.Uri, icon: String) = viewModelScope.launch {
        // The file name the user chose names the skin; a unique id keeps several exported skins apart when imported.
        val fileName = runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()?.substringBeforeLast('.')?.trim()?.takeIf { it.isNotEmpty() && it != "my-skin" }
        val skin = com.luchangcs.swan.core.data.skin.Skin.from(ui.value, "skin-${System.currentTimeMillis()}", fileName ?: context.getString(R.string.skin_my_skin), icon)
        val ok = runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { skinRepository.export(it, skin) } }.isSuccess
        android.widget.Toast.makeText(context, if (ok) R.string.skin_exported else R.string.skin_export_failed, android.widget.Toast.LENGTH_SHORT).show()
    }

    fun deleteSkin(id: String) = viewModelScope.launch { skinRepository.delete(id) }

    val packStatus = kotlinx.coroutines.flow.MutableStateFlow<com.luchangcs.swan.core.playback.pack.PackStatus?>(null)

    fun refreshPack() = viewModelScope.launch { packStatus.value = decoderPack.status() }

    fun backup(context: android.content.Context, uri: android.net.Uri, version: String) {
        val app = context.applicationContext
        backup.runDetached({ app.contentResolver.openOutputStream(uri, "wt")!!.use { backup.export(it, version) } }) { r ->
            val msg = r.fold(
                { app.getString(R.string.settings_backup_done, it.favorites, it.playlists, it.events) },
                { app.getString(R.string.settings_backup_failed, it.message ?: it.javaClass.simpleName) },
            )
            android.widget.Toast.makeText(app, msg, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    fun restore(context: android.content.Context, uri: android.net.Uri) {
        val app = context.applicationContext
        backup.runDetached({ app.contentResolver.openInputStream(uri)!!.use { backup.restore(it) } }) { r ->
            val msg = r.fold(
                { app.getString(R.string.settings_restore_done, it.favorites, it.playlists, it.events, it.unmatched) },
                {
                    if (it is com.luchangcs.swan.core.data.backup.LibraryNotReadyException) app.getString(R.string.settings_restore_not_ready)
                    else app.getString(R.string.settings_backup_failed, it.message ?: it.javaClass.simpleName)
                },
            )
            android.widget.Toast.makeText(app, msg, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    val ui: StateFlow<UiSettings> = settings.uiState(viewModelScope)
    val library: StateFlow<LibrarySettings> = settings.library.stateIn(viewModelScope, SharingStarted.Eagerly, LibrarySettings())
    val lastScan: StateFlow<Long?> = settings.lastScanAt.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val scanState = scanner.state

    fun updateUi(transform: (UiSettings) -> UiSettings) = viewModelScope.launch { settings.updateUi(transform) }

    fun importFont(context: android.content.Context, uri: android.net.Uri) = viewModelScope.launch {
        if (com.luchangcs.swan.core.data.settings.CustomFont.import(context, uri)) {
            settings.notifyFontChanged()
            settings.updateUi { it.copy(appFont = com.luchangcs.swan.core.data.settings.AppFont.CUSTOM) }
        } else {
            android.widget.Toast.makeText(context, R.string.appearance_font_invalid, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    /**
     * Library changes that affect parsing trigger a full rebuild; changes to which files count ([filters]: folders,
     * minimum length) rescan and may remove many songs at once, so ask with [songsLeaving] first.
     */
    fun updateLibrary(rebuild: Boolean = true, filters: Boolean = false, transform: (LibrarySettings) -> LibrarySettings) = viewModelScope.launch {
        settings.updateLibrary(transform)
        when {
            rebuild -> scanner.scanInBackground(force = true)
            filters -> scanner.scanInBackground(allowRemoval = true)
        }
    }

    fun scan(force: Boolean) = scanner.scanInBackground(force)

    /** How many songs (with their favorites, playlist places and play counts) a filter change would take out. */
    suspend fun songsLeaving(transform: (LibrarySettings) -> LibrarySettings): Int = scanner.songsLeaving(transform(settings.currentLibrary()))
}

private enum class Picker { NONE, BUBBLE, LANGUAGE, MIN_DURATION, SEPARATORS, EXCEPTIONS, FOLDERS, EXCLUDED, START_PAGE, HIDDEN, TAP }

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    versionName: String,
    /** Null shows the settings home (search and categories). */
    category: SettingsCategory? = null,
    /** Key of a setting to scroll to and highlight on this page. */
    focus: String? = null,
    onOpenCategory: (SettingsCategory, String?) -> Unit = { _, _ -> },
    onOpenHelp: () -> Unit = {},
    onOpenThanks: () -> Unit = {},
) {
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
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var pendingFilter by remember { mutableStateOf<Pair<(LibrarySettings) -> LibrarySettings, Int>?>(null) }
    fun changeFilters(transform: (LibrarySettings) -> LibrarySettings) {
        scope.launch {
            val leaving = viewModel.songsLeaving(transform)
            if (leaving == 0) viewModel.updateLibrary(rebuild = false, filters = true, transform = transform) else pendingFilter = transform to leaving
        }
    }
    var confirmClearHistory by remember { mutableStateOf(false) }
    if (confirmClearHistory) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            title = { Text(stringResource(R.string.settings_clear_history)) },
            text = { Text(stringResource(R.string.settings_clear_history_confirm)) },
            confirmButton = {
                TextButton(onClick = { confirmClearHistory = false; viewModel.clearHistory(context) }) {
                    Text(stringResource(R.string.settings_clear_history_action), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmClearHistory = false }) { Text(stringResource(R.string.settings_cancel)) } },
        )
    }
    val restoreLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri -> restoreUri = uri }
    var crashes by remember { mutableStateOf(com.luchangcs.swan.core.data.backup.CrashLog.list(context)) }
    var showPackInfo by remember { mutableStateOf(false) }
    // Highlighted once; coming back to this page later doesn't flash it again.
    val pendingFocus = rememberSaveable { mutableStateOf(focus) }

    Column(Modifier.fillMaxSize().windowInsetsPadding(stableStatusBars())) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.settings_back)) }
            Text(stringResource(category?.titleRes() ?: R.string.settings_title), style = MaterialTheme.typography.headlineSmall)
        }
        if (category == null) {
            SettingsHome(versionName, contentPadding.calculateBottomPadding(), onOpenCategory)
            return@Column
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalSettingsFocus provides pendingFocus) {
        Column(
            // The viewport ends above the mini player, so a highlighted setting is scrolled fully into sight.
            Modifier.fillMaxSize().padding(bottom = contentPadding.calculateBottomPadding())
                .verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        ) {
            when (category) {
                SettingsCategory.GENERAL -> {
                    SettingsGroup(stringResource(R.string.settings_group_basics)) {
                    Entry(stringResource(R.string.settings_language), languageLabel(languageTag), key = "language") { picker = Picker.LANGUAGE }
                    Entry(stringResource(R.string.settings_start_page), startPageLabel(ui.startPage), key = "start_page") { picker = Picker.START_PAGE }
                    Entry(stringResource(R.string.settings_tap), tapLabel(ui.tapToPlay), key = "tap") { picker = Picker.TAP }
                    }
                    SettingsGroup(stringResource(R.string.settings_group_lists)) {
                    Toggle(stringResource(R.string.settings_index_bar), stringResource(R.string.settings_index_bar_desc), ui.showIndexBar, key = "index_bar") { v -> viewModel.updateUi { it.copy(showIndexBar = v) } }
                    Toggle(stringResource(R.string.settings_hide_nav), stringResource(R.string.settings_hide_nav_desc), ui.hideNavOnScroll, key = "hide_nav") { v -> viewModel.updateUi { it.copy(hideNavOnScroll = v) } }
                    Entry(stringResource(R.string.settings_bubble), bubbleLabel(ui.scrollerBubble), key = "bubble") { picker = Picker.BUBBLE }
                    }
                }
                SettingsCategory.LIBRARY -> {
                    SettingsGroup(stringResource(R.string.settings_scan)) {
                    Entry(
                        stringResource(R.string.settings_rescan),
                        stringResource(R.string.settings_rescan_desc, lastScan?.let { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it)) } ?: stringResource(R.string.settings_never)),
                        key = "rescan",
                    ) { viewModel.scan(false) }
                    Entry(stringResource(R.string.settings_full_rescan), stringResource(R.string.settings_full_rescan_desc), key = "full_rescan") { viewModel.scan(true) }
                    if (com.luchangcs.swan.core.data.scan.StorageAccess.canRequestAllFiles) {
                        val granted = com.luchangcs.swan.core.data.scan.StorageAccess.hasAllFiles()
                        Entry(stringResource(R.string.settings_all_files), stringResource(if (granted) R.string.settings_all_files_on else R.string.settings_all_files_off), key = "all_files") {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}")))
                            }
                        }
                    }
                    Entry(
                        stringResource(R.string.settings_folders),
                        lib.includedFolders.sorted().joinToString { it.substringAfterLast('/') }.ifEmpty { stringResource(R.string.settings_folders_all) },
                        key = "folders",
                    ) { picker = Picker.FOLDERS }
                    Entry(stringResource(R.string.settings_excluded), lib.excludedFolders.sorted().joinToString { it.substringAfterLast('/') }.ifEmpty { "—" }, key = "excluded") { picker = Picker.EXCLUDED }
                    Entry(stringResource(R.string.settings_min_duration), stringResource(R.string.settings_seconds, lib.minDurationSec), key = "min_duration") { picker = Picker.MIN_DURATION }
                    Entry(
                        stringResource(R.string.settings_hidden),
                        if (lib.hiddenFiles.isEmpty()) stringResource(R.string.settings_hidden_none)
                        else androidx.compose.ui.res.pluralStringResource(R.plurals.settings_hidden_count, lib.hiddenFiles.size, lib.hiddenFiles.size),
                        key = "hidden",
                    ) { if (lib.hiddenFiles.isNotEmpty()) picker = Picker.HIDDEN }
                    }
                    SettingsGroup(stringResource(R.string.settings_tags)) {
                    Toggle(stringResource(R.string.settings_ignore_articles), stringResource(R.string.settings_ignore_articles_desc), lib.ignoreArticles, key = "ignore_articles") { v -> viewModel.updateLibrary { it.copy(ignoreArticles = v) } }
                    Toggle(stringResource(R.string.settings_featured), stringResource(R.string.settings_featured_desc), lib.featuredFromTitle, key = "featured") { v -> viewModel.updateLibrary { it.copy(featuredFromTitle = v) } }
                    Entry(stringResource(R.string.settings_separators), lib.artistSeparators.joinToString("  "), key = "separators") { picker = Picker.SEPARATORS }
                    Entry(stringResource(R.string.settings_exceptions), stringResource(R.string.settings_exceptions_desc) + " · ${lib.artistExceptions.size}", key = "exceptions") { picker = Picker.EXCEPTIONS }
                    }
                    SettingsGroup(stringResource(R.string.settings_formats)) {
                    val pack by viewModel.packStatus.collectAsStateWithLifecycle()
                    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
                        viewModel.refreshPack()
                        onPauseOrDispose { }
                    }
                    Entry(
                        stringResource(R.string.settings_pack),
                        pack?.let { p ->
                            if (p.installed) stringResource(R.string.settings_pack_installed, p.versionName.orEmpty(), p.extensions.joinToString(" ") { it.uppercase() })
                            else stringResource(R.string.settings_pack_missing)
                        } ?: "…",
                        key = "pack",
                    ) { showPackInfo = true }
                    }
                }
                SettingsCategory.DATA -> {
                    SettingsGroup(stringResource(R.string.settings_group_backup)) {
                    Entry(stringResource(R.string.settings_backup), stringResource(R.string.settings_backup_desc), key = "backup") {
                        backupLauncher.launch("swan-backup-${java.time.LocalDate.now()}.zip")
                    }
                    Entry(stringResource(R.string.settings_restore), stringResource(R.string.settings_restore_desc), key = "restore") { restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream")) }
                    }
                    SettingsGroup(stringResource(R.string.settings_group_records)) {
                    Entry(stringResource(R.string.settings_clear_history), stringResource(R.string.settings_clear_history_desc), key = "clear_history") { confirmClearHistory = true }
                    Entry(
                        stringResource(R.string.settings_crash_logs),
                        if (crashes.isEmpty()) stringResource(R.string.settings_crash_none) else stringResource(R.string.settings_crash_logs_desc, crashes.size),
                        key = "crash_logs",
                    ) {
                        crashes.firstOrNull()?.let { com.luchangcs.swan.core.designsystem.component.shareFile(context, it, "text/plain", context.getString(R.string.settings_crash_logs)) }
                    }
                    if (crashes.isNotEmpty()) {
                        Entry(stringResource(R.string.settings_crash_clear), "") { com.luchangcs.swan.core.data.backup.CrashLog.clear(context); crashes = emptyList() }
                    }
                    }
                }
                SettingsCategory.ABOUT -> {
                    SettingsGroup(null) {
                    Entry(stringResource(R.string.help_title), stringResource(R.string.settings_help_desc), key = "help") { onOpenHelp() }
                    Entry(stringResource(R.string.settings_thanks), stringResource(R.string.settings_thanks_desc), key = "thanks") { onOpenThanks() }
                    Entry(stringResource(R.string.settings_app_name), stringResource(R.string.settings_version, versionName) + " · " + stringResource(R.string.settings_license), key = "version", onClick = null)
                    }

                }
                // These have their own screens.
                SettingsCategory.APPEARANCE, SettingsCategory.PLAYBACK, SettingsCategory.LYRICS -> Unit
            }
        }
        }
    }

    if (showPackInfo) {
        AlertDialog(
            onDismissRequest = { showPackInfo = false },
            title = { Text(stringResource(R.string.settings_pack_title)) },
            text = { Text(stringResource(R.string.settings_pack_explain)) },
            confirmButton = { TextButton(onClick = { showPackInfo = false }) { Text(stringResource(R.string.settings_ok)) } },
        )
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

    pendingFilter?.let { (transform, leaving) ->
        AlertDialog(
            onDismissRequest = { pendingFilter = null },
            title = { Text(androidx.compose.ui.res.pluralStringResource(R.plurals.settings_filter_title, leaving, leaving)) },
            text = { Text(stringResource(R.string.settings_filter_body)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.updateLibrary(rebuild = false, filters = true, transform = transform)
                    pendingFilter = null
                }) { Text(stringResource(R.string.settings_filter_apply)) }
            },
            dismissButton = { TextButton(onClick = { pendingFilter = null }) { Text(stringResource(R.string.settings_cancel)) } },
        )
    }

    when (picker) {
        Picker.BUBBLE -> Choice(stringResource(R.string.settings_bubble), ScrollerBubble.entries, ui.scrollerBubble, { bubbleLabel(it) }, { picker = Picker.NONE }) { v -> viewModel.updateUi { it.copy(scrollerBubble = v) } }
        Picker.LANGUAGE -> Choice(stringResource(R.string.settings_language), listOf("", "zh-CN", "en"), languageTag, { languageLabel(it) }, { picker = Picker.NONE }) { tag ->
            AppCompatDelegate.setApplicationLocales(if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag))
        }
        Picker.MIN_DURATION -> Choice(stringResource(R.string.settings_min_duration), listOf(0, 10, 30, 60, 90), lib.minDurationSec, { stringResource(R.string.settings_seconds, it) }, { picker = Picker.NONE }) { v ->
            changeFilters { it.copy(minDurationSec = v) }
        }
        Picker.SEPARATORS -> ListEditor(stringResource(R.string.settings_separators), lib.artistSeparators, { picker = Picker.NONE }) { v -> viewModel.updateLibrary { it.copy(artistSeparators = v) } }
        Picker.EXCEPTIONS -> ListEditor(stringResource(R.string.settings_exceptions), lib.artistExceptions, { picker = Picker.NONE }) { v -> viewModel.updateLibrary { it.copy(artistExceptions = v) } }
        Picker.FOLDERS -> FolderListDialog(
            stringResource(R.string.settings_folders), stringResource(R.string.settings_folders_hint), stringResource(R.string.settings_folders_empty),
            lib.includedFolders, lib.includedFoldersOff, onDismiss = { picker = Picker.NONE },
        ) { on, off ->
            if (on != lib.includedFolders) changeFilters { it.copy(includedFolders = on, includedFoldersOff = off) }
            else viewModel.updateLibrary(rebuild = false) { it.copy(includedFoldersOff = off) }
        }
        Picker.EXCLUDED -> FolderListDialog(
            stringResource(R.string.settings_excluded), stringResource(R.string.settings_excluded_hint), stringResource(R.string.settings_excluded_empty),
            lib.excludedFolders, lib.excludedFoldersOff, onDismiss = { picker = Picker.NONE },
            accept = { p ->
                // Excluding a whole storage volume would empty the library in one go.
                val whole = p in setOf("", "/storage", "/storage/emulated", "/storage/emulated/0", "/sdcard") || Regex("^/storage/[^/]+$").matches(p)
                if (whole) android.widget.Toast.makeText(context, R.string.settings_excluded_root, android.widget.Toast.LENGTH_LONG).show()
                !whole
            },
        ) { on, off ->
            if (on != lib.excludedFolders) changeFilters { it.copy(excludedFolders = on, excludedFoldersOff = off) }
            else viewModel.updateLibrary(rebuild = false) { it.copy(excludedFoldersOff = off) }
        }
        Picker.HIDDEN -> {
            val titles by viewModel.hiddenTitles.collectAsStateWithLifecycle()
            HiddenSongsDialog(lib.hiddenFiles.sortedBy { titles[it]?.first ?: it.substringAfterLast('/') }, titles, onDismiss = { picker = Picker.NONE }, onRestore = viewModel::unhide)
        }
        Picker.START_PAGE -> Choice(stringResource(R.string.settings_start_page), com.luchangcs.swan.core.data.settings.StartPage.entries, ui.startPage, { startPageLabel(it) }, { picker = Picker.NONE }) { v -> viewModel.updateUi { it.copy(startPage = v) } }
        Picker.TAP -> Choice(stringResource(R.string.settings_tap), com.luchangcs.swan.core.data.settings.TapToPlay.entries, ui.tapToPlay, { tapLabel(it) }, { picker = Picker.NONE }) { v -> viewModel.updateUi { it.copy(tapToPlay = v) } }
        Picker.NONE -> Unit
    }
}

@Composable
private fun tapLabel(t: com.luchangcs.swan.core.data.settings.TapToPlay) = stringResource(
    when (t) {
        com.luchangcs.swan.core.data.settings.TapToPlay.LIST -> R.string.settings_tap_list
        com.luchangcs.swan.core.data.settings.TapToPlay.SONG -> R.string.settings_tap_song
        com.luchangcs.swan.core.data.settings.TapToPlay.INSERT -> R.string.settings_tap_insert
    },
)

@Composable
internal fun seekLabel(s: com.luchangcs.swan.core.data.settings.SeekBarStyle) = stringResource(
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
internal fun fullCoverPageLabel(p: com.luchangcs.swan.core.data.settings.FullCoverPage) = stringResource(
    when (p) {
        com.luchangcs.swan.core.data.settings.FullCoverPage.COVER -> R.string.settings_full_cover_page_cover
        com.luchangcs.swan.core.data.settings.FullCoverPage.THEME -> R.string.settings_full_cover_page_theme
        com.luchangcs.swan.core.data.settings.FullCoverPage.DARK -> R.string.settings_full_cover_page_dark
    },
)

@Composable
internal fun lyricsAlignLabel(a: com.luchangcs.swan.core.data.settings.LyricsAlign) = stringResource(
    when (a) {
        com.luchangcs.swan.core.data.settings.LyricsAlign.START -> R.string.settings_lyrics_align_start
        com.luchangcs.swan.core.data.settings.LyricsAlign.CENTER -> R.string.settings_lyrics_align_center
        com.luchangcs.swan.core.data.settings.LyricsAlign.END -> R.string.settings_lyrics_align_end
    },
)

@Composable
internal fun lyricsSizeLabel(s: com.luchangcs.swan.core.data.settings.LyricsSize) = stringResource(
    when (s) {
        com.luchangcs.swan.core.data.settings.LyricsSize.SMALL -> R.string.settings_lyrics_small
        com.luchangcs.swan.core.data.settings.LyricsSize.MEDIUM -> R.string.settings_lyrics_medium
        com.luchangcs.swan.core.data.settings.LyricsSize.LARGE -> R.string.settings_lyrics_large
    },
)

@Composable
internal fun styleLabel(s: UiStyle) = stringResource(
    when (s) {
        UiStyle.EXPRESSIVE -> R.string.settings_style_expressive
        UiStyle.MINIMAL -> R.string.settings_style_minimal
        UiStyle.VIVID -> R.string.settings_style_vivid
    },
)

@Composable
internal fun themeLabel(t: ThemeMode) = stringResource(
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
internal fun playerLabel(p: NowPlayingStyle) = stringResource(
    when (p) {
        NowPlayingStyle.CARD -> R.string.settings_np_card
        NowPlayingStyle.VINYL -> R.string.settings_np_vinyl
        NowPlayingStyle.FULLBLEED -> R.string.settings_np_fullbleed
        NowPlayingStyle.VISUALIZER -> R.string.settings_np_visualizer
        NowPlayingStyle.LYRICS -> R.string.settings_np_lyrics
    },
)

@Composable
private fun languageLabel(tag: String) = when {
    tag.isEmpty() -> stringResource(R.string.settings_language_system)
    tag.startsWith("zh") -> "简体中文"
    else -> "English"
}

@Composable
private fun Entry(title: String, subtitle: String, key: String? = null, onClick: (() -> Unit)?) {
    SettingsItem(title, subtitle, Modifier.settingFocus(key), onClick = onClick)
}

@Composable
private fun Toggle(title: String, subtitle: String, checked: Boolean, key: String? = null, onChange: (Boolean) -> Unit) {
    SettingsSwitch(title, subtitle, checked, Modifier.settingFocus(key), onChange = onChange)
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
    var text by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(values.joinToString("\n")) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth().height(220.dp),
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
internal fun npBackgroundLabel(b: com.luchangcs.swan.core.data.settings.NpBackground) = stringResource(
    when (b) {
        com.luchangcs.swan.core.data.settings.NpBackground.FLOW -> R.string.settings_bg_flow
        com.luchangcs.swan.core.data.settings.NpBackground.BLUR -> R.string.settings_bg_blur
        com.luchangcs.swan.core.data.settings.NpBackground.SOLID -> R.string.settings_bg_solid
    },
)

@Composable
internal fun visualizerLabel(v: com.luchangcs.swan.core.data.settings.VisualizerStyle) = stringResource(
    when (v) {
        com.luchangcs.swan.core.data.settings.VisualizerStyle.RING -> R.string.settings_vis_ring
        com.luchangcs.swan.core.data.settings.VisualizerStyle.BARS -> R.string.settings_vis_bars
        com.luchangcs.swan.core.data.settings.VisualizerStyle.SCOPE -> R.string.settings_vis_scope
        com.luchangcs.swan.core.data.settings.VisualizerStyle.PARTICLES -> R.string.settings_vis_particles
        com.luchangcs.swan.core.data.settings.VisualizerStyle.NEBULA -> R.string.settings_vis_nebula
        com.luchangcs.swan.core.data.settings.VisualizerStyle.DOTS -> R.string.settings_vis_dots
        com.luchangcs.swan.core.data.settings.VisualizerStyle.RIPPLE -> R.string.settings_vis_ripple
        com.luchangcs.swan.core.data.settings.VisualizerStyle.AURORA -> R.string.settings_vis_aurora
        com.luchangcs.swan.core.data.settings.VisualizerStyle.BLOOM -> R.string.settings_vis_bloom
        com.luchangcs.swan.core.data.settings.VisualizerStyle.FLAMES -> R.string.settings_vis_flames
        com.luchangcs.swan.core.data.settings.VisualizerStyle.MIST -> R.string.settings_vis_mist
        com.luchangcs.swan.core.data.settings.VisualizerStyle.KALEIDO -> R.string.settings_vis_kaleido
    },
)

@Composable
private fun startPageLabel(p: com.luchangcs.swan.core.data.settings.StartPage) = stringResource(
    when (p) {
        com.luchangcs.swan.core.data.settings.StartPage.HOME -> R.string.settings_start_home
        com.luchangcs.swan.core.data.settings.StartPage.SONGS -> R.string.settings_start_songs
        com.luchangcs.swan.core.data.settings.StartPage.PLAYLISTS -> R.string.settings_start_playlists
        com.luchangcs.swan.core.data.settings.StartPage.SEARCH -> R.string.settings_start_search
        com.luchangcs.swan.core.data.settings.StartPage.STATS -> R.string.settings_start_stats
    },
)

/**
 * File path of a folder picked with the system folder picker (external storage provider), e.g.
 * `primary:Music/Live` -> `/storage/emulated/0/Music/Live`, `1A2B-3C4D:Music` -> `/storage/1A2B-3C4D/Music`.
 */
internal fun treeUriToPath(uri: android.net.Uri): String? {
    if (uri.authority != "com.android.externalstorage.documents") return null
    val id = runCatching { android.provider.DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return null
    val volume = id.substringBefore(':')
    val rel = id.substringAfter(':', "").trim('/')
    val root = if (volume.equals("primary", ignoreCase = true)) "/storage/emulated/0" else "/storage/$volume"
    return if (rel.isEmpty()) root else "$root/$rel"
}

/** Hidden songs (file names, folder underneath) with a way to bring them back. */
@Composable
private fun HiddenSongsDialog(paths: List<String>, titles: Map<String, Pair<String, String>>, onDismiss: () -> Unit, onRestore: (List<String>) -> Unit) {
    var left by remember(paths) { mutableStateOf(paths) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_hidden)) },
        text = {
            androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                items(left.size) { i ->
                    val p = left[i]
                    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        androidx.compose.foundation.layout.Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                            val t = titles[p]
                            Text(t?.first ?: p.substringAfterLast('/'), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(t?.second?.takeIf { it.isNotBlank() }, p.substringAfterLast('/').takeIf { t != null } ?: p.substringBeforeLast('/')).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(onClick = { onRestore(listOf(p)); left = left - p; if (left.isEmpty()) onDismiss() }) { Text(stringResource(R.string.settings_hidden_restore)) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onRestore(left); onDismiss() }) { Text(stringResource(R.string.settings_hidden_restore_all)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) } },
    )
}
