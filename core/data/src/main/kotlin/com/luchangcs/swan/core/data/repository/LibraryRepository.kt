package com.luchangcs.swan.core.data.repository

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import com.luchangcs.swan.core.data.scan.SongIndexer
import com.luchangcs.swan.core.database.SwanDatabase
import com.luchangcs.swan.core.database.dao.AlbumRow
import com.luchangcs.swan.core.database.dao.ArtistRow
import com.luchangcs.swan.core.database.dao.SongRow
import com.luchangcs.swan.core.database.entity.FavoriteEntity
import com.luchangcs.swan.core.i18n.SearchMatcher
import com.luchangcs.swan.core.i18n.SortInfo
import com.luchangcs.swan.core.model.Album
import com.luchangcs.swan.core.model.AlbumSort
import com.luchangcs.swan.core.model.AlbumSortField
import com.luchangcs.swan.core.model.Artist
import com.luchangcs.swan.core.model.ArtistRole
import com.luchangcs.swan.core.model.ArtistSort
import com.luchangcs.swan.core.model.ArtistSortField
import com.luchangcs.swan.core.model.ArtworkRef
import com.luchangcs.swan.core.model.Folder
import com.luchangcs.swan.core.model.Genre
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.SongSort
import com.luchangcs.swan.core.model.SongSortField
import com.luchangcs.swan.core.model.SortDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.io.File
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

data class ReplayGainInfo(val trackGain: Float?, val trackPeak: Float?, val albumGain: Float?, val albumPeak: Float?, val albumId: Long?)

/** Library rows with the sort-dependent index label for the fast scroller. */
data class SongItem(val song: Song, val playCount: Int, val favorite: Boolean)

data class SearchResults(
    val songs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
) {
    val isEmpty: Boolean get() = songs.isEmpty() && albums.isEmpty() && artists.isEmpty()
}

