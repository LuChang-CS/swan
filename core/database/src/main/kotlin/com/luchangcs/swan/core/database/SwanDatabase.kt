package com.luchangcs.swan.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.luchangcs.swan.core.database.dao.LibraryDao
import com.luchangcs.swan.core.database.dao.PlaylistDao
import com.luchangcs.swan.core.database.dao.UserDataDao
import com.luchangcs.swan.core.database.entity.AlbumArtistEntity
import com.luchangcs.swan.core.database.entity.AlbumEntity
import com.luchangcs.swan.core.database.entity.ArtistEntity
import com.luchangcs.swan.core.database.entity.FavoriteEntity
import com.luchangcs.swan.core.database.entity.GenreEntity
import com.luchangcs.swan.core.database.entity.LyricsIndexEntity
import com.luchangcs.swan.core.database.entity.LyricsSettingsEntity
import com.luchangcs.swan.core.database.entity.PlayEventEntity
import com.luchangcs.swan.core.database.entity.PlaylistEntity
import com.luchangcs.swan.core.database.entity.PlaylistEntryEntity
import com.luchangcs.swan.core.database.entity.SongArtistEntity
import com.luchangcs.swan.core.database.entity.SongEntity
import com.luchangcs.swan.core.database.entity.SongGenreEntity
import com.luchangcs.swan.core.database.entity.SongStatsEntity

@Database(
    entities = [
        SongEntity::class, ArtistEntity::class, SongArtistEntity::class, AlbumEntity::class, AlbumArtistEntity::class,
        GenreEntity::class, SongGenreEntity::class, FavoriteEntity::class, PlaylistEntity::class, PlaylistEntryEntity::class,
        PlayEventEntity::class, SongStatsEntity::class, LyricsSettingsEntity::class, LyricsIndexEntity::class,
    ],
    version = 5,
    exportSchema = true,
)
abstract class SwanDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun userDataDao(): UserDataDao
    abstract fun playlistDao(): PlaylistDao

    companion object {
        const val NAME = "swan.db"

        /** v2: custom playlist covers. */
        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE playlists ADD COLUMN coverSongId INTEGER")
                db.execSQL("ALTER TABLE playlists ADD COLUMN coverFile TEXT")
            }
        }

        /** v3: CUE tracks — several songs can share one file, told apart by their start time. */
        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE songs ADD COLUMN startMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE songs ADD COLUMN endMs INTEGER")
                db.execSQL("ALTER TABLE songs ADD COLUMN cue TEXT")
                db.execSQL("DROP INDEX IF EXISTS index_songs_path")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_songs_path_startMs ON songs (path, startMs)")
            }
        }

        /** v4: lyrics full-text search index. */
        val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `lyrics_index` (`songId` INTEGER NOT NULL, `text` TEXT NOT NULL, `stamp` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`songId`), FOREIGN KEY(`songId`) REFERENCES `songs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
            }
        }

        /** v5: hidden songs stay in the library (with their user data) instead of being removed. */
        val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE songs ADD COLUMN hidden INTEGER NOT NULL DEFAULT 0")
            }
        }
    }
}
