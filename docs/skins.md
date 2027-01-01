# Swan skins (`.swanskin`)

A skin is a small JSON file that sets Swan's look in one tap. Import one in **Settings › Appearance › Import skin…**,
or create your own with **Save current look as a skin** and share the file.

Every field except `id` and `name` is optional. A skin only changes what it mentions, and values Swan doesn't know
(for example from a newer version) are ignored.

```json
{
  "id": "ocean",
  "name": "Ocean",
  "nameZh": "海洋",
  "author": "you",
  "style": "VIVID",
  "theme": "DARK",
  "accent": "#1E88E5",
  "gradients": true,
  "font": "SYSTEM",
  "corners": "LARGE",
  "nowPlaying": "VISUALIZER",
  "background": "FLOW",
  "fullCoverPage": "COVER",
  "vinylHole": true,
  "seekBar": "SQUIGGLE",
  "visualizer": "PARTICLES",
  "lyricsSize": "MEDIUM",
  "lyricsAlign": "START",
  "titleAlign": "START",
  "icon": "default"
}
```

| Field | Values |
| --- | --- |
| `style` | `EXPRESSIVE`, `MINIMAL`, `VIVID` |
| `theme` | `SYSTEM`, `LIGHT`, `DARK`, `BLACK` |
| `accent` | `#RRGGBB`, `cover` (colors from the playing cover), `wallpaper` (Android 12+), `none` |
| `gradients` | `true`, `false` (the theme color's backgrounds, mini player and cards as gradients or flat colors) |
| `font` | `SYSTEM`, `SERIF` (imported font files aren't part of skins) |
| `corners` | `SMALL`, `MEDIUM`, `LARGE` |
| `nowPlaying` | `CARD`, `VINYL`, `FULLBLEED`, `VISUALIZER`, `LYRICS` |
| `background` | `FLOW`, `BLUR`, `SOLID` (Now Playing backdrop) |
| `fullCoverPage` | `COVER` (a light cover edge gives a light page with dark text), `THEME` (light only in a light theme), `DARK` (always dark, white text): the page under the full-screen cover |
| `vinylHole` | `true`, `false` (the vinyl style's record has its small dark center hole) |
| `seekBar` | `WAVEFORM`, `CLASSIC`, `SQUIGGLE`, `PILL`, `DOTS`, `GLOW` |
| `visualizer` | `RING`, `BARS`, `SCOPE`, `PARTICLES`, `NEBULA` (Nebula needs Android 13+) |
| `lyricsSize` | `SMALL`, `MEDIUM`, `LARGE` |
| `lyricsAlign` | `START`, `CENTER`, `END` (lyrics on Now Playing; start and end follow the reading direction) |
| `titleAlign` | `START`, `CENTER`, `END` (the song's title and artist on Now Playing) |
| `icon` | `default`, `sunset`, `forest`, `night`, `sakura` (launcher icon) |

Files are limited to 64 KB. Built-in skins live in `core/data/.../skin/Skin.kt` (`Skin.BUILT_IN`).
