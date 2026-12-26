package com.luchangcs.swan.core.data.playlist

import com.luchangcs.swan.core.metadata.playlist.M3uEntry
import java.text.Normalizer

/**
 * Finds library songs for M3U entries, which often come from another device or a PC:
 * exact path → relative to the playlist's folder → longest matching path suffix → "artist - title" from `#EXTINF`.
 */
internal class PlaylistPathResolver(songs: List<Candidate>) {
    data class Candidate(val id: Long, val path: String, val title: String, val artist: String)

    // Several songs can share a path: the tracks of a CUE sheet.
    private val byPath = songs.groupBy { it.path }
    private val byFileName = songs.groupBy { fileName(it.path) }
    private val byTitle = songs.groupBy { fold(it.title) }

    fun resolve(entry: M3uEntry, baseDir: String?): Long? {
        val location = entry.location
        byPath[location]?.let { return pick(it, entry.title).id }
        if (baseDir != null && !location.startsWith("/") && !Regex("^[A-Za-z]:").containsMatchIn(location)) {
            byPath[normalize("$baseDir/$location")]?.let { return pick(it, entry.title).id }
        }
        val wanted = components(location)
        if (wanted.isNotEmpty()) {
            val candidates = byFileName[wanted.last().lowercase()].orEmpty()
            val bestLength = candidates.maxOfOrNull { suffixLength(components(it.path), wanted) } ?: 0
            val best = candidates.filter { suffixLength(components(it.path), wanted) == bestLength }
            // A bare common name ("01.mp3") in several folders is ambiguous unless a parent folder matches too.
            if (best.isNotEmpty() && (bestLength >= 2 || best.map { it.path }.distinct().size == 1)) return pick(best, entry.title).id
        }
        return entry.title?.let(::byExtInf)
    }

    /** Among songs of one file (CUE tracks), the one named in `#EXTINF`. */
    private fun pick(candidates: List<Candidate>, extInf: String?): Candidate {
        if (candidates.size == 1 || extInf == null) return candidates.first()
        val name = fold(extInf.substringAfter(" - ", extInf))
        return candidates.firstOrNull { fold(it.title) == name } ?: candidates.first()
    }

    private fun byExtInf(title: String): Long? {
        val dash = title.indexOf(" - ")
        val (artist, name) = if (dash > 0) title.substring(0, dash) to title.substring(dash + 3) else null to title
        val candidates = byTitle[fold(name)].orEmpty()
        if (artist == null) return candidates.singleOrNull()?.id
        val a = fold(artist)
        return candidates.firstOrNull { c -> fold(c.artist).split(" / ").any { it == a } || fold(c.artist) == a }?.id
    }

    private fun suffixLength(have: List<String>, wanted: List<String>): Int {
        var n = 0
        while (n < have.size && n < wanted.size && have[have.size - 1 - n].equals(wanted[wanted.size - 1 - n], ignoreCase = true)) n++
        return n
    }

    companion object {
        fun fileName(path: String) = path.substringAfterLast('/').lowercase()

        private fun components(path: String): List<String> =
            path.split('/').filter { it.isNotEmpty() && it != "." && it != ".." && !Regex("^[A-Za-z]:$").matches(it) }

        /** Resolves `.` and `..` segments. */
        fun normalize(path: String): String {
            val out = ArrayDeque<String>()
            for (part in path.split('/')) {
                when (part) {
                    "", "." -> Unit
                    ".." -> out.removeLastOrNull()
                    else -> out.addLast(part)
                }
            }
            return out.joinToString("/", prefix = "/")
        }

        private fun fold(s: String) = Normalizer.normalize(s, Normalizer.Form.NFKC).lowercase().trim()
    }
}
