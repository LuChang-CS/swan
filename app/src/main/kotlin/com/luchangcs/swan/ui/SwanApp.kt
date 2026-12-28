package com.luchangcs.swan.ui

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.animation.scaleOut
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.luchangcs.swan.R
import com.luchangcs.swan.core.data.settings.ThemeMode
import com.luchangcs.swan.core.data.settings.UiStyle
import com.luchangcs.swan.core.designsystem.component.LocalCoverColors
import com.luchangcs.swan.core.designsystem.component.rememberCoverColors
import com.luchangcs.swan.core.designsystem.theme.DarkMode
import com.luchangcs.swan.core.designsystem.theme.SwanStyle
import com.luchangcs.swan.core.designsystem.theme.SwanTheme
import com.luchangcs.swan.core.model.artwork
import com.luchangcs.swan.feature.home.HomeNav
import com.luchangcs.swan.feature.home.HomeScreen
import com.luchangcs.swan.feature.library.CollectionScreen
import com.luchangcs.swan.feature.library.LibraryNav
import com.luchangcs.swan.feature.library.LibraryScreen
import com.luchangcs.swan.feature.library.LibraryViewModel
import com.luchangcs.swan.feature.library.SearchScreen
import com.luchangcs.swan.feature.player.MiniPlayer
import com.luchangcs.swan.feature.player.NowPlayingScreen
import com.luchangcs.swan.feature.player.PlayerViewModel
import com.luchangcs.swan.feature.settings.SettingsScreen
import com.luchangcs.swan.feature.stats.StatsScreen
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import androidx.compose.ui.zIndex
import com.luchangcs.swan.feature.library.open

private object Routes {
    const val HOME = "home"
    const val LIBRARY = "library"
    const val PLAYLISTS = "playlists"
    const val SEARCH = "search"
    const val STATS = "stats"
    const val SETTINGS = "settings"
    const val LYRICS_SETTINGS = "settings/lyrics"
    const val AUDIO_SETTINGS = "settings/audio"
    const val APPEARANCE = "settings/appearance"
    const val HELP = "settings/help"
    const val THANKS = "settings/thanks"
    const val SETTINGS_PAGE = "settings/c/{category}?focus={focus}"
    const val COLLECTION = "collection/{kind}?id={id}&key={key}&title={title}"
    const val PLAYLIST = "playlist/{id}"
    const val WRAPPED = "stats/wrapped/{period}"
    const val TOP = "stats/top/{kind}?range={range}"
    const val TAGS = "tags/{id}"
    const val ACHIEVEMENTS = "stats/achievements"

    fun playlist(id: Long) = "playlist/$id"

    fun collection(kind: String, id: Long? = null, key: String = "", title: String = "") =
        "collection/$kind?id=${id ?: ""}&key=${Uri.encode(key)}&title=${Uri.encode(title)}"
}

@Composable
fun SwanApp(openPlayerRequests: StateFlow<Boolean>, onPlayerOpened: () -> Unit) {
    val appVm: AppViewModel = hiltViewModel()
    val loadedUi by appVm.ui.collectAsStateWithLifecycle()
    val onboarded by appVm.onboarded.collectAsStateWithLifecycle()
    val ui = loadedUi ?: return
    // Created once the settings are loaded, so its own copy of them starts from the user's values.
    val playerVm: PlayerViewModel = hiltViewModel()
    val playerState by playerVm.state.collectAsStateWithLifecycle()
    val coverColors = rememberCoverColors(playerState.current?.takeIf { it.path.isNotEmpty() }?.artwork)
    val style = when (ui.style) {
        UiStyle.EXPRESSIVE -> SwanStyle.EXPRESSIVE
        UiStyle.MINIMAL -> SwanStyle.MINIMAL
        UiStyle.VIVID -> SwanStyle.VIVID
    }
    val seed = when {
        ui.customAccent != null -> Color(ui.customAccent!!.toInt())
        ui.coverColors && style != SwanStyle.MINIMAL -> coverColors?.let { if (style == SwanStyle.VIVID) it.vibrant else it.dominant }
        else -> null
    }
    SwanTheme(
        style = style,
        darkMode = when (ui.themeMode) {
            ThemeMode.SYSTEM -> DarkMode.SYSTEM
            ThemeMode.LIGHT -> DarkMode.LIGHT
            ThemeMode.DARK -> DarkMode.DARK
            ThemeMode.BLACK -> DarkMode.BLACK
        },
        dynamicColor = ui.wallpaperColors,
        seedColor = seed,
        monochromeSeed = ui.customAccent == null && coverColors?.monochrome == true,
        cornerScale = ui.cornerScale,
        roundArtists = ui.roundArtists,
        fontFamily = rememberAppFont(ui.appFont, appVm.fontVersion.collectAsStateWithLifecycle().value),
    ) {
        val rowOptions = com.luchangcs.swan.core.designsystem.component.SongRowOptions(
            compact = ui.songRowStyle == com.luchangcs.swan.core.data.settings.SongRowStyle.COMPACT,
            cover = ui.songRowStyle != com.luchangcs.swan.core.data.settings.SongRowStyle.NO_COVER,
            album = ui.songRowAlbum, quality = ui.songRowQuality, format = ui.songRowFormat, duration = ui.songRowDuration,
        )
        CompositionLocalProvider(
            LocalCoverColors provides coverColors,
            LocalContentColor provides MaterialTheme.colorScheme.onSurface,
            com.luchangcs.swan.core.designsystem.component.LocalSongRowOptions provides rowOptions,
        ) {
            when (onboarded) {
                null -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
                false -> OnboardingScreen(onDone = appVm::finishOnboarding)
                true -> {
                    MainScaffold(style, playerVm, openPlayerRequests, onPlayerOpened, ui.startPage, ui.hideNavOnScroll)
                    LibraryGuards(appVm)
                }
            }
        }
    }
}

