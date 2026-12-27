package com.luchangcs.swan.core.data.scan

import com.luchangcs.swan.core.data.settings.LibrarySettings
import com.luchangcs.swan.core.i18n.SortInfo
import com.luchangcs.swan.core.i18n.SortKeyGenerator
import com.luchangcs.swan.core.i18n.TextKind
import com.luchangcs.swan.core.metadata.artists.ArtistSplitter
import com.luchangcs.swan.core.metadata.tags.AudioMetadata
import java.text.Normalizer
import java.util.Locale

data class DiscoveredFile(
    val path: String,
    val mediaStoreId: Long?,
    val size: Long,
    val modifiedAt: Long,
    val addedAt: Long,
    val durationMs: Long?,
)

data class IndexedName(val name: String, val key: String, val sort: SortInfo)

/** Everything derived from one file's tags, ready to be written to the database. */
data class IndexedSong(
    val file: DiscoveredFile,
    val meta: AudioMetadata,
    val title: String,
    val titleSort: SortInfo,
    val artists: List<IndexedName>,
    val albumArtists: List<IndexedName>,
    val composers: List<IndexedName>,
    val lyricists: List<IndexedName>,
    val album: String?,
    val albumSort: SortInfo?,
    val albumArtistText: String?,
    val albumGroupKey: String?,
    val genres: List<IndexedName>,
    val searchText: String,
) {
    val artistText: String get() = artists.joinToString(" / ") { it.name }
    val folder: String get() = file.path.substringBeforeLast('/', "")
}

/** Pure (Android-free) conversion from tags to indexed data, so it can be unit tested on the JVM. */
class SongIndexer(
    private val keys: SortKeyGenerator,
    settings: LibrarySettings,
) {
    private val splitter = ArtistSplitter(settings.artistSeparators, settings.artistExceptions)
    private val featuredFromTitle = settings.featuredFromTitle

    fun index(file: DiscoveredFile, meta: AudioMetadata): IndexedSong {
        val fileName = file.path.substringAfterLast('/').substringBeforeLast('.')
        val title = meta.title?.takeIf { it.isNotBlank() } ?: fileName

        val artistNames = (splitter.split(meta.artists) + if (featuredFromTitle) splitter.featuredInTitle(title) else emptyList())
            .distinctBy { nameKey(it) }
            .ifEmpty { listOf(UNKNOWN_ARTIST) }
        val artists = names(artistNames, if (artistNames.size == 1) meta.artistSort else null)

        // "Various", "VA", "群星", "原声带"…: placeholders rather than names, all shown as Various Artists (群星).
        val taggedAlbumArtists = splitter.split(meta.albumArtists)
            .let { tagged -> if (tagged.isNotEmpty() && tagged.all(::isVariousArtists)) listOf(VARIOUS_ARTISTS) else tagged }
        val albumArtistNames = taggedAlbumArtists.ifEmpty {
            if (meta.compilation) listOf(VARIOUS_ARTISTS) else artistNames.take(1)
        }
        val albumArtists = names(albumArtistNames, if (albumArtistNames.size == 1) meta.albumArtistSort else null)

        val album = meta.album?.trim()?.takeIf { it.isNotEmpty() }
        val albumArtistText = albumArtists.joinToString(" / ") { it.name }
        val albumSort = album?.let { keys.generate(it, TextKind.TITLE, meta.albumSort) }
        // Album identity: title + album artist. Without an album artist tag the folder stands in for it, so a
        // soundtrack or compilation whose tracks have different artists stays one album (see [albumFolder]).
        val groupKey = album?.let {
            if (taggedAlbumArtists.isNotEmpty() || meta.compilation) nameKey(it) + GROUP_SEPARATOR + nameKey(albumArtistText)
            else nameKey(it) + GROUP_SEPARATOR + FOLDER_GROUP + nameKey(albumFolder(file.path))
        }

        val genres = meta.genres.flatMap { it.split(';', '；') }.map { it.trim() }.filter { it.isNotEmpty() }
            .distinctBy { nameKey(it) }
            .map { IndexedName(it, nameKey(it), keys.generate(it, TextKind.TITLE)) }

        val titleSort = keys.generate(title, TextKind.TITLE, meta.titleSort)
        val search = buildString {
            append(titleSort.searchText(title))
            artists.forEach { append('\u0002').append(it.sort.searchText(it.name)) }
            if (album != null && albumSort != null) append('\u0002').append(albumSort.searchText(album))
        }
        return IndexedSong(
            file = file,
            meta = meta,
            title = title,
            titleSort = titleSort,
            artists = artists,
            albumArtists = albumArtists,
            composers = names(splitter.split(meta.composers), null),
            lyricists = names(splitter.split(meta.lyricists), null),
            album = album,
            albumSort = albumSort,
            albumArtistText = albumArtistText,
            albumGroupKey = groupKey,
            genres = genres,
            searchText = search,
        )
    }

    private fun names(list: List<String>, sortTag: String?): List<IndexedName> =
        list.map { IndexedName(it, nameKey(it), keys.generate(it, TextKind.NAME, sortTag)) }

    companion object {
        const val UNKNOWN_ARTIST = "<unknown>"
        const val VARIOUS_ARTISTS = "Various Artists"
        const val GROUP_SEPARATOR = "\u0001"
        /** Marks an album group keyed by folder (no album artist tag) rather than by album artist. */
        const val FOLDER_GROUP = "dir:"

        private val DISC_FOLDER = Regex("^(cd|disc|disk|碟|光盘)\\s*\\d+$", RegexOption.IGNORE_CASE)

        /** The album's folder: a disc subfolder ("CD1", "Disc 2") counts as its parent, so discs stay one album. */
        fun albumFolder(path: String): String {
            val dir = path.substringBeforeLast('/', "")
            return if (DISC_FOLDER.matches(dir.substringAfterLast('/').trim())) dir.substringBeforeLast('/', "") else dir
        }

        private val VARIOUS_ALIASES = setOf(
            "various artists", "various artist", "various", "va", "v.a.", "v/a", "v.a", "multiple artists", "varios artistas",
            "verschiedene interpreten", "artistes divers", "群星", "华语群星", "多位艺术家", "多位歌手", "合辑", "群星合辑",
            "原声带", "原声", "电视原声带", "电影原声带", "ost", "o.s.t.", "soundtrack", "original soundtrack",
        )

        /** Album artist tags that mean "several artists" (or a soundtrack) rather than naming one. */
        fun isVariousArtists(name: String): Boolean = nameKey(name) in VARIOUS_ALIASES

        /** Identity used to merge spellings: NFKC, collapsed spaces, case-insensitive. */
        fun nameKey(name: String): String =
            Normalizer.normalize(name, Normalizer.Form.NFKC).trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)
    }
}
