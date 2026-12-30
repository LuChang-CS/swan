# Swan architecture

This is a map of the code for people who want to change it. The app is called Swan (Swan Music Player) in English
and 天歌 (天歌音乐播放器) in Chinese. Each module also has a short `README.md` with its
main files. User-facing behaviour is described in the [README](../README.md).

## Modules

```mermaid
flowchart TD
    app --> feature
    app --> playback
    feature["feature:player / library / home / stats / settings / lyrics / widget"] --> playback["core:playback"]
    feature --> data["core:data"]
    feature --> designsystem["core:designsystem"]
    playback --> data
    playback --> api["extension:api"]
    data --> metadata["core:metadata"]
    data --> database["core:database"]
    data --> i18n["core:i18n"]
    data --> model["core:model"]
    designsystem --> model
    decoder["extension:decoder (separate app)"] --> api
```

| Module | Holds | Android? |
| --- | --- | --- |
| `core:model` | Plain data classes: `Song`, `Album`, `Artist`, `Playlist`, `PlayContext`, `ArtworkRef`… | no |
| `core:i18n` | Sort keys, pinyin / kana / Hangul romanisation, index letters, search matching and highlighting | no |
| `core:metadata` | Tag readers (FLAC, MP3, MP4, Ogg, Opus, WAV, AIFF, APE) and writers (FLAC, MP3), LRC / TTML lyrics, CUE, M3U, artist splitting | no |
| `core:database` | Room database: songs, albums, artists, genres, playlists, play events, favorites, lyrics index | yes |
| `core:data` | Repositories, the library scanner and watcher, settings (DataStore), skins, backup, waveforms, lyrics search | yes |
| `core:playback` | `PlaybackService` (Media3), `PlayerController` (UI side), DSP, ReplayGain, crossfade, spectrum, Android Auto browsing | yes |
| `core:designsystem` | Theme, `Motion` tokens, shared components (lists, fast scroller, collapsing headers, sheets), visualizers, share cards | yes |
| `feature:*` | One module per area of the app; each has its screens and their view models | yes |
| `extension:api` | AIDL contract between Swan and the decoder pack | yes |
| `extension:decoder` | The optional decoder pack app (FFmpeg) for APE, WMA, DSD and others | yes |
| `app` | `MainActivity`, navigation (`SwanApp`), onboarding, Hilt application | yes |

The pure Kotlin modules (`model`, `i18n`, `metadata`) have most of the unit tests: sorting, search, tag parsing and
writing are tested on the JVM without a device. `core:data` keeps Android-free logic (song indexing, CUE matching,
smart playlist rules, skins) in classes that are tested the same way.

## Library: from files to lists

```mermaid
flowchart LR
    ms[MediaStore] --> disc[MediaDiscovery]
    walk["folder walk (all files access)"] --> disc
    disc --> scanner[LibraryScanner]
    scanner -->|TagReader| idx[SongIndexer]
    idx --> db[(Room)]
    watcher[LibraryWatcher] -->|changes| scanner
    db --> repo[LibraryRepository] --> vm[view models] --> ui[screens]
```

- **Discovery** (`core:data/scan/MediaDiscovery`): every audio file MediaStore knows, plus (with all files access)
  formats MediaStore skips and, in the user's own *Music folders*, files it hasn't indexed. Filters: music folders,
  excluded folders, minimum length.
- **Scanning** (`LibraryScanner`): incremental by path, size and date; reads tags with `core:metadata`, splits
  artists, builds sort keys with `core:i18n`, matches CUE sheets, re-links moved files (`Relinker`) so play counts and
  playlists follow them. Bumping `INDEX_VERSION` rebuilds every library once after a change to how songs are indexed.
- **Watching** (`LibraryWatcher`): a MediaStore observer while Swan is in the foreground; coming back from the
  background rescans once if anything changed.
- **Reading** (`LibraryRepository`, `PlaylistRepository`, `StatsRepository`…): Room flows mapped to `core:model`
  types. Screens never touch the database directly.

## Playback

```mermaid
flowchart LR
    ui[screens] --> pc[PlayerController]
    pc <-->|MediaController| svc[PlaybackService]
    svc --> exo[ExoPlayer + effects + spectrum]
    svc --> session[MediaLibrarySession]
    session --> notif[notification / lock screen]
    session --> auto[Android Auto, Bluetooth]
    widget[widget] --> pc
```

- `PlaybackService` owns the ExoPlayer, wrapped in a `ForwardingPlayer` for fades, and the media session. It restores
  the saved queue on start, persists it, runs the sleep timer, A-B repeat, crossfade (`Crossfader`), ReplayGain and
  the effects chain (`audio/EffectsEngine`). Features that live next to playback (desktop / status bar lyrics, the
  widget) plug in through `PlaybackPlugin` without `core:playback` depending on them.
- `PlayerController` is the UI side: a `MediaController` turned into a `StateFlow<PlayerState>` (current song, queue,
  play state…). Swan's shuffle reorders the real queue, so the visible queue is the real play order
  (`SharedPlaybackState`). The queue list is rebuilt only when the playlist changes.
