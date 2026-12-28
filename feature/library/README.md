# feature:library

The library and everything opened from it.

- `LibraryScreen.kt` — the tab scaffold (pager, collapsing header, side rail in landscape), list toolbar.
- `LibraryPages.kt` — songs, albums, artists, genres, folders; locating the playing song.
- `DetailScreens.kt` — album / artist / genre / folder pages; `CollectionScaffold.kt` — their collapsing header with
  pinned info and buttons, and the fast scroller (also used by playlists).
- `PlaylistScreens.kt`, `SmartPlaylistEditor.kt`, `SearchScreen.kt`, `TagEditorScreen.kt`, `FolderTree.kt`.
- `Selection.kt` (multi-select), `CollectionActions.kt`, `Sorting.kt`, `PermissionRequest.kt`, `LibraryViewModel.kt`.
