package com.luchangcs.swan.feature.library

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luchangcs.swan.core.data.history.RecentPlaysRepository
import com.luchangcs.swan.core.data.playlist.M3uImportResult
import com.luchangcs.swan.core.data.playlist.PlaylistRepository
import com.luchangcs.swan.core.data.playlist.SmartRules
import com.luchangcs.swan.core.data.repository.LibraryRepository
import com.luchangcs.swan.core.data.repository.LyricsMatch
import com.luchangcs.swan.core.data.repository.LyricsRepository
import com.luchangcs.swan.core.data.repository.LyricsSearch
import com.luchangcs.swan.core.data.repository.SearchResults
import com.luchangcs.swan.core.data.repository.SongItem
import com.luchangcs.swan.core.data.repository.StatsRepository
import com.luchangcs.swan.core.data.scan.LibraryScanner
import com.luchangcs.swan.core.data.settings.SettingsRepository
import com.luchangcs.swan.core.data.settings.UiSettings
import com.luchangcs.swan.core.data.text.SortKeys
import com.luchangcs.swan.core.designsystem.component.ShareLine
import com.luchangcs.swan.core.i18n.SearchMatcher
import com.luchangcs.swan.core.model.Album
import com.luchangcs.swan.core.model.AlbumSort
import com.luchangcs.swan.core.model.AlbumSortField
import com.luchangcs.swan.core.model.Artist
import com.luchangcs.swan.core.model.ArtistRole
import com.luchangcs.swan.core.model.ArtistSort
import com.luchangcs.swan.core.model.ArtistSortField
import com.luchangcs.swan.core.model.Folder
import com.luchangcs.swan.core.model.Genre
import com.luchangcs.swan.core.model.PlayContext
import com.luchangcs.swan.core.model.Playlist
import com.luchangcs.swan.core.model.ScanState
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.SongSort
import com.luchangcs.swan.core.model.SongSortField
import com.luchangcs.swan.core.model.SortDirection
import com.luchangcs.swan.core.playback.PlayerController
import com.luchangcs.swan.core.playback.QueueUndo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Shared song actions used by every list screen. */
abstract class SongActionsViewModel(
    protected val library: LibraryRepository,
    protected val player: PlayerController,
    protected val playlistRepository: PlaylistRepository,
    private val lyricsRepository: LyricsRepository,
    private val statsRepository: StatsRepository,
    protected val recents: RecentPlaysRepository,
) : ViewModel() {
    fun songStats(songId: Long) = statsRepository.songStats(songId)
    fun songPlaylists(songId: Long) = playlistRepository.playlistNamesContaining(songId)

    val currentSongId: StateFlow<Long?> = player.state.map { it.current?.id }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        player.connect()
    }

    /** The song playing now (for the mini player's locate button). */
    fun currentSong(): Song? = player.state.value.current

    private val _locate = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** The mini player's locate button: the library page on screen scrolls to what's playing. */
    val locateRequests: SharedFlow<Unit> = _locate

    fun locateCurrent() {
        _locate.tryEmit(Unit)
    }

    /** The album / playlist / … this screen plays from; remembered for the home screen's "recently played". */
    protected open val playContext: PlayContext? = null

    fun play(songs: List<Song>, index: Int) {
        player.play(songs, index)
        playContext?.let { viewModelScope.launch { recents.note(it) } }
    }

    /** A song row was tapped: plays as chosen in Settings; [onReplaced] offers to undo replacing an edited queue. */
    fun playTapped(songs: List<Song>, index: Int, onReplaced: (QueueUndo) -> Unit) {
        player.playTapped(songs, index, onReplaced)
        playContext?.let { viewModelScope.launch { recents.note(it) } }
    }

    fun shuffle(songs: List<Song>) {
        player.shuffleAll(songs)
        playContext?.let { viewModelScope.launch { recents.note(it) } }
    }

    suspend fun songsOf(context: PlayContext): List<Song> = recents.songs(context)

    fun playContext(context: PlayContext, shuffle: Boolean = false) {
        viewModelScope.launch {
            val songs = recents.songs(context)
            if (songs.isEmpty()) return@launch
            if (shuffle) player.shuffleAll(songs) else player.play(songs, 0)
            recents.note(context)
        }
    }
    fun playNext(song: Song) = player.playNext(listOf(song))
    fun addToQueue(song: Song) = player.addToQueue(listOf(song))
    fun playNext(songs: List<Song>) = player.playNext(songs)
    fun addToQueue(songs: List<Song>) = player.addToQueue(songs)

    fun isFavorite(songId: Long): Flow<Boolean> = library.isFavorite(songId)

    fun setFavorite(song: Song, favorite: Boolean) {
        viewModelScope.launch { library.setFavorite(song.id, favorite) }
    }

    suspend fun artistIdByName(name: String): Long? = library.artistIdByName(name)

    /** Looks the artist up and opens their page; runs in this screen's scope, so closing a menu first doesn't cancel it. */
    fun openArtistNamed(name: String, open: (Long) -> Unit) {
        viewModelScope.launch { library.artistIdByName(name)?.let(open) }
    }

    suspend fun shareLines(song: Song): List<ShareLine>? =
        if (song.path.isEmpty()) null
        else lyricsRepository.load(song)?.lyrics?.lines?.map { ShareLine(it.text, it.translation) }?.takeIf { it.isNotEmpty() }

    val playlists: StateFlow<List<Playlist>> = playlistRepository.playlists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun playlistsContaining(songId: Long): Flow<Set<Long>> = playlistRepository.playlistsContaining(songId)

    /** Adds songs and reports how many were new through [onResult]. */
    fun addToPlaylist(playlist: Playlist, songs: List<Song>, onResult: (Int) -> Unit = {}) {
        viewModelScope.launch { onResult(playlistRepository.add(playlist.id, songs.map { it.id })) }
    }

    fun createPlaylist(name: String, songs: List<Song> = emptyList(), onCreated: (Long) -> Unit = {}) {
        viewModelScope.launch { onCreated(playlistRepository.create(name, songs.map { it.id })) }
    }
}

