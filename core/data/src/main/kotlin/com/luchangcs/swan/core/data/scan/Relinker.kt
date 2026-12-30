package com.luchangcs.swan.core.data.scan

import com.luchangcs.swan.core.database.dao.ScanIndexRow
import kotlin.math.abs
import kotlin.math.max

/** Pairs files that disappeared with files that appeared in the same scan, i.e. moved or renamed files. */
object Relinker {
    /**
     * A new file takes over a vanished file's rows (and with them its favorites, playlist places and statistics) when
     * the byte size matches and either:
     * - the file name matches too (a moved file), or
     * - nothing else could be meant (a renamed file): the size is unique among both the vanished and the new files,
     *   the type is the same, and the lengths agree. Two different songs can have the same size (WAV or DSD files of
     *   the same length are common), so a size alone never moves a song's history to another song.
     *
     * [removed] must only hold files that are really gone, not ones on a card that is not plugged in or invisible
     * without file access: those come back, and must keep their rows. (CUE tracks of one file move together.)
     * @return new path → the old rows it inherits.
     */
    fun match(removed: Map<String, List<ScanIndexRow>>, added: List<DiscoveredFile>): Map<String, List<ScanIndexRow>> {
        if (removed.isEmpty() || added.isEmpty()) return emptyMap()
        val bySize = removed.entries.groupBy { it.value.first().size }
        val addedPerSize = added.groupingBy { it.size }.eachCount()
        val taken = HashSet<String>()
        val out = HashMap<String, List<ScanIndexRow>>()
        // Moved files first, so a renamed-file guess can't take a row that a file of the same name is waiting for.
        for (f in added) {
            val name = f.path.substringAfterLast('/')
            val pick = bySize[f.size]?.firstOrNull { it.key !in taken && it.key.substringAfterLast('/') == name } ?: continue
            taken += pick.key
            out[f.path] = pick.value
        }
        for (f in added) {
            if (f.path in out || addedPerSize[f.size] != 1) continue
            val (oldPath, rows) = bySize[f.size]?.singleOrNull()?.takeIf { it.key !in taken } ?: continue
            if (!oldPath.substringAfterLast('.').equals(f.path.substringAfterLast('.'), ignoreCase = true)) continue
            if (!sameLength(rows, f.durationMs)) continue
            taken += oldPath
            out[f.path] = rows
        }
        return out
    }

    /** The old file's length (the end of its last CUE track) and the new file's agree; unknown on either side: no. */
    private fun sameLength(rows: List<ScanIndexRow>, durationMs: Long?): Boolean {
        val now = durationMs?.takeIf { it > 0 } ?: return false
        val before = rows.maxOf { it.startMs + it.durationMs }.takeIf { it > 0 } ?: return false
        // MediaStore and the tag reader estimate some lengths (VBR MP3) a little differently.
        return abs(now - before) <= max(LENGTH_TOLERANCE_MS, before / 50)
    }

    private const val LENGTH_TOLERANCE_MS = 2_000L
}
