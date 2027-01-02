package com.luchangcs.swan.ui

import android.app.Activity
import android.graphics.Typeface
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.luchangcs.swan.R
import com.luchangcs.swan.core.data.settings.AppFont
import com.luchangcs.swan.core.data.settings.CustomFont
import com.luchangcs.swan.core.data.settings.PhoneFonts
import com.luchangcs.swan.core.data.settings.SongRowStyle
import com.luchangcs.swan.core.data.settings.StartPage
import com.luchangcs.swan.core.data.settings.ThemeMode
import com.luchangcs.swan.core.data.settings.UiStyle
import com.luchangcs.swan.core.designsystem.component.LocalCoverColors
import com.luchangcs.swan.core.designsystem.component.LocalPlaybackActive
import com.luchangcs.swan.core.designsystem.component.LocalRevealBottomBar
import com.luchangcs.swan.core.designsystem.component.LocalRevealNavBar
import com.luchangcs.swan.core.designsystem.component.LocalSnackbarHost
import com.luchangcs.swan.core.designsystem.component.LocalSongRowOptions
import com.luchangcs.swan.core.designsystem.component.SongRowOptions
import com.luchangcs.swan.core.designsystem.component.rememberCoverColors
import com.luchangcs.swan.core.designsystem.theme.DarkMode
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.designsystem.theme.Motion
import com.luchangcs.swan.core.designsystem.theme.SwanStyle
import com.luchangcs.swan.core.designsystem.theme.SwanTheme
import com.luchangcs.swan.core.designsystem.theme.weightedFontFamily
import com.luchangcs.swan.core.model.ScanState
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.artwork
import com.luchangcs.swan.core.playback.PlaybackIssue
import com.luchangcs.swan.feature.home.HomeNav
import com.luchangcs.swan.feature.home.HomeScreen
import com.luchangcs.swan.feature.library.CollectionActionsSheet
import com.luchangcs.swan.feature.library.CollectionScreen
import com.luchangcs.swan.feature.library.CollectionTarget
import com.luchangcs.swan.feature.library.LibraryNav
import com.luchangcs.swan.feature.library.LibraryScreen
import com.luchangcs.swan.feature.library.LibraryViewModel
import com.luchangcs.swan.feature.library.PlaylistScreen
import com.luchangcs.swan.feature.library.PlaylistsScreen
import com.luchangcs.swan.feature.library.SearchScreen
import com.luchangcs.swan.feature.library.SongActionsSheet
import com.luchangcs.swan.feature.library.TagEditorScreen
import com.luchangcs.swan.feature.library.open
import com.luchangcs.swan.feature.lyrics.DesktopLyricsSettingsScreen
import com.luchangcs.swan.feature.lyrics.LyricsSettingsScreen
import com.luchangcs.swan.feature.player.MiniPlayer
import com.luchangcs.swan.feature.player.NowPlayingScreen
import com.luchangcs.swan.feature.player.PlayerViewModel
import com.luchangcs.swan.feature.settings.AppearanceScreen
import com.luchangcs.swan.feature.settings.AudioEffectsScreen
import com.luchangcs.swan.feature.settings.ChangelogScreen
import com.luchangcs.swan.feature.settings.CornerSettingsScreen
import com.luchangcs.swan.feature.settings.EqualizerScreen
import com.luchangcs.swan.feature.settings.FontSettingsScreen
import com.luchangcs.swan.feature.settings.HelpScreen
import com.luchangcs.swan.feature.settings.NowPlayingSettingsScreen
import com.luchangcs.swan.feature.settings.PlaybackMoreScreen
import com.luchangcs.swan.feature.settings.ReplayGainScreen
import com.luchangcs.swan.feature.settings.SettingsCategory
import com.luchangcs.swan.feature.settings.SettingsPage
import com.luchangcs.swan.feature.settings.SettingsScreen
import com.luchangcs.swan.feature.settings.ThanksScreen
import com.luchangcs.swan.feature.stats.AchievementsScreen
import com.luchangcs.swan.feature.stats.StatsScreen
import com.luchangcs.swan.feature.stats.TopKind
import com.luchangcs.swan.feature.stats.TopListScreen
import com.luchangcs.swan.feature.stats.WrappedArchiveScreen
import com.luchangcs.swan.feature.stats.WrappedScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException
@Composable
fun SwanApp(openPlayerRequests: StateFlow<Boolean>, onPlayerOpened: () -> Unit) {
    val appVm: AppViewModel = hiltViewModel()
    val loadedUi by appVm.ui.collectAsStateWithLifecycle()
    val onboarded by appVm.onboarded.collectAsStateWithLifecycle()
    val ui = loadedUi ?: return
    // Created once the settings are loaded, so its own copy of them starts from the user's values.
    val playerVm: PlayerViewModel = hiltViewModel()
    val playerState by playerVm.state.collectAsStateWithLifecycle()
    val coverColors = rememberCoverColors(playerState.current?.takeIf { it.path.isNotEmpty() }?.artwork, persist = true)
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
        gradients = ui.gradients,
        fontFamily = rememberAppFont(ui.appFont, ui.appFontFamily, appVm.fontVersion.collectAsStateWithLifecycle().value),
    ) {
        val rowOptions = SongRowOptions(
            compact = ui.songRowStyle == SongRowStyle.COMPACT,
            cover = ui.songRowStyle != SongRowStyle.NO_COVER,
            album = ui.songRowAlbum, quality = ui.songRowQuality, format = ui.songRowFormat, duration = ui.songRowDuration,
        )
        CompositionLocalProvider(
            LocalCoverColors provides coverColors,
            LocalContentColor provides MaterialTheme.colorScheme.onSurface,
            LocalSongRowOptions provides rowOptions,
        ) {
            when (onboarded) {
                null -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
                false -> OnboardingScreen(onDone = appVm::finishOnboarding)
                true -> {
                    MainScaffold(style, playerVm, openPlayerRequests, onPlayerOpened, ui.startPage, ui.hideNavOnScroll, ui.npHideStatusBar)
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
    startPage: StartPage,
    hideNavOnScroll: Boolean,
    npHideStatusBar: Boolean,
) {
    val nav = rememberNavController()
    // Read once: changing the setting applies from the next launch instead of rebuilding the graph under the user.
    val startRoute = rememberSaveable {
        when (startPage) {
            StartPage.SONGS -> Routes.LIBRARY
            StartPage.PLAYLISTS -> Routes.PLAYLISTS
            StartPage.SEARCH -> Routes.SEARCH
            StartPage.STATS -> Routes.STATS
            StartPage.HOME -> Routes.HOME
        }
    }
    // Opened from a widget / the notification: Now Playing is shown straight away, without sliding up over the
    // page the app was left on (or the start page on a cold start).
    var playerOpen by rememberSaveable { mutableStateOf(openPlayerRequests.value) }
    // Still on the page Swan opened on: no tab has been picked yet.
    var onStartPage by rememberSaveable { mutableStateOf(true) }
    var openInstantly by remember { mutableStateOf(openPlayerRequests.value) }
    // A text field under the player (e.g. search) must not keep the keyboard up over Now Playing.
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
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
    var playerBackOrder by remember { mutableStateOf(0) }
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
                        delay(Motion.PAGE_POP_MS + 20L)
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
    // Dark status / navigation bar icons that Now Playing asked for (it's light behind them).
    var playerLightBars by remember { mutableStateOf(false to false) }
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
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val currentEntry = nav.currentBackStackEntryAsState().value
    val route = currentEntry?.destination?.route
    val context = LocalContext.current
    // Back on a tab with nothing above it leaves Swan but keeps it as it was (the Android 12+ behaviour for apps opened
    // from the launcher). The system finishes the activity instead, because the launcher entry is an icon alias rather
    // than MainActivity itself, so the next launch started over on the start page.
    BackHandler(enabled = currentEntry != null && route in TabRoutes && nav.previousBackStackEntry == null && !playerOpen) {
        (context as? Activity)?.moveTaskToBack(true)
    }
    LaunchedEffect(Unit) {
        // A queue of unplayable files fails in quick succession: fold those into one updating message.
        var toast: Toast? = null
        var count = 0
        var lastAt = 0L
        playerVm.issues.collect { issue ->
            val now = SystemClock.elapsedRealtime()
            count = if (now - lastAt < 4_000) count + 1 else 1
            lastAt = now
            val pack = issue.kind == PlaybackIssue.Kind.NEEDS_DECODER_PACK
            val text = when {
                count > 1 && pack -> context.resources.getQuantityString(R.plurals.playback_needs_pack_many, count, count)
                count > 1 -> context.resources.getQuantityString(R.plurals.playback_failed_many, count, count)
                pack -> context.getString(R.string.playback_needs_pack, issue.title)
                else -> context.getString(R.string.playback_failed, issue.title)
            }
            toast?.cancel()
            toast = Toast.makeText(context, text, Toast.LENGTH_LONG).also { it.show() }
        }
    }
    // System bar icons follow Swan's theme (not the system's); over the player they are light, unless it asks for dark
    // ones (a light full-screen cover or page behind them).
    val view = LocalView.current
    val playerShowing = playerOnTop && playerState.current != null
    val themeLight = MaterialTheme.colorScheme.surface.luminance() > 0.5f && route != Routes.WRAPPED
    val lightStatus = if (playerShowing) playerLightBars.first else themeLight
    val lightNavigation = if (playerShowing) playerLightBars.second else themeLight
    LaunchedEffect(lightStatus, lightNavigation) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = lightStatus
            isAppearanceLightNavigationBars = lightNavigation
        }
    }
    // Now Playing can hide the status bar (a swipe down from the top shows it over the page for a moment); it comes
    // back as Now Playing closes or a page covers it. Pages keep the bar's room meanwhile (stableStatusBars), so
    // nothing moves.
    val hideStatusBar = playerShowing && npHideStatusBar
    LaunchedEffect(hideStatusBar) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        val bar = WindowInsetsCompat.Type.statusBars()
        if (hideStatusBar) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(bar)
        } else {
            controller.show(bar)
        }
    }
    // The bottom bar tucks away while a list scrolls down and comes back on scrolling up (or on another page).
    var navShown by remember { mutableStateOf(true) }
    LaunchedEffect(route, hideNavOnScroll) { navShown = true }
    val navScroll = remember {
        object : NestedScrollConnection {
            // Any pull downwards brings it back, even at the top of a list that can't scroll further (a short list
            // could otherwise lose its bottom bar for good); it hides only when content really scrolled up.
            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (available.y > NAV_HIDE_SLOP) navShown = true
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (consumed.y < -NAV_HIDE_SLOP) navShown = false
                return Offset.Zero
            }
        }
    }
    // Kept as one instance: a new lambda on every recomposition would refresh everything reading the local.
    val revealNav: () -> Unit = remember { { navShown = true } }
    val snackbar = remember { SnackbarHostState() }
    NewSongsNotice(snackbar, onShow = { nav.navigate(Routes.collection("added")) })
    CompositionLocalProvider(
        LocalSnackbarHost provides snackbar,
        LocalPlaybackActive provides playerState.isPlaying,
        LocalRevealBottomBar provides revealNav,
    ) {
    Box(Modifier.fillMaxSize()) {
        // Blends into the next song's colors (read while drawing, so the fade doesn't recompose the app).
        val bgAnim = animateColorAsState(bg, tween(Motion.COLOR_BLEND_MS), label = "appBg")
        val tintAnim = animateColorAsState(tint, tween(Motion.COLOR_BLEND_MS), label = "appTint")
        val vivid = style == SwanStyle.VIVID
        val gradients = LocalSwanMetrics.current.gradients
        val appBackground: DrawScope.() -> Unit = remember(vivid, gradients) {
            {
                val b = bgAnim.value
                when {
                    vivid && gradients -> drawRect(Brush.verticalGradient(0f to lerp(b, tintAnim.value, 0.30f), 0.45f to lerp(b, tintAnim.value, 0.08f), 1f to b, endY = size.height))
                    // Flat: about as much of the tint as the gradient shows over the whole screen.
                    vivid -> drawRect(lerp(b, tintAnim.value, 0.10f))
                    else -> drawRect(b)
                }
            }
        }
        // While a page covers Now Playing, the app's backdrop and bars step aside: Now Playing shows wherever the page
        // isn't (as it slides in and out).
        val playerBelow = belowPage != null
        // On its side, the phone's buttons (and the camera) are at a side: the pages and the rail keep clear of them, the
        // backdrop doesn't. Wrapped is a full-screen story that keeps clear of them itself.
        val sides = WindowInsets.navigationBars.union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal)
        Row(
            Modifier.fillMaxSize().drawBehind { if (!playerBelow) appBackground() }
                .then(if (route == Routes.WRAPPED) Modifier else Modifier.windowInsetsPadding(sides)),
        ) {
            // A tab switch passes through the tab's own top page: that must not count as "back from a page opened in Now Playing".
            val selectTab: (String) -> Unit = { r ->
                onStartPage = false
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
                snackbarHost = { SnackbarHost(snackbar) },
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
                                enter = expandVertically(tween(Motion.SHORT_MS)),
                                exit = shrinkVertically(tween(Motion.SHORT_MS)),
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
                    LocalRevealNavBar provides { navShown = true },
                ) {
                NavHost(
                    nav, startDestination = startRoute,
                    modifier = if (hideNavOnScroll && !wide) Modifier.nestedScroll(navScroll) else Modifier,
                    // One motion everywhere: a page slides in from the right over the one below (which moves a little
                    // to the left) and slides back out to the right; tabs cross-fade; Now Playing slides up and down.
                    enterTransition = {
                        if (isTabSwitch(nav)) fadeIn(tween(Motion.TAB_FADE_MS))
                        else slideInHorizontally(tween(Motion.PAGE_PUSH_MS, easing = Motion.PageEasing)) { it }
                    },
                    exitTransition = {
                        if (isTabSwitch(nav)) fadeOut(tween(Motion.TAB_FADE_MS))
                        else slideOutHorizontally(tween(Motion.PAGE_PUSH_MS, easing = Motion.PageEasing)) { -it / 4 }
                    },
                    popEnterTransition = {
                        if (isTabSwitch()) fadeIn(tween(Motion.TAB_FADE_MS))
                        else slideInHorizontally(tween(Motion.PAGE_POP_MS, easing = Motion.PageEasing)) { -it / 4 }
                    },
                    popExitTransition = {
                        if (isTabSwitch()) fadeOut(tween(Motion.TAB_FADE_MS))
                        else slideOutHorizontally(tween(Motion.PAGE_POP_MS, easing = Motion.PageEasing)) { it }
                    },
                    // Back gesture: the page follows the finger to the right, revealing the one below. The back button
                    // also arrives as a "predictive" back once it is held a moment (a slow tap is enough): it plays the
                    // same slide as the arrow at the top, driven by the system, instead of moving a third of the way and
                    // vanishing. (The library default shrank the page to 70 %.)
                    predictivePopEnterTransition = { edge ->
                        when {
                            isTabSwitch() -> fadeIn(tween(Motion.PREDICTIVE_MS, easing = LinearEasing))
                            edge.isBackButton() -> slideInHorizontally(tween(Motion.PAGE_POP_MS, easing = Motion.PageEasing)) { -it / 4 }
                            else -> slideInHorizontally(tween(Motion.PREDICTIVE_MS, easing = LinearEasing)) { -it / 4 }
                        }
                    },
                    predictivePopExitTransition = { edge ->
                        when {
                            isTabSwitch() -> fadeOut(tween(Motion.PREDICTIVE_MS, easing = LinearEasing))
                            edge.isBackButton() -> slideOutHorizontally(tween(Motion.PAGE_POP_MS, easing = Motion.PageEasing)) { it }
                            else -> slideOutHorizontally(tween(Motion.PREDICTIVE_MS, easing = LinearEasing)) { it }
                        }
                    },
                ) {
                    page(Routes.HOME) {
                        var homeActions by remember { mutableStateOf<Song?>(null) }
                        var homeCollection by remember { mutableStateOf<CollectionTarget?>(null) }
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
                                    libraryNav.open(CollectionTarget(ctx, title, null, null))
                                },
                                collectionMenu = { ctx, title, subtitle, cover ->
                                    homeCollection = CollectionTarget(ctx, title, subtitle, cover)
                                },
                            ),
                            padding,
                        )
                        homeActions?.let { song -> SongActionsSheet(song, libraryVm, libraryNav, onDismiss = { homeActions = null }) }
                        homeCollection?.let { t -> CollectionActionsSheet(t, libraryVm, libraryNav, onDismiss = { homeCollection = null }) }
                    }
                    page(Routes.LIBRARY) { LibraryScreen(libraryVm, libraryNav, padding) }
                    page(Routes.PLAYLISTS) { PlaylistsScreen(libraryVm, libraryNav, padding) }
                    // No keyboard popping up when Search is the page Swan opens on (until another tab was visited).
                    page(Routes.SEARCH) { SearchScreen(libraryVm, libraryNav, padding, autoFocus = !(onStartPage && startRoute == Routes.SEARCH && nav.previousBackStackEntry == null)) }
                    page(Routes.STATS) {
                        StatsScreen(
                            hiltViewModel(), padding, onOpenArtist = openArtistByName,
                            onOpenWrapped = { period, offset -> nav.navigate("stats/wrapped/${period.name}?offset=$offset") },
                            onOpenWrappedArchive = { nav.navigate(Routes.WRAPPED_ARCHIVE) },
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
                            ?.let { k -> TopKind.entries.firstOrNull { it.name == k } }
                            ?: TopKind.SONGS
                        TopListScreen(
                            hiltViewModel(), kind, padding, onBack = { nav.popBackStack() },
                            onOpenArtist = openArtistByName, onOpenAlbum = libraryNav.openAlbum,
                        )
                    }
                    page(Routes.WRAPPED_ARCHIVE) {
                        WrappedArchiveScreen(
                            hiltViewModel(), onBack = { nav.popBackStack() }, contentPadding = padding,
                            onOpen = { period, offset -> nav.navigate("stats/wrapped/${period.name}?offset=$offset") },
                        )
                    }
                    page(
                        Routes.WRAPPED,
                        arguments = listOf(navArgument("period") { type = NavType.StringType }, navArgument("offset") { type = NavType.IntType; defaultValue = 0 }),
                    ) {
                        WrappedScreen(hiltViewModel(), onClose = { nav.popBackStack() })
                    }
                    page(Routes.TAGS, arguments = listOf(navArgument("id") { type = NavType.StringType })) {
                        TagEditorScreen(hiltViewModel(), onBack = { nav.popBackStack() }, contentPadding = padding)
                    }
                    page(Routes.ACHIEVEMENTS) {
                        AchievementsScreen(hiltViewModel(), onBack = { nav.popBackStack() }, contentPadding = padding)
                    }
                    page(Routes.SETTINGS) {
                        SettingsScreen(
                            hiltViewModel(), onBack = { nav.popBackStack() }, contentPadding = padding, versionName = versionName(),
                            onOpenPage = { page, focus -> nav.openSettings(page, focus) },
                            onOpenHelp = { nav.navigate(Routes.HELP) },
                            onOpenThanks = { nav.navigate(Routes.THANKS) },
                            onOpenChangelog = { nav.navigate(Routes.CHANGELOG) },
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
                            ?.let { c -> SettingsCategory.entries.firstOrNull { it.name == c } }
                            ?: SettingsCategory.GENERAL
                        SettingsScreen(
                            hiltViewModel(), onBack = { nav.popBackStack() }, contentPadding = padding, versionName = versionName(),
                            category = category, focus = entry.arguments?.getString("focus"),
                            onOpenPage = { page, focus -> nav.openSettings(page, focus) },
                            onOpenHelp = { nav.navigate(Routes.HELP) },
                            onOpenThanks = { nav.navigate(Routes.THANKS) },
                            onOpenChangelog = { nav.navigate(Routes.CHANGELOG) },
                        )
                    }
                    page(Routes.APPEARANCE + "?focus={focus}", arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
                        val context = LocalContext.current
                        var icon by remember { mutableStateOf(AppIcons.current(context)) }
                        AppearanceScreen(
                            hiltViewModel(), onBack = { nav.popBackStack() }, contentPadding = padding,
                            icons = remember { AppIcons.options(context) },
                            currentIcon = icon,
                            onIcon = { AppIcons.set(context, it); icon = AppIcons.current(context) },
                            focus = entry.arguments?.getString("focus"),
                            onOpenNowPlaying = { nav.openSettings(SettingsPage.NOW_PLAYING) },
                            onOpenPage = { nav.openSettings(it) },
                        )
                    }
                    page(Routes.FONT_SETTINGS + "?focus={focus}", arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
                        FontSettingsScreen(hiltViewModel(), onBack = { nav.popBackStack() }, contentPadding = padding, focus = entry.arguments?.getString("focus"))
                    }
                    page(Routes.CORNER_SETTINGS + "?focus={focus}", arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
                        CornerSettingsScreen(hiltViewModel(), onBack = { nav.popBackStack() }, contentPadding = padding, focus = entry.arguments?.getString("focus"))
                    }
                    page(Routes.NOW_PLAYING_SETTINGS + "?focus={focus}", arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
                        NowPlayingSettingsScreen(hiltViewModel(), onBack = { nav.popBackStack() }, contentPadding = padding, focus = entry.arguments?.getString("focus"))
                    }
                    page(Routes.HELP) {
                        HelpScreen(
                            onBack = { nav.popBackStack() }, contentPadding = padding,
                            onOpenSettings = { c, focus -> nav.openSettings(c, focus) },
                            onRescan = { libraryVm.scan() },
                        )
                    }
                    page(Routes.CHANGELOG) {
                        ChangelogScreen(onBack = { nav.popBackStack() }, contentPadding = padding, versionName = versionName())
                    }
                    page(Routes.THANKS) {
                        ThanksScreen(onBack = { nav.popBackStack() }, contentPadding = padding)
                    }
                    page(Routes.AUDIO_SETTINGS + "?focus={focus}", arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
                        AudioEffectsScreen(
                            hiltViewModel(), onBack = { nav.popBackStack() }, contentPadding = padding, focus = entry.arguments?.getString("focus"),
                            onOpenPage = { page -> nav.openSettings(page) },
                        )
                    }
                    page(Routes.EQUALIZER + "?focus={focus}", arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
                        EqualizerScreen(hiltViewModel(), onBack = { nav.popBackStack() }, contentPadding = padding, focus = entry.arguments?.getString("focus"))
                    }
                    page(Routes.REPLAY_GAIN + "?focus={focus}", arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
                        ReplayGainScreen(hiltViewModel(), onBack = { nav.popBackStack() }, contentPadding = padding, focus = entry.arguments?.getString("focus"))
                    }
                    page(Routes.PLAYBACK_MORE + "?focus={focus}", arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
                        PlaybackMoreScreen(hiltViewModel(), onBack = { nav.popBackStack() }, contentPadding = padding, focus = entry.arguments?.getString("focus"))
                    }
                    page(Routes.LYRICS_SETTINGS + "?focus={focus}", arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
                        LyricsSettingsScreen(
                            hiltViewModel(), onBack = { nav.popBackStack() }, contentPadding = padding, focus = entry.arguments?.getString("focus"),
                            onOpenDesktop = { nav.openSettings(SettingsPage.DESKTOP_LYRICS) },
                        )
                    }
                    page(Routes.DESKTOP_LYRICS + "?focus={focus}", arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
                        DesktopLyricsSettingsScreen(hiltViewModel(), onBack = { nav.popBackStack() }, contentPadding = padding, focus = entry.arguments?.getString("focus"))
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
                        PlaylistScreen(hiltViewModel(), libraryNav, onBack = { nav.popBackStack() }, contentPadding = padding)
                    }
                }
                }
            }
        }
        // Back gesture over the player: it shrinks a little and lowers with the finger, then slides away (or springs
        // back if the gesture is cancelled). The player's own handlers (lyrics, layout editing) come first.
        val backProgress = remember { Animatable(0f) }
        // The last registered back handler wins. When the activity is recreated (rotation) with the player open, the
        // player composes before the NavHost, which registers later inside the Scaffold's subcomposition and would
        // take Back away from the player; so the player's handlers register again one frame later.
        val playerOpenAtStart = remember { playerOpen }
        if (playerOpenAtStart) {
            LaunchedEffect(Unit) {
                withFrameNanos { }
                playerBackOrder++
            }
        }
        LaunchedEffect(playerOpen) { if (playerOpen) backProgress.snapTo(0f) }
        val playerShown = playerOpen && playerState.current != null
        LaunchedEffect(playerShown) {
            if (playerShown && openInstantly) {
                delay(500)
                openInstantly = false
            }
        }
        // Covered by a page opened from it, Now Playing sits under the app and leaves Back to that page.
        AnimatedVisibility(
            visible = playerShown,
            enter = if (openInstantly) EnterTransition.None else slideInVertically(tween(Motion.PLAYER_OPEN_MS)) { it } + fadeIn(),
            exit = slideOutVertically(tween(Motion.PLAYER_CLOSE_MS)) { it } + fadeOut(),
            modifier = Modifier.zIndex(if (playerBelow) -1f else 0f),
        ) {
            // Keyed: a new key registers the handler again, making it the newest (Now Playing's own state is kept).
            androidx.compose.runtime.key(playerBackOrder) {
                PredictiveBackHandler(enabled = playerOpen && !playerCovered) { events ->
                    try {
                        events.collect { backProgress.snapTo(it.progress) }
                        playerOpen = false
                    } catch (e: CancellationException) {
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
                    shape = RoundedCornerShape(32.dp * p)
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
                    onLightSystemBars = { status, navigation -> playerLightBars = status to navigation },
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
private fun NewSongsNotice(snackbar: SnackbarHostState, onShow: () -> Unit) {
    val appVm: AppViewModel = hiltViewModel()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scan by appVm.scanState.collectAsStateWithLifecycle()
    LaunchedEffect(scan) {
        val s = scan as? ScanState.Finished ?: return@LaunchedEffect
        // The first scan of an empty library isn't news.
        if (s.added == 0 || s.firstScan || s.added >= s.total || appVm.consumeNotice(s)) return@LaunchedEffect
        snackbar.currentSnackbarData?.dismiss()
        val text = context.resources.getQuantityString(R.plurals.new_songs, s.added, s.added)
        scope.launch {
            val r = snackbar.showSnackbar(text, context.getString(R.string.new_songs_show), duration = SnackbarDuration.Long)
            if (r == SnackbarResult.ActionPerformed) onShow()
        }
    }
}

@Composable
private fun versionName(): String {
    val context = LocalContext.current
    return runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
}

/** Scroll distance (px per event) that hides or shows the bottom bar; ignores tiny jitters. */
private const val NAV_HIDE_SLOP = 4f

@Composable
private fun rememberAppFont(font: AppFont, family: String, version: Int): FontFamily? {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    return remember(font, family, version, locale) {
        when (font) {
            AppFont.SYSTEM -> null
            // The phone's serif font files, as its "serif" family may be its regular font.
            AppFont.SERIF -> PhoneFonts.serif(locale)?.let(::weightedFontFamily) ?: FontFamily.Serif
            // A font that's gone from the phone (after an update) leaves the phone's own.
            AppFont.PHONE -> PhoneFonts.typeface(family)?.let(::weightedFontFamily)
            AppFont.CUSTOM -> CustomFont.file(context)
                .takeIf { it.length() > 0 }
                ?.let { f -> runCatching { Typeface.createFromFile(f) }.getOrNull() }
                ?.let(::weightedFontFamily)
        }
    }
}
