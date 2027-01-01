package com.luchangcs.swan.feature.player

import android.content.Context
import android.media.AudioDeviceInfo
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.luchangcs.swan.core.data.playlist.PlaylistRepository
import com.luchangcs.swan.core.data.repository.LibraryRepository
import com.luchangcs.swan.core.data.repository.LoadedLyrics
import com.luchangcs.swan.core.data.repository.LyricsRepository
import com.luchangcs.swan.core.data.repository.LyricsSource
import com.luchangcs.swan.core.data.repository.StatsRepository
import com.luchangcs.swan.core.data.repository.WaveformRepository
import com.luchangcs.swan.core.data.settings.NowPlayingStyle
import com.luchangcs.swan.core.data.settings.SettingsRepository
import com.luchangcs.swan.core.data.settings.UiSettings
import com.luchangcs.swan.core.metadata.lyrics.Lyrics
import com.luchangcs.swan.core.model.ArtworkRef
import com.luchangcs.swan.core.model.Playlist
import com.luchangcs.swan.core.playback.AudioOutput
import com.luchangcs.swan.core.playback.AudioOutputTracker
import com.luchangcs.swan.core.playback.OutputChoice
import com.luchangcs.swan.core.playback.PlayerController
import com.luchangcs.swan.core.playback.PlayerState
import com.luchangcs.swan.core.playback.QueueUndo
import com.luchangcs.swan.core.playback.RepeatMode
import com.luchangcs.swan.core.playback.SleepTimer
import com.luchangcs.swan.core.playback.audio.SpectrumAnalyzer
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface LyricsState {
    data object Loading : LyricsState
    data object None : LyricsState
    data class Ready(val lyrics: Lyrics, val offsetMs: Long, val source: LoadedLyrics) : LyricsState
}

