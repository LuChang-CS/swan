package com.luchangcs.swan.core.data.settings

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.luchangcs.swan.core.model.PlayContext
import com.luchangcs.swan.core.model.PlayContextKind
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

// A corrupt settings file (power loss mid-write) resets to defaults instead of crashing every launch.
private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

const val MAX_RECENT_SEARCHES = 10
private const val MAX_RECENT_CONTEXTS = 20
private const val CONTEXT_SEP = '\u001F'
private const val NO_BUTTON = "NONE"

@Singleton
class SettingsRepository internal constructor(private val store: DataStore<Preferences>) {
    @Inject constructor(@ApplicationContext context: Context) : this(context.dataStore)

    /**
     * What the settings views read. A settings file that can't be read (a storage error, not a corrupt file, which
     * [ReplaceFileCorruptionHandler] resets) shows the defaults instead of crashing whoever collects them; the file is
     * left alone, and a write then fails instead of replacing it.
     */
    private val data: Flow<Preferences> = store.data.catch { e ->
        if (e !is IOException) throw e
        Log.w("SettingsRepository", "reading settings failed", e)
        emit(emptyPreferences())
    }

    private object Keys {
        val separators = stringPreferencesKey("artist_separators")
        val exceptions = stringPreferencesKey("artist_exceptions")
        val featured = booleanPreferencesKey("featured_from_title")
        val ignoreArticles = booleanPreferencesKey("ignore_articles")
        val minDuration = intPreferencesKey("min_duration_sec")
        val excluded = stringSetPreferencesKey("excluded_folders")
        val included = stringSetPreferencesKey("included_folders")
        val includedOff = stringSetPreferencesKey("included_folders_off")
        val excludedOff = stringSetPreferencesKey("excluded_folders_off")
        val hidden = stringSetPreferencesKey("hidden_files")
        val style = stringPreferencesKey("ui_style")
        val theme = stringPreferencesKey("theme_mode")
        val coverColors = booleanPreferencesKey("cover_colors")
        val wallpaperColors = booleanPreferencesKey("wallpaper_colors")
        val accent = longPreferencesKey("custom_accent")
        val npStyle = stringPreferencesKey("now_playing_style")
        val indexBar = booleanPreferencesKey("show_index_bar")
        val hideNavOnScroll = booleanPreferencesKey("hide_nav_on_scroll")
        val bubble = stringPreferencesKey("scroller_bubble")
        val seekBar = stringPreferencesKey("seek_bar_style")
        val lyricsSize = stringPreferencesKey("np_lyrics_size")
        val lyricsAlign = stringPreferencesKey("np_lyrics_align")
        val titleAlign = stringPreferencesKey("np_title_align")
        val titleSize = stringPreferencesKey("np_title_size")
        val npQueuePosition = booleanPreferencesKey("np_queue_position")
        val lyricsWordByWord = booleanPreferencesKey("lyrics_word_by_word")
        val visualizer = stringPreferencesKey("visualizer_style")
        val npBackground = stringPreferencesKey("np_background")
        val fullCoverPage = stringPreferencesKey("np_full_cover_page")
        val npBlur = intPreferencesKey("np_blur")
        val corner = stringPreferencesKey("corner_style")
        val cornerScale = floatPreferencesKey("corner_scale")
        val roundArtists = booleanPreferencesKey("round_artists")
        val font = stringPreferencesKey("app_font")
        val fontFamily = stringPreferencesKey("app_font_family")
        val npButtons = stringPreferencesKey("np_buttons")
        val npShowFavorite = booleanPreferencesKey("np_show_favorite")
        val npShowShuffleRepeat = booleanPreferencesKey("np_show_shuffle_repeat")
        val npTitleButton = stringPreferencesKey("np_title_button")
        val npLeftButton = stringPreferencesKey("np_left_button")
        val npRightButton = stringPreferencesKey("np_right_button")
        val npPlayFilled = booleanPreferencesKey("np_play_filled")
        val songRowStyle = stringPreferencesKey("song_row_style")
        val songRowAlbum = booleanPreferencesKey("song_row_album")
        val songRowQuality = booleanPreferencesKey("song_row_quality")
        val songRowFormat = booleanPreferencesKey("song_row_format")
        val songRowDuration = booleanPreferencesKey("song_row_duration")
        val albumView = stringPreferencesKey("album_view")
        val artistView = stringPreferencesKey("artist_view")
        val tapToPlay = stringPreferencesKey("tap_to_play")
        val statsOrder = stringPreferencesKey("stats_order")
        val statsHidden = stringPreferencesKey("stats_hidden")
        val npQualityFields = stringPreferencesKey("np_quality_fields")
        val npShowQuality = booleanPreferencesKey("np_show_quality")
        val npLyricLine = booleanPreferencesKey("np_lyric_line")
        val npHideStatusBar = booleanPreferencesKey("np_hide_status_bar")
        val npSwipeSkip = booleanPreferencesKey("np_swipe_skip")
        val vinylHole = booleanPreferencesKey("np_vinyl_hole")
        val gradients = booleanPreferencesKey("gradients")
        val startPage = stringPreferencesKey("start_page")
        val lastScan = longPreferencesKey("last_scan_at")
        val onboarded = booleanPreferencesKey("onboarded")
        val lyricsDisplay = stringPreferencesKey("lyrics_display")
        val audio = stringPreferencesKey("audio")
        val lyricsFolders = stringPreferencesKey("lyrics_folders")
        val lyricsPreference = stringPreferencesKey("lyrics_preference")
        val recentSearches = stringPreferencesKey("recent_searches")
        val recentContexts = stringPreferencesKey("recent_contexts")
        val librarySorts = stringPreferencesKey("library_sorts")
        val libraryIndexVersion = intPreferencesKey("library_index_version")
    }