@Composable
private fun MainScaffold(
    style: SwanStyle,
    playerVm: PlayerViewModel,
    openPlayerRequests: StateFlow<Boolean>,
    onPlayerOpened: () -> Unit,
    startPage: com.luchangcs.swan.core.data.settings.StartPage,
    hideNavOnScroll: Boolean,
) {
    val nav = rememberNavController()
    // Read once: changing the setting applies from the next launch instead of rebuilding the graph under the user.
    val startRoute = rememberSaveable {
        when (startPage) {
            com.luchangcs.swan.core.data.settings.StartPage.SONGS -> Routes.LIBRARY
            com.luchangcs.swan.core.data.settings.StartPage.PLAYLISTS -> Routes.PLAYLISTS
            com.luchangcs.swan.core.data.settings.StartPage.SEARCH -> Routes.SEARCH
            com.luchangcs.swan.core.data.settings.StartPage.STATS -> Routes.STATS
            com.luchangcs.swan.core.data.settings.StartPage.HOME -> Routes.HOME
        }
    }
    // Opened from a widget / the notification: Now Playing is shown straight away, without sliding up over the
    // page the app was left on (or the start page on a cold start).
    var playerOpen by rememberSaveable { mutableStateOf(openPlayerRequests.value) }
    var openInstantly by androidx.compose.runtime.remember { mutableStateOf(openPlayerRequests.value) }
    // A text field under the player (e.g. search) must not keep the keyboard up over Now Playing.
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(playerOpen) {
        if (playerOpen) {
            focusManager.clearFocus()
            keyboard?.hide()
        }
    }
    val openRequest by openPlayerRequests.collectAsState()
    // Pages opened from Now Playing (album, artist, settings, tag editor…) slide in over it while it stays open
    // underneath; Back slides them away and uncovers it. [returnToPlayerAt] is the page under Now Playing.
    var returnToPlayerAt by rememberSaveable { mutableStateOf<String?>(null) }
    // Covered: a page is open above Now Playing (Back belongs to it). [belowPage] is the visual side: while set, Now
    // Playing is drawn under the app and that page (the one under Now Playing) is hidden. It lags behind [playerCovered]
    // by the page's slide-out, so Back works on Now Playing as soon as the page above starts leaving.
    var playerCovered by rememberSaveable { mutableStateOf(false) }
    var belowPage by rememberSaveable { mutableStateOf<String?>(null) }
    // The last registered back handler wins; bumped to register Now Playing's handlers again (see below).
    var playerBackOrder by androidx.compose.runtime.remember { mutableStateOf(0) }
    LaunchedEffect(openRequest) {
        if (openRequest) {
            openInstantly = true
            playerOpen = true
            // Asked for from a widget while a page covers it: show it on top again.
            playerCovered = false
            returnToPlayerAt = null
            belowPage = null
            onPlayerOpened()
        }
    }
    // Recreated (rotation) half-way through uncovering: finish it.
    LaunchedEffect(Unit) { if (!playerCovered) belowPage = null }
    val playerState by playerVm.state.collectAsStateWithLifecycle()
    fun openFromPlayer(route: String) {
        val under = nav.currentBackStackEntry?.id
        returnToPlayerAt = under
        belowPage = under
        playerCovered = true
        nav.navigate(route)
    }
    LaunchedEffect(nav) {
        var previous: String? = null
        nav.currentBackStackEntryFlow.collect { entry ->
            val target = returnToPlayerAt
            // previous == null: the collector started over (rotation) while the page above was being closed.
            if (target != null && entry.id == target && previous != target && (previous != null || playerCovered)) {
                if (playerCovered) {
                    // Back on the page under Now Playing: Back belongs to Now Playing again at once (registered anew,
                    // so it comes before that page's own handlers); it shows on top once the page above has slid away.
                    playerCovered = false
                    returnToPlayerAt = null
                    playerBackOrder++
                    launch {
                        kotlinx.coroutines.delay(POP_MS + 20L)
                        if (belowPage == target) belowPage = null
                    }
                } else {
                    playerOpen = true
                    returnToPlayerAt = null
                }
            }
            previous = entry.id
        }
    }
    LaunchedEffect(playerOpen) {
        if (playerOpen && !playerCovered) returnToPlayerAt = null
        // Closed while still drawn underneath (a quick second Back): nothing is under anything any more.
        if (!playerOpen) belowPage = null
    }
    val playerOnTop = playerOpen && !playerCovered && belowPage == null
    // Floating lyrics step aside over Now Playing, which shows the lyrics itself.
    LaunchedEffect(playerOnTop, playerState.current != null) { playerVm.setPlayerScreenVisible(playerOnTop && playerState.current != null) }
    val libraryVm: LibraryViewModel = hiltViewModel()
    val scope = rememberCoroutineScope()
    val libraryNav = LibraryNav(
        // Already on that album / artist (e.g. "Go to album" from its own list): stay instead of stacking a copy.
        openAlbum = { if (!nav.isShowing("album", it)) nav.navigate(Routes.collection("album", it)) },
        openArtist = { if (!nav.isShowing("artist", it)) nav.navigate(Routes.collection("artist", it)) },
        openGenre = { id, name -> nav.navigate(Routes.collection("genre", id, title = name)) },
        openFolder = { path -> nav.navigate(Routes.collection("folder", key = path, title = path.substringAfterLast('/'))) },
        // Opened on top of the library / playlists (not as a tab switch), so Back returns there.
        openSearch = { nav.navigate(Routes.SEARCH) { launchSingleTop = true } },
        openSettings = { nav.navigate(Routes.SETTINGS) },
        openPlaylist = { nav.navigate(Routes.playlist(it)) },
        openCollection = { kind -> nav.navigate(Routes.collection(kind)) },
        editTags = { id -> nav.navigate("tags/$id") },
        openArtistAs = { id, role -> if (!nav.isShowing("artist", id)) nav.navigate(Routes.collection("artist", id, key = role.name)) },
        openAudioEffects = { nav.navigate(Routes.AUDIO_SETTINGS) },
        openHelp = { nav.navigate(Routes.HELP) },
    )
    val openArtistByName: (String) -> Unit = { name -> scope.launch { libraryVm.artistIdByName(name)?.let(libraryNav.openArtist) } }
    val bg = MaterialTheme.colorScheme.surface
    val tint = LocalCoverColors.current?.vibrant ?: MaterialTheme.colorScheme.primary
    // Tablets, landscape phones and unfolded foldables use a side rail instead of the bottom bar.
    val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        // A queue of unplayable files fails in quick succession: fold those into one updating message.
        var toast: android.widget.Toast? = null
        var count = 0
        var lastAt = 0L
        playerVm.issues.collect { issue ->
            val now = android.os.SystemClock.elapsedRealtime()
            count = if (now - lastAt < 4_000) count + 1 else 1
            lastAt = now
            val pack = issue.kind == com.luchangcs.swan.core.playback.PlaybackIssue.Kind.NEEDS_DECODER_PACK
            val text = when {
                count > 1 && pack -> context.resources.getQuantityString(R.plurals.playback_needs_pack_many, count, count)
                count > 1 -> context.resources.getQuantityString(R.plurals.playback_failed_many, count, count)
                pack -> context.getString(R.string.playback_needs_pack, issue.title)
                else -> context.getString(R.string.playback_failed, issue.title)
            }
            toast?.cancel()
            toast = android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).also { it.show() }
        }
    }
    // System bar icons follow Swan's theme (not the system's), and stay light over the always-dark player.
    val view = androidx.compose.ui.platform.LocalView.current
    val lightBars = MaterialTheme.colorScheme.surface.luminance() > 0.5f && !(playerOnTop && playerState.current != null) && route != Routes.WRAPPED
    LaunchedEffect(lightBars) {
        val window = (view.context as? android.app.Activity)?.window ?: return@LaunchedEffect
        androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightBars
        }
    }
    // The bottom bar tucks away while a list scrolls down and comes back on scrolling up (or on another page).
    var navShown by androidx.compose.runtime.remember { mutableStateOf(true) }
    LaunchedEffect(route, hideNavOnScroll) { navShown = true }
    val navScroll = androidx.compose.runtime.remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            // Any pull downwards brings it back, even at the top of a list that can't scroll further (a short list
            // could otherwise lose its bottom bar for good); it hides only when content really scrolled up.
            override fun onPreScroll(
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
                if (available.y > NAV_HIDE_SLOP) navShown = true
                return androidx.compose.ui.geometry.Offset.Zero
            }

            override fun onPostScroll(
                consumed: androidx.compose.ui.geometry.Offset,
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
                if (consumed.y < -NAV_HIDE_SLOP) navShown = false
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }
    val snackbar = androidx.compose.runtime.remember { androidx.compose.material3.SnackbarHostState() }
    NewSongsNotice(snackbar, onShow = { nav.navigate(Routes.collection("added")) })
    CompositionLocalProvider(
        com.luchangcs.swan.core.designsystem.component.LocalSnackbarHost provides snackbar,
        com.luchangcs.swan.core.designsystem.component.LocalPlaybackActive provides playerState.isPlaying,
    ) {
    Box(Modifier.fillMaxSize()) {
        // Blends into the next song's colors (read while drawing, so the fade doesn't recompose the app).
        val bgAnim = androidx.compose.animation.animateColorAsState(bg, tween(600), label = "appBg")
        val tintAnim = androidx.compose.animation.animateColorAsState(tint, tween(600), label = "appTint")
        val vivid = style == SwanStyle.VIVID
        val appBackground: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = androidx.compose.runtime.remember(vivid) {
            {
                val b = bgAnim.value
                if (vivid) drawRect(Brush.verticalGradient(0f to lerp(b, tintAnim.value, 0.30f), 0.45f to lerp(b, tintAnim.value, 0.08f), 1f to b, endY = size.height))
                else drawRect(b)
            }
        }
        // While a page covers Now Playing, the app's backdrop and bars step aside: Now Playing shows wherever the page
        // isn't (as it slides in and out).
        val playerBelow = belowPage != null
        Row(Modifier.fillMaxSize().drawBehind { if (!playerBelow) appBackground() }) {
            // A tab switch passes through the tab's own top page: that must not count as "back from a page opened in Now Playing".
            val selectTab: (String) -> Unit = { r ->
                returnToPlayerAt = null
                if (playerCovered || belowPage != null) {
                    playerCovered = false
                    belowPage = null
                    playerOpen = false
                }
                nav.selectTab(r, startRoute)
            }
            if (wide && route != Routes.WRAPPED && !playerBelow) SideRail(nav, style, startRoute, selectTab)
            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = Color.Transparent,
                snackbarHost = { androidx.compose.material3.SnackbarHost(snackbar) },
                bottomBar = {
                    if (route == Routes.WRAPPED || playerBelow) return@Scaffold
                    Column(
                        Modifier.background(
                            when (style) {
                                SwanStyle.EXPRESSIVE -> MaterialTheme.colorScheme.surfaceContainer
                                SwanStyle.MINIMAL -> MaterialTheme.colorScheme.surface
                                SwanStyle.VIVID -> MaterialTheme.colorScheme.surfaceContainerLow
                            },
                        ).navigationBarsPadding(),
                    ) {
                        if (playerState.current != null) MiniPlayer(playerVm, onExpand = { playerOpen = true }, onLocate = if (route == Routes.LIBRARY) libraryVm::locateCurrent else null)
                        if (!wide) {
                            AnimatedVisibility(
                                visible = navShown || !hideNavOnScroll,
                                enter = androidx.compose.animation.expandVertically(tween(200)),
                                exit = androidx.compose.animation.shrinkVertically(tween(200)),
                            ) { BottomBar(nav, style, startRoute, selectTab) }
                        }
                    }
                },
            ) { padding ->
                // Every page draws the app's backdrop itself, so pages can slide over each other without showing through.
                CompositionLocalProvider(
                    LocalPageBackground provides appBackground,
                    // The page under Now Playing hides at once (before the new page's slide even starts) and stays
                    // hidden until Now Playing is back on top: what shows around the sliding page is Now Playing.
                    LocalHiddenPage provides { belowPage },
                    com.luchangcs.swan.core.designsystem.component.LocalRevealNavBar provides { navShown = true },
                ) {
                NavHost(
                    nav, startDestination = startRoute,
                    modifier = if (hideNavOnScroll && !wide) Modifier.nestedScroll(navScroll) else Modifier,
                    // One motion everywhere: a page slides in from the right over the one below (which moves a little
                    // to the left) and slides back out to the right; tabs cross-fade; Now Playing slides up and down.
                    enterTransition = {
                        if (isTabSwitch()) fadeIn(tween(TAB_FADE_MS))
                        else slideInHorizontally(tween(PUSH_MS, easing = PageEasing)) { it }
                    },
                    exitTransition = {
                        if (isTabSwitch()) fadeOut(tween(TAB_FADE_MS))
                        else slideOutHorizontally(tween(PUSH_MS, easing = PageEasing)) { -it / 4 }
                    },
                    popEnterTransition = {
                        if (isTabSwitch()) fadeIn(tween(TAB_FADE_MS))
                        else slideInHorizontally(tween(POP_MS, easing = PageEasing)) { -it / 4 }
                    },
                    popExitTransition = {
                        if (isTabSwitch()) fadeOut(tween(TAB_FADE_MS))
                        else slideOutHorizontally(tween(POP_MS, easing = PageEasing)) { it }
                    },
                    // Back gesture: the page follows the finger to the right, revealing the one below. The back button
                    // also arrives as a "predictive" back once it is held a moment (a slow tap is enough): it plays the
                    // same slide as the arrow at the top, driven by the system, instead of moving a third of the way and
                    // vanishing. (The library default shrank the page to 70 %.)
                    predictivePopEnterTransition = { edge ->
                        when {
                            isTabSwitch() -> fadeIn(tween(PREDICTIVE_MS, easing = LinearEasing))
                            edge.isBackButton() -> slideInHorizontally(tween(POP_MS, easing = PageEasing)) { -it / 4 }
                            else -> slideInHorizontally(tween(PREDICTIVE_MS, easing = LinearEasing)) { -it / 4 }
                        }
                    },
                    predictivePopExitTransition = { edge ->
                        when {
                            isTabSwitch() -> fadeOut(tween(PREDICTIVE_MS, easing = LinearEasing))
                            edge.isBackButton() -> slideOutHorizontally(tween(POP_MS, easing = PageEasing)) { it }
                            else -> slideOutHorizontally(tween(PREDICTIVE_MS, easing = LinearEasing)) { it }
                        }
                    },
                ) {
                    page(Routes.HOME) {
                        var homeActions by androidx.compose.runtime.remember { mutableStateOf<com.luchangcs.swan.core.model.Song?>(null) }
                        var homeCollection by androidx.compose.runtime.remember { mutableStateOf<com.luchangcs.swan.feature.library.CollectionTarget?>(null) }
                        HomeScreen(
                            hiltViewModel(),
                            HomeNav(
                                openCollection = { kind -> nav.navigate(Routes.collection(kind)) },
                                openAlbum = libraryNav.openAlbum,
                                openArtist = libraryNav.openArtist,
                                openSettings = libraryNav.openSettings,
                                rescan = { libraryVm.scan() },
                                openAudioEffects = libraryNav.openAudioEffects,
                                openHelp = libraryNav.openHelp,
                                openPlayer = { playerOpen = true },
                                songActions = { homeActions = it },
                                openContext = { ctx, title ->
                                    libraryNav.open(com.luchangcs.swan.feature.library.CollectionTarget(ctx, title, null, null))
                                },
                                collectionMenu = { ctx, title, subtitle, cover ->
                                    homeCollection = com.luchangcs.swan.feature.library.CollectionTarget(ctx, title, subtitle, cover)
                                },
                            ),
                            padding,
                        )
                        homeActions?.let { song -> com.luchangcs.swan.feature.library.SongActionsSheet(song, libraryVm, libraryNav, onDismiss = { homeActions = null }) }
                        homeCollection?.let { t -> com.luchangcs.swan.feature.library.CollectionActionsSheet(t, libraryVm, libraryNav, onDismiss = { homeCollection = null }) }
                    }
                    page(Routes.LIBRARY) { LibraryScreen(libraryVm, libraryNav, padding) }
                    page(Routes.PLAYLISTS) { com.luchangcs.swan.feature.library.PlaylistsScreen(libraryVm, libraryNav, padding) }
                    // No keyboard popping up when Search is the page Swan opens on.
                    page(Routes.SEARCH) { SearchScreen(libraryVm, libraryNav, padding, autoFocus = nav.previousBackStackEntry != null) }
                    page(Routes.STATS) {
                        StatsScreen(
                            hiltViewModel(), padding, onOpenArtist = openArtistByName,
                            onOpenWrapped = { nav.navigate("stats/wrapped/${it.name}") },
                            onOpenAchievements = { nav.navigate(Routes.ACHIEVEMENTS) },
                            onOpenTop = { kind, range -> nav.navigate("stats/top/${kind.name}?range=${range.name}") },
                            onOpenAlbum = libraryNav.openAlbum,
                        )
                    }
                    page(
                        Routes.TOP,
                        arguments = listOf(
                            navArgument("kind") { type = NavType.StringType },
                            navArgument("range") { type = NavType.StringType; nullable = true; defaultValue = null },
                        ),
                    ) { entry ->
                        val kind = entry.arguments?.getString("kind")
                            ?.let { k -> com.luchangcs.swan.feature.stats.TopKind.entries.firstOrNull { it.name == k } }
                            ?: com.luchangcs.swan.feature.stats.TopKind.SONGS
                        com.luchangcs.swan.feature.stats.TopListScreen(
                            hiltViewModel(), kind, padding, onBack = { nav.popBackStack() },
                            onOpenArtist = openArtistByName, onOpenAlbum = libraryNav.openAlbum,
                        )
                    }
                    page(Routes.WRAPPED, arguments = listOf(navArgument("period") { type = NavType.StringType })) {
                        com.luchangcs.swan.feature.stats.WrappedScreen(hiltViewModel(), onClose = { nav.popBackStack() })
                    }
                    page(Routes.TAGS, arguments = listOf(navArgument("id") { type = NavType.StringType })) {
                        com.luchangcs.swan.feature.library.TagEditorScreen(hiltViewModel(), onBack = { nav.popBackStack() }, contentPadding = padding)
                    }
                    page(Routes.ACHIEVEMENTS) {
                        com.luchangcs.swan.feature.stats.AchievementsScreen(hiltViewModel(), onBack = { nav.popBackStack() }, contentPadding = padding)
                    }
                    page(Routes.SETTINGS) {
                        SettingsScreen(
                            hiltViewModel(), onBack = { nav.popBackStack() }, contentPadding = padding, versionName = versionName(),
                            onOpenCategory = { c, focus -> nav.openSettings(c, focus) },
                            onOpenHelp = { nav.navigate(Routes.HELP) },
                            onOpenThanks = { nav.navigate(Routes.THANKS) },
                        )
                    }
                    page(
                        Routes.SETTINGS_PAGE,
                        arguments = listOf(
                            navArgument("category") { type = NavType.StringType },
                            navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null },
                        ),
                    ) { entry ->
                        val category = entry.arguments?.getString("category")
                            ?.let { c -> com.luchangcs.swan.feature.settings.SettingsCategory.entries.firstOrNull { it.name == c } }
                            ?: com.luchangcs.swan.feature.settings.SettingsCategory.GENERAL
                        SettingsScreen(
                            hiltViewModel(), onBack = { nav.popBackStack() }, contentPadding = padding, versionName = versionName(),
                            category = category, focus = entry.arguments?.getString("focus"),
                            onOpenCategory = { c, focus -> nav.openSettings(c, focus) },
                            onOpenHelp = { nav.navigate(Routes.HELP) },
                            onOpenThanks = { nav.navigate(Routes.THANKS) },
                        )
                    }
                    page(Routes.APPEARANCE) {
                        val context = LocalContext.current
                        var icon by androidx.compose.runtime.remember { mutableStateOf(AppIcons.current(context)) }
                        com.luchangcs.swan.feature.settings.AppearanceScreen(
                            hiltViewModel(), onBack = { nav.popBackStack() }, contentPadding = padding,
                            icons = androidx.compose.runtime.remember { AppIcons.options(context) },
                            currentIcon = icon,
                            onIcon = { AppIcons.set(context, it); icon = AppIcons.current(context) },
                        )
                    }
                    page(Routes.HELP) {
                        com.luchangcs.swan.feature.settings.HelpScreen(
                            onBack = { nav.popBackStack() }, contentPadding = padding,
                            onOpenSettings = { c, focus -> nav.openSettings(c, focus) },
                            onRescan = { libraryVm.scan() },
                        )
                    }
                    page(Routes.THANKS) {
                        com.luchangcs.swan.feature.settings.ThanksScreen(onBack = { nav.popBackStack() }, contentPadding = padding)
                    }
                    page(Routes.AUDIO_SETTINGS) {
                        com.luchangcs.swan.feature.settings.AudioEffectsScreen(hiltViewModel(), onBack = { nav.popBackStack() }, contentPadding = padding)
                    }
                    page(Routes.LYRICS_SETTINGS) {
                        com.luchangcs.swan.feature.lyrics.LyricsSettingsScreen(hiltViewModel(), onBack = { nav.popBackStack() }, contentPadding = padding)
                    }
                    page(
                        Routes.COLLECTION,
                        arguments = listOf(
                            navArgument("kind") { type = NavType.StringType },
                            navArgument("id") { type = NavType.StringType; defaultValue = "" },
                            navArgument("key") { type = NavType.StringType; defaultValue = "" },
                            navArgument("title") { type = NavType.StringType; defaultValue = "" },
                        ),
                    ) { entry ->
                        val kind = entry.arguments?.getString("kind").orEmpty()
                        val title = entry.arguments?.getString("title").orEmpty().ifEmpty {
                            when (kind) {
                                "favorites" -> stringResource(R.string.favorites)
                                "recent" -> stringResource(R.string.recently_played)
                                "added" -> stringResource(R.string.recently_added)
                                "most" -> stringResource(R.string.most_played)
                                "never" -> stringResource(R.string.never_played)
                                else -> ""
                            }
                        }
                        CollectionScreen(hiltViewModel(), libraryNav, title, onBack = { nav.popBackStack() }, contentPadding = padding)
                    }
                    page(Routes.PLAYLIST, arguments = listOf(navArgument("id") { type = NavType.StringType })) {
                        com.luchangcs.swan.feature.library.PlaylistScreen(hiltViewModel(), libraryNav, onBack = { nav.popBackStack() }, contentPadding = padding)
                    }
                }
                }
            }
        }
        // Back gesture over the player: it shrinks a little and lowers with the finger, then slides away (or springs
        // back if the gesture is cancelled). The player's own handlers (lyrics, layout editing) come first.
        val backProgress = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
        // The last registered back handler wins. When the activity is recreated (rotation) with the player open, the
        // player composes before the NavHost, which registers later inside the Scaffold's subcomposition and would
        // take Back away from the player; so the player's handlers register again one frame later.
        val playerOpenAtStart = androidx.compose.runtime.remember { playerOpen }
        if (playerOpenAtStart) {
            LaunchedEffect(Unit) {
                androidx.compose.runtime.withFrameNanos { }
                playerBackOrder++
            }
        }
        LaunchedEffect(playerOpen) { if (playerOpen) backProgress.snapTo(0f) }
        val playerShown = playerOpen && playerState.current != null
        LaunchedEffect(playerShown) {
            if (playerShown && openInstantly) {
                kotlinx.coroutines.delay(500)
                openInstantly = false
            }
        }
        // Covered by a page opened from it, Now Playing sits under the app and leaves Back to that page.
        AnimatedVisibility(
            visible = playerShown,
            enter = if (openInstantly) androidx.compose.animation.EnterTransition.None else slideInVertically(tween(380)) { it } + fadeIn(),
            exit = slideOutVertically(tween(320)) { it } + fadeOut(),
            modifier = Modifier.zIndex(if (playerBelow) -1f else 0f),
        ) {
            // Keyed: a new key registers the handler again, making it the newest (Now Playing's own state is kept).
            androidx.compose.runtime.key(playerBackOrder) {
                androidx.activity.compose.PredictiveBackHandler(enabled = playerOpen && !playerCovered) { events ->
                    try {
                        events.collect { backProgress.snapTo(it.progress) }
                        playerOpen = false
                    } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                        scope.launch { backProgress.animateTo(0f) }
                        throw e
                    }
                }
            }
            Surface(
                Modifier.fillMaxSize().graphicsLayer {
                    val p = backProgress.value
                    scaleX = 1f - 0.08f * p
                    scaleY = 1f - 0.08f * p
                    translationY = p * 48.dp.toPx()
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(32.dp * p)
                    clip = p > 0f
                },
                // Transparent: dragging the player down or the back gesture shows the app underneath.
                color = Color.Transparent,
            ) {
                NowPlayingScreen(
                    playerVm,
                    onCollapse = { playerOpen = false },
                    // Album and artist pages opened from Now Playing lead back to it, like settings do.
                    onOpenAlbum = { id ->
                        // Already showing under Now Playing: just reveal it.
                        if (nav.isShowing("album", id)) playerOpen = false else openFromPlayer(Routes.collection("album", id))
                    },
                    onOpenArtist = { name ->
                        scope.launch {
                            val id = libraryVm.artistIdByName(name) ?: return@launch
                            if (nav.isShowing("artist", id)) playerOpen = false else openFromPlayer(Routes.collection("artist", id))
                        }
                    },
                    onOpenAudioEffects = { openFromPlayer(Routes.AUDIO_SETTINGS) },
                    onEditTags = { id -> openFromPlayer("tags/$id") },
                    onOpenSettings = { openFromPlayer(Routes.SETTINGS) },
                    covered = playerCovered,
                    backOrder = playerBackOrder,
                )
            }
        }
    }
    }
}

