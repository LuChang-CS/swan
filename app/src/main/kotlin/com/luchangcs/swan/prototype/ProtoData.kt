package com.luchangcs.swan.prototype

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import com.luchangcs.swan.core.i18n.SortInfo
import com.luchangcs.swan.core.data.text.AndroidTransliteration
import com.luchangcs.swan.core.i18n.SortKeyGenerator
import com.luchangcs.swan.core.i18n.TextKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.sin

data class ProtoSong(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val year: Int,
    val path: String,
    val mime: String,
    val sort: SortInfo,
) {
    val uri: Uri get() = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
    val artists: List<String> get() = artist.split(Regex("\\s*[;/、&]\\s*")).filter { it.isNotBlank() }
}

data class LyricLine(val timeMs: Long, val text: String, val translation: String? = null)

object ProtoRepository {
    private val generator by lazy { SortKeyGenerator(AndroidTransliteration()) }

    suspend fun loadSongs(context: Context): List<ProtoSong> = withContext(Dispatchers.IO) {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.YEAR, MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.MIME_TYPE,
        )
        val songs = mutableListOf<ProtoSong>()
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val title = c.getString(1) ?: continue
                songs += ProtoSong(
                    id = c.getLong(0), title = title, artist = c.getString(2) ?: "<unknown>",
                    album = c.getString(3) ?: "", albumId = c.getLong(4), durationMs = c.getLong(5),
                    year = c.getInt(6), path = c.getString(7) ?: "", mime = c.getString(8) ?: "",
                    sort = generator.generate(title, TextKind.TITLE),
                )
            }
        }
        songs.sortedBy { it.sort.key }
    }

    fun sortName(name: String) = generator.generate(name, TextKind.NAME)

    /** Prototype-only LRC reader (the real parser comes in M3). */
    suspend fun loadLyrics(song: ProtoSong): List<LyricLine> = withContext(Dispatchers.IO) {
        val file = File(song.path.substringBeforeLast('.') + ".lrc")
        if (!file.canRead()) return@withContext emptyList()
        val regex = Regex("\\[(\\d+):(\\d+)(?:[.:](\\d+))?]")
        val raw = file.readText().removePrefix("\uFEFF").lines().flatMap { line ->
            val times = regex.findAll(line).toList()
            if (times.isEmpty()) return@flatMap emptyList()
            val text = line.substring(times.last().range.last + 1).trim()
            times.map { m ->
                val (mm, ss, frac) = m.destructured
                val ms = mm.toLong() * 60_000 + ss.toLong() * 1000 + (frac.padEnd(3, '0').take(3).toLongOrNull() ?: 0)
                ms to text
            }
        }.sortedBy { it.first }
        val lines = mutableListOf<LyricLine>()
        raw.forEach { (t, text) ->
            val prev = lines.lastOrNull()
            if (prev != null && prev.timeMs == t && prev.translation == null && text.isNotEmpty()) {
                lines[lines.lastIndex] = prev.copy(translation = text)
            } else if (text.isNotEmpty()) {
                lines += LyricLine(t, text)
            }
        }
        lines
    }

    /** Deterministic pseudo waveform until real PCM analysis exists. */
    fun fakeWaveform(seed: Long, bars: Int = 64): FloatArray {
        val s = abs(seed % 997).toDouble()
        return FloatArray(bars) { i ->
            val env = 0.35 + 0.65 * sin(Math.PI * i / bars)
            val v = 0.5 + 0.3 * sin(i * 0.7 + s) + 0.2 * sin(i * 2.3 + s * 3)
            (env * v).toFloat().coerceIn(0.08f, 1f)
        }
    }
}

object CoverCache {
    private val cache = object : LruCache<Long, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: Long, value: Bitmap) = value.byteCount
    }

    suspend fun load(context: Context, song: ProtoSong, px: Int): Bitmap? = withContext(Dispatchers.IO) {
        val key = song.id * 10 + if (px > 400) 1 else 0
        cache.get(key) ?: (embedded(context, song, px) ?: runCatching {
            context.contentResolver.loadThumbnail(song.uri, Size(px, px), null)
        }.getOrNull())?.also { cache.put(key, it) }
    }
}

private fun embedded(context: Context, song: ProtoSong, px: Int): Bitmap? = runCatching {
    val bytes = android.media.MediaMetadataRetriever().use { mmr ->
        mmr.setDataSource(context, song.uri)
        mmr.embeddedPicture
    } ?: return null
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= px) sample *= 2
    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
}.getOrNull()

@Composable
fun rememberCover(song: ProtoSong?, large: Boolean = false): ImageBitmap? {
    val context = LocalContext.current
    var image by remember(song?.id, large) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(song?.id, large) {
        image = song?.let { CoverCache.load(context, it, if (large) 900 else 220)?.asImageBitmap() }
    }
    return image
}

data class CoverColors(val dominant: Color, val vibrant: Color, val darkMuted: Color)

@Composable
fun rememberCoverColors(song: ProtoSong?): CoverColors? {
    val context = LocalContext.current
    var colors by remember(song?.id) { mutableStateOf<CoverColors?>(null) }
    LaunchedEffect(song?.id) {
        val bmp = song?.let { CoverCache.load(context, it, 220) } ?: return@LaunchedEffect
        colors = withContext(Dispatchers.Default) {
            val p = Palette.from(bmp).generate()
            val dom = Color(p.getDominantColor(0xFF6750F5.toInt()))
            CoverColors(
                dominant = dom,
                vibrant = Color(p.getVibrantColor(p.getLightVibrantColor(dom.toArgbInt()))),
                darkMuted = Color(p.getDarkMutedColor(p.getDarkVibrantColor(0xFF1B1B21.toInt()))),
            )
        }
    }
    return colors
}

private fun Color.toArgbInt(): Int =
    (alpha * 255).toInt() shl 24 or ((red * 255).toInt() shl 16) or ((green * 255).toInt() shl 8) or (blue * 255).toInt()

fun formatDuration(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}
