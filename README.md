# Swan

**English** | [简体中文](README.zh-CN.md)

Swan is a beautiful, privacy-first **local music player for Android**, built with Kotlin, Jetpack Compose and Media3.

> Status: early development.

## Highlights

- **First-class Chinese support** — pinyin sorting that interleaves with Latin titles (阿杜 sits next to Adele),
  a fast scroller with an A–Z bubble and index bar, and search by pinyin or initials (`zjl` → 周杰伦).
  Sorting is pluggable so more languages can follow.
- **Multiple artists** — multi-value tags, configurable separators and `feat.` detection.
- **Lyrics** — synced / word-by-word / bilingual lyrics, a floating desktop lyrics window.
- **Statistics** — play history, dashboards, heatmaps, yearly recaps.
- **Visualizers** — spectrum, ring, waveform and more, rendered from decoded PCM (no microphone permission).
- **Offline by default** — no ads, no tracking, no Google Play Services; F-Droid friendly.

## Building

Requirements: JDK 17+ and the Android SDK (compileSdk 37).

```bash
./gradlew :app:assembleDebug
./gradlew test
```

## Project structure

| Module | Purpose |
| --- | --- |
| `app` | Application entry point, navigation |
| `core:model` | Domain models |
| `core:i18n` | Locale-independent sort keys, pinyin, index buckets, search matching (pure Kotlin) |
| `core:designsystem` | Theme and shared Compose components |
| `build-logic` | Gradle convention plugins |

## License

[MIT](LICENSE)