/**
 * After a scan that found new songs (a download, files copied from a PC), a short notice with a shortcut to them.
 * The play queue isn't changed: it's what the user chose to play.
 */
@Composable
private fun NewSongsNotice(snackbar: androidx.compose.material3.SnackbarHostState, onShow: () -> Unit) {
    val appVm: AppViewModel = hiltViewModel()
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val scan by appVm.scanState.collectAsStateWithLifecycle()
    LaunchedEffect(scan) {
        val s = scan as? com.luchangcs.swan.core.model.ScanState.Finished ?: return@LaunchedEffect
        // The first scan of an empty library isn't news.
        if (s.added == 0 || s.firstScan || s.added >= s.total || appVm.consumeNotice(s)) return@LaunchedEffect
        snackbar.currentSnackbarData?.dismiss()
        val text = context.resources.getQuantityString(R.plurals.new_songs, s.added, s.added)
        scope.launch {
            val r = snackbar.showSnackbar(text, context.getString(R.string.new_songs_show), duration = androidx.compose.material3.SnackbarDuration.Long)
            if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) onShow()
        }
    }
}

@Composable
private fun versionName(): String {
    val context = LocalContext.current
    return runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
}

/** Opens a settings page; [focus] names a setting there to scroll to and highlight. */
private fun NavHostController.openSettings(category: com.luchangcs.swan.feature.settings.SettingsCategory, focus: String? = null) = navigate(
    when (category) {
        com.luchangcs.swan.feature.settings.SettingsCategory.APPEARANCE -> Routes.APPEARANCE
        com.luchangcs.swan.feature.settings.SettingsCategory.PLAYBACK -> Routes.AUDIO_SETTINGS
        com.luchangcs.swan.feature.settings.SettingsCategory.LYRICS -> Routes.LYRICS_SETTINGS
        else -> "settings/c/${category.name}" + (focus?.let { "?focus=$it" } ?: "")
    },
)

