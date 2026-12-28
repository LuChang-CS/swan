# core:data

Everything between the database / files and the screens.

- `scan/` — `MediaDiscovery` (what files exist), `LibraryScanner` (incremental scan, `INDEX_VERSION`),
  `SongIndexer` (tags → rows, JVM-testable), `CueMatcher`, `Relinker` (moved files), `LibraryWatcher`
  (MediaStore changes while in use), `StorageAccess`, `AudioProber` (decoder pack durations).
- `repository/` — `LibraryRepository` (lists, search, artwork lookups), `StatsRepository` + Wrapped / achievements,
  `LyricsRepository` (embedded, .lrc / .ttml, edited), `LyricsSearch`, `WaveformRepository`.
- `playlist/` — playlists, smart playlist rules and their evaluation, M3U path matching.
- `settings/` — `SettingsRepository` (DataStore): `UiSettings`, `LibrarySettings`, `AudioSettings`. Use
  `uiState(scope)` in view models; it starts from the values already loaded.
- `skin/` — built-in and imported skins. `backup/` — backup / restore, crash log. `tags/` — tag editing.
- `files/`, `artwork/`, `text/`, `history/`, `di/`.
