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
    /** Folders kept in the music / excluded folder lists but switched off for now (not in the sets above). */
    val includedFoldersOff: Set<String> = emptySet(),
    val excludedFoldersOff: Set<String> = emptySet(),
    /** Song files the user hid: left out of the library like excluded folders, the files stay untouched. */
    val hiddenFiles: Set<String> = emptySet(),
)

enum class UiStyle { EXPRESSIVE, MINIMAL, VIVID }
enum class ThemeMode { SYSTEM, LIGHT, DARK, BLACK }
enum class NowPlayingStyle { CARD, VINYL, FULLBLEED, VISUALIZER, LYRICS }
enum class ScrollerBubble { FOLLOW_STYLE, TEARDROP, CIRCLE, SQUIRCLE }
enum class SeekBarStyle { WAVEFORM, CLASSIC, SQUIGGLE, PILL, DOTS, GLOW }
/** Center visual of the "visualizer" Now Playing layout; NEBULA needs AGSL (Android 13+). */
/**
 * Which lyrics to use when a song has both a lyrics file and embedded lyrics. [AUTO]: the richer one (timed over
 * plain, then word timing and translation), the file on a tie.
 */
enum class LyricsPreference { AUTO, FILE, EMBEDDED }

enum class VisualizerStyle { RING, BARS, SCOPE, PARTICLES, NEBULA, DOTS, RIPPLE, AURORA, BLOOM, FLAMES, MIST, KALEIDO }
/** Now Playing backdrop: flowing cover colors, blurred cover, or a flat cover tone. */
enum class NpBackground { FLOW, BLUR, SOLID }
/**
 * The page a full-screen cover runs into: light (with dark text) beside a light cover edge, light only while Swan's
 * theme is light, or always dark (with white text).
 */
enum class FullCoverPage { COVER, THEME, DARK }
/** Named corner presets (kept for skins and older settings); [scale] multiplies the style's base radii. */
enum class CornerStyle(val scale: Float) {
    SMALL(0.35f), MEDIUM(0.6f), LARGE(1f);

    companion object {
        const val MIN = 0f
        const val MAX = 1.4f
        fun snap(scale: Float): Float = (Math.round(scale.coerceIn(MIN, MAX) * 20) / 20f)
    }
}
/** App font: system sans, system serif (Noto Serif CJK on most phones), or a user-imported font file. */
/** SYSTEM: the phone's own font (its font style). PHONE: another font on the phone ([UiSettings.appFontFamily]). */
enum class AppFont { SYSTEM, SERIF, CUSTOM, PHONE }
/** Screen shown when Swan opens. */
/** Page Swan opens on; [SONGS] is the library tab (name kept for saved settings). */
enum class StartPage { SONGS, PLAYLISTS, HOME, SEARCH, STATS }
/** Actions that can sit in a Now Playing button slot (each in at most one slot, except [SPACE]). */
enum class NpButton {
    LYRICS, DEVICE, SLEEP, QUEUE, SPEED, EQUALIZER, SHARE, AB_REPEAT, ADD_TO_PLAYLIST, INFO, FAVORITE, SHUFFLE, REPEAT, LOOK, SETTINGS,
    /** Floating (desktop) lyrics on / off. */
    DESKTOP_LYRICS,
    /** An empty spot in the bottom row, to space the buttons out; can be used several times. */
    SPACE,
}
val DefaultNpButtons = listOf(NpButton.LYRICS, NpButton.DEVICE, NpButton.SLEEP, NpButton.QUEUE)
const val MAX_NP_BUTTONS = 5