private const val TAB_FADE_MS = 120
private const val PUSH_MS = 320
// Closing is a little quicker than opening: the page being uncovered also has to be rebuilt, and a long tail on top
// of that reads as sluggish.
private const val POP_MS = 260
private const val PREDICTIVE_MS = 300
/** Scroll distance (px per event) that hides or shows the bottom bar; ignores tiny jitters. */
private const val NAV_HIDE_SLOP = 4f

private val TabRoutes = setOf(Routes.LIBRARY, Routes.PLAYLISTS, Routes.HOME, Routes.SEARCH, Routes.STATS)

/** The current page is the album / artist page with this id. */
private fun NavHostController.isShowing(kind: String, id: Long): Boolean {
    val entry = currentBackStackEntry ?: return false
    return entry.destination.route == Routes.COLLECTION && entry.arguments?.getString("kind") == kind &&
        entry.arguments?.getString("id")?.toLongOrNull() == id
}

/** A back event that doesn't come from a swipe at a screen edge: the back button (or key). */
private fun Int.isBackButton() = this != androidx.activity.BackEventCompat.EDGE_LEFT && this != androidx.activity.BackEventCompat.EDGE_RIGHT

private fun androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.isTabSwitch() =
    initialState.destination.route in TabRoutes && targetState.destination.route in TabRoutes

