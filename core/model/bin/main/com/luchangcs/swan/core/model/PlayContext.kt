package com.luchangcs.swan.core.model

enum class PlayContextKind { ALBUM, ARTIST, PLAYLIST, GENRE, FOLDER }

/** Where a queue came from: an album, a playlist, … ([key] is an id, or the path for folders). */
data class PlayContext(val kind: PlayContextKind, val key: String) {
    val id: Long get() = key.toLongOrNull() ?: -1

    companion object {
        fun album(id: Long) = PlayContext(PlayContextKind.ALBUM, id.toString())
        fun artist(id: Long) = PlayContext(PlayContextKind.ARTIST, id.toString())
        fun playlist(id: Long) = PlayContext(PlayContextKind.PLAYLIST, id.toString())
        fun genre(id: Long) = PlayContext(PlayContextKind.GENRE, id.toString())
        fun folder(path: String) = PlayContext(PlayContextKind.FOLDER, path)
    }
}

/** A recently played album / playlist / … resolved for display. */
data class RecentPlay(
    val context: PlayContext,
    val title: String,
    /** Artist for albums, song count for the rest. */
    val subtitle: String?,
    val songCount: Int,
    val cover: ArtworkRef?,
    val playedAt: Long,
)