/** The Now Playing button slots: beside the title, either side of the play controls, and the bottom row. */
data class NpLayout(
    val title: NpButton? = NpButton.FAVORITE,
    val left: NpButton? = NpButton.SHUFFLE,
    val right: NpButton? = NpButton.REPEAT,
    val bottom: List<NpButton> = DefaultNpButtons,
) {
    sealed interface Slot {
        data object Title : Slot
        data object Left : Slot
        data object Right : Slot
        /** A bottom row position; `index == bottom.size` is the free spot at the end. */
        data class Bottom(val index: Int) : Slot
    }

    operator fun get(slot: Slot): NpButton? = when (slot) {
        Slot.Title -> title
        Slot.Left -> left
        Slot.Right -> right
        is Slot.Bottom -> bottom.getOrNull(slot.index)
    }

    fun slotOf(button: NpButton): Slot? = if (button == NpButton.SPACE) null else when (button) {
        title -> Slot.Title
        left -> Slot.Left
        right -> Slot.Right
        else -> bottom.indexOf(button).takeIf { it >= 0 }?.let { Slot.Bottom(it) }
    }

    /**
     * Puts [button] into [slot] (null empties it). A button already shown elsewhere trades places with what [slot]
     * held, so nothing is lost by accident and no action appears twice.
     */
    fun assign(slot: Slot, button: NpButton?): NpLayout {
        if (button == null) return set(slot, null)
        val appending = slot is Slot.Bottom && slot.index >= bottom.size
        if (appending && bottom.size >= MAX_NP_BUTTONS && (button == NpButton.SPACE || button !in bottom)) return this
        if (button == NpButton.SPACE) return set(slot, button)
        val from = slotOf(button)
        if (from == slot) return this
        val old = get(slot)
        val placed = set(slot, button)
        return if (from == null) placed else placed.set(from, old)
    }

    /** Moves a bottom row button from one position to another. */
    fun moveBottom(from: Int, to: Int): NpLayout {
        if (from !in bottom.indices || to !in bottom.indices || from == to) return this
        return copy(bottom = bottom.toMutableList().apply { add(to, removeAt(from)) })
    }

    private fun set(slot: Slot, button: NpButton?): NpLayout = when (slot) {
        Slot.Title -> copy(title = button)
        Slot.Left -> copy(left = button)
        Slot.Right -> copy(right = button)
        is Slot.Bottom -> {
            val list = bottom.toMutableList()
            when {
                slot.index < list.size && button == null -> list.removeAt(slot.index)
                slot.index < list.size -> list[slot.index] = button!!
                button != null -> list.add(button)
            }
            copy(bottom = list)
        }
    }
}
/** What tapping a song in a list does. */
enum class TapToPlay {
    /** Play the list from that song (the queue becomes the list). */
    LIST,
    /** Play only that song. */
    SONG,
    /** Play it now, inserted into the current queue (which is kept). */
    INSERT,
}
/** Details in the Now Playing audio info line. */
enum class QualityField { FORMAT, BIT_DEPTH, SAMPLE_RATE, BITRATE, OUTPUT }
val DefaultQualityFields = setOf(QualityField.FORMAT, QualityField.BIT_DEPTH, QualityField.SAMPLE_RATE)
/** Song rows: cover and height. */
enum class SongRowStyle { STANDARD, COMPACT, NO_COVER }
/** How the albums tab lays out albums. */
enum class AlbumView { GRID, COMPACT_GRID, LIST }
/** How the artists tab lays out artists. */
enum class ArtistView { LIST, GRID }
/** Now Playing lyrics size in sp. */
enum class LyricsSize(val sp: Int) { SMALL(18), MEDIUM(22), LARGE(26) }

/** How the lyrics on Now Playing line up (start and end follow the reading direction). */
enum class LyricsAlign { START, CENTER, END }

/** How the song's title and artist on Now Playing line up (start and end follow the reading direction). */
enum class TitleAlign { START, CENTER, END }

/** The size of the song's title and artist on Now Playing (not of the title over the lyrics), as a factor. */
enum class TitleSize(val scale: Float) { SMALL(0.85f), MEDIUM(1f), LARGE(1.15f), XLARGE(1.3f) }