/**
 * The tab the user is in: everything opened from a tab (album pages, settings, a top list) sits above it in the back
 * stack. The start tab is at the bottom; any other tab is on top of it.
 */
private fun NavHostController.section(startRoute: String): String =
    TabRoutes.firstOrNull { it != startRoute && runCatching { getBackStackEntry(it) }.isSuccess } ?: startRoute

/**
 * Bottom bar tap. The tab being left first goes back to its own top page, so pages opened from it (settings, an album,
 * achievements) don't reappear later; its scroll position is kept. Tapping the current tab returns to its top page.
 */
private fun NavHostController.selectTab(tab: String, startRoute: String) {
    val current = section(startRoute)
    popBackStack(current, inclusive = false)
    if (tab != current) navigateTab(tab)
}

private fun NavHostController.navigateTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

// Home sits in the middle, with the library and playlists on one side and search and stats on the other.
private val TopLevel = listOf(
    Triple(Routes.LIBRARY, Icons.Rounded.LibraryMusic, R.string.nav_library),
    Triple(Routes.PLAYLISTS, Icons.AutoMirrored.Rounded.QueueMusic, R.string.nav_playlists),
    Triple(Routes.HOME, Icons.Rounded.Home, R.string.nav_home),
    Triple(Routes.SEARCH, Icons.Rounded.Search, R.string.nav_search),
    Triple(Routes.STATS, Icons.Rounded.BarChart, R.string.nav_stats),
)