- `BrowseTree` is what Android Auto and other controllers browse (playlists, albums, artists, songs). A song's browse
  id carries its list (`album:12/345`), so tapping it plays the whole list.
- `ArtworkProvider` serves covers to other apps by song id (a content URI in each `MediaItem`); Swan's own loader
  reads the file directly.
- `SpectrumAnalyzer` taps the decoded PCM inside ExoPlayer (no microphone permission). It only runs while a visual is
  on screen and publishes nothing once the visuals are at rest.

## UI

- **Navigation** (`app/ui/SwanApp.kt`): one `NavHost` for the tabs and every page, with the shared page motion from
  `Motion`. Now Playing is an overlay above the `NavHost`, not a destination: it slides up over whatever is open.
  Pages opened from Now Playing (album, artist, settings, tag editor) slide in *above* it while it stays open
  underneath; `playerCovered` (Back belongs to the page) and `belowPage` (what is drawn) track that.
- **Tabs**: switching tabs replaces the tab at the bottom of the back stack and restores that tab's pages and scroll
  position (`navigateTab`); tapping the current tab again returns to its root (`selectTab`). Back on a tab's root
  moves the app to the background with the system animation.
- **Back**: the last registered handler wins. Now Playing's handlers are re-registered (keyed by `playerBackOrder`)
  whenever they must come before a page's. The back button arrives as a predictive back without an edge once held
  briefly; it plays the same slide as the back arrow.
- **State**: each screen has a Hilt view model exposing `StateFlow`s. Settings come from `SettingsRepository.uiState`
  (or `uiLoaded` for the app root), which start from the values already read, so no screen draws a frame with the
  defaults. Cover colors (`rememberCoverColors`) are cached, and the latest is saved for a cold start. They are
  picked by area (`coverColorsOf`): shades of one hue are added up, black, grey and white count for less than colors,
  and small accents never set a backdrop, so a blue cover with a red title stays blue. `backdrop` is the color covering
  most of the cover (Now Playing, the widget), `dominant` its main color (themes), `vibrant` the accent.
- **Design system** (`core:designsystem`): `SwanTheme` (styles, cover-based colors), `Motion` (durations and the page
  easing), `LocalSwanMetrics` (corner radii, shapes), list rows, `FastScroller`, `CollapsingHeaderState` /
  `TabHeader`, `CollectionScaffold`-style headers in `feature:library`, and the visualizers. Visuals ask for frames
  only while something moves (`rememberRunningClock`), so an idle screen draws nothing.

## Conventions

- **Strings**: every user-visible text is a resource in `values/strings.xml` (English) and
  `values-zh-rCN/strings.xml` (Simplified Chinese). Add both.
- **Comments** explain *why* (the problem a line avoids), not what the code says.
- **Settings**: a field in `UiSettings` / `LibrarySettings` / `AudioSettings`, its key in `SettingsRepository`, a row
  in its settings page, and a `SearchEntry` in `SettingsHome` so settings search finds it. A search result opens the
  page and flashes the row: rows built from `SettingsItem` / `SettingsSwitch` / `SettingsBlock` / `SettingsGroup`
  are found by their title (`settingFocus` in `core:designsystem`); give the entry a `key` only when the title on the
  page differs. Pages built as a lazy list also map titles to items in `SettingsFocusScroll`.
- **Names**: user-facing text says "Swan" in English and "天歌" in Chinese (no space next to Chinese text); the long
  names are only the installer label (`app_name`) and store listings.
- **Performance**: read fast-changing state (positions, clocks, spectrum) inside draw lambdas, not in composition;
  don't run frame loops while nothing moves.
- **Commits**: small and verified; the version and changelog (`fastlane/metadata/android/*/changelogs`) change with
  each release ([RELEASING.md](RELEASING.md)).

## Common changes

| To add… | Touch |
| --- | --- |
| A setting | `core:data/settings/Settings.kt` + `SettingsRepository`, the screen in `feature:settings`, `SettingsHome` search entry, strings |
| A visualizer | A composable in `core:designsystem/component` (use `rememberRunningClock` / `rememberVisualState`), a `VisualizerStyle` entry, `VisualizerStage` in `NowPlayingLayouts.kt`, its label |
| A Now Playing button | `NpButton` in `core:data/settings`, `NpAction` in `NowPlayingParts.kt`, its icon and label |
| A tag format | A reader in `core:metadata/tags`, dispatch in `TagReader`, tests with a sample file |
| A page | A route in `Routes` and a `page(...)` entry in `SwanApp`; it gets the shared page motion |

## Building and testing

```bash
./gradlew :app:assembleDebug        # debug build, package com.luchangcs.swan.debug
./gradlew test                      # all unit tests
./gradlew :core:i18n:test           # one module
./gradlew :app:assembleRelease      # release build (signed if keystore.properties is found)
```

`baselineprofile` generates the startup baseline profile on a device or emulator. Publishing a version is described
in [RELEASING.md](RELEASING.md).