@OptIn(UnstableApi::class)
@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val controller: PlayerController,
    private val library: LibraryRepository,
    private val lyricsRepository: LyricsRepository,
    private val settings: SettingsRepository,
    private val spectrum: SpectrumAnalyzer,
    private val playlistRepository: PlaylistRepository,
    private val waveforms: WaveformRepository,
    private val stats: StatsRepository,
    private val outputs: AudioOutputTracker,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {
    fun songStats(songId: Long) = stats.songStats(songId)
    fun songPlaylists(songId: Long) = playlistRepository.playlistNamesContaining(songId)

    init {
        controller.connect()
    }

    val state: StateFlow<PlayerState> = controller.state

    /** Polled 5× a second, and read again the moment the song changes so the old song's time isn't shown with the new one. */
    val position: StateFlow<Long> = merge(
        controller.positionUpdates(200),
        controller.state.map { it.current?.id }.distinctUntilChanged().map { controller.currentPosition },
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(1_000), 0L)

    /** The player's position right now (for a screen's first frame, before [position] has caught up). */
    fun positionNow(): Long = controller.currentPosition

    val sleepTimer: StateFlow<SleepTimer?> = controller.sleepTimer

    /** The device Swan plays on, and the ones it could play on instead (the output sheet). */
    val output: StateFlow<AudioOutput> = outputs.output
    val outputChoices: StateFlow<List<OutputChoice>> = outputs.choices
    fun selectOutput(device: AudioDeviceInfo) = outputs.select(device)
    /** Whether a device is picked in the output sheet (rather than following the system), and where the system plays. */
    val outputPinned: StateFlow<Boolean> = outputs.pick.map { it != null }.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val systemOutput: StateFlow<AudioOutput> = outputs.system
    fun followSystemOutput() = outputs.followSystem()
    fun refreshOutputs() = outputs.refresh()
    val issues = controller.issues

    val ui: StateFlow<UiSettings> = settings.uiState(viewModelScope)

    /** Artist pictures by name (picked, else the artist list's song cover), for the "which artist" menus. */
    val artistCover: StateFlow<(String) -> ArtworkRef?> = library.artistCoverLookup
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000)) { _ -> null }

    /** Floating lyrics are switched on (they show outside Now Playing). */
    val desktopLyrics: StateFlow<Boolean> = settings.lyricsDisplay.map { it.desktopEnabled }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Turning them on starts locked (touches pass through), as from the notification button. */
    fun setDesktopLyrics(on: Boolean) = viewModelScope.launch {
        settings.updateLyricsDisplay { it.copy(desktopEnabled = on, desktopLocked = if (on) true else it.desktopLocked) }
    }

    private val currentId = state.map { it.current?.id }.distinctUntilChanged()

    val isFavorite: StateFlow<Boolean> = currentId
        .flatMapLatest { id -> id?.let(library::isFavorite) ?: flowOf(false) }
        // Kept current in the background, so the heart is right as soon as Now Playing opens (e.g. from a widget).
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val lyrics: StateFlow<LyricsState> = state.map { it.current }.distinctUntilChanged { a, b -> a?.id == b?.id && a?.path == b?.path }
        .flatMapLatest { song ->
            if (song == null || song.path.isEmpty()) {
                flowOf(LyricsState.None)
            } else {
                val loaded = merge(flowOf(null), lyricsRepository.observe(song).map { it ?: NONE })
                combine(loaded, lyricsRepository.offset(song.id)) { l, offset ->
                    when (l) {
                        null -> LyricsState.Loading
                        NONE -> LyricsState.None
                        else -> LyricsState.Ready(l.lyrics.shifted(offset), offset, l)
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LyricsState.Loading)

    /** Real loudness envelope of the current song (null while loading or when the format can't be decoded). */
    val waveform: StateFlow<FloatArray?> = state.map { it.current }.distinctUntilChanged { a, b -> a?.id == b?.id }
        .flatMapLatest { song -> flow { emit(null); if (song != null) emit(waveforms.load(song)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val spectrumBands: StateFlow<FloatArray> = spectrum.bands
    val bass: StateFlow<Float> = spectrum.bass
    val wave: StateFlow<FloatArray> = spectrum.wave

    fun startVisualizer() = spectrum.start()
    fun stopVisualizer() = spectrum.stop()

    fun togglePlay() = controller.togglePlay()

    fun setPlayerScreenVisible(visible: Boolean) {
        controller.playerScreenVisible.value = visible
    }
    fun next() {
        val s = state.value
        // At the end of the queue (unless repeating all), Next would silently do nothing.
        if (s.repeat != RepeatMode.ALL && s.queue.isNotEmpty() && s.currentIndex >= s.queue.lastIndex) {
            notice(R.string.player_queue_end)
            return
        }
        controller.next()
    }
    fun previous() = controller.previous()
    /** The previous song itself, not the start of this one (swiping the art). */
    fun previousSong() = controller.previousSong()
    fun seekTo(ms: Long) = controller.seekTo(ms)
    /** Shuffle and repeat say what the new mode means, since the icons alone are easy to misread. */
    fun toggleShuffle() {
        val on = !state.value.shuffled
        controller.setShuffle(on)
        // A single song can't be shuffled (the button stays off): say so instead of seeming to ignore the tap.
        if (on && state.value.queue.size < 2) return notice(R.string.player_mode_shuffle_single)
        notice(if (on) R.string.player_mode_shuffle_on else R.string.player_mode_shuffle_off)
    }

    fun cycleRepeat() {
        val next = when (state.value.repeat) {
            RepeatMode.OFF -> R.string.player_mode_repeat_all
            RepeatMode.ALL -> R.string.player_mode_repeat_one
            RepeatMode.ONE -> R.string.player_mode_repeat_off
        }
        controller.cycleRepeat()
        notice(next)
    }

    private var lastNotice: Toast? = null

    private fun notice(text: Int) {
        // Replaces the previous one, so tapping through the repeat modes doesn't queue up messages.
        lastNotice?.cancel()
        lastNotice = Toast.makeText(appContext, text, Toast.LENGTH_SHORT).also { it.show() }
    }
    fun skipTo(index: Int) = controller.skipTo(index)
    fun moveQueueItem(from: Int, to: Int) = controller.moveQueueItem(from, to)
    fun removeQueueItem(index: Int, onDone: (QueueUndo) -> Unit) = controller.removeQueueItem(index, onDone)
    fun clearUpcoming(onDone: (QueueUndo) -> Unit) = controller.clearQueueExceptCurrent(onDone)
    fun setSleepTimer(minutes: Int?, finishSong: Boolean) = controller.setSleepTimer(minutes, finishSong)
    fun setPlaybackParameters(speed: Float, pitch: Float) = controller.setPlaybackParameters(speed, pitch)

    /**
     * The current song's library id, or null for a file opened from outside the library ("Open with"), which can't be
     * favorited, added to playlists or get lyric settings (those tables reference library songs).
     */
    private val libraryId: Long? get() = state.value.current?.id?.takeIf { it > 0 }

    fun toggleFavorite() {
        val id = libraryId ?: return
        val fav = isFavorite.value
        viewModelScope.launch { library.setFavorite(id, !fav) }
    }

    val abRepeat = controller.abRepeat
    fun cycleAbRepeat() = controller.cycleAbRepeat()
    fun clearAbRepeat() = controller.clearAbRepeat()

    val playlists: StateFlow<List<Playlist>> = playlistRepository.playlists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun playlistsContaining(songId: Long) = playlistRepository.playlistsContaining(songId)

    fun addCurrentToPlaylist(playlistId: Long, onResult: (Int) -> Unit) {
        val id = libraryId ?: return
        viewModelScope.launch { onResult(playlistRepository.add(playlistId, listOf(id))) }
    }

    fun createPlaylistWithCurrent(name: String, onDone: () -> Unit) {
        val id = libraryId ?: return
        viewModelScope.launch { playlistRepository.create(name, listOf(id)); onDone() }
    }

    fun saveQueueAsPlaylist(name: String, onDone: (Int) -> Unit) {
        val ids = state.value.queue.mapNotNull { it.song?.id?.takeIf { id -> id > 0 } }.distinct()
        if (ids.isEmpty()) return
        viewModelScope.launch { playlistRepository.create(name, ids); onDone(ids.size) }
    }

    /** Saves lyrics edited for [id] (the song the editor was opened for, which may no longer be the one playing). */
    fun saveLyrics(id: Long, text: String) {
        viewModelScope.launch {
            lyricsRepository.saveUserLyrics(id, text)
            lyricsRepository.setOffset(id, 0)
        }
    }

    fun resetLyrics(id: Long) {
        viewModelScope.launch { lyricsRepository.deleteUserLyrics(id) }
    }

    fun hasUserLyrics(id: Long): Boolean = lyricsRepository.hasUserLyrics(id)

    fun adjustLyricsOffset(deltaMs: Long?) {
        val id = libraryId ?: return
        val current = (lyrics.value as? LyricsState.Ready)?.offsetMs ?: 0L
        viewModelScope.launch { lyricsRepository.setOffset(id, if (deltaMs == null) 0 else current + deltaMs) }
    }

    fun updateUi(transform: (UiSettings) -> UiSettings) {
        viewModelScope.launch { settings.updateUi(transform) }
    }

    fun setNowPlayingStyle(style: NowPlayingStyle) {
        viewModelScope.launch { settings.updateUi { it.copy(nowPlayingStyle = style) } }
    }

    private companion object {
        /** Marker for "looked, found nothing". */
        val NONE = LoadedLyrics(Lyrics(emptyList(), false), LyricsSource.FILE, null)
    }
}