enum class LibraryTab { SONGS, ALBUMS, ARTISTS, PLAYLISTS, GENRES, FOLDERS }
enum class ArtistListMode { ARTISTS, ALBUM_ARTISTS, COMPOSERS }

@OptIn(FlowPreview::class)
@HiltViewModel
class LibraryViewModel @Inject constructor(
    library: LibraryRepository,
    player: PlayerController,
    private val scanner: LibraryScanner,
    private val settings: SettingsRepository,
    private val lyricsSearch: LyricsSearch,
    private val savedState: SavedStateHandle,
    playlistRepository: PlaylistRepository,
    lyricsRepository: LyricsRepository,
    statsRepository: StatsRepository,
    recents: RecentPlaysRepository,
    private val sortKeys: SortKeys,
) : SongActionsViewModel(library, player, playlistRepository, lyricsRepository, statsRepository, recents) {
    val songSort = MutableStateFlow(SongSort())
    /** Folders tab shows every folder in one list instead of the tree; kept while the library page is rebuilt. */
    val foldersFlat = mutableStateOf(false)
    val albumSort = MutableStateFlow(AlbumSort())
    val artistSort = MutableStateFlow(ArtistSort())
    val artistMode = MutableStateFlow(ArtistListMode.ARTISTS)
    val genreSort = MutableStateFlow(CollectionSort())
    val folderSort = MutableStateFlow(CollectionSort())
    /** The lists wait for the remembered sort orders so they don't flash in the default order first. */
    private val sortsLoaded = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            LibrarySorts.decode(settings.librarySorts())?.let { s ->
                songSort.value = s.songs
                albumSort.value = s.albums
                artistSort.value = s.artists
                artistMode.value = s.mode
                genreSort.value = s.genres
                folderSort.value = s.folders
            }
            sortsLoaded.value = true
            combine(
                combine(songSort, albumSort, artistSort, artistMode) { a, b, c, d -> LibrarySorts(a, b, c, d) },
                genreSort, folderSort,
            ) { s, g, f -> s.copy(genres = g, folders = f) }
                .drop(1)
                .collect { settings.setLibrarySorts(it.encode()) }
        }
    }

    val ui: StateFlow<UiSettings> = settings.uiState(viewModelScope)
    fun updateUi(transform: (UiSettings) -> UiSettings) = viewModelScope.launch { settings.updateUi(transform) }

    val songs: StateFlow<List<SongItem>?> = sortsLoaded.filter { it }.flatMapLatest { songSort }.flatMapLatest { library.songs(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val albums: StateFlow<List<Album>?> = sortsLoaded.filter { it }.flatMapLatest { albumSort }.flatMapLatest { library.albums(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val artists: StateFlow<List<Artist>?> = sortsLoaded.filter { it }.flatMapLatest { combine(artistMode, artistSort) { m, s -> m to s } }
        .flatMapLatest { (mode, sort) ->
            val role = when (mode) {
                ArtistListMode.ARTISTS -> ArtistRole.ARTIST
                ArtistListMode.ALBUM_ARTISTS -> ArtistRole.ALBUM_ARTIST
                ArtistListMode.COMPOSERS -> ArtistRole.COMPOSER
            }
            library.artists(role, sort)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val genres: StateFlow<List<Genre>?> = library.genres().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val folders: StateFlow<List<Folder>?> = library.folders().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Folder shown in the Folders tab's tree (null: its top); survives rotation and process death. */
    val folderPath: StateFlow<String?> = savedState.getStateFlow<String?>("folderPath", null)

    fun openFolderInTree(path: String?) {
        savedState["folderPath"] = path
    }

    fun folderSongsDirect(path: String) = library.folderSongsDirect(path)

    /** Plays a folder with everything below it, in file order. */
    fun playFolder(path: String, shuffle: Boolean = false) = viewModelScope.launch {
        val songs = library.folderSongs(path).first()
        if (songs.isEmpty()) return@launch
        if (shuffle) player.shuffleAll(songs) else player.play(songs, 0)
        recents.note(PlayContext.folder(path))
    }

    val scanState: StateFlow<ScanState> = scanner.state

    var selectedTab: Int
        get() = savedState["tab"] ?: 0
        set(value) { savedState["tab"] = value }

    fun importM3u(name: String, bytes: ByteArray, baseDir: String?, onResult: (M3uImportResult) -> Unit) {
        viewModelScope.launch { onResult(playlistRepository.importM3u(name, bytes, baseDir)) }
    }

    fun createSmartPlaylist(name: String, rules: SmartRules, onCreated: (Long) -> Unit) {
        viewModelScope.launch { onCreated(playlistRepository.create(name, rules = rules)) }
    }

    suspend fun previewRules(rules: SmartRules): Int = playlistRepository.preview(rules)

    /** Albums in random order, each played through in track order. */
    fun shuffleAlbums(albums: List<Album>) {
        viewModelScope.launch {
            val songs = albums.shuffled().flatMap { library.albumSongs(it.id).first() }
            if (songs.isNotEmpty()) player.play(songs, 0)
        }
    }

    fun scan(force: Boolean = false) {
        scanner.scanInBackground(force)
    }

    // ---------- search ----------
    val query = MutableStateFlow("")
    /** Results with the query they answer, so the screen can tell "still searching" from "nothing found". */
    data class Searched<T>(val query: String, val value: T)

    val searchResults: StateFlow<Searched<SearchResults>> = query.debounce(120).distinctUntilChanged()
        .flatMapLatest { q -> if (q.isBlank()) flowOf(SearchResults()).map { Searched(q, it) } else library.search(q).map { Searched(q, it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Searched("", SearchResults()))

    /** Songs whose lyrics contain the query (one Chinese / Japanese / Korean character, or two of anything else). */
    /** Emphasizes what [query] matched in result rows. */
    fun highlighter(query: String): (String) -> List<IntRange> {
        val q = SearchMatcher.prepare(query)
        return { text -> runCatching { sortKeys.highlighter.ranges(text, q) }.getOrDefault(emptyList()) }
    }

    val lyricsResults: StateFlow<Searched<List<LyricsMatch>>> = query.debounce(250).distinctUntilChanged()
        .mapLatest { q -> Searched(q, if (q.isBlank()) emptyList() else runCatching { lyricsSearch.search(q) }.getOrDefault(emptyList())) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Searched("", emptyList()))

    val recentSearches: StateFlow<List<String>> = settings.recentSearches.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Remembers the current query once the user acts on it (submits, or opens / plays a result). */
    fun rememberQuery() {
        val q = query.value
        if (q.isNotBlank()) viewModelScope.launch { settings.addRecentSearch(q) }
    }

    fun removeRecentSearch(q: String) {
        viewModelScope.launch { settings.removeRecentSearch(q) }
    }

    fun clearRecentSearches() {
        viewModelScope.launch { settings.clearRecentSearches() }
    }
}

/** Sort orders of the library tabs, remembered across launches. */
internal data class LibrarySorts(
    val songs: SongSort,
    val albums: AlbumSort,
    val artists: ArtistSort,
    val mode: ArtistListMode,
    val genres: CollectionSort = CollectionSort(),
    val folders: CollectionSort = CollectionSort(),
) {
    fun encode() = listOf(
        songs.field.name, songs.direction.name, albums.field.name, albums.direction.name, artists.field.name, artists.direction.name, mode.name,
        genres.field.name, genres.direction.name, folders.field.name, folders.direction.name,
    ).joinToString(",")

    companion object {
        /** Null for an empty or unreadable value (e.g. a field removed in a newer version): use the defaults. */
        private fun collectionSort(p: List<String>, at: Int) = runCatching {
            CollectionSort(CollectionSortField.valueOf(p[at]), SortDirection.valueOf(p[at + 1]))
        }.getOrDefault(CollectionSort())

        fun decode(text: String): LibrarySorts? = runCatching {
            val p = text.split(',')
            LibrarySorts(
                SongSort(SongSortField.valueOf(p[0]), SortDirection.valueOf(p[1])),
                AlbumSort(AlbumSortField.valueOf(p[2]), SortDirection.valueOf(p[3])),
                ArtistSort(ArtistSortField.valueOf(p[4]), SortDirection.valueOf(p[5])),
                ArtistListMode.valueOf(p[6]),
                // Added later: older saved values don't have these.
                collectionSort(p, 7),
                collectionSort(p, 9),
            )
        }.getOrNull()
    }
}
