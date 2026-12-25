package com.luchangcs.swan.core.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.ListenableFuture
import com.luchangcs.swan.core.data.repository.LibraryRepository
import com.luchangcs.swan.core.data.repository.StatsRepository
import com.luchangcs.swan.core.model.ArtistRole
import com.luchangcs.swan.core.model.Song
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

/**
 * Background playback: ExoPlayer + MediaLibrarySession (notification, lock screen, headset buttons,
 * Bluetooth, Android Auto browsing). Restores the last queue on start and records listening statistics.
 */
@UnstableApi
@AndroidEntryPoint
class PlaybackService : MediaLibraryService() {
    @Inject lateinit var library: LibraryRepository
    @Inject lateinit var stats: StatsRepository
    @Inject lateinit var queueStore: QueueStore
    @Inject lateinit var shared: SharedPlaybackState
    @Inject lateinit var spectrum: com.luchangcs.swan.core.playback.audio.SpectrumAnalyzer
    @Inject lateinit var plugins: Set<@JvmSuppressWildcards PlaybackPlugin>

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaLibrarySession
    private lateinit var statsTracker: PlayStatsTracker
    private var restored = false
    private var sleepJob: Job? = null
    private var pauseAtTransition = false

    override fun onCreate() {
        super.onCreate()
        val renderers = object : androidx.media3.exoplayer.DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): androidx.media3.exoplayer.audio.AudioSink =
                androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(spectrum.processor))
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
        }.setEnableDecoderFallback(true)
        player = ExoPlayer.Builder(this, renderers)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        statsTracker = PlayStatsTracker(player, scope, library, stats)
        player.addListener(statsTracker)
        player.addListener(persistListener)

        val launch = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_PLAYER, true)
        }
        val builder = MediaLibrarySession.Builder(this, player, LibraryCallback())
            .setBitmapLoader(ArtworkBitmapLoader(this))
        launch?.let {
            builder.setSessionActivity(PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
        session = builder.build()

        plugins.forEach { it.onServiceStarted(this) }
        updateButtons()
        scope.launch { restoreQueue() }
        scope.launch { savePositionPeriodically() }
        scope.launch { shared.sleepTimer.collect { scheduleSleep(it) } }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        runBlocking { saveQueue() }
        plugins.forEach { it.onServiceStopped() }
        statsTracker.release()
        session.release()
        player.release()
        scope.cancel()
        super.onDestroy()
    }

    // ---------- persistence ----------

    private val persistListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (pauseAtTransition && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) stopForSleep()
            updateButtons()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (pauseAtTransition && playbackState == Player.STATE_ENDED) stopForSleep()
        }

        override fun onEvents(player: Player, events: Player.Events) {
            if (events.containsAny(
                    Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_TIMELINE_CHANGED, Player.EVENT_IS_PLAYING_CHANGED,
                    Player.EVENT_REPEAT_MODE_CHANGED, Player.EVENT_PLAYBACK_PARAMETERS_CHANGED,
                )
            ) {
                scope.launch { saveQueue() }
            }
        }
    }

    private suspend fun saveQueue() {
        if (!restored) return
        val ids = (0 until player.mediaItemCount).mapNotNull { MediaItems.songId(player.getMediaItemAt(it)) }
        queueStore.save(
            SavedQueue(
                songIds = ids,
                originalOrder = if (shared.shuffled) shared.originalOrder else emptyList(),
                index = player.currentMediaItemIndex.coerceAtLeast(0),
                positionMs = player.currentPosition.coerceAtLeast(0),
                repeatMode = player.repeatMode,
                shuffled = shared.shuffled,
                speed = player.playbackParameters.speed,
                pitch = player.playbackParameters.pitch,
            ),
        )
    }

    private suspend fun savePositionPeriodically() {
        while (scope.isActive) {
            delay(5_000)
            if (player.isPlaying) saveQueue()
        }
    }

    private suspend fun restoreQueue() {
        val saved = queueStore.load()
        if (player.mediaItemCount == 0 && saved.songIds.isNotEmpty()) {
            val songs = library.songsByIds(saved.songIds)
            if (songs.isNotEmpty()) {
                val index = saved.index.coerceIn(0, songs.lastIndex)
                player.setMediaItems(songs.map(MediaItems::fromSong), index, saved.positionMs)
                player.repeatMode = saved.repeatMode
                player.playbackParameters = PlaybackParameters(saved.speed, saved.pitch)
                player.prepare()
            }
        }
        shared.shuffled = saved.shuffled
        shared.originalOrder = saved.originalOrder
        restored = true
    }

    // ---------- notification buttons ----------

    private var favoriteJob: Job? = null

    /** Favorite + plugin buttons in the media notification; the heart reflects the current song. */
    private fun updateButtons() {
        favoriteJob?.cancel()
        val id = MediaItems.songId(player.currentMediaItem)
        favoriteJob = scope.launch {
            val flow = if (id != null) library.isFavorite(id) else kotlinx.coroutines.flow.flowOf(false)
            flow.collect { fav ->
                val buttons = buildList {
                    add(
                        androidx.media3.session.CommandButton.Builder(
                            if (fav) androidx.media3.session.CommandButton.ICON_HEART_FILLED else androidx.media3.session.CommandButton.ICON_HEART_UNFILLED,
                        )
                            .setDisplayName(getString(R.string.playback_favorite))
                            .setSessionCommand(androidx.media3.session.SessionCommand(ACTION_FAVORITE, Bundle.EMPTY))
                            .build(),
                    )
                    plugins.flatMap { it.commands() }.forEach { c ->
                        add(
                            androidx.media3.session.CommandButton.Builder(androidx.media3.session.CommandButton.ICON_UNDEFINED)
                                .setCustomIconResId(c.icon)
                                .setDisplayName(getString(c.label))
                                .setSessionCommand(androidx.media3.session.SessionCommand(c.action, Bundle.EMPTY))
                                .build(),
                        )
                    }
                }
                session.setMediaButtonPreferences(buttons)
            }
        }
    }

    private fun handleCustomCommand(action: String) {
        when (action) {
            ACTION_FAVORITE -> {
                val id = MediaItems.songId(player.currentMediaItem) ?: return
                scope.launch { library.setFavorite(id, !library.isFavorite(id).first()) }
            }
            else -> plugins.firstOrNull { p -> p.commands().any { it.action == action } }?.onCommand(this, action)
        }
    }

    // ---------- sleep timer ----------

    private fun stopForSleep() {
        pauseAtTransition = false
        player.pause()
        shared.setSleepTimer(null)
    }

    private fun scheduleSleep(timer: SleepTimer?) {
        sleepJob?.cancel()
        pauseAtTransition = false
        player.volume = 1f
        timer ?: return
        sleepJob = scope.launch {
            val fadeMs = if (timer.fadeOut && !timer.finishCurrentSong) FADE_MS else 0L
            delay((timer.endsAt - System.currentTimeMillis() - fadeMs).coerceAtLeast(0))
            if (timer.finishCurrentSong && player.isPlaying) {
                // Stop when the current song ends: see persistListener.
                pauseAtTransition = true
                return@launch
            }
            if (fadeMs > 0) {
                val steps = 30
                repeat(steps) { i ->
                    player.volume = 1f - (i + 1).toFloat() / steps
                    delay(fadeMs / steps)
                }
            }
            player.pause()
            player.volume = 1f
            shared.setSleepTimer(null)
        }
    }

    // ---------- library browsing (Android Auto / other controllers) ----------

    private inner class LibraryCallback : MediaLibrarySession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val commands = androidx.media3.session.MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                .add(androidx.media3.session.SessionCommand(ACTION_FAVORITE, Bundle.EMPTY))
                .apply { plugins.flatMap { it.commands() }.forEach { add(androidx.media3.session.SessionCommand(it.action, Bundle.EMPTY)) } }
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session).setAvailableSessionCommands(commands).build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: androidx.media3.session.SessionCommand,
            args: Bundle,
        ): ListenableFuture<androidx.media3.session.SessionResult> {
            handleCustomCommand(customCommand.customAction)
            return com.google.common.util.concurrent.Futures.immediateFuture(androidx.media3.session.SessionResult(androidx.media3.session.SessionResult.RESULT_SUCCESS))
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            com.google.common.util.concurrent.Futures.immediateFuture(LibraryResult.ofItem(folder(ROOT, "Swan"), params))

        override fun onGetItem(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String): ListenableFuture<LibraryResult<MediaItem>> =
            scope.future {
                val song = mediaId.toLongOrNull()?.let { library.songsByIds(listOf(it)).firstOrNull() }
                if (song != null) LibraryResult.ofItem(MediaItems.fromSong(song), null) else LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE)
            }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            val items: List<MediaItem> = when {
                parentId == ROOT -> listOf(
                    folder(SONGS, getString(R.string.playback_browse_songs)),
                    folder(ALBUMS, getString(R.string.playback_browse_albums)),
                    folder(ARTISTS, getString(R.string.playback_browse_artists)),
                )
                parentId == SONGS -> library.songs().first().map { MediaItems.fromSong(it.song) }
                parentId == ALBUMS -> library.albums().first().map { folder("$ALBUM_PREFIX${it.id}", it.title, it.artist) }
                parentId == ARTISTS -> library.artists().first().map { folder("$ARTIST_PREFIX${it.id}", it.name, null) }
                parentId.startsWith(ALBUM_PREFIX) -> library.albumSongs(parentId.removePrefix(ALBUM_PREFIX).toLong()).first().map(MediaItems::fromSong)
                parentId.startsWith(ARTIST_PREFIX) -> library.artistSongs(parentId.removePrefix(ARTIST_PREFIX).toLong(), ArtistRole.ARTIST).first().map(MediaItems::fromSong)
                else -> emptyList()
            }
            val from = (page * pageSize).coerceAtMost(items.size)
            val to = (from + pageSize).coerceAtMost(items.size)
            LibraryResult.ofItemList(ImmutableList.copyOf(items.subList(from, to)), params)
        }

        /** Controllers such as Android Auto send media IDs only; resolve them to playable items. */
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = scope.future {
            val missing = mediaItems.filter { it.localConfiguration == null }.mapNotNull { MediaItems.songId(it) }
            val resolved: Map<Long, Song> = if (missing.isEmpty()) emptyMap() else library.songsByIds(missing).associateBy { it.id }
            mediaItems.map { item ->
                if (item.localConfiguration != null) item else MediaItems.songId(item)?.let { resolved[it] }?.let(MediaItems::fromSong) ?: item
            }.toMutableList()
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            val saved = queueStore.load()
            val songs = library.songsByIds(saved.songIds)
            MediaSession.MediaItemsWithStartPosition(
                songs.map(MediaItems::fromSong),
                saved.index.coerceIn(0, (songs.size - 1).coerceAtLeast(0)),
                saved.positionMs,
            )
        }
    }

    private fun folder(id: String, title: String, subtitle: String? = null): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(title).setSubtitle(subtitle).setIsBrowsable(true).setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED).setExtras(Bundle()).build(),
        )
        .build()

    companion object {
        const val EXTRA_OPEN_PLAYER = "com.luchangcs.swan.OPEN_PLAYER"
        const val ACTION_FAVORITE = "swan.FAVORITE"
        private const val ROOT = "root"
        private const val SONGS = "songs"
        private const val ALBUMS = "albums"
        private const val ARTISTS = "artists"
        private const val ALBUM_PREFIX = "album:"
        private const val ARTIST_PREFIX = "artist:"
        private const val FADE_MS = 15_000L
    }
}
