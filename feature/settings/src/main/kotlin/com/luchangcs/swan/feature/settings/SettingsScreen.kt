package com.luchangcs.swan.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.luchangcs.swan.core.data.backup.BackupManager
import com.luchangcs.swan.core.data.backup.CrashLog
import com.luchangcs.swan.core.data.backup.LibraryNotReadyException
import com.luchangcs.swan.core.data.files.SongFiles
import com.luchangcs.swan.core.data.repository.StatsRepository
import com.luchangcs.swan.core.data.scan.LibraryScanner
import com.luchangcs.swan.core.data.scan.StorageAccess
import com.luchangcs.swan.core.data.settings.AppFont
import com.luchangcs.swan.core.data.settings.CustomFont
import com.luchangcs.swan.core.data.settings.FullCoverPage
import com.luchangcs.swan.core.data.settings.LibrarySettings
import com.luchangcs.swan.core.data.settings.LyricsAlign
import com.luchangcs.swan.core.data.settings.LyricsSize
import com.luchangcs.swan.core.data.settings.NowPlayingStyle
import com.luchangcs.swan.core.data.settings.NpBackground
import com.luchangcs.swan.core.data.settings.ScrollerBubble
import com.luchangcs.swan.core.data.settings.SeekBarStyle
import com.luchangcs.swan.core.data.settings.SettingsRepository
import com.luchangcs.swan.core.data.settings.StartPage
import com.luchangcs.swan.core.data.settings.TapToPlay
import com.luchangcs.swan.core.data.settings.ThemeMode
import com.luchangcs.swan.core.data.settings.UiSettings
import com.luchangcs.swan.core.data.settings.UiStyle
import com.luchangcs.swan.core.data.settings.VisualizerStyle
import com.luchangcs.swan.core.data.skin.Skin
import com.luchangcs.swan.core.data.skin.SkinRepository
import com.luchangcs.swan.core.designsystem.component.LocalSettingsFocus
import com.luchangcs.swan.core.designsystem.component.SettingsGroup
import com.luchangcs.swan.core.designsystem.component.SettingsItem
import com.luchangcs.swan.core.designsystem.component.SettingsSwitch
import com.luchangcs.swan.core.designsystem.component.settingFocus
import com.luchangcs.swan.core.designsystem.component.shareFile
import com.luchangcs.swan.core.designsystem.component.stableStatusBars
import com.luchangcs.swan.core.playback.pack.DecoderPack
import com.luchangcs.swan.core.playback.pack.PackStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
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
    private val backup: BackupManager,
    private val decoderPack: DecoderPack,
    private val skinRepository: SkinRepository,
    private val stats: StatsRepository,
    private val songFiles: SongFiles,
) : ViewModel() {
    fun unhide(paths: List<String>) = viewModelScope.launch { songFiles.unhide(paths) }
    /** Titles of hidden songs by path (files hidden by older versions may have none yet). */
    val hiddenTitles: StateFlow<Map<String, Pair<String, String>>> = songFiles.hiddenSongTitles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Forgets listening history and statistics; favorites and playlists stay. */
    fun clearHistory(context: Context) = viewModelScope.launch {
        stats.clearHistory()
        settings.clearRecentContexts()
        Toast.makeText(context, R.string.settings_clear_history_done, Toast.LENGTH_SHORT).show()
    }

    val builtInSkins = skinRepository.builtIn
    val importedSkins: StateFlow<List<Skin>> =
        skinRepository.imported.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun applySkin(skin: Skin) = updateUi { skin.applyTo(it) }

    fun importSkin(context: Context, uri: Uri, onImported: (Skin) -> Unit) = viewModelScope.launch {
        skinRepository.import(uri).fold(
            onSuccess = onImported,
            onFailure = { Toast.makeText(context, R.string.skin_import_failed, Toast.LENGTH_LONG).show() },
        )
    }

    fun exportSkin(context: Context, uri: Uri, icon: String) = viewModelScope.launch {
        // The file name the user chose names the skin; a unique id keeps several exported skins apart when imported.
        val fileName = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()?.substringBeforeLast('.')?.trim()?.takeIf { it.isNotEmpty() && it != "my-skin" }
        val skin = Skin.from(ui.value, "skin-${System.currentTimeMillis()}", fileName ?: context.getString(R.string.skin_my_skin), icon)
        val ok = runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { skinRepository.export(it, skin) } }.isSuccess
        Toast.makeText(context, if (ok) R.string.skin_exported else R.string.skin_export_failed, Toast.LENGTH_SHORT).show()
    }

    fun deleteSkin(id: String) = viewModelScope.launch { skinRepository.delete(id) }

    val packStatus = MutableStateFlow<PackStatus?>(null)

    fun refreshPack() = viewModelScope.launch { packStatus.value = decoderPack.status() }

    fun backup(context: Context, uri: Uri, version: String) {
        val app = context.applicationContext
        backup.runDetached({ app.contentResolver.openOutputStream(uri, "wt")!!.use { backup.export(it, version) } }) { r ->
            val msg = r.fold(
                { app.getString(R.string.settings_backup_done, it.favorites, it.playlists, it.events) },
                { app.getString(R.string.settings_backup_failed, it.message ?: it.javaClass.simpleName) },
            )
            Toast.makeText(app, msg, Toast.LENGTH_LONG).show()
        }
    }

    fun restore(context: Context, uri: Uri) {
        val app = context.applicationContext
        backup.runDetached({ app.contentResolver.openInputStream(uri)!!.use { backup.restore(it) } }) { r ->
            val msg = r.fold(
                { app.getString(R.string.settings_restore_done, it.favorites, it.playlists, it.events, it.unmatched) },
                {
                    if (it is LibraryNotReadyException) app.getString(R.string.settings_restore_not_ready)
                    else app.getString(R.string.settings_backup_failed, it.message ?: it.javaClass.simpleName)
                },
            )
            Toast.makeText(app, msg, Toast.LENGTH_LONG).show()
        }
    }

    val ui: StateFlow<UiSettings> = settings.uiState(viewModelScope)
    val library: StateFlow<LibrarySettings> = settings.library.stateIn(viewModelScope, SharingStarted.Eagerly, LibrarySettings())
    val lastScan: StateFlow<Long?> = settings.lastScanAt.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val scanState = scanner.state

    fun updateUi(transform: (UiSettings) -> UiSettings) = viewModelScope.launch { settings.updateUi(transform) }

    fun importFont(context: Context, uri: Uri) = viewModelScope.launch {
        if (CustomFont.import(context, uri)) {
            settings.notifyFontChanged()
            settings.updateUi { it.copy(appFont = AppFont.CUSTOM) }
        } else {
            Toast.makeText(context, R.string.appearance_font_invalid, Toast.LENGTH_LONG).show()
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
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let { viewModel.backup(context, it, versionName) }
    }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    val scope = rememberCoroutineScope()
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
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> restoreUri = uri }
    var crashes by remember { mutableStateOf(CrashLog.list(context)) }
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
        CompositionLocalProvider(LocalSettingsFocus provides pendingFocus) {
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
                    if (StorageAccess.canRequestAllFiles) {
                        val granted = StorageAccess.hasAllFiles()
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
                        else pluralStringResource(R.plurals.settings_hidden_count, lib.hiddenFiles.size, lib.hiddenFiles.size),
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
                    LifecycleResumeEffect(Unit) {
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
                        crashes.firstOrNull()?.let { shareFile(context, it, "text/plain", context.getString(R.string.settings_crash_logs)) }
                    }
                    if (crashes.isNotEmpty()) {
                        Entry(stringResource(R.string.settings_crash_clear), "") { CrashLog.clear(context); crashes = emptyList() }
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
            title = { Text(pluralStringResource(R.plurals.settings_filter_title, leaving, leaving)) },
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
                if (whole) Toast.makeText(context, R.string.settings_excluded_root, Toast.LENGTH_LONG).show()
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
        Picker.START_PAGE -> Choice(stringResource(R.string.settings_start_page), StartPage.entries, ui.startPage, { startPageLabel(it) }, { picker = Picker.NONE }) { v -> viewModel.updateUi { it.copy(startPage = v) } }
        Picker.TAP -> Choice(stringResource(R.string.settings_tap), TapToPlay.entries, ui.tapToPlay, { tapLabel(it) }, { picker = Picker.NONE }) { v -> viewModel.updateUi { it.copy(tapToPlay = v) } }
        Picker.NONE -> Unit
    }
}

@Composable
private fun tapLabel(t: TapToPlay) = stringResource(
    when (t) {
        TapToPlay.LIST -> R.string.settings_tap_list
        TapToPlay.SONG -> R.string.settings_tap_song
        TapToPlay.INSERT -> R.string.settings_tap_insert
    },
)

@Composable
internal fun seekLabel(s: SeekBarStyle) = stringResource(
    when (s) {
        SeekBarStyle.WAVEFORM -> R.string.settings_seek_waveform
        SeekBarStyle.CLASSIC -> R.string.settings_seek_classic
        SeekBarStyle.SQUIGGLE -> R.string.settings_seek_squiggle
        SeekBarStyle.PILL -> R.string.settings_seek_pill
        SeekBarStyle.DOTS -> R.string.settings_seek_dots
        SeekBarStyle.GLOW -> R.string.settings_seek_glow
    },
)

@Composable
internal fun fullCoverPageLabel(p: FullCoverPage) = stringResource(
    when (p) {
        FullCoverPage.COVER -> R.string.settings_full_cover_page_cover
        FullCoverPage.THEME -> R.string.settings_full_cover_page_theme
        FullCoverPage.DARK -> R.string.settings_full_cover_page_dark
    },
)

/** The labels say left and right: right to left, the start is on the right. */
@Composable
internal fun lyricsAlignLabel(a: LyricsAlign): String {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return stringResource(
        when (a) {
            LyricsAlign.START -> if (rtl) R.string.settings_lyrics_align_end else R.string.settings_lyrics_align_start
            LyricsAlign.CENTER -> R.string.settings_lyrics_align_center
            LyricsAlign.END -> if (rtl) R.string.settings_lyrics_align_start else R.string.settings_lyrics_align_end
        },
    )
}

@Composable
internal fun lyricsSizeLabel(s: LyricsSize) = stringResource(
    when (s) {
        LyricsSize.SMALL -> R.string.settings_lyrics_small
        LyricsSize.MEDIUM -> R.string.settings_lyrics_medium
        LyricsSize.LARGE -> R.string.settings_lyrics_large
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
    var text by rememberSaveable { mutableStateOf(values.joinToString("\n")) }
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
internal fun npBackgroundLabel(b: NpBackground) = stringResource(
    when (b) {
        NpBackground.FLOW -> R.string.settings_bg_flow
        NpBackground.BLUR -> R.string.settings_bg_blur
        NpBackground.SOLID -> R.string.settings_bg_solid
    },
)

@Composable
internal fun visualizerLabel(v: VisualizerStyle) = stringResource(
    when (v) {
        VisualizerStyle.RING -> R.string.settings_vis_ring
        VisualizerStyle.BARS -> R.string.settings_vis_bars
        VisualizerStyle.SCOPE -> R.string.settings_vis_scope
        VisualizerStyle.PARTICLES -> R.string.settings_vis_particles
        VisualizerStyle.NEBULA -> R.string.settings_vis_nebula
        VisualizerStyle.DOTS -> R.string.settings_vis_dots
        VisualizerStyle.RIPPLE -> R.string.settings_vis_ripple
        VisualizerStyle.AURORA -> R.string.settings_vis_aurora
        VisualizerStyle.BLOOM -> R.string.settings_vis_bloom
        VisualizerStyle.FLAMES -> R.string.settings_vis_flames
        VisualizerStyle.MIST -> R.string.settings_vis_mist
        VisualizerStyle.KALEIDO -> R.string.settings_vis_kaleido
    },
)

@Composable
private fun startPageLabel(p: StartPage) = stringResource(
    when (p) {
        StartPage.HOME -> R.string.settings_start_home
        StartPage.SONGS -> R.string.settings_start_songs
        StartPage.PLAYLISTS -> R.string.settings_start_playlists
        StartPage.SEARCH -> R.string.settings_start_search
        StartPage.STATS -> R.string.settings_start_stats
    },
)

/**
 * File path of a folder picked with the system folder picker (external storage provider), e.g.
 * `primary:Music/Live` -> `/storage/emulated/0/Music/Live`, `1A2B-3C4D:Music` -> `/storage/1A2B-3C4D/Music`.
 */
internal fun treeUriToPath(uri: Uri): String? {
    if (uri.authority != "com.android.externalstorage.documents") return null
    val id = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return null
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
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                items(left.size) { i ->
                    val p = left[i]
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                            val t = titles[p]
                            Text(t?.first ?: p.substringAfterLast('/'), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(t?.second?.takeIf { it.isNotBlank() }, p.substringAfterLast('/').takeIf { t != null } ?: p.substringBeforeLast('/')).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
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
