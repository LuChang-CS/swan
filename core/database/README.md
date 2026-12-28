# core:database

The Room database (`SwanDatabase`). Library tables (`songs`, `albums`, `artists`, `genres` and their join tables)
are rebuilt by the scanner; user data (`favorites`, `playlists`, `playlist_entries`, `play_events`, `song_stats`,
`lyrics_settings`) is kept across rescans and moved files. `lyrics_index` backs full-text lyrics search.

DAOs: `LibraryDao` (library lists and lookups), `PlaylistDao`, `UserDataDao`; `Rows.kt` has the query result types.
