<p align="center"><img src="docs/icon.svg" width="112" alt="Swan icon"></p>

<h1 align="center">Swan</h1>

<p align="center"><b>English</b> | <a href="README.zh-CN.md">简体中文</a></p>

<p align="center">A beautiful, privacy-first <b>local music player for Android</b>, built with Kotlin, Jetpack Compose and Media3.<br>
No ads, no tracking, no network, no Google Play Services.</p>

![Swan screenshots](docs/screenshots/banner-en.jpg)

## Highlights

**Library**
- **First-class Chinese support**: pinyin sorting that interleaves with Latin titles (阿杜 sits next to Adele), a fast scroller with
  an A–Z bubble and index bar, and search by full pinyin or initials (`zjl` → 周杰伦) that highlights what matched.
  Characters with the same sound follow their tones (风 before 凤); Japanese kana and Korean titles go under `#`.
  Sorting is pluggable for more languages.
- **Multiple artists**: multi-value tags, configurable separators with exceptions (e.g. `AC/DC`), `feat.` detection from titles.
- Songs, albums, artists / album artists / composers, genres, years; multi-disc albums; a **folder tree** to browse
  your storage the way it is organised. Tracks without an album artist tag stay one album (a soundtrack sung by
  several people isn't split per singer); compilations tagged Various, VA, 群星, 原声带, OST … are grouped under
  Various Artists. Pick a picture for any artist (a photo or one of their album covers); it is the same everywhere.
- **Follows the device**: new, changed and deleted files are picked up within seconds while Swan is open (or when you
  come back to it), pull down to rescan, and deleted songs leave the play queue. Moved or renamed files are relinked,
  keeping favorites, play counts and playlist entries.
- **Music folders**: by default all music on the phone that Android has indexed; or list the folders the library
  should come from (a checkable list: unchecked folders stay for later). With all files access, files Android skipped
  there are found too (even in a folder marked `.nomedia`). Excluded folders and a minimum length filter out the rest;
  Swan says how many songs a change would take out before doing it.
- Hide single songs (ringtones, voice notes): they leave every list but keep their favorites, playlist places and
  statistics, and come back as they were from Settings.
- Pull down to rescan and see what changed ("up to date" or what was added); a progress card shows the first scan.
- **List views**: standard, compact or text-only song rows with optional album, quality badge, file format and
  duration; albums as a large grid, small grid or list; artists as a list or grid. Every list (genres and folders
  too) sorts ascending or descending, with a sort bar that stays on top.
- Choose what tapping a song does: play its list, play only that song, or insert it into the current queue
  (replacing a queue you edited can be undone).
- **CUE sheets**: one-file albums (FLAC / APE / WAV … + `.cue`, or a sheet embedded as a `CUESHEET` tag) show up as
  separate, gapless tracks; GBK / Big5 sheets and mismatched `FILE` names (`.wav` vs `.flac`) are handled.
  External `.cue` files need "All files access".
- The mini player in the library has a locate button that scrolls to the playing song and lights it up; the playing
  song's bars move while it plays.
- Album, artist and playlist pages fold their big cover up next to the title as you scroll, keeping the play buttons
  in reach, with a scroll thumb on every list.
- Removing songs from a playlist or the play queue can be undone from a snackbar. In the queue, swipe a song left to
  remove it, long-press for play next / move to end / go to album or artist, drag the handle to reorder.
- Playlists have their own tab in the bottom bar (Library · Playlists · Home · Search · Stats), with drag-to-reorder, custom covers (a song's artwork or any picture), **smart playlists** (15 rule types),
  automatic playlists, **M3U import / export** (understands Windows paths and GBK encoding); save the play queue as a playlist;
  add songs from a playlist's own page. A song's info shows which playlists it is in.
- **Multi-select** in song lists, albums and playlists: play, play next, queue, add to a playlist or remove from a playlist in one go;
  long-press any album, artist or playlist for its own menu.
- **Search lyrics**: find a song by a line you remember (works offline from your own lyrics files).
- **Tag editor** for FLAC and MP3 that keeps unknown tags; audio data stays byte-identical, and an interrupted save
  (storage full, card removed) is finished from a kept copy on the next start. Delete a song's file from its menu,
  or set it as ringtone, notification or alarm sound.

**Playback**
- Gapless playback, optional **crossfade** (equal-power, keeps albums gapless), fade on pause / resume, skip silence.
- Swan's own DSP: **10-band EQ remembered per output device**, ReplayGain (track / album / smart) with clipping prevention,
  balance, mono, soft limiter. Works the same on every phone; system equalizers can still attach.
- Speed and pitch, A-B repeat, sleep timer (with fade and "finish current song"), resume position for long audio.
- **Headphones and interruptions**: optionally start playing when headphones, a Bluetooth headset or a car connect;
  choose whether playback carries on after a call or after a video or another player stops, and whether navigation
  prompts pause it or only lower the volume.
- **Android Auto** with tabs for playlists (favorites, recently played, your own), albums as a cover grid, artists and
  songs; tapping a song plays its list from there (apps from outside Google Play need "Unknown sources" in Android
  Auto's developer settings). Bluetooth, notification and lock-screen controls (pick the notification's two extra
  buttons: favorite, desktop lyrics, shuffle, repeat or ±10 s); optional **car lyrics** (the current line is sent as the
  title over Bluetooth, so car head units show it); home-screen widgets offered as Bar 4×1, Square 2×2, Card 4×2 and
  Big cover 4×4 (queue position, the next song, desktop lyrics (off / locked / unlocked) and favorite buttons), all freely resizable and kept in
  sync with the app, and a quick-settings tile.

**Lyrics**
- LRC, word-by-word LRC (`<mm:ss.xx>` or `[mm:ss.xx]` tags inside the line), TTML and bilingual lyrics, from `.lrc`
  files, embedded tags or your own folders. When a song has both, the richer one wins (timing, word timing,
  translation), or always prefer the file or the embedded lyrics.
- Scrolling karaoke lyrics that light word-timed lines character by character, offset adjustment, a
  **tap-to-sync lyrics editor** (keeps unsynced lines and word timing). Credit lines ("Lyrics by", "混音") and duet
  markers ("女：") are shown quietly.
- **Desktop lyrics** (floating, lockable, word highlighting, translation; hidden while paused if you like, also shown
  on Swan's own pages; the notification button shows off / locked / unlocked) and **status bar lyrics**
  (Android 16 live-update chip, Flyme, and lyric-module broadcasts), which can be turned off from their notification.
  Desktop lyrics can be switched from the lyrics page, the Now Playing menu or an optional button.

**Look and feel**
- Three styles (Expressive / Minimal / Vivid), light / dark / AMOLED black, colors from the cover, the wallpaper or your pick,
  your own font file, a corner slider (square to round, mini player included), round or square artist pictures.
- **Skins**: six built-in looks plus shareable `.swanskin` files ([format](docs/skins.md)), and five launcher icons.
- Five Now Playing layouts with an **in-place button layout editor** (long-press any button: pick what goes next to the
  title, beside the play controls and in the bottom row, empty spots, drag to reorder), the album and queue position
  on top, a flowing cover-color background (or the blurred cover, blur amount adjustable), a **real waveform** seek bar and five other seek bar styles.
  Long-press the audio info line to choose what it shows (format, bit depth, sample rate, bitrate, output device).
  Text stays readable over light covers.
- **Settings grouped into categories with search**, every page laid out the same way in titled cards (a result opens its page and highlights the setting), and a
  searchable FAQ whose answers link straight to the settings they mention, and the open-source projects Swan builds on.
- **Twelve visualizers** computed from decoded PCM (no microphone permission): spectrum ring, reflected bars, oscilloscope,
  particles, an AGSL nebula shader (Android 13+), LED matrix, ripples, aurora, bloom, flames, sea mist and
  kaleidoscope, with a beat-pulsing cover.
- Room for your lists: the same big title on every tab that folds away while scrolling (its buttons move into the tab
  row), all five library sections in one row (in landscape, a column beside the list), a slim bottom bar that tucks away while scrolling (optional), one slide motion for every page and
  predictive back gestures that follow your finger; the mini player shows progress as a ring around play / pause.
- Pages opened from Now Playing (album, artist, settings) slide in over it, and Back returns to it.
- Tablet, landscape and foldable layouts with a navigation rail and a two-pane player; on a landscape phone titles
  shrink to one line.

**Statistics**
- Listening time, plays, streaks, top songs / artists / albums (each with a full top list: Top 10 / 100 / 500 / 1000 or everything), heatmaps and insights ("72% of your listening happens late at night"); tap a summary card for its top list,
  clear this week, month, year or everything.
- **Year and month in review** as story cards with a shareable summary; 15 achievements.
- Customize the page: show, hide and reorder its cards.
- Per-song history: plays, listening time, rank, months, time of day, weekdays, how much is heard and the latest plays.

**Sharing and data**
- Share cover / lyrics / polaroid cards (rendered at 1080 px) or the audio file itself.
- Backup and restore favorites, playlists (with custom covers), history, statistics and settings to a single zip;
  clear listening history.
- **Your data is safe from scans**: losing the music permission, an unplugged memory card or a renamed folder never
  deletes favorites, playlists or statistics; Swan asks before removing many missing songs.
  Crash logs stay on the device.

![Statistics](docs/screenshots/stats.jpg)

## Decoder pack (APE, WMA, DSD …)

Android can't decode APE, WMA, WavPack, DSD (DSF / DFF), TAK, TTA, Musepack or AIFF by itself. The optional
**Swan Decoder Pack** app (`extension/decoder`, FFmpeg under the LGPL) adds them: install it next to Swan and those
songs just play, with seeking, waveform, EQ and visualizers. Swan stays small for everyone who doesn't need it.
See [extension/decoder/README.md](extension/decoder/README.md).

## Permissions

| Permission | Why |
| --- | --- |
| Music and audio (`READ_MEDIA_AUDIO`) | Read your music library |
| All files access (optional) | Read `.lrc` files and folders MediaStore doesn't index, edit tags without per-file prompts |
| Notifications | Playback controls and status bar lyrics |
| Display over other apps (optional) | Desktop lyrics |
| Modify system settings (optional, asked when used) | Set a song as ringtone, notification or alarm sound |

Swan has no `INTERNET` permission.

## Building

Requirements: JDK 17+ and the Android SDK (compileSdk 37). minSdk is 29 (Android 10).

```bash
./gradlew :app:assembleDebug     # debug build (installs side by side as com.luchangcs.swan.debug)
./gradlew test                   # unit tests
./gradlew :app:assembleRelease   # release build
```

Release builds are unsigned unless a `keystore.properties` file is found (it is never read from the repository):
`-Pswan.signing=<path>`, the `SWAN_SIGNING` environment variable, or `~/.swan-keys/keystore.properties`.

```properties
storeFile=swan-release.jks   # relative to the properties file
storePassword=…
keyAlias=swan
keyPassword=…
```

The app icon is generated from code: `python tools/make_icon.py` (needs Pillow) rewrites the vector drawables and `docs/icon.svg`.

## Project structure

How the pieces fit together (library scanning, playback, navigation, conventions, where to make common changes) is in
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md); each module has a `README.md` listing its main files.

| Module | Purpose |
| --- | --- |
| `app` | Entry point, navigation, onboarding |
| `core:model` | Domain models |
| `core:i18n` | Locale-aware sort keys, pinyin, index buckets, search matching (pure Kotlin) |
| `core:metadata` | Tag reading (FLAC / MP3 / MP4 / Ogg / Opus / WAV / AIFF / APE) and writing (FLAC / MP3), lyrics and M3U (pure Kotlin) |
| `core:database` | Room database |
| `core:data` | Repositories, library scanner, settings, backup, waveforms |
| `core:playback` | Media3 service, DSP, ReplayGain, crossfade, spectrum analyzer |
| `core:designsystem` | Theme, shared Compose components, visualizers, share cards |
| `feature:*` | Home, library, player, lyrics (desktop / status bar), stats, settings, widget |
| `extension:api` / `extension:decoder` | AIDL contract and the optional decoder pack app (FFmpeg) |
| `build-logic` | Gradle convention plugins |

## License

[MIT](LICENSE) © 2026 Chang Lu
