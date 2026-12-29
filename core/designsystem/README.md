# core:designsystem

The look shared by every feature.

- `theme/Theme.kt` — `SwanTheme`: styles (expressive / minimal / vivid), light / dark / black, colors from the cover,
  wallpaper or a custom accent, `LocalSwanMetrics` (corner radii, shapes, artist shape).
- `theme/Motion.kt` — shared durations and the page easing. Use these instead of ad hoc numbers.
- `component/` — list rows (`ListItems`), `FastScroller`, `TabHeader` + `CollapsingHeaderState`, sheets and menus,
  `CoverImage` + `rememberCoverColors`, seek bars, `PlayingBars`, `LocateFlash`, `Highlight`, share cards.
- `component/SettingsUi.kt` + `SettingsFocus.kt` — the building blocks of every settings page; a row whose title (or
  key) is the settings-search target scrolls into view and flashes.
- Visualizers: `Visualizers.kt`, `AnimatedVisuals.kt`, `MoreVisuals.kt`. They keep their state while Now Playing is
  closed (`rememberVisualState`) and only ask for frames while something moves (`rememberRunningClock`).
