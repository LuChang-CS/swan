package com.luchangcs.swan.core.metadata.playlist

import com.luchangcs.swan.core.metadata.text.TextDecoding
import java.net.URLDecoder

/** One track of an M3U playlist: where it points to plus the optional `#EXTINF` details. */
data class M3uEntry(val location: String, val durationSec: Int? = null, val title: String? = null)

data class M3uPlaylist(val name: String?, val entries: List<M3uEntry>)

/** Reads and writes M3U / M3U8 playlists, including files written on Windows or by other players. */
object M3u {
    fun parse(bytes: ByteArray): M3uPlaylist = parse(TextDecoding.decodeFile(bytes))

    fun parse(text: String): M3uPlaylist {
        var name: String? = null
        var pendingDuration: Int? = null
        var pendingTitle: String? = null
        val entries = mutableListOf<M3uEntry>()
        for (raw in text.removePrefix("\uFEFF").lineSequence()) {
            val line = raw.trim()
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val body = line.substring(8)
                    val comma = body.indexOf(',')
                    val head = if (comma >= 0) body.substring(0, comma) else body
                    pendingDuration = head.trim().split(' ').firstOrNull()?.toDoubleOrNull()?.toInt()?.takeIf { it >= 0 }
                    pendingTitle = if (comma >= 0) body.substring(comma + 1).trim().ifEmpty { null } else null
                }
                line.startsWith("#PLAYLIST:", ignoreCase = true) -> name = line.substring(10).trim().ifEmpty { null }
                line.startsWith("#") -> Unit
                else -> {
                    entries += M3uEntry(normalizeLocation(line), pendingDuration, pendingTitle)
                    pendingDuration = null
                    pendingTitle = null
                }
            }
        }
        return M3uPlaylist(name, entries)
    }

    fun write(playlist: M3uPlaylist): String = buildString {
        append("#EXTM3U\n")
        playlist.name?.let { append("#PLAYLIST:").append(it.replace('\n', ' ')).append('\n') }
        for (e in playlist.entries) {
            if (e.durationSec != null || e.title != null) {
                append("#EXTINF:").append(e.durationSec ?: -1).append(',').append(e.title.orEmpty().replace('\n', ' ')).append('\n')
            }
            append(e.location).append('\n')
        }
    }

    /** Turns `file://` URLs into paths and Windows separators into `/`. */
    fun normalizeLocation(location: String): String {
        var s = location.trim()
        if (s.startsWith("file:", ignoreCase = true)) {
            s = s.substring(5).replace(Regex("^/{2,}"), "/")
            s = runCatching { URLDecoder.decode(s.replace("+", "%2B"), Charsets.UTF_8) }.getOrDefault(s)
            if (Regex("^/[A-Za-z]:").containsMatchIn(s)) s = s.substring(1)
        }
        return s.replace('\\', '/')
    }
}
