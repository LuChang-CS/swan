package com.luchangcs.swan.core.database

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val db = "migration-test"
    private val all = arrayOf(SwanDatabase.MIGRATION_1_2, SwanDatabase.MIGRATION_2_3, SwanDatabase.MIGRATION_3_4, SwanDatabase.MIGRATION_4_5)

    @get:Rule val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        SwanDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test fun aFirstVersionLibraryKeepsItsSongsPlaylistsAndFavorites() {
        helper.createDatabase(db, 1).use { v1 ->
            v1.execSQL(
                "INSERT INTO songs (id, path, folder, size, modifiedAt, addedAt, title, titleKey, titleBucket, artistText, artistKey, " +
                    "durationMs, format, lossless, hasArt, hasEmbeddedLyrics, searchText) " +
                    "VALUES (7, '/music/a.flac', '/music', 1, 2, 3, 'A', 'a', 'A', 'X', 'x', 1000, 'flac', 1, 0, 0, 'a x')",
            )
            v1.execSQL("INSERT INTO favorites (songId, addedAt) VALUES (7, 5)")
            v1.execSQL("INSERT INTO playlists (id, name, sortKey, bucket, createdAt, updatedAt) VALUES (1, 'P', 'p', 'P', 1, 1)")
            v1.execSQL("INSERT INTO playlist_entries (playlistId, songId, position) VALUES (1, 7, 0)")
        }
        // Checks every table against the latest exported schema.
        helper.runMigrationsAndValidate(db, 5, true, *all).use { v5 ->
            v5.query("SELECT path, startMs, endMs, hidden FROM songs WHERE id = 7").use { c ->
                assertThat(c.moveToFirst()).isTrue()
                assertThat(c.getString(0)).isEqualTo("/music/a.flac")
                assertThat(c.getLong(1)).isEqualTo(0L)
                assertThat(c.isNull(2)).isTrue()
                assertThat(c.getInt(3)).isEqualTo(0)
            }
            v5.query("SELECT COUNT(*) FROM favorites WHERE songId = 7").use { c -> c.moveToFirst(); assertThat(c.getInt(0)).isEqualTo(1) }
            v5.query("SELECT coverSongId FROM playlists WHERE id = 1").use { c -> c.moveToFirst(); assertThat(c.isNull(0)).isTrue() }
            v5.query("SELECT songId FROM playlist_entries WHERE playlistId = 1").use { c -> c.moveToFirst(); assertThat(c.getLong(0)).isEqualTo(7L) }
        }
    }

    @Test fun cueTracksOfOneFileCanBeStoredAfterMigrating() {
        helper.createDatabase(db, 2).close()
        helper.runMigrationsAndValidate(db, 5, true, *all).use { v5 ->
            for (start in listOf(0, 60_000)) {
                v5.execSQL(
                    "INSERT INTO songs (path, folder, size, modifiedAt, addedAt, title, titleKey, titleBucket, artistText, artistKey, " +
                        "durationMs, format, lossless, hasArt, hasEmbeddedLyrics, searchText, startMs) " +
                        "VALUES ('/music/album.flac', '/music', 1, 2, 3, 'T', 't', 'T', 'X', 'x', 1000, 'flac', 1, 0, 0, 't', $start)",
                )
            }
            v5.query("SELECT COUNT(*) FROM songs").use { c -> c.moveToFirst(); assertThat(c.getInt(0)).isEqualTo(2) }
        }
    }

    @Test fun roomOpensTheMigratedDatabase() {
        helper.createDatabase(db, 1).close()
        val room = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), SwanDatabase::class.java, db)
            .addMigrations(*all)
            .build()
        try {
            room.openHelper.writableDatabase.query("SELECT COUNT(*) FROM lyrics_index").use { c -> assertThat(c.moveToFirst()).isTrue() }
        } finally {
            room.close()
        }
    }
}
