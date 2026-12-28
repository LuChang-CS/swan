# core:playback

Playback with Media3. See [ARCHITECTURE](../../docs/ARCHITECTURE.md#playback).

- `PlaybackService` — ExoPlayer and the media session: queue restore / persist, fades, sleep timer, A-B repeat,
  notification buttons, long-audio resume, custom commands.
- `PlayerController` — the UI side: `StateFlow<PlayerState>` and every playback command.
- `BrowseTree` — the library as Android Auto and other controllers browse it.
- `MediaItems`, `ArtworkProvider`, `ArtworkBitmapLoader` — media items and their covers for other apps.
- `audio/` — `EffectsEngine` (EQ, bass, virtualizer, balance…), `ReplayGain`, `SpectrumAnalyzer` + `Fft`.
- `Crossfader`, `PlayStatsTracker`, `QueueStore`, `AudioFocusHandler`, `AudioOutputTracker`, `SharedPlaybackState`.
- `pack/` — the decoder pack client (APE, WMA, DSD… decoded by `extension:decoder`).
- `PlaybackPlugin`, `SessionTitleOverride` — hooks for features next to playback (lyrics, widget).
