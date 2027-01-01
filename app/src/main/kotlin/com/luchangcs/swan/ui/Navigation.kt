package com.luchangcs.swan.ui

import android.net.Uri
import androidx.activity.BackEventCompat
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import com.luchangcs.swan.R
import com.luchangcs.swan.core.designsystem.component.stableStatusBars
import com.luchangcs.swan.core.designsystem.theme.SwanStyle
import com.luchangcs.swan.feature.settings.SettingsPage

// Routes, tab switching, the bottom bar / side rail and the page wrapper every destination uses.

internal object Routes {
    const val HOME = "home"
    const val LIBRARY = "library"
    const val PLAYLISTS = "playlists"
    const val SEARCH = "search"
    const val STATS = "stats"
    const val SETTINGS = "settings"
    const val LYRICS_SETTINGS = "settings/lyrics"
    const val AUDIO_SETTINGS = "settings/audio"
    const val APPEARANCE = "settings/appearance"
    const val NOW_PLAYING_SETTINGS = "settings/appearance/now-playing"
    const val FONT_SETTINGS = "settings/appearance/font"
    const val CORNER_SETTINGS = "settings/appearance/corner"
    const val EQUALIZER = "settings/audio/equalizer"
    const val REPLAY_GAIN = "settings/audio/replay-gain"
    const val PLAYBACK_MORE = "settings/audio/more"
    const val DESKTOP_LYRICS = "settings/lyrics/desktop"
    const val HELP = "settings/help"
    const val THANKS = "settings/thanks"
    const val CHANGELOG = "settings/changelog"
    const val SETTINGS_PAGE = "settings/c/{category}?focus={focus}"
    const val COLLECTION = "collection/{kind}?id={id}&key={key}&title={title}"
    const val PLAYLIST = "playlist/{id}"
    const val WRAPPED = "stats/wrapped/{period}?offset={offset}"
    const val WRAPPED_ARCHIVE = "stats/wrapped-archive"
    const val TOP = "stats/top/{kind}?range={range}"
    const val TAGS = "tags/{id}"
    const val ACHIEVEMENTS = "stats/achievements"

    fun playlist(id: Long) = "playlist/$id"

    fun collection(kind: String, id: Long? = null, key: String = "", title: String = "") =
        "collection/$kind?id=${id ?: ""}&key=${Uri.encode(key)}&title=${Uri.encode(title)}"
}

/** Opens a settings page; [focus] names a setting there to scroll to and highlight. */
internal fun NavHostController.openSettings(page: SettingsPage, focus: String? = null) = navigate(
    when (page) {
        SettingsPage.APPEARANCE -> Routes.APPEARANCE
        SettingsPage.NOW_PLAYING -> Routes.NOW_PLAYING_SETTINGS
        SettingsPage.FONT -> Routes.FONT_SETTINGS
        SettingsPage.CORNER -> Routes.CORNER_SETTINGS
        SettingsPage.PLAYBACK -> Routes.AUDIO_SETTINGS
        SettingsPage.EQUALIZER -> Routes.EQUALIZER
        SettingsPage.REPLAY_GAIN -> Routes.REPLAY_GAIN
        SettingsPage.PLAYBACK_MORE -> Routes.PLAYBACK_MORE
        SettingsPage.LYRICS -> Routes.LYRICS_SETTINGS
        SettingsPage.DESKTOP_LYRICS -> Routes.DESKTOP_LYRICS
        SettingsPage.LIBRARY, SettingsPage.GENERAL, SettingsPage.DATA, SettingsPage.ABOUT -> "settings/c/${page.name}"
    } + (focus?.let { "?focus=${Uri.encode(it)}" } ?: ""),
)

internal val TabRoutes = setOf(Routes.LIBRARY, Routes.PLAYLISTS, Routes.HOME, Routes.SEARCH, Routes.STATS)

/** The current page is the album / artist page with this id. */
internal fun NavHostController.isShowing(kind: String, id: Long): Boolean {
    val entry = currentBackStackEntry ?: return false
    return entry.destination.route == Routes.COLLECTION && entry.arguments?.getString("kind") == kind &&
        entry.arguments?.getString("id")?.toLongOrNull() == id
}

/** A back event that doesn't come from a swipe at a screen edge: the back button (or key). */
internal fun Int.isBackButton() = this != BackEventCompat.EDGE_LEFT && this != BackEventCompat.EDGE_RIGHT

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch() =
    initialState.destination.route in TabRoutes && targetState.destination.route in TabRoutes

/**
 * A forward move that is really a tab switch: the page left is no longer in the back stack (it was saved with its tab),
 * also when it or the page shown is one opened from a tab (an album page kept in the library tab).
 */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch(nav: NavHostController) =
    isTabSwitch() || nav.currentBackStack.value.none { it.id == initialState.id }

