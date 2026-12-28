package com.luchangcs.swan.feature.library

import com.luchangcs.swan.core.model.ArtworkRef
import com.luchangcs.swan.core.model.Folder

/**
 * The library's folders (only folders that directly contain songs are known) arranged as a tree for browsing.
 * Chains of folders that only lead into one other folder ("/storage/emulated/0" → "Music") are skipped over, so the
 * first screen already shows something useful.
 */
class FolderTree(folders: List<Folder>) {
    /** A folder in the tree: [songCount] includes everything below it. */
    data class Node(val path: String, val name: String, val songCount: Int, val folderCount: Int, val cover: ArtworkRef?)

    private val direct: Map<String, Folder> = folders.associateBy { it.path.trimEnd('/') }

    /** Child folder paths of every known folder or ancestor. */
    private val children = HashMap<String, MutableSet<String>>()

    /** The deepest folder that contains everything (where browsing starts). */
    val root: String

    init {
        for (path in direct.keys) {
            var child = path
            var parent = parentOf(child)
            while (parent != null) {
                if (!children.getOrPut(parent) { linkedSetOf() }.add(child)) break
                child = parent
                parent = parentOf(child)
            }
        }
        // With a single folder the page starts one level up, so the Folders tab still shows that folder instead of
        // jumping straight into its songs.
        root = commonAncestor(direct.keys).let { if (direct.size == 1) it else skipChain(it) }
    }

    /** Folder directly at [path] (its own songs), if any. */
    fun folder(path: String): Folder? = direct[path]

    /** Subfolders of [path], each advanced past folders that only contain one subfolder. */
    fun children(path: String): List<Node> = children[path].orEmpty()
        .map { skipChain(it, stopAtVolume = true) }
        .map { p -> Node(p, displayName(p), countSongs(p), countFolders(p), coverOf(p)) }
        .sortedBy { it.name.lowercase() }

    /** Folders from [root] down to [path], for the breadcrumb. */
    fun trail(path: String): List<String> {
        if (!path.startsWith(root)) return listOf(root)
        val out = mutableListOf<String>()
        var p: String? = path
        while (p != null && p.length >= root.length) {
            out += p
            if (p == root) break
            p = parentOf(p)
        }
        return out.reversed()
    }

    fun parent(path: String): String? = if (path == root) null else parentOf(path)?.let { if (it.length < root.length) root else it }

    fun contains(path: String): Boolean = path == root || direct.containsKey(path) || children.containsKey(path)

    /** @param stopAtVolume keep storage volumes ("phone", a memory card) as their own entries. */
    private fun skipChain(start: String, stopAtVolume: Boolean = false): String {
        var p = start
        while (direct[p] == null && !(stopAtVolume && isVolume(p))) {
            val only = children[p]?.singleOrNull() ?: break
            p = only
        }
        return p
    }

    private fun countSongs(path: String): Int = (direct[path]?.songCount ?: 0) + children[path].orEmpty().sumOf { countSongs(it) }

    private fun countFolders(path: String): Int = children[path].orEmpty().sumOf { 1 + countFolders(it) }

    private fun coverOf(path: String): ArtworkRef? = direct[path]?.cover ?: children[path].orEmpty().firstNotNullOfOrNull { coverOf(it) }

    companion object {
        fun isVolume(path: String): Boolean = path == "/storage/emulated/0" || Regex("^/storage/[^/]+$").matches(path) && path != "/storage/emulated"

        fun parentOf(path: String): String? = path.substringBeforeLast('/', "").takeIf { it.isNotEmpty() }

        fun commonAncestor(paths: Collection<String>): String {
            if (paths.isEmpty()) return "/"
            val split = paths.map { it.trim('/').split('/') }
            var n = 0
            while (split.all { it.size > n } && split.all { it[n] == split[0][n] }) n++
            // A single folder: start at its parent so it shows up as an entry.
            if (paths.size == 1 && n > 0) n--
            return "/" + split[0].take(n).joinToString("/")
        }

        /** Storage volume roots get readable names; other folders show their own name. */
        fun displayName(path: String): String = when {
            path == "/storage/emulated/0" -> INTERNAL
            Regex("^/storage/[^/]+$").matches(path) && path != "/storage/emulated" -> path.substringAfterLast('/')
            else -> path.substringAfterLast('/').ifEmpty { "/" }
        }

        /** Placeholder replaced by a localized label in the UI. */
        const val INTERNAL = "\u0000internal"
    }
}