data class UiSettings(
    val style: UiStyle = UiStyle.VIVID,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val coverColors: Boolean = true,
    val wallpaperColors: Boolean = false,
    val customAccent: Long? = null,
    /** The theme color's backgrounds, mini player and cards drawn as gradients; off, they are flat colors. */
    val gradients: Boolean = true,
    val nowPlayingStyle: NowPlayingStyle = NowPlayingStyle.CARD,
    val showIndexBar: Boolean = true,
    /** The bottom bar slides away while scrolling down a list and comes back on scrolling up. */
    val hideNavOnScroll: Boolean = true,
    val scrollerBubble: ScrollerBubble = ScrollerBubble.FOLLOW_STYLE,
    val seekBarStyle: SeekBarStyle = SeekBarStyle.SQUIGGLE,
    val lyricsSize: LyricsSize = LyricsSize.MEDIUM,
    val lyricsAlign: LyricsAlign = LyricsAlign.START,
    val titleAlign: TitleAlign = TitleAlign.START,
    val titleSize: TitleSize = TitleSize.MEDIUM,
    /** Where the song is in the queue ("3 / 20") shows by the title on Now Playing. */
    val npQueuePosition: Boolean = true,
    /** Word-timed lyrics on Now Playing light up word by word; off, the whole line lights at once. */
    val lyricsWordByWord: Boolean = true,
    val visualizerStyle: VisualizerStyle = VisualizerStyle.RING,
    val npBackground: NpBackground = NpBackground.FLOW,
    val fullCoverPage: FullCoverPage = FullCoverPage.COVER,
    /** The vinyl style's record has its small dark center hole. */
    val vinylHole: Boolean = true,
    /** Blur radius (dp) of the blurred-cover backdrop; 0 shows the cover sharp. */
    val npBlurDp: Int = 80,
    /** Multiplies every rounded corner (covers, cards, mini player); 0 is square. */
    val cornerScale: Float = CornerStyle.MEDIUM.scale,
    /** Artist pictures drawn as circles (the usual "this is a person" cue) instead of rounded squares. */
    val roundArtists: Boolean = true,
    val appFont: AppFont = AppFont.SYSTEM,
    /** With [AppFont.PHONE]: which of the phone's fonts ([PhoneFonts.fonts]). */
    val appFontFamily: String = "",
    val startPage: StartPage = StartPage.HOME,
    /** Now Playing buttons (long-press one there to edit the layout). */
    val npLayout: NpLayout = NpLayout(),
    val npShowQuality: Boolean = true,
    /** The line being sung, under the title on the layouts other than the lyrics one. */
    val npLyricLine: Boolean = true,
    val npQualityFields: Set<QualityField> = DefaultQualityFields,
    /** Play / pause drawn on a filled shape instead of as a plain icon. */
    val npPlayButtonFilled: Boolean = false,
    /** The status bar steps aside while Now Playing is open (a swipe down from the top brings it back for a moment). */
    val npHideStatusBar: Boolean = false,
    /** Swiping the art on Now Playing sideways skips to the next or the previous song. */
    val npSwipeSkip: Boolean = true,
    val songRowStyle: SongRowStyle = SongRowStyle.STANDARD,
    /** What song rows show besides title and artist. */
    val songRowAlbum: Boolean = true,
    val songRowQuality: Boolean = true,
    val songRowFormat: Boolean = false,
    val songRowDuration: Boolean = false,
    val albumView: AlbumView = AlbumView.GRID,
    val artistView: ArtistView = ArtistView.LIST,
    val tapToPlay: TapToPlay = TapToPlay.LIST,
    /** The Stats page's cards, in the user's order; modules missing from it (added later) follow in default order. */
    val statsOrder: List<StatsModule> = emptyList(),
    val statsHidden: Set<StatsModule> = emptySet(),
) {
    val npButtons: List<NpButton> get() = npLayout.bottom

    /** Every Stats card in display order, shown or not. */
    val statsModules: List<StatsModule> get() = statsOrder.distinct() + StatsModule.entries.filter { it !in statsOrder }
}

/** The cards of the Stats page, in their default order. */
enum class StatsModule { OVERVIEW, WRAPPED, ACHIEVEMENTS, INSIGHTS, CALENDAR, TOP_ARTISTS, TOP_SONGS, TOP_ALBUMS, HOURS, LIBRARY }

/** Desktop (floating) and status bar lyrics. Colors are ARGB. */
data class LyricsDisplaySettings(
    val desktopEnabled: Boolean = false,
    val desktopLocked: Boolean = false,
    /** Floating lyrics step aside a few seconds after playback pauses (they stay while unlocked, for their buttons). */
    val desktopHideWhenPaused: Boolean = true,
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
