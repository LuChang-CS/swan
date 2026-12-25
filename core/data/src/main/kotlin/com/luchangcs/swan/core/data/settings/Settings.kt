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

data class UiSettings(
    val style: UiStyle = UiStyle.VIVID,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val coverColors: Boolean = true,
    val wallpaperColors: Boolean = false,
    val customAccent: Long? = null,
    val nowPlayingStyle: NowPlayingStyle = NowPlayingStyle.CARD,
    val showIndexBar: Boolean = true,
    val scrollerBubble: ScrollerBubble = ScrollerBubble.FOLLOW_STYLE,
)