@Composable
private fun SideRail(nav: NavHostController, style: SwanStyle, startRoute: String, onSelect: (String) -> Unit) {
    val entry by nav.currentBackStackEntryAsState()
    val section = androidx.compose.runtime.remember(entry) { runCatching { nav.section(startRoute) }.getOrDefault(startRoute) }
    // A landscape phone is too short for the logo and five labelled items: the logo goes, so items aren't squeezed.
    val tall = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp >= 480
    androidx.compose.material3.NavigationRail(
        containerColor = Color.Transparent,
        modifier = Modifier.statusBarsPadding(),
        header = if (tall) {
            { Icon(painterResource(R.drawable.media3_notification_small_icon), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 12.dp).size(28.dp)) }
        } else null,
    ) {
        Spacer(Modifier.weight(1f))
        TopLevel.forEach { (r, icon, label) ->
            androidx.compose.material3.NavigationRailItem(
                selected = r == section,
                onClick = { onSelect(r) },
                icon = { Icon(icon, null) },
                label = { Text(stringResource(label)) },
                colors = if (style == SwanStyle.MINIMAL) {
                    androidx.compose.material3.NavigationRailItemDefaults.colors(
                        indicatorColor = Color.Transparent,
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                    )
                } else androidx.compose.material3.NavigationRailItemDefaults.colors(),
            )
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun BottomBar(nav: NavHostController, style: SwanStyle, startRoute: String, onSelect: (String) -> Unit) {
    val entry by nav.currentBackStackEntryAsState()
    // The tab stays lit on pages opened from it (settings included).
    val section = androidx.compose.runtime.remember(entry) { runCatching { nav.section(startRoute) }.getOrDefault(startRoute) }
    val items = TopLevel
    // The short (64 dp) bar leaves more room for lists than the classic 80 dp one. Insets are handled by the caller.
    androidx.compose.material3.ShortNavigationBar(containerColor = Color.Transparent, windowInsets = androidx.compose.foundation.layout.WindowInsets(0)) {
        items.forEach { (r, icon, label) ->
            androidx.compose.material3.ShortNavigationBarItem(
                selected = r == section,
                onClick = { onSelect(r) },
                icon = { Icon(icon, null) },
                label = { Text(stringResource(label)) },
                colors = if (style == SwanStyle.MINIMAL) {
                    androidx.compose.material3.ShortNavigationBarItemDefaults.colors(
                        selectedIndicatorColor = Color.Transparent,
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColorTopIconPosition = MaterialTheme.colorScheme.primary,
                    )
                } else androidx.compose.material3.ShortNavigationBarItemDefaults.colors(),
            )
        }
    }
}

@Composable
private fun rememberAppFont(font: com.luchangcs.swan.core.data.settings.AppFont, version: Int): androidx.compose.ui.text.font.FontFamily? {
    val context = androidx.compose.ui.platform.LocalContext.current
    return androidx.compose.runtime.remember(font, version) {
        when (font) {
            com.luchangcs.swan.core.data.settings.AppFont.SYSTEM -> null
            com.luchangcs.swan.core.data.settings.AppFont.SERIF -> androidx.compose.ui.text.font.FontFamily.Serif
            com.luchangcs.swan.core.data.settings.AppFont.CUSTOM -> com.luchangcs.swan.core.data.settings.CustomFont.file(context)
                .takeIf { it.length() > 0 }
                ?.let { f -> runCatching { android.graphics.Typeface.createFromFile(f) }.getOrNull() }
                ?.let { androidx.compose.ui.text.font.FontFamily(it) }
        }
    }
}

/** Draws the app's backdrop behind a page (set by the scaffold). */
private val LocalPageBackground = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit> { {} }

/** The back stack entry hidden because Now Playing (open over it) is covered by a page opened from it; read while drawing. */
private val LocalHiddenPage = androidx.compose.runtime.staticCompositionLocalOf<() -> String?> { { null } }

/** A NavHost destination whose page is opaque (the app's backdrop), so sliding pages don't show through each other. */
private fun androidx.navigation.NavGraphBuilder.page(
    route: String,
    arguments: List<androidx.navigation.NamedNavArgument> = emptyList(),
    content: @Composable androidx.compose.animation.AnimatedContentScope.(androidx.navigation.NavBackStackEntry) -> Unit,
) = composable(route, arguments) { entry ->
    val background = LocalPageBackground.current
    val hidden = LocalHiddenPage.current
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (hidden() == entry.id) 0f else 1f }.drawBehind(background)) { content(entry) }
}

/**
 * Material's "emphasized decelerate": pages start moving at full speed and settle gently, so a tap or a back press
 * gets an immediate response (an ease-in-out curve felt slow at the start).
 */
private val PageEasing = androidx.compose.animation.core.CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