/**
 * The tab the user is in: the one at the bottom of the back stack, with everything opened from it (album pages,
 * settings, a top list) above. Search opened from the library or playlists sits above them; those come first in
 * [TabRoutes], so they stay the current tab.
 */
internal fun NavHostController.section(startRoute: String): String =
    TabRoutes.firstOrNull { runCatching { getBackStackEntry(it) }.isSuccess } ?: startRoute

/**
 * Bottom bar tap. Another tab: switch to it as it was left, with the pages opened from it (an album, settings) and its
 * scroll position. The current tab: back to its own top page.
 */
internal fun NavHostController.selectTab(tab: String, startRoute: String) {
    val current = section(startRoute)
    if (tab == current) popBackStack(current, inclusive = false) else navigateTab(tab)
}

internal fun NavHostController.navigateTab(route: String) = navigate(route) {
    // The tab replaces the one it is switched from at the bottom of the stack: Back on any tab leaves Swan instead of
    // going to the start tab first. The tab left is saved with the pages opened from it, and comes back as it was.
    popUpTo(graph.id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

// Home sits in the middle, with the library and playlists on one side and search and stats on the other.
internal val TopLevel = listOf(
    Triple(Routes.LIBRARY, Icons.Rounded.LibraryMusic, R.string.nav_library),
    Triple(Routes.PLAYLISTS, Icons.AutoMirrored.Rounded.QueueMusic, R.string.nav_playlists),
    Triple(Routes.HOME, Icons.Rounded.Home, R.string.nav_home),
    Triple(Routes.SEARCH, Icons.Rounded.Search, R.string.nav_search),
    Triple(Routes.STATS, Icons.Rounded.BarChart, R.string.nav_stats),
)

@Composable
internal fun SideRail(nav: NavHostController, style: SwanStyle, startRoute: String, onSelect: (String) -> Unit) {
    val entry by nav.currentBackStackEntryAsState()
    val section = remember(entry) { runCatching { nav.section(startRoute) }.getOrDefault(startRoute) }
    // A landscape phone is too short for the logo and five labelled items: the logo goes, so items aren't squeezed.
    val tall = LocalConfiguration.current.screenHeightDp >= 480
    NavigationRail(
        containerColor = Color.Transparent,
        modifier = Modifier.windowInsetsPadding(stableStatusBars()),
        header = if (tall) {
            { Icon(painterResource(R.drawable.media3_notification_small_icon), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 12.dp).size(28.dp)) }
        } else null,
    ) {
        Spacer(Modifier.weight(1f))
        TopLevel.forEach { (r, icon, label) ->
            NavigationRailItem(
                selected = r == section,
                onClick = { onSelect(r) },
                icon = { Icon(icon, null) },
                label = { Text(stringResource(label)) },
                colors = if (style == SwanStyle.MINIMAL) {
                    NavigationRailItemDefaults.colors(
                        indicatorColor = Color.Transparent,
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                    )
                } else NavigationRailItemDefaults.colors(),
            )
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
internal fun BottomBar(nav: NavHostController, style: SwanStyle, startRoute: String, onSelect: (String) -> Unit) {
    val entry by nav.currentBackStackEntryAsState()
    // The tab stays lit on pages opened from it (settings included).
    val section = remember(entry) { runCatching { nav.section(startRoute) }.getOrDefault(startRoute) }
    val items = TopLevel
    // The short (64 dp) bar leaves more room for lists than the classic 80 dp one. Insets are handled by the caller.
    ShortNavigationBar(containerColor = Color.Transparent, windowInsets = WindowInsets(0)) {
        items.forEach { (r, icon, label) ->
            ShortNavigationBarItem(
                selected = r == section,
                onClick = { onSelect(r) },
                icon = { Icon(icon, null) },
                label = { Text(stringResource(label)) },
                colors = if (style == SwanStyle.MINIMAL) {
                    ShortNavigationBarItemDefaults.colors(
                        selectedIndicatorColor = Color.Transparent,
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColorTopIconPosition = MaterialTheme.colorScheme.primary,
                    )
                } else ShortNavigationBarItemDefaults.colors(),
            )
        }
    }
}

/** Draws the app's backdrop behind a page (set by the scaffold). */
internal val LocalPageBackground = staticCompositionLocalOf<DrawScope.() -> Unit> { {} }

/** The back stack entry hidden because Now Playing (open over it) is covered by a page opened from it; read while drawing. */
internal val LocalHiddenPage = staticCompositionLocalOf<() -> String?> { { null } }

/** A NavHost destination whose page is opaque (the app's backdrop), so sliding pages don't show through each other. */
internal fun NavGraphBuilder.page(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) = composable(route, arguments) { entry ->
    val background = LocalPageBackground.current
    val hidden = LocalHiddenPage.current
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (hidden() == entry.id) 0f else 1f }.drawBehind(background)) { content(entry) }
}
