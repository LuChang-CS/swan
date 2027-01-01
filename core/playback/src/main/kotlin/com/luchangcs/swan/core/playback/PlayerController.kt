package com.luchangcs.swan.core.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.webkit.MimeTypeMap
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.Util
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.luchangcs.swan.core.data.repository.LibraryRepository
import com.luchangcs.swan.core.data.settings.SettingsRepository
import com.luchangcs.swan.core.data.settings.TapToPlay
import com.luchangcs.swan.core.metadata.artists.ArtistSplitter
import com.luchangcs.swan.core.metadata.io.FileChannelSource
import com.luchangcs.swan.core.metadata.tags.AudioFormat
import com.luchangcs.swan.core.metadata.tags.TagReader
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.playback.pack.DecoderPack
import com.luchangcs.swan.decoder.api.DecoderContract
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileInputStream
import javax.inject.Inject
import javax.inject.Singleton

enum class RepeatMode { OFF, ALL, ONE }

data class QueueEntry(val index: Int, val songId: Long, val song: Song?)

data class PlayerState(
    val current: Song? = null,
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val durationMs: Long = 0,
    val shuffled: Boolean = false,
    val repeat: RepeatMode = RepeatMode.OFF,
    val queue: List<QueueEntry> = emptyList(),
    val speed: Float = 1f,
    val pitch: Float = 1f,
    val connected: Boolean = false,
)

/**
 * UI-side entry point to playback. Wraps a [MediaController] connected to [PlaybackService] and exposes
 * Compose-friendly state. Shuffle reorders the real queue (BlackPlayer style) instead of using a hidden order.
 */