    // Lists are stored as text with one entry per line (entries may contain any symbol but newlines).
    private fun List<String>.encode() = joinToString("\n")
    private fun String.decodeList() = split('\n').filter { it.isNotEmpty() }

    val library: Flow<LibrarySettings> = data.map { p ->
        val d = LibrarySettings()
        LibrarySettings(
            artistSeparators = p[Keys.separators]?.decodeList() ?: d.artistSeparators,
            artistExceptions = p[Keys.exceptions]?.decodeList() ?: d.artistExceptions,
            featuredFromTitle = p[Keys.featured] ?: d.featuredFromTitle,
            ignoreArticles = p[Keys.ignoreArticles] ?: d.ignoreArticles,
            minDurationSec = p[Keys.minDuration] ?: d.minDurationSec,
            excludedFolders = p[Keys.excluded] ?: d.excludedFolders,
            includedFolders = p[Keys.included] ?: d.includedFolders,
            includedFoldersOff = p[Keys.includedOff] ?: d.includedFoldersOff,
            excludedFoldersOff = p[Keys.excludedOff] ?: d.excludedFoldersOff,
            hiddenFiles = p[Keys.hidden] ?: d.hiddenFiles,
        )
    }.distinctUntilChanged()

    val ui: Flow<UiSettings> = data.map(::decodeUi).distinctUntilChanged()

