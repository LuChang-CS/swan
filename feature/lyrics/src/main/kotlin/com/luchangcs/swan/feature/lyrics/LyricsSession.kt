package com.luchangcs.swan.feature.lyrics

import com.luchangcs.swan.core.data.repository.LyricsRepository
import com.luchangcs.swan.core.metadata.lyrics.Lyrics
import com.luchangcs.swan.core.metadata.lyrics.LyricsLine
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.playback.PlayerController
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Snapshot of "what lyric is being sung right now", shared by desktop and status bar lyrics. */
data class LyricsFrame(
    val song: Song?,
    val lyrics: Lyrics?,
    val index: Int,
    val positionMs: Long,
    val isPlaying: Boolean,
) {
    val line: LyricsLine? get() = lyrics?.lines?.getOrNull(index)
    val next: LyricsLine? get() = lyrics?.lines?.getOrNull(index + 1)

    /** 0..1 progress through the current line (word timing aware). */
    val lineProgress: Float
        get() {
            val l = line ?: return 0f
            if (l.words.isNotEmpty()) {
                val total = l.text.length.coerceAtLeast(1)
                var done = l.text.length - l.words.sumOf { it.text.length }
                for (w in l.words) {
                    val end = w.endMs ?: (w.startMs + 400)
                    when {
                        positionMs >= end -> done += w.text.length
                        positionMs > w.startMs -> {
                            done += (w.text.length * (positionMs - w.startMs).toFloat() / (end - w.startMs)).toInt()
                            return done.toFloat() / total
                        }
                        else -> return done.toFloat() / total
                    }
                }
                return done.toFloat() / total
            }
            val end = l.endMs ?: return 1f
            return ((positionMs - l.startMs).toFloat() / (end - l.startMs).coerceAtLeast(1)).coerceIn(0f, 1f)
        }
}

@Singleton
class LyricsSession @Inject constructor(
    private val player: PlayerController,
    private val repository: LyricsRepository,
) {
    private val lyrics: Flow<Pair<Song?, Lyrics?>> = player.state.map { it.current }
        .distinctUntilChanged { a, b -> a?.id == b?.id && a?.path == b?.path }
        .flatMapLatest { song ->
            if (song == null || song.path.isEmpty()) {
                flowOf<Pair<Song?, Lyrics?>>(song to null)
            } else {
                combine(repository.observe(song), repository.offset(song.id)) { l, off -> Pair<Song?, Lyrics?>(song, l?.lyrics?.shifted(off)?.withoutCredits()) }
            }
        }

    fun frames(intervalMs: Long = 100): Flow<LyricsFrame> =
        combine(lyrics, player.positionUpdates(intervalMs), player.state) { (song, l), pos, state ->
            LyricsFrame(song, l, l?.indexAt(pos) ?: -1, pos, state.isPlaying)
        }
}
