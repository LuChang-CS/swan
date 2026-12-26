package com.luchangcs.swan.core.data.scan

import com.luchangcs.swan.core.database.dao.ScanIndexRow

/** Pairs files that disappeared with files that appeared in the same scan, i.e. moved or renamed files. */
object Relinker {
    /**
     * A new file takes over a vanished file's rows when the byte size matches and either the file name matches
     * too or that size is unique among the vanished files. (CUE tracks of one file move together.)
     * @return new path → the old rows it inherits.
     */
    fun match(removed: Map<String, List<ScanIndexRow>>, added: List<DiscoveredFile>): Map<String, List<ScanIndexRow>> {
        if (removed.isEmpty() || added.isEmpty()) return emptyMap()
        val bySize = removed.entries.groupBy { it.value.first().size }
        val taken = HashSet<String>()
        val out = HashMap<String, List<ScanIndexRow>>()
        for (f in added) {
            val sameSize = bySize[f.size] ?: continue
            val candidates = sameSize.filter { it.key !in taken }
            val name = f.path.substringAfterLast('/')
            val pick = candidates.firstOrNull { it.key.substringAfterLast('/') == name }
                ?: candidates.takeIf { sameSize.size == 1 }?.singleOrNull() ?: continue
            taken += pick.key
            out[f.path] = pick.value
        }
        return out
    }
}
