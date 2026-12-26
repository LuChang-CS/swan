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
    /** Song files the user hid: left out of the library like excluded folders, the files stay untouched. */
    val hiddenFiles: Set<String> = emptySet(),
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
/** Corner radius family; [scale] multiplies the style's base radii. */
enum class CornerStyle(val scale: Float) { SMALL(0.5f), MEDIUM(1f), LARGE(1.3f) }
/** App font: system sans, system serif (Noto Serif CJK on most phones), or a user-imported font file. */
enum class AppFont { SYSTEM, SERIF, CUSTOM }
/** Screen shown when Swan opens. */
enum class StartPage { HOME, SONGS }
/** Buttons in the Now Playing bottom row, in user order. */
enum class NpButton { LYRICS, DEVICE, SLEEP, QUEUE, SPEED, EQUALIZER, SHARE, AB_REPEAT, ADD_TO_PLAYLIST, INFO }
val DefaultNpButtons = listOf(NpButton.LYRICS, NpButton.DEVICE, NpButton.SLEEP, NpButton.QUEUE)
const val MAX_NP_BUTTONS = 5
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
    val seekBarStyle: SeekBarStyle = SeekBarStyle.SQUIGGLE,
    val lyricsSize: LyricsSize = LyricsSize.MEDIUM,
    val visualizerStyle: VisualizerStyle = VisualizerStyle.RING,
    val npBackground: NpBackground = NpBackground.FLOW,
    val cornerStyle: CornerStyle = CornerStyle.MEDIUM,
    val appFont: AppFont = AppFont.SYSTEM,
    val npButtons: List<NpButton> = DefaultNpButtons,
    val startPage: StartPage = StartPage.HOME,
    /** What Now Playing shows besides the essentials (long-press an element there to change). */
    val npShowFavorite: Boolean = true,
    val npShowShuffleRepeat: Boolean = true,
    val npShowQuality: Boolean = true,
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
    /** Bluetooth / car lyrics: the media session's title becomes the current lyric line. */
    val carLyrics: Boolean = false,
)