@Singleton
class PlayerController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val library: LibraryRepository,
    private val shared: SharedPlaybackState,
    private val settings: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val connectMutex = Mutex()
    private var controller: MediaController? = null
    private val songCache = HashMap<Long, Song>()
    private val requested = HashSet<Long>()

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()
    val sleepTimer: StateFlow<SleepTimer?> = shared.sleepTimer

    /** Now Playing is on screen (set by the app), so floating lyrics needn't repeat what it shows. */
    val playerScreenVisible = MutableStateFlow(false)
    val issues: SharedFlow<PlaybackIssue> = shared.issues

    /** Current position, emitted every [intervalMs] while connected. */
    fun positionUpdates(intervalMs: Long = 250): Flow<Long> = flow {
        while (true) {
            emit(controller?.currentPosition ?: 0L)
            delay(intervalMs)
        }
    }

    val currentPosition: Long get() = controller?.currentPosition ?: 0L

    fun connect() {
        scope.launch { ensureController() }
    }

    private suspend fun ensureController(): MediaController = connectMutex.withLock {
        controller?.let { return it }
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val c = MediaController.Builder(context, token).buildAsync().await()
        c.addListener(listener)
        controller = c
        refresh()
        c
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refresh(queueChanged = events.contains(Player.EVENT_TIMELINE_CHANGED))
    }

    /** The queue as last built: most events (play / pause, the next song) leave it as it is. */
    private var queue: List<QueueEntry> = emptyList()

    private fun refresh(queueChanged: Boolean = true) {
        val c = controller ?: return
        if (queueChanged || queue.size != c.mediaItemCount) {
            queue = (0 until c.mediaItemCount).map { i ->
                val item = c.getMediaItemAt(i)
                val id = MediaItems.songId(item) ?: -1
                QueueEntry(i, id, songCache[id] ?: songFromItem(id, item))
            }
            val missing = queue.filter { songCache[it.songId] == null && requested.add(it.songId) }.map { it.songId }
            if (missing.isNotEmpty()) scope.launch { cache(library.songsByIds(missing)); refresh() }
        }
        val entries = queue
        val index = c.currentMediaItemIndex
        val currentId = MediaItems.songId(c.currentMediaItem)
        _state.value = PlayerState(
            current = currentId?.let { songCache[it] } ?: entries.getOrNull(index)?.song,
            currentIndex = index,
            isPlaying = shownPlaying(c),
            isBuffering = c.playbackState == Player.STATE_BUFFERING,
            durationMs = c.duration.takeIf { it > 0 } ?: entries.getOrNull(index)?.song?.durationMs ?: 0,
            shuffled = shared.shuffled,
            repeat = when (c.repeatMode) {
                Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                else -> RepeatMode.OFF
            },
            queue = entries,
            speed = c.playbackParameters.speed,
            pitch = c.playbackParameters.pitch,
            connected = true,
        )
    }

    /** What the user asked for and hasn't been confirmed by the player yet (play / pause just tapped). */
    private var expectedPlaying: Boolean? = null
    private var expectedUntil = 0L

    /**
     * Whether controls show "pause". Follows the intent to play rather than audio coming out, so the button doesn't
     * flicker while the next song or a seek target buffers, and answers a tap at once even though the pause fade or
     * the service is still catching up.
     */
    private fun shownPlaying(c: Player): Boolean {
        val actual = !Util.shouldShowPlayButton(c)
        val expected = expectedPlaying ?: return actual
        if (expected == actual || SystemClock.elapsedRealtime() > expectedUntil) {
            expectedPlaying = null
            return actual
        }
        return expected
    }

    private fun expectPlaying(play: Boolean) {
        expectedPlaying = play
        expectedUntil = SystemClock.elapsedRealtime() + EXPECT_MS
        _state.value = _state.value.copy(isPlaying = play)
        // Falls back to the real state if the player never confirms (e.g. playback failed).
        scope.launch {
            delay(EXPECT_MS + 50)
            refresh(queueChanged = false)
        }
    }

    /** Minimal Song built from MediaItem metadata until the full row is loaded from the database. */
    // Until the library has been read (a cold start): enough from the session to show the song and its cover. The path
    // and URI travel in the metadata, so the cover is the same picture as once the full song is known.
    private fun songFromItem(id: Long, item: MediaItem): Song? {
        val m = item.mediaMetadata
        val extras = m.extras
        val path = extras?.getString(MediaItems.EXTRA_PATH).orEmpty()
        // The artwork URI carries the song's own URI (what is played may be a decoder stream instead).
        val uri = m.artworkUri?.getQueryParameter("uri") ?: item.localConfiguration?.uri?.toString().orEmpty()
        // A CUE track is a slice of the file: without it, lyrics and the waveform would be the whole file's.
        val clip = item.clippingConfiguration
        return Song(
            id = id, path = path, uri = uri, title = m.title?.toString().orEmpty(),
            artist = m.artist?.toString().orEmpty(), album = m.albumTitle?.toString(), albumId = null,
            albumArtist = m.albumArtist?.toString(), durationMs = m.durationMs ?: 0, trackNumber = m.trackNumber,
            discNumber = m.discNumber, year = m.releaseYear, genre = m.genre?.toString(),
            format = extras?.getString(MediaItems.EXTRA_FORMAT).orEmpty(),
            sampleRate = extras?.getInt(MediaItems.EXTRA_SAMPLE_RATE)?.takeIf { it > 0 },
            bitDepth = extras?.getInt(MediaItems.EXTRA_BIT_DEPTH)?.takeIf { it > 0 },
            bitrate = extras?.getInt(MediaItems.EXTRA_BITRATE)?.takeIf { it > 0 },
            lossless = extras?.getBoolean(MediaItems.EXTRA_LOSSLESS) ?: false,
            hasArt = true, addedAt = 0, folder = "", sortBucket = "",
            startMs = clip.startPositionMs,
            endMs = clip.endPositionMs.takeIf { it != C.TIME_END_OF_SOURCE },
        )
    }

    private fun cache(songs: List<Song>) = songs.forEach { songCache[it.id] = it }

    /**
     * Reloads [ids] after their tags were edited, so Now Playing, the queue, the notification and the car show the new
     * title, artist and cover. Replacing an item with the same file keeps it playing.
     */
    fun songsChanged(ids: Collection<Long>) = scope.launch {
        val songs = library.songsByIds(ids.toList()).associateBy { it.id }
        cache(songs.values.toList())
        val c = controller
        if (c != null) {
            for (i in 0 until c.mediaItemCount) {
                val id = MediaItems.songId(c.getMediaItemAt(i)) ?: continue
                songs[id]?.let { c.replaceMediaItem(i, MediaItems.fromSong(it)) }
            }
        }
        refresh()
    }

    // ---------- commands ----------

    fun play(songs: List<Song>, startIndex: Int = 0, shuffle: Boolean = false) = command { c -> playNow(c, songs, startIndex, shuffle) }

    /**
     * A song tapped in a list, handled as the user chose in Settings (play the list / only the song / insert it).
     * The shuffle mode stays as it is. When this replaces a queue the user had edited, [onReplaced] can bring it back.
     */
    fun playTapped(songs: List<Song>, index: Int, onReplaced: (QueueUndo) -> Unit = {}) = command { c ->
        if (index !in songs.indices) return@command
        val song = songs[index]
        val behavior = settings.ui.first().tapToPlay
        if (behavior == TapToPlay.INSERT && c.mediaItemCount > 0) {
            cache(listOf(song))
            val at = c.currentMediaItemIndex + 1
            c.addMediaItem(at, MediaItems.fromSong(song))
            if (shared.shuffled) shared.originalOrder = shared.originalOrder + song.id
            shared.queueEdited = true
            c.seekTo(at, 0)
            c.prepare()
            c.play()
            return@command
        }
        val undo = if (shared.queueEdited && c.mediaItemCount > 0) snapshot(c) else null
        if (behavior == TapToPlay.SONG) {
            // One song has nothing to shuffle, but the mode stays on for what is played next.
            val shuffled = shared.shuffled
            playNow(c, listOf(song), 0, false)
            if (shuffled) {
                shared.shuffled = true
                shared.originalOrder = listOf(song.id)
                refresh()
            }
        } else {
            playNow(c, songs, index, shuffle = shared.shuffled && songs.size > 1)
        }
        undo?.let(onReplaced)
    }

    /** The queue as it is now, to put back with [QueueUndo.undo]. */
    private fun snapshot(c: MediaController): QueueUndo {
        val items = (0 until c.mediaItemCount).map(c::getMediaItemAt)
        val index = c.currentMediaItemIndex
        val position = c.currentPosition
        val shuffled = shared.shuffled
        val order = shared.originalOrder
        return QueueUndo {
            command { c2 ->
                shared.shuffled = shuffled
                shared.originalOrder = order
                shared.queueEdited = true
                c2.setMediaItems(items, index.coerceIn(0, (items.size - 1).coerceAtLeast(0)), position)
                c2.prepare()
                c2.play()
                refresh()
            }
        }
    }

    private suspend fun playNow(c: MediaController, songs: List<Song>, startIndex: Int, shuffle: Boolean) {
        if (songs.isEmpty()) return
        shared.queueEdited = false
        cache(songs)
        var list = songs
        var start = startIndex.coerceIn(0, songs.lastIndex)
        if (shuffle) {
            val first = if (startIndex in songs.indices) songs[startIndex] else songs.random()
            list = listOf(first) + (songs - first).shuffled()
            start = 0
            shared.originalOrder = songs.map { it.id }
            shared.shuffled = true
        } else {
            shared.shuffled = false
            shared.originalOrder = emptyList()
        }
        c.setMediaItems(list.map(MediaItems::fromSong), start, 0)
        c.prepare()
        c.play()
        refresh()
    }

    fun shuffleAll(songs: List<Song>) = play(songs, startIndex = -1, shuffle = true)

    /**
     * Plays a file that is not in the library (e.g. opened from a browser's downloads before Swan has scanned it).
     * [fileName] (with its extension) and [mimeType] tell formats that only the decoder pack can play, which go
     * through it like library songs do.
     */
    fun playUri(uri: String, fileName: String, mimeType: String? = null) = command { c ->
        shared.shuffled = false
        val name = fileName.substringAfterLast('/')
        val extension = name.substringAfterLast('.', "").lowercase().ifEmpty { mimeType?.let(::extensionForMime).orEmpty() }
        val viaPack = extension in DecoderContract.PACK_EXTENSIONS
        val metadata = withContext(Dispatchers.IO) { externalMetadata(uri, name, extension) }
        val item = MediaItem.Builder()
            .setMediaId("uri:$uri")
            .setUri(if (viaPack) DecoderPack.wrap(uri) else Uri.parse(uri))
            .setMediaMetadata(metadata)
            .build()
        c.setMediaItem(item)
        c.prepare()
        c.play()
    }

    /**
     * What a file that isn't in the library yet shows: its own tags (title, artists split as in the library, album,
     * audio details) read the same way the library reads them, and its embedded cover. The player can't supply them
     * itself for formats played through the decoder pack, and doesn't hand them to Swan's own screens for the others.
     */
    private suspend fun externalMetadata(uri: String, name: String, extension: String): MediaMetadata {
        val meta = runCatching {
            val u = Uri.parse(uri)
            if (u.scheme == "file") {
                TagReader.read(File(u.path.orEmpty()))
            } else {
                context.contentResolver.openFileDescriptor(u, "r")?.use { pfd ->
                    FileInputStream(pfd.fileDescriptor).use {
                        TagReader.read(FileChannelSource(it.channel) {}, extensionHint = extension)
                    }
                }
            }
        }.getOrNull()
        val library = settings.library.first()
        val splitter = ArtistSplitter(library.artistSeparators, library.artistExceptions)
        val audio = meta?.audio
        return MediaMetadata.Builder()
            .setTitle(meta?.title?.takeIf { it.isNotBlank() } ?: name.substringBeforeLast('.').ifBlank { name })
            .setArtist(meta?.let { splitter.split(it.artists).joinToString(" / ") }?.ifEmpty { null })
            .setAlbumTitle(meta?.album?.trim()?.ifEmpty { null })
            .setAlbumArtist(meta?.let { splitter.split(it.albumArtists).joinToString(" / ") }?.ifEmpty { null })
            .setTrackNumber(meta?.trackNumber)
            .setDiscNumber(meta?.discNumber)
            .setReleaseYear(meta?.year)
            .setGenre(meta?.genres?.firstOrNull())
            .setDurationMs(audio?.durationMs?.takeIf { it > 0 })
            // Carries the file's own URI for its cover (what is played may be a decoder stream instead).
            .setArtworkUri(MediaItems.artworkUri(-1, "", uri))
            .setExtras(
                Bundle().apply {
                    audio?.format?.takeIf { it != AudioFormat.UNKNOWN }?.let { putString(MediaItems.EXTRA_FORMAT, it.label) }
                        ?: extension.takeIf { it.isNotEmpty() }?.let { putString(MediaItems.EXTRA_FORMAT, it.uppercase()) }
                    audio?.sampleRate?.let { putInt(MediaItems.EXTRA_SAMPLE_RATE, it) }
                    audio?.bitDepth?.let { putInt(MediaItems.EXTRA_BIT_DEPTH, it) }
                    audio?.bitrate?.let { putInt(MediaItems.EXTRA_BITRATE, it) }
                    audio?.let { putBoolean(MediaItems.EXTRA_LOSSLESS, it.lossless) }
                },
            )
            .build()
    }

    private fun extensionForMime(mime: String): String? =
        MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: PACK_MIME_TYPES[mime.lowercase()]

    fun playNext(songs: List<Song>) = command { c ->
        if (songs.isEmpty()) return@command
        cache(songs)
        if (c.mediaItemCount == 0) return@command playNow(c, songs, 0, false)
        c.addMediaItems(c.currentMediaItemIndex + 1, songs.map(MediaItems::fromSong))
        if (shared.shuffled) shared.originalOrder = shared.originalOrder + songs.map { it.id }
        shared.queueEdited = true
    }

    fun addToQueue(songs: List<Song>) = command { c ->
        if (songs.isEmpty()) return@command
        cache(songs)
        if (c.mediaItemCount == 0) return@command playNow(c, songs, 0, false)
        c.addMediaItems(songs.map(MediaItems::fromSong))
        if (shared.shuffled) shared.originalOrder = shared.originalOrder + songs.map { it.id }
        shared.queueEdited = true
    }

    fun moveQueueItem(from: Int, to: Int) = command { c ->
        if (from != to) c.moveMediaItem(from, to)
        shared.queueEdited = true
    }

    /** Takes every queue entry of a song out of the queue (its file was deleted). */
    fun removeSong(songId: Long) = command { c ->
        for (i in c.mediaItemCount - 1 downTo 0) if (MediaItems.songId(c.getMediaItemAt(i)) == songId) c.removeMediaItem(i)
        if (shared.shuffled) shared.originalOrder = shared.originalOrder - songId
    }

    /** Removes one queue entry; [onDone] receives a way to put it back. */
    fun removeQueueItem(index: Int, onDone: (QueueUndo) -> Unit = {}) = command { c ->
        if (index !in 0 until c.mediaItemCount) return@command
        val item = c.getMediaItemAt(index)
        val id = MediaItems.songId(item)
        val orderPos = if (shared.shuffled && id != null) shared.originalOrder.indexOf(id) else -1
        c.removeMediaItem(index)
        shared.queueEdited = true
        if (orderPos >= 0) shared.originalOrder = shared.originalOrder.toMutableList().apply { removeAt(orderPos) }
        onDone(
            QueueUndo {
                command { c2 ->
                    c2.addMediaItem(index.coerceAtMost(c2.mediaItemCount), item)
                    if (orderPos >= 0 && shared.shuffled) {
                        shared.originalOrder = shared.originalOrder.toMutableList().apply { add(orderPos.coerceAtMost(size), id!!) }
                    }
                }
            },
        )
    }

    /** Leaves only the playing song in the queue; [onDone] receives a way to bring the others back. */
    fun clearQueueExceptCurrent(onDone: (QueueUndo) -> Unit = {}) = command { c ->
        val idx = c.currentMediaItemIndex
        if (idx < 0) return@command
        val current = c.getMediaItemAt(idx).mediaId
        val before = (0 until idx).map(c::getMediaItemAt)
        val after = (idx + 1 until c.mediaItemCount).map(c::getMediaItemAt)
        if (before.isEmpty() && after.isEmpty()) return@command
        if (after.isNotEmpty()) c.removeMediaItems(idx + 1, c.mediaItemCount)
        if (before.isNotEmpty()) c.removeMediaItems(0, idx)
        onDone(
            QueueUndo {
                command { c2 ->
                    // Only while that song is still queued (a new queue started meanwhile is left alone).
                    val at = (0 until c2.mediaItemCount).firstOrNull { c2.getMediaItemAt(it).mediaId == current } ?: return@command
                    if (after.isNotEmpty()) c2.addMediaItems(at + 1, after)
                    if (before.isNotEmpty()) c2.addMediaItems(0, before)
                }
            },
        )
    }

    fun skipTo(index: Int) = transport { c ->
        if (index !in 0 until c.mediaItemCount) return@transport
        c.seekTo(index, 0)
        c.play()
    }

    fun togglePlay() {
        val play = !_state.value.isPlaying
        expectPlaying(play)
        transport { c ->
            if (!play) c.pause() else {
                if (c.playbackState == Player.STATE_ENDED) c.seekTo(0, 0)
                if (c.playbackState == Player.STATE_IDLE) c.prepare()
                c.play()
            }
        }
    }

    fun pause() {
        expectPlaying(false)
        transport { it.pause() }
    }

    fun next() = transport { it.seekToNextMediaItem() }

    /** Restarts the song when more than 3 s were played, otherwise goes to the previous one. */
    fun previous() = transport { it.seekToPrevious() }

    /** Goes to the previous song however much of this one was played (nothing at the start of the queue). */
    fun previousSong() = transport { it.seekToPreviousMediaItem() }

    fun seekTo(positionMs: Long) = command { it.seekTo(positionMs) }

    fun cycleRepeat() = command { c ->
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun setShuffle(enabled: Boolean) = command { c ->
        if (enabled == shared.shuffled || c.mediaItemCount < 2) {
            shared.shuffled = enabled && c.mediaItemCount >= 2
            refresh()
            return@command
        }
        val items = (0 until c.mediaItemCount).map(c::getMediaItemAt)
        val ids = items.mapNotNull { MediaItems.songId(it) }
        val current = c.currentMediaItemIndex
        if (enabled) {
            shared.originalOrder = ids
            // Keep the current song playing at the top and shuffle the rest after it.
            val rest = (items.indices - current).shuffled()
            arrange(c, listOf(current) + rest)
        } else {
            val original = shared.originalOrder.filter { it in ids }
            val extra = ids.filter { it !in original }
            val target = original + extra
            // Map target ids to current indices, consuming duplicates in order.
            val used = BooleanArray(ids.size)
            // An id listed more often than it is queued (queue edited meanwhile) is skipped, not a crash.
            val mapped = target.mapNotNull { id -> ids.indices.firstOrNull { !used[it] && ids[it] == id }?.also { used[it] = true } }
            val order = mapped + ids.indices.filter { !used[it] }
            arrange(c, order)
        }
        shared.shuffled = enabled
        refresh()
    }

    /**
     * Puts the queue in [order] (current indices in their new order) while the current song keeps playing: the songs
     * before and after it are replaced in one go each. Moving them one by one took seconds on long queues, since every
     * move is a round trip to the service and a queue update.
     */
    private fun arrange(c: MediaController, order: List<Int>) {
        val current = c.currentMediaItemIndex
        val items = (0 until c.mediaItemCount).map(c::getMediaItemAt)
        val at = order.indexOf(current)
        if (current < 0 || at < 0 || order.size != items.size) return
        val before = order.subList(0, at).map(items::get)
        val after = order.subList(at + 1, order.size).map(items::get)
        if (current + 1 < items.size) c.replaceMediaItems(current + 1, items.size, after) else if (after.isNotEmpty()) c.addMediaItems(after)
        if (current > 0) c.replaceMediaItems(0, current, before) else if (before.isNotEmpty()) c.addMediaItems(0, before)
    }

    fun setPlaybackParameters(speed: Float, pitch: Float) = command { it.playbackParameters = PlaybackParameters(speed, pitch) }

    val abRepeat: StateFlow<AbRepeat?> = shared.abRepeat

    /** Player audio session, for system / third-party equalizers. */
    val audioSessionId: Int get() = shared.audioSessionId

    /** Cycles A-B repeat: set A at the current position → set B → off. */
    fun cycleAbRepeat() {
        val id = _state.value.current?.id ?: return
        val pos = currentPosition
        val ab = shared.abRepeat.value
        shared.setAbRepeat(
            when {
                ab == null || ab.songId != id -> AbRepeat(id, pos, null)
                ab.endMs == null && pos > ab.startMs + 500 -> ab.copy(endMs = pos)
                ab.endMs == null -> AbRepeat(id, pos, null)
                else -> null
            },
        )
        if (shared.abRepeat.value?.endMs != null) seekTo(ab!!.startMs)
    }

    fun clearAbRepeat() = shared.setAbRepeat(null)

    fun setSleepTimer(minutes: Int?, finishCurrentSong: Boolean = false) {
        shared.setSleepTimer(minutes?.let { SleepTimer(System.currentTimeMillis() + it * 60_000L, finishCurrentSong) })
    }

    private fun command(block: suspend (MediaController) -> Unit) {
        scope.launch { block(ensureController()) }
    }

    /**
     * Commands on the existing queue: when the tap started the service (widget, tile, app just launched) they wait
     * until the saved queue is back, otherwise "next" would act on an empty player.
     */
    private fun transport(block: suspend (MediaController) -> Unit) {
        scope.launch {
            val c = ensureController()
            withTimeoutOrNull(RESTORE_WAIT_MS) { shared.queueRestored.first { it } }
            block(c)
        }
    }

    private companion object {
        const val EXPECT_MS = 1_500L
        /** MIME types some apps give the decoder pack's formats, which Android's own table doesn't know. */
        val PACK_MIME_TYPES = mapOf(
            "audio/ape" to "ape", "audio/x-ape" to "ape", "audio/x-monkeys-audio" to "ape",
            "audio/x-ms-wma" to "wma", "audio/wma" to "wma",
            "audio/wavpack" to "wv", "audio/x-wavpack" to "wv",
            "audio/dsf" to "dsf", "audio/x-dsf" to "dsf", "audio/dff" to "dff", "audio/x-dff" to "dff",
            "audio/x-tak" to "tak", "audio/x-tta" to "tta", "audio/x-musepack" to "mpc",
            "audio/aiff" to "aiff", "audio/x-aiff" to "aiff",
        )
        const val RESTORE_WAIT_MS = 3_000L
    }
}

/** Reverts a queue edit (offered as "Undo" right after it). */
fun interface QueueUndo {
    fun undo()
}
