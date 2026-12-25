package com.luchangcs.swan.core.data.settings

import com.luchangcs.swan.core.metadata.artists.ArtistSplitter

/** Library parsing options; changing them triggers a rebuild of sort keys / artist links. */
data class LibrarySettings(
    val artistSeparators: List<String> = ArtistSplitter.DEFAULT_SEPARATORS,
    val artistExceptions: List<String> = ArtistSplitter.DEFAULT_EXCEPTIONS,
    val featuredFromTitle: Boolean = true,
    val ignoreArticles: Boolean = true,
    val minDurationSec: Int = 30,
    val excludedFolders: Set<String> = emptySet(),
    val includedFolders: Set<String> = emptySet(),
)

enum class UiStyle { EXPRESSIVE, MINIMAL, VIVID }
enum class ThemeMode { SYSTEM, LIGHT, DARK, BLACK }
enum class NowPlayingStyle { CARD, VINYL, FULLBLEED, VISUALIZER, LYRICS }
enum class ScrollerBubble { FOLLOW_STYLE, TEARDROP, CIRCLE, SQUIRCLE }
enum class SeekBarStyle { WAVEFORM, CLASSIC, SQUIGGLE, PILL, DOTS, GLOW }
/** Center visual of the "visualizer" Now Playing layout; NEBULA needs AGSL (Android 13+). */
enum class VisualizerStyle { RING, BARS, SCOPE, PARTICLES, NEBULA }
/** Now Playing backdrop: flowing cover colors, blurred cover, or a flat cover tone. */
enum class NpBackground { FLOW, BLUR, SOLID }
/** Now Playing lyrics size in sp. */
enum class LyricsSize(val sp: Int) { SMALL(18), MEDIUM(22), LARGE(26) }

data class UiSettings(
    val style: UiStyle = UiStyle.VIVID,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val coverColors: Boolean = true,
    val wallpaperColors: Boolean = false,
    val customAccent: Long? = null,
    val nowPlayingStyle: NowPlayingStyle = NowPlayingStyle.CARD,
    val showIndexBar: Boolean = true,
    val scrollerBubble: ScrollerBubble = ScrollerBubble.FOLLOW_STYLE,
    val seekBarStyle: SeekBarStyle = SeekBarStyle.WAVEFORM,
    val lyricsSize: LyricsSize = LyricsSize.MEDIUM,
    val visualizerStyle: VisualizerStyle = VisualizerStyle.RING,
    val npBackground: NpBackground = NpBackground.FLOW,
)

/** Desktop (floating) and status bar lyrics. Colors are ARGB. */
data class LyricsDisplaySettings(
    val desktopEnabled: Boolean = false,
    val desktopLocked: Boolean = false,
    val fontSizeSp: Int = 20,
    val playedColor: Long = 0xFFFFC857,
    val unplayedColor: Long = 0xFFFFFFFF,
    val followCoverColor: Boolean = false,
    val stroke: Boolean = true,
    val backgroundAlpha: Float = 0f,
    val twoLines: Boolean = true,
    val showTranslation: Boolean = true,
    val karaoke: Boolean = true,
    /** Vertical position of the window, 0 (top) .. 1 (bottom). */
    val positionY: Float = 0.78f,
    val statusBarEnabled: Boolean = false,
)