@Singleton
class LibraryRepository @Inject constructor(
    private val db: SwanDatabase,
    private val artistImages: com.luchangcs.swan.core.data.files.ArtistImages,
) {
    private val dao = db.libraryDao()
    private val userDao = db.userDataDao()

    fun songs(sort: SongSort = SongSort()): Flow<List<SongItem>> =
        dao.observeSongs().map { rows -> sortSongs(rows, sort) }.flowOn(Dispatchers.Default)

    fun albumSongs(albumId: Long): Flow<List<Song>> = dao.observeAlbumSongs(albumId).map { it.map(::toSong) }
    /**
     * Songs of an artist in [role]; when they have none in that role (an album artist like "Various Artists", a
     * composer opened from search or the home row), their songs in any role.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun artistSongs(artistId: Long, role: ArtistRole = ArtistRole.ARTIST): Flow<List<Song>> =
        dao.observeArtistSongs(artistId, role.ordinal)
            .flatMapLatest { rows -> if (rows.isNotEmpty()) kotlinx.coroutines.flow.flowOf(rows) else dao.observeArtistSongsAnyRole(artistId) }
            .map { it.map(::toSong) }
    fun genreSongs(genreId: Long): Flow<List<Song>> = dao.observeGenreSongs(genreId).map { it.map(::toSong) }
    /** Songs of a folder including its subfolders. */
    fun folderSongs(folder: String): Flow<List<Song>> {
        val escaped = folder.trimEnd('/').replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return dao.observeFolderSongs(folder, "$escaped/%").map { it.map(::toSong) }
    }

    /** Songs directly in a folder (not in its subfolders). */
    fun folderSongsDirect(folder: String): Flow<List<Song>> = dao.observeFolderSongsDirect(folder).map { it.map(::toSong) }
    fun artistAlbums(artistId: Long): Flow<List<Album>> = dao.observeArtistAlbums(artistId).map { it.map(::toAlbum) }
    val songCount: Flow<Int> = dao.observeSongCount()

    suspend fun songsByIds(ids: List<Long>): List<Song> {
        val byId = ids.chunked(900).flatMap { dao.songsByIds(it) }.associateBy { it.id }
        return ids.mapNotNull { byId[it]?.let(::toSong) }
    }

    suspend fun songByPath(path: String): Song? = dao.songByPath(path)?.let(::toSong)

    suspend fun replayGain(songId: Long): ReplayGainInfo? =
        dao.songEntity(songId)?.let { ReplayGainInfo(it.trackGain, it.trackPeak, it.albumGain, it.albumPeak, it.albumId) }

    fun albums(sort: AlbumSort = AlbumSort()): Flow<List<Album>> = dao.observeAlbums().map { rows ->
        val sorted = when (sort.field) {
            AlbumSortField.TITLE -> rows.sortedBy { it.sortKey }
            AlbumSortField.ARTIST -> rows.sortedWith(compareBy({ it.artistKey }, { it.sortKey }))
            AlbumSortField.YEAR -> rows.sortedWith(compareBy(nullsLast()) { it.year })
            AlbumSortField.SONG_COUNT -> rows.sortedBy { it.songCount }
            AlbumSortField.PLAY_COUNT -> rows.sortedBy { it.playCount ?: 0 }
            AlbumSortField.DATE_ADDED -> rows.sortedBy { it.addedAt }
        }.let { if (sort.direction == SortDirection.DESCENDING) it.reversed() else it }
        sorted.map { r ->
            toAlbum(r).copy(
                sortBucket = when (sort.field) {
                    AlbumSortField.TITLE -> r.bucket
                    AlbumSortField.ARTIST -> bucketOf(r.artistKey)
                    AlbumSortField.YEAR -> r.year?.toString() ?: SortInfo.OTHER_BUCKET
                    else -> ""
                },
            )
        }
    }.flowOn(Dispatchers.Default)

    fun artists(role: ArtistRole = ArtistRole.ARTIST, sort: ArtistSort = ArtistSort()): Flow<List<Artist>> =
        combine(dao.observeArtists(role.ordinal), artistImages.files) { rows, images ->
            val sorted = when (sort.field) {
                ArtistSortField.NAME -> rows.sortedBy { it.sortKey }
                ArtistSortField.SONG_COUNT -> rows.sortedBy { it.songCount }
                ArtistSortField.ALBUM_COUNT -> rows.sortedBy { it.albumCount }
                ArtistSortField.PLAY_COUNT -> rows.sortedBy { it.playCount ?: 0 }
            }.let { if (sort.direction == SortDirection.DESCENDING) it.reversed() else it }
            sorted.map { withImage(toArtist(it), images).copy(sortBucket = if (sort.field == ArtistSortField.NAME) it.bucket else "") }
        }.flowOn(Dispatchers.Default)

    /** An artist's picked picture replaces the song cover shown by default. */
    private fun withImage(a: Artist, images: Map<String, java.io.File>): Artist = artistImages.imageFor(a.name, images)?.let { a.copy(cover = it) } ?: a

    /** The picture the user picked for [name], or null (then a song cover is used). */
    fun artistImage(name: String): Flow<com.luchangcs.swan.core.model.ArtworkRef?> = artistImages.files.map { artistImages.imageFor(name, it) }

    /**
     * The picture shown for an artist, by name, for lists that only know names (statistics): the picked one,
     * else the same song cover the artist list and the artist page use.
     */
    val artistCoverLookup: Flow<(String) -> com.luchangcs.swan.core.model.ArtworkRef?> =
        combine(dao.observeArtists(ArtistRole.ARTIST.ordinal), artistImages.files) { rows, files ->
            val byKey = rows.associateBy({ SongIndexer.nameKey(it.name) }, { toArtist(it).cover })
            val lookup: (String) -> com.luchangcs.swan.core.model.ArtworkRef? = { name -> artistImages.imageFor(name, files) ?: byKey[SongIndexer.nameKey(name)] }
            lookup
        }.flowOn(Dispatchers.Default)

    /** The picture shown for one artist (picked, else the artist list's song cover). */
    fun artistCover(id: Long, role: ArtistRole = ArtistRole.ARTIST): Flow<com.luchangcs.swan.core.model.ArtworkRef?> =
        combine(dao.observeArtists(role.ordinal), artistImages.files) { rows, files ->
            rows.firstOrNull { it.id == id }?.let { withImage(toArtist(it), files).cover }
        }.flowOn(Dispatchers.Default)

    suspend fun setArtistImage(name: String, image: android.net.Uri): Boolean = artistImages.set(name, image)

    suspend fun setArtistImageFrom(name: String, art: com.luchangcs.swan.core.model.ArtworkRef): Boolean = artistImages.setFromArtwork(name, art)

    suspend fun clearArtistImage(name: String) = artistImages.clear(name)

    fun genres(): Flow<List<Genre>> = dao.observeGenres().map { rows ->
        rows.map { Genre(it.id, it.name, it.songCount, cover(it.coverSongId, it.coverPath, it.coverMediaStoreId), it.bucket) }
    }

    fun folders(): Flow<List<Folder>> = dao.observeFolders().map { rows ->
        rows.map { Folder(it.folder, it.folder.substringAfterLast('/').ifEmpty { "/" }, it.songCount, cover(it.coverSongId, it.coverPath, it.coverMediaStoreId)) }
    }

    /** Best match for a free-text request (voice, Android Auto): an exact artist or album, else matching songs; blank shuffles everything. */
    suspend fun bestMatch(query: String, shuffleAll: Boolean): List<Song> {
        val q = query.trim()
        if (q.isEmpty()) return if (shuffleAll) songs().first().map { it.song }.shuffled() else emptyList()
        val r = search(q).first()
        r.artists.firstOrNull { it.name.equals(q, ignoreCase = true) }?.let { return artistSongs(it.id).first() }
        r.albums.firstOrNull { it.title.equals(q, ignoreCase = true) }?.let { return albumSongs(it.id).first() }
        if (r.songs.isNotEmpty()) return r.songs
        r.artists.firstOrNull()?.let { return artistSongs(it.id).first() }
        r.albums.firstOrNull()?.let { return albumSongs(it.id).first() }
        return emptyList()
    }

    fun search(query: String): Flow<SearchResults> {
        val q = SearchMatcher.prepare(query)
        return combine(dao.observeSongs(), dao.observeAlbums(), dao.observeArtists(ArtistRole.ARTIST.ordinal), artistImages.files) { songs, albums, artists, images ->
            if (q.isEmpty) return@combine SearchResults()
            fun score(text: String) = text.split('\u0002').minOf { SearchMatcher.score(it, q) }
            fun matches(text: String) = text.split('\u0002').any { SearchMatcher.matches(it, q) }
            SearchResults(
                songs = songs.filter { matches(it.searchText) }.sortedWith(compareBy({ score(it.searchText) }, { it.titleKey })).take(200).map(::toSong),
                albums = albums.filter { matches(it.searchText) }.sortedWith(compareBy({ score(it.searchText) }, { it.sortKey })).take(50).map(::toAlbum),
                artists = artists.filter { SearchMatcher.matches(it.searchText, q) }.sortedWith(compareBy({ SearchMatcher.score(it.searchText, q) }, { it.sortKey })).take(50).map { withImage(toArtist(it), images) },
            )
        }.flowOn(Dispatchers.Default)
    }

    suspend fun artistIdByName(name: String): Long? = dao.artistByKey(SongIndexer.nameKey(name))?.id

    suspend fun artistName(id: Long): String? = dao.artistName(id)

    suspend fun album(id: Long): Album? = dao.albumRow(id)?.let(::toAlbum)

    fun favorites(): Flow<List<Song>> = dao.observeFavorites().map { it.map(::toSong) }

    fun recentlyAdded(limit: Int = 50): Flow<List<Song>> = dao.observeRecentlyAdded(limit).map { it.map(::toSong) }

    fun mostPlayed(limit: Int = 50): Flow<List<Song>> = dao.observeMostPlayed(limit).map { it.map(::toSong) }

    fun recentlyPlayed(limit: Int = 50): Flow<List<Song>> = dao.observeRecentlyPlayed(limit).map { it.map(::toSong) }

    fun neverPlayed(): Flow<List<Song>> = dao.observeNeverPlayed().map { it.map(::toSong) }

    fun isFavorite(songId: Long): Flow<Boolean> = userDao.observeIsFavorite(songId)

    suspend fun setFavorite(songId: Long, favorite: Boolean) {
        if (favorite) userDao.addFavorite(FavoriteEntity(songId, System.currentTimeMillis())) else userDao.removeFavorite(songId)
    }

    // ---------- mapping ----------

    private fun sortSongs(rows: List<SongRow>, sort: SongSort): List<SongItem> {
        val comparator: Comparator<SongRow> = when (sort.field) {
            SongSortField.TITLE -> compareBy { it.titleKey }
            SongSortField.ARTIST -> compareBy({ it.artistKey }, { it.albumKey }, { it.discNumber }, { it.trackNumber }, { it.titleKey })
            SongSortField.ALBUM -> compareBy({ it.albumKey ?: "\uFFFF" }, { it.discNumber }, { it.trackNumber }, { it.titleKey })
            SongSortField.YEAR -> compareBy<SongRow, Int?>(nullsLast()) { it.year }.thenBy { it.titleKey }
            SongSortField.DURATION -> compareBy { it.durationMs }
            SongSortField.DATE_ADDED -> compareBy { it.addedAt }
            SongSortField.PLAY_COUNT -> compareBy { it.playCount ?: 0 }
            SongSortField.LAST_PLAYED -> compareBy { it.lastPlayedAt ?: 0 }
            SongSortField.TRACK -> compareBy({ it.discNumber }, { it.trackNumber })
        }
        val sorted = rows.sortedWith(comparator).let { if (sort.direction == SortDirection.DESCENDING) it.reversed() else it }
        return sorted.map { r ->
            val bucket = when (sort.field) {
                SongSortField.TITLE -> r.titleBucket
                SongSortField.ARTIST -> bucketOf(r.artistKey)
                SongSortField.ALBUM -> r.albumKey?.let(::bucketOf) ?: SortInfo.OTHER_BUCKET
                SongSortField.YEAR -> r.year?.toString() ?: SortInfo.OTHER_BUCKET
                SongSortField.DATE_ADDED -> Instant.ofEpochMilli(r.addedAt).atZone(ZoneId.systemDefault()).let { "%d-%02d".format(it.year, it.monthValue) }
                else -> ""
            }
            SongItem(toSong(r).copy(sortBucket = bucket), r.playCount ?: 0, r.favorite)
        }
    }

    companion object {
        fun bucketOf(sortKey: String): String {
            val c = sortKey.firstOrNull() ?: return SortInfo.OTHER_BUCKET
            return if (c in 'a'..'z') c.uppercaseChar().toString() else SortInfo.OTHER_BUCKET
        }

        fun uriFor(mediaStoreId: Long?, path: String): String =
            mediaStoreId?.let { ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it).toString() }
                ?: Uri.fromFile(File(path)).toString()

        fun toSong(r: SongRow) = Song(
            id = r.id, path = r.path, uri = uriFor(r.mediaStoreId, r.path), title = r.title,
            artist = r.artistText.replace(SongIndexer.UNKNOWN_ARTIST, "").ifBlank { "" },
            album = r.album, albumId = r.albumId, albumArtist = r.albumArtistText, durationMs = r.durationMs,
            trackNumber = r.trackNumber, discNumber = r.discNumber, year = r.year, genre = r.genreText, format = r.format,
            sampleRate = r.sampleRate, bitDepth = r.bitDepth, bitrate = r.bitrate, lossless = r.lossless, hasArt = r.hasArt,
            addedAt = r.addedAt, folder = r.folder, sortBucket = r.titleBucket, startMs = r.startMs, endMs = r.endMs,
        )

        fun cover(songId: Long?, path: String?, mediaStoreId: Long?): ArtworkRef? =
            if (songId == null || path == null) null else ArtworkRef(songId, path, uriFor(mediaStoreId, path))

        fun toAlbum(r: AlbumRow) = Album(
            r.id, r.title, r.artistText.replace(SongIndexer.UNKNOWN_ARTIST, ""), r.year, r.songCount, r.durationMs,
            cover(r.coverSongId, r.coverPath, r.coverMediaStoreId), r.bucket,
        )

        fun toArtist(r: ArtistRow) = Artist(
            r.id, r.name, r.songCount, r.albumCount, cover(r.coverSongId, r.coverPath, r.coverMediaStoreId), r.bucket,
        )
    }
}
