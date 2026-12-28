package com.luchangcs.swan.core.playback

import android.app.PendingIntent
import android.content.Intent
import com.luchangcs.swan.core.data.text.inAppLanguage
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
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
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
    @Inject lateinit var titleOverride: SessionTitleOverride
    @Inject lateinit var effects: com.luchangcs.swan.core.playback.audio.AudioEffects
    @Inject lateinit var outputs: AudioOutputTracker
    @Inject lateinit var settings: com.luchangcs.swan.core.data.settings.SettingsRepository
    @Inject lateinit var longPositions: LongAudioPositions
    @Inject lateinit var decoderPack: com.luchangcs.swan.core.playback.pack.DecoderPack
    @Inject lateinit var scanner: com.luchangcs.swan.core.data.scan.LibraryScanner
    @Inject lateinit var playlistRepository: com.luchangcs.swan.core.data.playlist.PlaylistRepository
    // Lazy: shuffle from the notification reorders the queue the same way the app does.
    @Inject lateinit var controller: dagger.Lazy<PlayerController>

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    /** Saves (statistics, audiobook positions) that must finish even while the service is being destroyed. */
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val restoredSignal = kotlinx.coroutines.CompletableDeferred<Unit>()
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaLibrarySession
    private lateinit var statsTracker: PlayStatsTracker
    private var restored = false
    private var sleepJob: Job? = null
    private var pauseAtTransition = false
    private var audioSettings = com.luchangcs.swan.core.data.settings.AudioSettings()
    private val replayGainSource = kotlinx.coroutines.flow.MutableStateFlow<Pair<com.luchangcs.swan.core.data.repository.ReplayGainInfo?, Boolean>>(null to false)
    private var fadeJob: Job? = null
    private lateinit var crossfader: Crossfader
    private var eqPreampDb = 0f
    private var consecutiveErrors = 0
    private lateinit var audioFocus: AudioFocusHandler
    private lateinit var headsetResume: HeadsetResume

    override fun onCreate() {
        super.onCreate()
        val renderers = object : androidx.media3.exoplayer.DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): androidx.media3.exoplayer.audio.AudioSink =
                androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(effects.processor, spectrum.processor))
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
        }.setEnableDecoderFallback(true)
        val mediaSources = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(
            com.luchangcs.swan.core.playback.pack.RoutingDataSource.Factory(this, decoderPack),
            NoPictureExtractorsFactory(),
        )
        player = ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(mediaSources)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                // Handled by AudioFocusHandler, which follows the user's interruption settings.
                /* handleAudioFocus = */ false,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        shared.audioSessionId = player.audioSessionId
        // Lets system and third-party equalizers attach to Swan's session.
        sendBroadcast(
            Intent(android.media.audiofx.AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
                .putExtra(android.media.audiofx.AudioEffect.EXTRA_AUDIO_SESSION, player.audioSessionId)
                .putExtra(android.media.audiofx.AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                .putExtra(android.media.audiofx.AudioEffect.EXTRA_CONTENT_TYPE, android.media.audiofx.AudioEffect.CONTENT_TYPE_MUSIC),
        )
        crossfader = Crossfader(
            context = this, main = player, scope = scope,
            mediaSourceFactory = {
                androidx.media3.exoplayer.source.DefaultMediaSourceFactory(
                    com.luchangcs.swan.core.playback.pack.RoutingDataSource.Factory(this, decoderPack),
                    NoPictureExtractorsFactory(),
                )
            },
            config = {
                CrossfadeConfig(
                    durationMs = audioSettings.crossfadeSec * 1_000L,
                    keepAlbumsGapless = audioSettings.crossfadeKeepAlbums,
                    allowed = shared.abRepeat.value == null && !pauseAtTransition,
                )
            },
            paramsFor = { item ->
                val info = MediaItems.songId(item)?.let { library.replayGain(it) }
                effects.params.copy(gainDb = eqPreampDb + com.luchangcs.swan.core.playback.audio.ReplayGain.gainDb(audioSettings, info, false))
            },
            isSameAlbumInOrder = { a, b ->
                val album = a.mediaMetadata.albumTitle?.toString()
                !shared.shuffled && !album.isNullOrBlank() && album == b.mediaMetadata.albumTitle?.toString() &&
                    (a.mediaMetadata.albumArtist ?: a.mediaMetadata.artist)?.toString() == (b.mediaMetadata.albumArtist ?: b.mediaMetadata.artist)?.toString()
            },
        )
        crossfader.start()
        statsTracker = PlayStatsTracker(player, persistScope, library, stats)
        player.addListener(statsTracker)
        player.addListener(persistListener)
        audioFocus = AudioFocusHandler(this, player) { audioSettings }
        player.addListener(audioFocus)
        headsetResume = HeadsetResume(this, player, scope, settings = { audioSettings }, onDisconnected = audioFocus::cancelResume)
        headsetResume.start()

        val launch = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_PLAYER, true)
        }
        val builder = MediaLibrarySession.Builder(this, FadingPlayer(player), LibraryCallback())
            // Cached: the notification is rebuilt on every metadata change (each lyric line with car lyrics on), which
            // would otherwise re-read and decode the embedded cover every time.
            .setBitmapLoader(androidx.media3.session.CacheBitmapLoader(ArtworkBitmapLoader(this)))
        launch?.let {
            builder.setSessionActivity(PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
        session = builder.build()

        plugins.forEach { it.onServiceStarted(this) }
        updateButtons()
        scope.launch { restoreQueue() }
        scope.launch { savePositionPeriodically() }
        scope.launch { shared.sleepTimer.collect { scheduleSleep(it) } }
        scope.launch { applyAudioSettings() }
        scope.launch { runAbRepeat() }
        scope.launch { trackLongAudio() }
        scope.launch { scanner.removed.collect(::dropRemovedSongs) }
    }

    /**
     * Songs deleted from the device leave the queue right away instead of failing one by one later. The one playing
     * is left alone: its file is usually still open and can finish (or fails and is skipped like any broken file).
     */
    /** Songs whose files went away while they were playing: taken out of the queue once playback moves on. */
    private val goneWhilePlaying = HashSet<Long>()

    private fun dropRemovedSongs(ids: List<Long>) {
        val gone = ids.toHashSet()
        val current = player.currentMediaItemIndex
        for (i in player.mediaItemCount - 1 downTo 0) {
            val id = MediaItems.songId(player.getMediaItemAt(i))
            if (id !in gone) continue
            if (i == current) goneWhilePlaying += id!! else player.removeMediaItem(i)
        }
        if (shared.shuffled) shared.originalOrder = shared.originalOrder.filterNot { it in gone }
    }

    private fun dropFinishedGoneSongs() {
        if (goneWhilePlaying.isEmpty()) return
        val current = player.currentMediaItemIndex
        val currentId = MediaItems.songId(player.currentMediaItem)
        for (i in player.mediaItemCount - 1 downTo 0) {
            if (i != current && MediaItems.songId(player.getMediaItemAt(i)) in goneWhilePlaying) player.removeMediaItem(i)
        }
        goneWhilePlaying.retainAll(setOfNotNull(currentId))
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession = session

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_SKIP_TO) {
            val index = intent.getIntExtra(EXTRA_INDEX, -1)
            scope.launch {
                // Started cold from the widget: wait for the saved queue to come back first.
                restoredSignal.await()
                if (player.mediaItemCount == 0) return@launch
                // The widget's list may be older than the queue: then just resume.
                if (index in 0 until player.mediaItemCount) player.seekTo(index, 0)
                player.prepare()
                player.play()
            }
        }
        if (intent?.action == ACTION_PLUGIN_COMMAND) intent.getStringExtra(EXTRA_COMMAND)?.let(::handleCustomCommand)
        if (intent?.action == ACTION_SKIP_TO || intent?.action == Intent.ACTION_MEDIA_BUTTON) ensureForegroundStarted()
        return super.onStartCommand(intent, flags, startId)
    }

    /**
     * These intents arrive through startForegroundService (widget, tile, media buttons). Media3 only goes to the
     * foreground once something plays; when nothing will (empty library, nothing saved), Android would crash the app
     * for not calling startForeground in time, so do it briefly here and stop again.
     */
    private fun ensureForegroundStarted() {
        scope.launch {
            restoredSignal.await()
            delay(FOREGROUND_GRACE_MS)
            if (foregroundServiceType != 0 || player.playWhenReady && player.mediaItemCount > 0) return@launch
            val nm = getSystemService(android.app.NotificationManager::class.java)
            nm.createNotificationChannel(
                android.app.NotificationChannel(IDLE_CHANNEL, inAppLanguage().getString(R.string.playback_idle_channel), android.app.NotificationManager.IMPORTANCE_MIN),
            )
            val n = androidx.core.app.NotificationCompat.Builder(this@PlaybackService, IDLE_CHANNEL)
                .setSmallIcon(androidx.media3.session.R.drawable.media3_notification_small_icon)
                .setContentTitle(inAppLanguage().getString(R.string.playback_idle_channel))
                .setPriority(androidx.core.app.NotificationCompat.PRIORITY_MIN)
                .build()
            runCatching {
                startForeground(IDLE_NOTIFICATION_ID, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
                stopForeground(STOP_FOREGROUND_REMOVE)
            }
            if (!player.playWhenReady) stopSelf()
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        runBlocking { saveQueue() }
        saveLongAudioPosition()
        sendBroadcast(
            Intent(android.media.audiofx.AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
                .putExtra(android.media.audiofx.AudioEffect.EXTRA_AUDIO_SESSION, player.audioSessionId)
                .putExtra(android.media.audiofx.AudioEffect.EXTRA_PACKAGE_NAME, packageName),
        )
        plugins.forEach { it.onServiceStopped() }
        headsetResume.stop()
        audioFocus.release()
        statsTracker.release()
        restoredSignal.cancel()
        shared.queueRestored.value = false
        crossfader.release()
        decoderPack.release()
        session.release()
        player.release()
        scope.cancel()
        super.onDestroy()
    }

    // ---------- persistence ----------

    private val persistListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // With repeat-one the song "transitions" to itself (REPEAT) and the player never ends.
            if (pauseAtTransition && (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)) stopForSleep()
            updateButtons()
            updateReplayGainSource()
            val id = MediaItems.songId(mediaItem)
            if (shared.abRepeat.value?.songId != id) shared.setAbRepeat(null)
            onLongAudioTransition(id, mediaItem, reason)
            // Removing items from inside the callback would re-enter the player; do it right after.
            if (goneWhilePlaying.isNotEmpty()) scope.launch(Dispatchers.Main) { dropFinishedGoneSongs() }
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            updateReplayGainSource()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            spectrum.playing = isPlaying
            if (!isPlaying) saveLongAudioPosition()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (pauseAtTransition && playbackState == Player.STATE_ENDED) stopForSleep()
            if (playbackState == Player.STATE_READY) consecutiveErrors = 0
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            val title = player.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty()
            val needsPack = generateSequence<Throwable>(error) { it.cause }.any { it is com.luchangcs.swan.core.playback.pack.PackMissingException }
            shared.report(PlaybackIssue(title, if (needsPack) PlaybackIssue.Kind.NEEDS_DECODER_PACK else PlaybackIssue.Kind.FAILED))
            // Skip the broken song, but don't spin through a whole queue of unplayable files.
            // playWhenReady survives the error, so this keeps playing only if the user was playing (not after a restore).
            if (++consecutiveErrors <= MAX_CONSECUTIVE_ERRORS && player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
                player.prepare()
            }
        }

        override fun onEvents(player: Player, events: Player.Events) {
            if (events.contains(Player.EVENT_REPEAT_MODE_CHANGED)) repeatMode.value = player.repeatMode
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
        try {
            val saved = queueStore.load()
            if (player.mediaItemCount == 0 && saved.songIds.isNotEmpty()) {
                val songs = library.songsByIds(saved.songIds)
                // Re-check: a play request (voice search, "open with", widget) may have set a new queue while loading.
                if (songs.isNotEmpty() && player.mediaItemCount == 0) {
                    val (index, position) = restoredIndex(saved, songs)
                    player.setMediaItems(songs.map(MediaItems::fromSong), index, position)
                    player.repeatMode = saved.repeatMode
                    player.playbackParameters = PlaybackParameters(saved.speed, saved.pitch)
                    player.prepare()
                    shared.shuffled = saved.shuffled
                    shared.originalOrder = saved.originalOrder
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("PlaybackService", "restoring the queue failed", e)
        } finally {
            restored = true
            restoredSignal.complete(Unit)
            shared.queueRestored.value = true
        }
    }

    /**
     * Where to resume in a restored queue whose deleted songs were dropped: the saved song if it's still there
     * (with its position), otherwise the song that followed it, from the start.
     */
    private fun restoredIndex(saved: SavedQueue, songs: List<com.luchangcs.swan.core.model.Song>): Pair<Int, Long> {
        val currentId = saved.songIds.getOrNull(saved.index)
        val present = songs.mapTo(HashSet()) { it.id }
        if (currentId != null && currentId in present) {
            // Count surviving entries before it, so duplicates of the same song resolve to the right one.
            val before = saved.songIds.take(saved.index).count { it in present }
            return before.coerceIn(0, songs.lastIndex) to saved.positionMs
        }
        val before = saved.songIds.take(saved.index.coerceAtLeast(0)).count { it in present }
        return before.coerceIn(0, songs.lastIndex) to 0L
    }

    // ---------- audio effects ----------

    private suspend fun applyAudioSettings() {
        kotlinx.coroutines.flow.combine(settings.audio, outputs.output, replayGainSource) { a, out, rg -> Triple(a, out, rg) }
            .collect { (a, out, rg) ->
                audioSettings = a
                val eq = a.profileFor(out.key)
                eqPreampDb = if (eq.enabled) eq.preampDb else 0f
                effects.params = com.luchangcs.swan.core.playback.audio.EffectsParams(
                    eqGainsDb = if (eq.enabled) eq.gainsDb.toFloatArray() else null,
                    gainDb = (if (eq.enabled) eq.preampDb else 0f) + com.luchangcs.swan.core.playback.audio.ReplayGain.gainDb(a, rg.first, rg.second),
                    balance = a.balance,
                    mono = a.mono,
                )
                if (player.skipSilenceEnabled != a.skipSilence) player.skipSilenceEnabled = a.skipSilence
                audioFocus.onSettingsChanged()
            }
    }

    private var replayGainJob: Job? = null

    private fun updateReplayGainSource() {
        replayGainJob?.cancel()
        val id = MediaItems.songId(player.currentMediaItem)
        val neighbours = listOf(player.previousMediaItemIndex, player.nextMediaItemIndex)
            .filter { it != C.INDEX_UNSET }
            .mapNotNull { MediaItems.songId(player.getMediaItemAt(it)) }
        replayGainJob = scope.launch {
            val info = id?.let { library.replayGain(it) }
            val album = info?.albumId
            val sameAlbum = album != null && !shared.shuffled && neighbours.any { library.replayGain(it)?.albumId == album }
            replayGainSource.value = info to sameAlbum
        }
    }

    /** Pause / resume with a short volume ramp (Settings › Audio). */
    private inner class FadingPlayer(private val exo: ExoPlayer) : androidx.media3.common.ForwardingPlayer(exo) {
        private fun fadeMs(): Int = if (audioSettings.fadeOnPause) audioSettings.fadeMs else 0

        // ---- car lyrics: report the current lyric line as the title, "Title · Artist" as the artist ----
        private val listeners = java.util.concurrent.CopyOnWriteArraySet<androidx.media3.common.Player.Listener>()

        init {
            scope.launch {
                titleOverride.title.collect {
                    val metadata = mediaMetadata
                    val events = androidx.media3.common.Player.Events(
                        androidx.media3.common.FlagSet.Builder().add(androidx.media3.common.Player.EVENT_MEDIA_METADATA_CHANGED).build(),
                    )
                    listeners.forEach { l ->
                        l.onMediaMetadataChanged(metadata)
                        l.onEvents(this@FadingPlayer, events)
                    }
                }
            }
        }

        override fun addListener(listener: androidx.media3.common.Player.Listener) {
            listeners += listener
            super.addListener(listener)
        }

        override fun removeListener(listener: androidx.media3.common.Player.Listener) {
            listeners -= listener
            super.removeListener(listener)
        }

        override fun getMediaMetadata(): MediaMetadata {
            val base = super.getMediaMetadata()
            val line = titleOverride.title.value ?: return base
            val song = listOfNotNull(base.title?.toString(), base.artist?.toString()?.takeIf { it.isNotBlank() }).joinToString(" · ")
            return base.buildUpon().setTitle(line).setArtist(song).build()
        }

        /**
         * True while a pause fades out: controllers already see "paused" (the button answers at once) although audio
         * keeps playing for the length of the fade.
         */
        private var fadingOut = false

        override fun getPlayWhenReady(): Boolean = !fadingOut && super.getPlayWhenReady()

        override fun isPlaying(): Boolean = !fadingOut && super.isPlaying()

        private fun setFadingOut(value: Boolean) {
            if (fadingOut == value) return
            fadingOut = value
            val reason = androidx.media3.common.Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST
            val events = androidx.media3.common.Player.Events(
                androidx.media3.common.FlagSet.Builder()
                    .add(androidx.media3.common.Player.EVENT_PLAY_WHEN_READY_CHANGED)
                    .add(androidx.media3.common.Player.EVENT_IS_PLAYING_CHANGED)
                    .build(),
            )
            listeners.forEach { l ->
                l.onPlayWhenReadyChanged(playWhenReady, reason)
                l.onIsPlayingChanged(isPlaying)
                l.onEvents(this, events)
            }
        }

        override fun play() {
            val ms = fadeMs()
            val fadingOut = fadeJob?.isActive == true
            fadeJob?.cancel()
            // Played again mid-fade: the player never actually paused, so tell controllers it's playing again.
            setFadingOut(false)
            if (ms <= 0) {
                exo.volume = 1f
                super.play()
                return
            }
            val from = if (exo.isPlaying || fadingOut) exo.volume else 0f
            exo.volume = from
            super.play()
            fadeJob = scope.launch { ramp(from, 1f, ms) }
        }

        override fun pause() {
            audioFocus.cancelResume()
            val ms = fadeMs()
            fadeJob?.cancel()
            if (ms <= 0 || !exo.isPlaying) {
                super.pause()
                exo.volume = 1f
                setFadingOut(false)
                return
            }
            setFadingOut(true)
            fadeJob = scope.launch {
                ramp(exo.volume, 0f, ms)
                exo.pause()
                exo.volume = 1f
                setFadingOut(false)
            }
        }

        private suspend fun ramp(from: Float, to: Float, ms: Int) {
            val steps = (ms / 15).coerceAtLeast(1)
            for (i in 1..steps) {
                exo.volume = from + (to - from) * i / steps
                delay(ms.toLong() / steps)
            }
        }
    }

    // ---------- A-B repeat ----------

    private suspend fun runAbRepeat() {
        shared.abRepeat.collectLatest { ab ->
            val end = ab?.endMs ?: return@collectLatest
            while (true) {
                if (MediaItems.songId(player.currentMediaItem) != ab.songId) break
                if (player.currentPosition >= end) player.seekTo(ab.startMs)
                delay(30)
            }
        }
    }

    // ---------- long audio memory ----------

    private var longId: Long? = null
    private var longPos = 0L
    private var longDuration = 0L

    private fun durationOf(item: MediaItem?): Long =
        player.duration.takeIf { it > 0 && item == player.currentMediaItem } ?: item?.mediaMetadata?.durationMs ?: 0L

    private fun isLong(durationMs: Long) = audioSettings.resumeLongAudio && durationMs >= audioSettings.longAudioMinutes * 60_000L

    private suspend fun trackLongAudio() {
        while (true) {
            delay(1_000)
            val item = player.currentMediaItem
            val id = MediaItems.songId(item)
            val duration = durationOf(item)
            if (id != null && isLong(duration)) {
                longId = id
                longPos = player.currentPosition
                longDuration = duration
            }
        }
    }

    private fun saveLongAudioPosition() {
        val id = longId ?: return
        val item = player.currentMediaItem
        if (MediaItems.songId(item) == id) longPos = player.currentPosition
        persistLong(id, longPos, longDuration)
    }

    private fun persistLong(id: Long, pos: Long, duration: Long) {
        val keep = pos > 10_000 && pos < duration - 15_000
        persistScope.launch { longPositions.set(id, if (keep) pos else null) }
    }

    private fun onLongAudioTransition(newId: Long?, item: MediaItem?, reason: Int) {
        longId?.let { prev -> if (prev != newId) persistLong(prev, longPos, longDuration) }
        longId = null
        if (newId == null || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT || !isLong(durationOf(item))) return
        scope.launch {
            val saved = longPositions.get(newId) ?: return@launch
            if (saved > 5_000 && MediaItems.songId(player.currentMediaItem) == newId && player.currentPosition < 5_000) player.seekTo(saved)
        }
    }

    // ---------- notification buttons ----------

    private var favoriteJob: Job? = null
    private val repeatMode = kotlinx.coroutines.flow.MutableStateFlow(Player.REPEAT_MODE_OFF)

    private class ButtonState(
        val chosen: List<com.luchangcs.swan.core.data.settings.NotificationButton>,
        val favorite: Boolean,
        val plugins: List<PluginCommand>,
        val shuffled: Boolean,
        val repeat: Int,
    )

    /** The two buttons chosen in settings (favorite, floating lyrics, shuffle…), each showing its current state. */
    private fun updateButtons() {
        favoriteJob?.cancel()
        val id = MediaItems.songId(player.currentMediaItem)
        favoriteJob = scope.launch {
            val favorite = if (id != null) library.isFavorite(id) else kotlinx.coroutines.flow.flowOf(false)
            val pluginButtons = if (plugins.isEmpty()) kotlinx.coroutines.flow.flowOf(emptyList())
            else kotlinx.coroutines.flow.combine(plugins.map { it.commandsFlow() }) { lists -> lists.flatMap { it } }
            val chosen = settings.audio.map { it.notificationButtons }.distinctUntilChanged()
            kotlinx.coroutines.flow.combine(chosen, favorite, pluginButtons, shared.shuffledState, repeatMode) { c, f, p, s, r -> ButtonState(c, f, p, s, r) }
                .collect { s -> session.setMediaButtonPreferences(s.chosen.mapNotNull { button(it, s) }) }
        }
    }

    private fun button(kind: com.luchangcs.swan.core.data.settings.NotificationButton, s: ButtonState): androidx.media3.session.CommandButton? {
        val text = inAppLanguage()
        // Overflow slot: a ±10 s icon would otherwise take the place of previous / next (also on the lock screen and in cars).
        fun make(icon: Int, label: Int, action: String) = androidx.media3.session.CommandButton.Builder(icon)
            .setDisplayName(text.getString(label))
            .setSessionCommand(androidx.media3.session.SessionCommand(action, Bundle.EMPTY))
            .setSlots(androidx.media3.session.CommandButton.SLOT_OVERFLOW)
            .build()
        return when (kind) {
            com.luchangcs.swan.core.data.settings.NotificationButton.NONE -> null
            com.luchangcs.swan.core.data.settings.NotificationButton.FAVORITE ->
                make(
                    if (s.favorite) androidx.media3.session.CommandButton.ICON_HEART_FILLED else androidx.media3.session.CommandButton.ICON_HEART_UNFILLED,
                    if (s.favorite) R.string.playback_unfavorite else R.string.playback_favorite, ACTION_FAVORITE,
                )
            com.luchangcs.swan.core.data.settings.NotificationButton.DESKTOP_LYRICS -> s.plugins.firstOrNull { it.action == PluginCommand.DESKTOP_LYRICS }?.let { c ->
                androidx.media3.session.CommandButton.Builder(androidx.media3.session.CommandButton.ICON_UNDEFINED)
                    .setCustomIconResId(c.icon)
                    .setDisplayName(text.getString(c.label))
                    .setSessionCommand(androidx.media3.session.SessionCommand(c.action, Bundle.EMPTY))
                    .setSlots(androidx.media3.session.CommandButton.SLOT_OVERFLOW)
                    .build()
            }
            com.luchangcs.swan.core.data.settings.NotificationButton.SHUFFLE -> make(
                if (s.shuffled) androidx.media3.session.CommandButton.ICON_SHUFFLE_ON else androidx.media3.session.CommandButton.ICON_SHUFFLE_OFF,
                if (s.shuffled) R.string.playback_shuffle_on else R.string.playback_shuffle_off, ACTION_SHUFFLE,
            )
            com.luchangcs.swan.core.data.settings.NotificationButton.REPEAT -> when (s.repeat) {
                Player.REPEAT_MODE_ALL -> make(androidx.media3.session.CommandButton.ICON_REPEAT_ALL, R.string.playback_repeat_all, ACTION_REPEAT)
                Player.REPEAT_MODE_ONE -> make(androidx.media3.session.CommandButton.ICON_REPEAT_ONE, R.string.playback_repeat_one, ACTION_REPEAT)
                else -> make(androidx.media3.session.CommandButton.ICON_REPEAT_OFF, R.string.playback_repeat_off, ACTION_REPEAT)
            }
            com.luchangcs.swan.core.data.settings.NotificationButton.REWIND_10 -> make(androidx.media3.session.CommandButton.ICON_SKIP_BACK_10, R.string.playback_rewind_10, ACTION_REWIND)
            com.luchangcs.swan.core.data.settings.NotificationButton.FORWARD_10 -> make(androidx.media3.session.CommandButton.ICON_SKIP_FORWARD_10, R.string.playback_forward_10, ACTION_FORWARD)
        }
    }

    private fun handleCustomCommand(action: String) {
        when (action) {
            ACTION_FAVORITE -> {
                val id = MediaItems.songId(player.currentMediaItem) ?: return
                scope.launch { library.setFavorite(id, !library.isFavorite(id).first()) }
            }
            ACTION_SHUFFLE -> controller.get().setShuffle(!shared.shuffled)
            ACTION_REPEAT -> player.repeatMode = when (player.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
            ACTION_REWIND -> player.seekTo((player.currentPosition - SEEK_STEP_MS).coerceAtLeast(0))
            ACTION_FORWARD -> {
                val duration = player.duration
                // Past the end the song is over anyway: go to the next one, as the player would.
                if (duration > 0 && player.currentPosition + SEEK_STEP_MS >= duration) player.seekToNextMediaItem()
                else player.seekTo(player.currentPosition + SEEK_STEP_MS)
            }
            // Not only notification buttons: other notifications (status bar lyrics) send commands here too.
            else -> plugins.any { it.onCommand(this, action) }
        }
    }

    // ---------- sleep timer ----------

    private fun stopForSleep() {
        pauseAtTransition = false
        audioFocus.cancelResume()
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
            // Short steps against the wall clock: a single long delay doesn't advance while the phone sleeps.
            while (System.currentTimeMillis() < timer.endsAt - fadeMs) delay((timer.endsAt - fadeMs - System.currentTimeMillis()).coerceIn(1, 5_000))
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
            audioFocus.cancelResume()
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
                .apply { listOf(ACTION_SHUFFLE, ACTION_REPEAT, ACTION_REWIND, ACTION_FORWARD).forEach { add(androidx.media3.session.SessionCommand(it, Bundle.EMPTY)) } }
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
        ): ListenableFuture<LibraryResult<MediaItem>> {
            // Lists by default; the albums tab asks for a grid of covers itself.
            val extras = Bundle().apply {
                putInt(androidx.media3.session.MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, androidx.media3.session.MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
                putInt(androidx.media3.session.MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, androidx.media3.session.MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
            }
            return com.google.common.util.concurrent.Futures.immediateFuture(LibraryResult.ofItem(folder(ROOT, "Swan"), LibraryParams.Builder().setExtras(extras).build()))
        }

        override fun onGetItem(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String): ListenableFuture<LibraryResult<MediaItem>> =
            scope.future {
                val song = browsedSongId(mediaId)?.let { library.songsByIds(listOf(it)).firstOrNull() }
                if (song != null) LibraryResult.ofItem(MediaItems.fromSong(song), null) else LibraryResult.ofError(androidx.media3.session.SessionError.ERROR_BAD_VALUE)
            }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            val text = inAppLanguage()
            val items: List<MediaItem> = when {
                // Up to four tabs in the car: playlists first (favorites, recently played, your own), then the library.
                parentId == ROOT -> listOf(
                    folder(PLAYLISTS, text.getString(R.string.playback_browse_playlists)),
                    folder(ALBUMS, text.getString(R.string.playback_browse_albums), childStyle = androidx.media3.session.MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM),
                    folder(ARTISTS, text.getString(R.string.playback_browse_artists)),
                    folder(SONGS, text.getString(R.string.playback_browse_songs)),
                )
                parentId == PLAYLISTS -> buildList {
                    add(folder(FAVORITES, text.getString(R.string.playback_browse_favorites), playable = true))
                    add(folder(RECENT, text.getString(R.string.playback_browse_recent), playable = true))
                    playlistRepository.playlists().first().forEach { p ->
                        add(folder("$PLAYLIST_PREFIX${p.id}", p.name, text.resources.getQuantityString(R.plurals.playback_browse_song_count, p.songCount, p.songCount), MediaItems.playlistArtworkUri(p.id), playable = true))
                    }
                }
                parentId == ALBUMS -> library.albums().first().map { a ->
                    folder("$ALBUM_PREFIX${a.id}", a.title, a.artist, a.cover?.takeIf { !it.isImage }?.let { MediaItems.artworkUri(it.songId, it.path, it.uri) }, playable = true)
                }
                parentId == ARTISTS -> library.artists().first().map { a ->
                    folder("$ARTIST_PREFIX${a.id}", a.name, text.resources.getQuantityString(R.plurals.playback_browse_song_count, a.songCount, a.songCount), a.cover?.takeIf { !it.isImage }?.let { MediaItems.artworkUri(it.songId, it.path, it.uri) }, playable = true)
                }
                else -> browseSongs(parentId).map { browseItem(parentId, it) }
            }
            val from = (page * pageSize).coerceAtMost(items.size)
            val to = (from + pageSize).coerceAtMost(items.size)
            LibraryResult.ofItemList(ImmutableList.copyOf(items.subList(from, to)), params)
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> = scope.future {
            session.notifySearchResultChanged(browser, query, library.bestMatch(query, shuffleAll = false).size, params)
            LibraryResult.ofVoid()
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            val items = library.bestMatch(query, shuffleAll = false).map { browseItem("$SEARCH_PREFIX$query", it) }
            val from = (page * pageSize).coerceAtMost(items.size)
            LibraryResult.ofItemList(ImmutableList.copyOf(items.subList(from, (from + pageSize).coerceAtMost(items.size))), params)
        }

        /**
         * Controllers such as Android Auto send media IDs only; resolve them to playable items.
         * Voice requests ("play Jay Chou on Swan") arrive as a single item with only a search query.
         */
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = scope.future {
            val voice = mediaItems.singleOrNull()?.takeIf { it.mediaId.isEmpty() && it.localConfiguration == null }?.requestMetadata?.searchQuery
            if (voice != null) return@future library.bestMatch(voice, shuffleAll = true).map(MediaItems::fromSong).toMutableList()
            // A playlist / album / artist tapped as a whole ("play" on a folder) plays all of it.
            mediaItems.singleOrNull()?.mediaId?.takeIf { it.isPlayableFolder() }?.let { folderId ->
                return@future browseSongs(folderId).map(MediaItems::fromSong).toMutableList()
            }
            val missing = mediaItems.filter { it.localConfiguration == null }.mapNotNull { browsedSongId(it.mediaId) }
            val resolved: Map<Long, Song> = if (missing.isEmpty()) emptyMap() else library.songsByIds(missing).associateBy { it.id }
            mediaItems.map { item ->
                if (item.localConfiguration != null) item else browsedSongId(item.mediaId)?.let { resolved[it] }?.let(MediaItems::fromSong) ?: item
            }.toMutableList()
        }

        /**
         * A song tapped in a car's list plays that list from the song on (an album, a playlist, all songs, search
         * results), as tapping a song in Swan does, instead of only that one song.
         */
        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val single = mediaItems.singleOrNull()
            val parent = single?.mediaId?.substringBeforeLast('/', "").orEmpty()
            if (single == null || parent.isEmpty() || single.localConfiguration != null) {
                return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
            }
            return scope.future {
                val songs = browseSongs(parent)
                val id = browsedSongId(single.mediaId)
                val index = songs.indexOfFirst { it.id == id }
                if (index < 0) {
                    val song = id?.let { library.songsByIds(listOf(it)).firstOrNull() }
                    MediaSession.MediaItemsWithStartPosition(listOfNotNull(song?.let(MediaItems::fromSong)), 0, 0)
                } else {
                    MediaSession.MediaItemsWithStartPosition(songs.map(MediaItems::fromSong), index, if (startPositionMs == androidx.media3.common.C.TIME_UNSET) 0 else startPositionMs)
                }
            }
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            // The service restores the saved queue (with repeat mode, speed, shuffle order) as it starts; reuse that.
            restoredSignal.await()
            val items = (0 until player.mediaItemCount).map { player.getMediaItemAt(it) }
            MediaSession.MediaItemsWithStartPosition(items, player.currentMediaItemIndex.coerceAtLeast(0), player.currentPosition.coerceAtLeast(0))
        }
    }

    private fun folder(
        id: String,
        title: String,
        subtitle: String? = null,
        artwork: android.net.Uri? = null,
        playable: Boolean = false,
        childStyle: Int? = null,
    ): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(title).setSubtitle(subtitle).setArtworkUri(artwork).setIsBrowsable(true).setIsPlayable(playable)
                .setMediaType(
                    when {
                        id.startsWith(ALBUM_PREFIX) -> MediaMetadata.MEDIA_TYPE_ALBUM
                        id.startsWith(ARTIST_PREFIX) -> MediaMetadata.MEDIA_TYPE_ARTIST
                        id.startsWith(PLAYLIST_PREFIX) || id == FAVORITES || id == RECENT -> MediaMetadata.MEDIA_TYPE_PLAYLIST
                        else -> MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
                    },
                )
                .setExtras(Bundle().apply { childStyle?.let { putInt(androidx.media3.session.MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, it) } })
                .build(),
        )
        .build()

    /** The songs listed under a browsing folder (also what plays when one of them is tapped). */
    private suspend fun browseSongs(parentId: String): List<Song> = when {
        parentId == SONGS -> library.songs().first().map { it.song }
        parentId == FAVORITES -> library.favorites().first()
        parentId == RECENT -> library.recentlyPlayed(100).first()
        parentId.startsWith(ALBUM_PREFIX) -> parentId.removePrefix(ALBUM_PREFIX).toLongOrNull()?.let { library.albumSongs(it).first() }.orEmpty()
        parentId.startsWith(ARTIST_PREFIX) -> parentId.removePrefix(ARTIST_PREFIX).toLongOrNull()?.let { library.artistSongs(it, ArtistRole.ARTIST).first() }.orEmpty()
        parentId.startsWith(PLAYLIST_PREFIX) -> parentId.removePrefix(PLAYLIST_PREFIX).toLongOrNull()?.let { id -> playlistRepository.songs(id).first().map { it.song } }.orEmpty()
        parentId.startsWith(SEARCH_PREFIX) -> library.bestMatch(parentId.removePrefix(SEARCH_PREFIX), shuffleAll = false)
        else -> emptyList()
    }

    /** A song in a browsing list: its id carries the list ("album:12/345"), so tapping it can play the whole list. */
    private fun browseItem(parentId: String, song: Song): MediaItem = MediaItems.fromSong(song).buildUpon().setMediaId("$parentId/${song.id}").build()

    private fun browsedSongId(mediaId: String): Long? = mediaId.substringAfterLast('/').toLongOrNull()

    // A song inside a list ("album:12/345") isn't the list itself.
    private fun String.isPlayableFolder(): Boolean =
        '/' !in this && (this == FAVORITES || this == RECENT || startsWith(ALBUM_PREFIX) || startsWith(ARTIST_PREFIX) || startsWith(PLAYLIST_PREFIX))

    companion object {
        const val EXTRA_OPEN_PLAYER = "com.luchangcs.swan.OPEN_PLAYER"
        const val ACTION_FAVORITE = "swan.FAVORITE"
        private const val ACTION_SHUFFLE = "swan.SHUFFLE"
        private const val ACTION_REPEAT = "swan.REPEAT"
        private const val ACTION_REWIND = "swan.REWIND"
        private const val ACTION_FORWARD = "swan.FORWARD"
        private const val SEEK_STEP_MS = 10_000L
        /** Start intent from a plugin's own notification action: runs [EXTRA_COMMAND] like a notification button. */
        const val ACTION_PLUGIN_COMMAND = "swan.PLUGIN_COMMAND"
        const val EXTRA_COMMAND = "command"

        /** Start intent (widget "up next"): play the queue item at [EXTRA_INDEX]. */
        const val ACTION_SKIP_TO = "com.luchangcs.swan.SKIP_TO"
        const val EXTRA_INDEX = "index"
        private const val ROOT = "root"
        private const val SONGS = "songs"
        private const val ALBUMS = "albums"
        private const val ARTISTS = "artists"
        private const val ALBUM_PREFIX = "album:"
        private const val ARTIST_PREFIX = "artist:"
        private const val PLAYLISTS = "playlists"
        private const val FAVORITES = "favorites"
        private const val RECENT = "recent"
        private const val PLAYLIST_PREFIX = "playlist:"
        private const val SEARCH_PREFIX = "search:"
        private const val FADE_MS = 15_000L
        private const val MAX_CONSECUTIVE_ERRORS = 5
        private const val FOREGROUND_GRACE_MS = 1_500L
        private const val IDLE_CHANNEL = "swan_idle"
        private const val IDLE_NOTIFICATION_ID = 7341
    }
}