    private fun decodeUi(p: Preferences): UiSettings {
        val d = UiSettings()
        return UiSettings(
            style = p[Keys.style]?.let { runCatching { UiStyle.valueOf(it) }.getOrNull() } ?: d.style,
            themeMode = p[Keys.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: d.themeMode,
            coverColors = p[Keys.coverColors] ?: d.coverColors,
            wallpaperColors = p[Keys.wallpaperColors] ?: d.wallpaperColors,
            customAccent = p[Keys.accent],
            nowPlayingStyle = p[Keys.npStyle]?.let { runCatching { NowPlayingStyle.valueOf(it) }.getOrNull() } ?: d.nowPlayingStyle,
            showIndexBar = p[Keys.indexBar] ?: d.showIndexBar,
            hideNavOnScroll = p[Keys.hideNavOnScroll] ?: d.hideNavOnScroll,
            scrollerBubble = p[Keys.bubble]?.let { runCatching { ScrollerBubble.valueOf(it) }.getOrNull() } ?: d.scrollerBubble,
            seekBarStyle = p[Keys.seekBar]?.let { runCatching { SeekBarStyle.valueOf(it) }.getOrNull() } ?: d.seekBarStyle,
            lyricsSize = p[Keys.lyricsSize]?.let { runCatching { LyricsSize.valueOf(it) }.getOrNull() } ?: d.lyricsSize,
            lyricsAlign = p[Keys.lyricsAlign]?.let { runCatching { LyricsAlign.valueOf(it) }.getOrNull() } ?: d.lyricsAlign,
            titleAlign = p[Keys.titleAlign]?.let { runCatching { TitleAlign.valueOf(it) }.getOrNull() } ?: d.titleAlign,
            titleSize = p[Keys.titleSize]?.let { runCatching { TitleSize.valueOf(it) }.getOrNull() } ?: d.titleSize,
            npQueuePosition = p[Keys.npQueuePosition] ?: d.npQueuePosition,
            lyricsWordByWord = p[Keys.lyricsWordByWord] ?: d.lyricsWordByWord,
            visualizerStyle = p[Keys.visualizer]?.let { runCatching { VisualizerStyle.valueOf(it) }.getOrNull() } ?: d.visualizerStyle,
            npBackground = p[Keys.npBackground]?.let { runCatching { NpBackground.valueOf(it) }.getOrNull() } ?: d.npBackground,
            fullCoverPage = p[Keys.fullCoverPage]?.let { runCatching { FullCoverPage.valueOf(it) }.getOrNull() } ?: d.fullCoverPage,
            npBlurDp = p[Keys.npBlur] ?: d.npBlurDp,
            cornerScale = p[Keys.cornerScale]
                ?: p[Keys.corner]?.let { runCatching { CornerStyle.valueOf(it).scale }.getOrNull() }
                ?: d.cornerScale,
            roundArtists = p[Keys.roundArtists] ?: d.roundArtists,
            appFont = p[Keys.font]?.let { runCatching { AppFont.valueOf(it) }.getOrNull() } ?: d.appFont,
            appFontFamily = p[Keys.fontFamily] ?: d.appFontFamily,
            startPage = p[Keys.startPage]?.let { runCatching { StartPage.valueOf(it) }.getOrNull() } ?: d.startPage,
            npLayout = run {
                // Before slots, the favorite and shuffle / repeat buttons could only be switched on or off.
                val favorite = p[Keys.npShowFavorite] ?: true
                val shuffleRepeat = p[Keys.npShowShuffleRepeat] ?: true
                fun slot(key: Preferences.Key<String>, legacy: NpButton?) =
                    p[key]?.let { v -> NpButton.entries.firstOrNull { it.name == v } } ?: if (p[key] == null) legacy else null
                val title = slot(Keys.npTitleButton, NpButton.FAVORITE.takeIf { favorite })
                val left = slot(Keys.npLeftButton, NpButton.SHUFFLE.takeIf { shuffleRepeat }).takeIf { it != title }
                val right = slot(Keys.npRightButton, NpButton.REPEAT.takeIf { shuffleRepeat }).takeIf { it != title && it != left }
                val bottom = p[Keys.npButtons]?.let { raw ->
                    val seen = HashSet<NpButton>()
                    raw.split(',').mapNotNull { v -> NpButton.entries.firstOrNull { it.name == v } }.filter { it == NpButton.SPACE || seen.add(it) }
                } ?: DefaultNpButtons
                NpLayout(title, left, right, (bottom - (setOfNotNull(title, left, right) - NpButton.SPACE)).take(MAX_NP_BUTTONS))
            },
            npShowQuality = p[Keys.npShowQuality] ?: d.npShowQuality,
            npLyricLine = p[Keys.npLyricLine] ?: d.npLyricLine,
            npHideStatusBar = p[Keys.npHideStatusBar] ?: d.npHideStatusBar,
            npSwipeSkip = p[Keys.npSwipeSkip] ?: d.npSwipeSkip,
            vinylHole = p[Keys.vinylHole] ?: d.vinylHole,
            gradients = p[Keys.gradients] ?: d.gradients,
            npPlayButtonFilled = p[Keys.npPlayFilled] ?: d.npPlayButtonFilled,
            npQualityFields = p[Keys.npQualityFields]?.let { raw -> raw.split(',').mapNotNull { v -> QualityField.entries.firstOrNull { it.name == v } }.toSet() } ?: d.npQualityFields,
            songRowStyle = p[Keys.songRowStyle]?.let { v -> SongRowStyle.entries.firstOrNull { it.name == v } } ?: d.songRowStyle,
            songRowAlbum = p[Keys.songRowAlbum] ?: d.songRowAlbum,
            songRowQuality = p[Keys.songRowQuality] ?: d.songRowQuality,
            songRowFormat = p[Keys.songRowFormat] ?: d.songRowFormat,
            songRowDuration = p[Keys.songRowDuration] ?: d.songRowDuration,
            albumView = p[Keys.albumView]?.let { v -> AlbumView.entries.firstOrNull { it.name == v } } ?: d.albumView,
            artistView = p[Keys.artistView]?.let { v -> ArtistView.entries.firstOrNull { it.name == v } } ?: d.artistView,
            tapToPlay = p[Keys.tapToPlay]?.let { v -> TapToPlay.entries.firstOrNull { it.name == v } } ?: d.tapToPlay,
            statsOrder = p[Keys.statsOrder]?.split(',')?.mapNotNull { v -> StatsModule.entries.firstOrNull { it.name == v } } ?: d.statsOrder,
            statsHidden = p[Keys.statsHidden]?.split(',')?.mapNotNull { v -> StatsModule.entries.firstOrNull { it.name == v } }?.toSet() ?: d.statsHidden,
        )
    }

    /**
     * [ui] kept for the whole process, null until first read from disk. Screen models created later start from it
     * instead of drawing a first frame with the defaults (a cold start straight into Now Playing showed the default
     * visual for a moment).
     */
    val uiLoaded: StateFlow<UiSettings?> = ui.stateIn(CoroutineScope(SupervisorJob() + Dispatchers.Default), SharingStarted.Eagerly, null)

    /** [ui] as a state for [scope], starting from the last known settings. */
    fun uiState(scope: CoroutineScope): StateFlow<UiSettings> = ui.stateIn(scope, SharingStarted.Eagerly, uiLoaded.value ?: UiSettings())

    suspend fun currentLibrary(): LibrarySettings = library.first()

    suspend fun updateLibrary(transform: (LibrarySettings) -> LibrarySettings) {
        store.edit { p ->
            val current = LibrarySettings(
                artistSeparators = p[Keys.separators]?.decodeList() ?: LibrarySettings().artistSeparators,
                artistExceptions = p[Keys.exceptions]?.decodeList() ?: LibrarySettings().artistExceptions,
                featuredFromTitle = p[Keys.featured] ?: true,
                ignoreArticles = p[Keys.ignoreArticles] ?: true,
                minDurationSec = p[Keys.minDuration] ?: 30,
                excludedFolders = p[Keys.excluded] ?: emptySet(),
                includedFolders = p[Keys.included] ?: emptySet(),
                includedFoldersOff = p[Keys.includedOff] ?: emptySet(),
                excludedFoldersOff = p[Keys.excludedOff] ?: emptySet(),
                hiddenFiles = p[Keys.hidden] ?: emptySet(),
            )
            val next = transform(current)
            p[Keys.separators] = next.artistSeparators.encode()
            p[Keys.exceptions] = next.artistExceptions.encode()
            p[Keys.featured] = next.featuredFromTitle
            p[Keys.ignoreArticles] = next.ignoreArticles
            p[Keys.minDuration] = next.minDurationSec
            p[Keys.excluded] = next.excludedFolders
            p[Keys.hidden] = next.hiddenFiles
            p[Keys.included] = next.includedFolders
            p[Keys.includedOff] = next.includedFoldersOff
            p[Keys.excludedOff] = next.excludedFoldersOff
        }
    }

    suspend fun updateUi(transform: (UiSettings) -> UiSettings) {
        // Read inside the edit: reading first would let two quick changes overwrite each other.
        store.edit { p ->
            val next = transform(decodeUi(p))
            p[Keys.style] = next.style.name
            p[Keys.theme] = next.themeMode.name
            p[Keys.coverColors] = next.coverColors
            p[Keys.wallpaperColors] = next.wallpaperColors
            next.customAccent?.let { p[Keys.accent] = it } ?: p.remove(Keys.accent)
            p[Keys.npStyle] = next.nowPlayingStyle.name
            p[Keys.indexBar] = next.showIndexBar
            p[Keys.hideNavOnScroll] = next.hideNavOnScroll
            p[Keys.bubble] = next.scrollerBubble.name
            p[Keys.seekBar] = next.seekBarStyle.name
            p[Keys.lyricsSize] = next.lyricsSize.name
            p[Keys.lyricsAlign] = next.lyricsAlign.name
            p[Keys.titleAlign] = next.titleAlign.name
            p[Keys.titleSize] = next.titleSize.name
            p[Keys.npQueuePosition] = next.npQueuePosition
            p[Keys.lyricsWordByWord] = next.lyricsWordByWord
            p[Keys.visualizer] = next.visualizerStyle.name
            p[Keys.npBackground] = next.npBackground.name
            p[Keys.fullCoverPage] = next.fullCoverPage.name
            p[Keys.npBlur] = next.npBlurDp
            p[Keys.cornerScale] = next.cornerScale
            p[Keys.roundArtists] = next.roundArtists
            p[Keys.font] = next.appFont.name
            p[Keys.fontFamily] = next.appFontFamily
            p[Keys.npButtons] = next.npLayout.bottom.joinToString(",") { it.name }
            p[Keys.startPage] = next.startPage.name
            p[Keys.npTitleButton] = next.npLayout.title?.name ?: NO_BUTTON
            p[Keys.npLeftButton] = next.npLayout.left?.name ?: NO_BUTTON
            p[Keys.npRightButton] = next.npLayout.right?.name ?: NO_BUTTON
            p[Keys.npShowQuality] = next.npShowQuality
            p[Keys.npLyricLine] = next.npLyricLine
            p[Keys.npHideStatusBar] = next.npHideStatusBar
            p[Keys.npSwipeSkip] = next.npSwipeSkip
            p[Keys.vinylHole] = next.vinylHole
            p[Keys.gradients] = next.gradients
            p[Keys.npPlayFilled] = next.npPlayButtonFilled
            p[Keys.npQualityFields] = next.npQualityFields.joinToString(",") { it.name }
            p[Keys.songRowStyle] = next.songRowStyle.name
            p[Keys.songRowAlbum] = next.songRowAlbum
            p[Keys.songRowQuality] = next.songRowQuality
            p[Keys.songRowFormat] = next.songRowFormat
            p[Keys.songRowDuration] = next.songRowDuration
            p[Keys.albumView] = next.albumView.name
            p[Keys.artistView] = next.artistView.name
            p[Keys.tapToPlay] = next.tapToPlay.name
            p[Keys.statsOrder] = next.statsOrder.joinToString(",") { it.name }
            p[Keys.statsHidden] = next.statsHidden.joinToString(",") { it.name }
        }
    }

    private val _fontVersion = MutableStateFlow(0)
    /** Bumped after a custom font file is imported so the theme reloads it. */
    val fontVersion: StateFlow<Int> = _fontVersion

    fun notifyFontChanged() { _fontVersion.value++ }

    val lastScanAt: Flow<Long?> = data.map { it[Keys.lastScan] }

    val lyricsDisplay: Flow<LyricsDisplaySettings> = data.map { p ->
        p[Keys.lyricsDisplay]?.let { decodeLyrics(it) } ?: LyricsDisplaySettings()
    }.distinctUntilChanged()

    /** Raw preferences for backups (everything except bookkeeping such as the last scan time). */
    suspend fun exportPreferences(): List<PrefEntry> = store.data.first().asMap().mapNotNull { (k, v) ->
        if (k.name == "last_scan_at") return@mapNotNull null
        when (v) {
            is String -> PrefEntry(k.name, "s", listOf(v))
            is Boolean -> PrefEntry(k.name, "b", listOf(v.toString()))
            is Int -> PrefEntry(k.name, "i", listOf(v.toString()))
            is Long -> PrefEntry(k.name, "l", listOf(v.toString()))
            is Float -> PrefEntry(k.name, "f", listOf(v.toString()))
            is Set<*> -> PrefEntry(k.name, "set", v.map { it.toString() })
            else -> null
        }
    }

    suspend fun importPreferences(entries: List<PrefEntry>) {
        store.edit { p ->
            val existing = p.asMap().mapKeys { it.key.name }
            entries.forEach { e ->
                // A value of another type than this version stores under the key would crash every later read.
                val current = existing[e.key]
                val fits = current == null || when (e.type) {
                    "s" -> current is String
                    "b" -> current is Boolean
                    "i" -> current is Int
                    "l" -> current is Long
                    "f" -> current is Float
                    else -> current is Set<*>
                }
                val first = e.values.firstOrNull()
                if (!fits) return@forEach
                when (e.type) {
                    "s" -> if (first != null) p[stringPreferencesKey(e.key)] = first
                    "b" -> if (first != null) p[booleanPreferencesKey(e.key)] = first.toBoolean()
                    "i" -> first?.toIntOrNull()?.let { p[intPreferencesKey(e.key)] = it }
                    "l" -> first?.toLongOrNull()?.let { p[longPreferencesKey(e.key)] = it }
                    "f" -> first?.toFloatOrNull()?.let { p[floatPreferencesKey(e.key)] = it }
                    "set" -> {
                        // Folder lists from another phone would hide the whole library here.
                        val folders = e.key == Keys.excluded.name || e.key == Keys.included.name
                        val values = if (folders) e.values.filter { File(it).isDirectory } else e.values
                        if (!folders || values.isNotEmpty() || e.values.isEmpty()) p[stringSetPreferencesKey(e.key)] = values.toSet()
                    }
                }
            }
            // Backups from before the corner slider only carry the named size; it must win over this phone's slider.
            val names = entries.map { it.key }.toSet()
            if (Keys.corner.name in names && Keys.cornerScale.name !in names) p.remove(Keys.cornerScale)
        }
    }

    /** Extra folders searched for .lrc files (besides the song's own folder). */
    /** Most recent first, capped at [MAX_RECENT_SEARCHES]. */
    /** The library tabs' sort orders as an opaque string owned by the library screen (empty: defaults). */
    suspend fun librarySorts(): String = data.first()[Keys.librarySorts].orEmpty()

    /** How the library was indexed last (see LibraryScanner.INDEX_VERSION); older indexes are rebuilt once. */
    suspend fun libraryIndexVersion(): Int = store.data.first()[Keys.libraryIndexVersion] ?: 0

    suspend fun setLibraryIndexVersion(version: Int) {
        store.edit { it[Keys.libraryIndexVersion] = version }
    }

    suspend fun setLibrarySorts(value: String) {
        store.edit { it[Keys.librarySorts] = value }
    }

    val recentSearches: Flow<List<String>> = data.map { p -> p[Keys.recentSearches]?.decodeList() ?: emptyList() }.distinctUntilChanged()

    suspend fun addRecentSearch(query: String) {
        val q = query.trim().replace('\n', ' ')
        if (q.isEmpty()) return
        store.edit { p ->
            val old = p[Keys.recentSearches]?.decodeList() ?: emptyList()
            p[Keys.recentSearches] = (listOf(q) + old.filterNot { it.equals(q, ignoreCase = true) }).take(MAX_RECENT_SEARCHES).encode()
        }
    }

    suspend fun removeRecentSearch(query: String) {
        store.edit { p -> p[Keys.recentSearches] = (p[Keys.recentSearches]?.decodeList() ?: emptyList()).filterNot { it == query }.encode() }
    }

    suspend fun clearRecentSearches() {
        store.edit { it.remove(Keys.recentSearches) }
    }

    /** Albums / playlists / … the user played from, most recent first, with the time they were started. */
    suspend fun clearRecentContexts() {
        store.edit { it.remove(Keys.recentContexts) }
    }

    val recentContexts: Flow<List<Pair<PlayContext, Long>>> = data.map { p ->
        p[Keys.recentContexts]?.decodeList().orEmpty().mapNotNull { line ->
            val parts = line.split(CONTEXT_SEP)
            if (parts.size != 3) return@mapNotNull null
            val kind = runCatching { PlayContextKind.valueOf(parts[0]) }.getOrNull() ?: return@mapNotNull null
            PlayContext(kind, parts[1]) to (parts[2].toLongOrNull() ?: 0L)
        }
    }.distinctUntilChanged()

    suspend fun addRecentContext(context: PlayContext, at: Long = System.currentTimeMillis()) {
        store.edit { p ->
            val old = p[Keys.recentContexts]?.decodeList().orEmpty()
            val prefix = "${context.kind.name}$CONTEXT_SEP${context.key}$CONTEXT_SEP"
            p[Keys.recentContexts] = (listOf(prefix + at) + old.filterNot { it.startsWith(prefix) }).take(MAX_RECENT_CONTEXTS).encode()
        }
    }

    val lyricsFolders: Flow<List<String>> = data.map { p -> p[Keys.lyricsFolders]?.decodeList() ?: emptyList() }.distinctUntilChanged()

    suspend fun setLyricsFolders(folders: List<String>) {
        store.edit { it[Keys.lyricsFolders] = folders.encode() }
    }

    val lyricsPreference: Flow<LyricsPreference> = data
        .map { p -> p[Keys.lyricsPreference]?.let { v -> LyricsPreference.entries.firstOrNull { it.name == v } } ?: LyricsPreference.AUTO }
        .distinctUntilChanged()

    suspend fun setLyricsPreference(preference: LyricsPreference) {
        store.edit { it[Keys.lyricsPreference] = preference.name }
    }

    val audio: Flow<AudioSettings> = data.map { AudioSettings.decode(it[Keys.audio]) }.distinctUntilChanged()

    suspend fun updateAudio(transform: (AudioSettings) -> AudioSettings) {
        store.edit { p -> p[Keys.audio] = transform(AudioSettings.decode(p[Keys.audio])).encode() }
    }

    suspend fun updateLyricsDisplay(transform: (LyricsDisplaySettings) -> LyricsDisplaySettings) {
        store.edit { p ->
            val current = p[Keys.lyricsDisplay]?.let { decodeLyrics(it) } ?: LyricsDisplaySettings()
            p[Keys.lyricsDisplay] = encodeLyrics(transform(current))
        }
    }

    // Simple key=value encoding keeps this module free of a serialization plugin.
    private fun encodeLyrics(s: LyricsDisplaySettings) = listOf(
        "desktopEnabled=${s.desktopEnabled}", "desktopLocked=${s.desktopLocked}", "fontSizeSp=${s.fontSizeSp}",
        "playedColor=${s.playedColor}", "unplayedColor=${s.unplayedColor}", "followCoverColor=${s.followCoverColor}",
        "stroke=${s.stroke}", "backgroundAlpha=${s.backgroundAlpha}", "twoLines=${s.twoLines}",
        "showTranslation=${s.showTranslation}", "karaoke=${s.karaoke}", "positionY=${s.positionY}",
        "statusBarEnabled=${s.statusBarEnabled}", "carLyrics=${s.carLyrics}", "desktopHideWhenPaused=${s.desktopHideWhenPaused}",
    ).joinToString("\n")

    private fun decodeLyrics(text: String): LyricsDisplaySettings {
        val m = text.lines().mapNotNull { l -> l.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
        val d = LyricsDisplaySettings()
        return LyricsDisplaySettings(
            desktopEnabled = m["desktopEnabled"]?.toBooleanStrictOrNull() ?: d.desktopEnabled,
            desktopLocked = m["desktopLocked"]?.toBooleanStrictOrNull() ?: d.desktopLocked,
            fontSizeSp = m["fontSizeSp"]?.toIntOrNull() ?: d.fontSizeSp,
            playedColor = m["playedColor"]?.toLongOrNull() ?: d.playedColor,
            unplayedColor = m["unplayedColor"]?.toLongOrNull() ?: d.unplayedColor,
            followCoverColor = m["followCoverColor"]?.toBooleanStrictOrNull() ?: d.followCoverColor,
            stroke = m["stroke"]?.toBooleanStrictOrNull() ?: d.stroke,
            backgroundAlpha = m["backgroundAlpha"]?.toFloatOrNull() ?: d.backgroundAlpha,
            twoLines = m["twoLines"]?.toBooleanStrictOrNull() ?: d.twoLines,
            showTranslation = m["showTranslation"]?.toBooleanStrictOrNull() ?: d.showTranslation,
            karaoke = m["karaoke"]?.toBooleanStrictOrNull() ?: d.karaoke,
            positionY = m["positionY"]?.toFloatOrNull() ?: d.positionY,
            statusBarEnabled = m["statusBarEnabled"]?.toBooleanStrictOrNull() ?: d.statusBarEnabled,
            carLyrics = m["carLyrics"]?.toBooleanStrictOrNull() ?: d.carLyrics,
            desktopHideWhenPaused = m["desktopHideWhenPaused"]?.toBooleanStrictOrNull() ?: d.desktopHideWhenPaused,
        )
    }

    val onboarded: Flow<Boolean> = data.map { it[Keys.onboarded] ?: false }

    suspend fun setOnboarded() {
        store.edit { it[Keys.onboarded] = true }
    }

    suspend fun setLastScanAt(time: Long) {
        store.edit { it[Keys.lastScan] = time }
    }
}
