package com.luchangcs.swan.feature.player

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luchangcs.swan.core.data.settings.NowPlayingStyle
import com.luchangcs.swan.core.data.settings.NpBackground
import com.luchangcs.swan.core.data.settings.NpLayout
import com.luchangcs.swan.core.designsystem.component.AddToPlaylistSheet
import com.luchangcs.swan.core.designsystem.component.CoverImage
import com.luchangcs.swan.core.designsystem.component.FlowBackground
import com.luchangcs.swan.core.designsystem.component.LocalCoverColors
import com.luchangcs.swan.core.designsystem.component.PrefetchCoverColors
import com.luchangcs.swan.core.designsystem.component.PrefetchCovers
import com.luchangcs.swan.core.designsystem.component.ShareLine
import com.luchangcs.swan.core.designsystem.component.SongInfoSheet
import com.luchangcs.swan.core.designsystem.component.SongShareSheet
import com.luchangcs.swan.core.designsystem.component.stableStatusBars
import com.luchangcs.swan.core.designsystem.component.withMaxLuminance
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.designsystem.theme.Motion
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.artwork
import kotlinx.coroutines.launch

internal enum class Sheet { NONE, QUEUE, SLEEP, SPEED, INFO, LYRICS_OFFSET, ADD_TO_PLAYLIST, LYRICS_EDITOR, LOOK, SHARE, SECTION, OUTPUT }

/** Full-screen immersive player with five layouts. */
@Composable
fun NowPlayingScreen(
    viewModel: PlayerViewModel,
    onCollapse: () -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenAudioEffects: () -> Unit = {},
    /**
     * A page opened from Now Playing is on top of it: Back belongs to that page, and the visuals and the audio
     * analysis rest until it is uncovered.
     */
    covered: Boolean = false,
    /** Changes when Now Playing's back handlers must register again (to come before others registered meanwhile). */
    backOrder: Int = 0,
    onEditTags: (Long) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    /** Now Playing wants dark icons in the status bar and the navigation bar (it's light behind them). */
    onLightSystemBars: (status: Boolean, navigation: Boolean) -> Unit = { _, _ -> },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val song = state.current
    // Back closes the player: handled (with the predictive gesture) by the screen that shows it.
    if (song == null) {
        Box(Modifier.fillMaxSize().background(Color.Black))
        return
    }
    var sheet by rememberSaveable { mutableStateOf(Sheet.NONE) }
    var shareLine by rememberSaveable { mutableStateOf(-1) }
    // The part of Now Playing long-pressed, whose settings the section sheet shows.
    var section by rememberSaveable { mutableStateOf(NpSection.TITLE) }
    // Layout editing: slots get dashed frames; tapping one picks its button.
    var editing by rememberSaveable { mutableStateOf(false) }
    var pickSlot by remember { mutableStateOf<NpLayout.Slot?>(null) }
    val style = ui.nowPlayingStyle
    // Whether the lyrics button chose to show the lyrics; null: what the style shows by default (none, or the lyrics for
    // the lyrics style and beside the art on large screens). Choosing another style starts again from its default. It
    // is what's shown, not a flip of the default: turning a tablet, whose default differs either way up, keeps it.
    var lyricsChoice by rememberSaveable(style) { mutableStateOf<Boolean?>(null) }
    // The current layout's default, set by the layout below.
    var lyricsDefault by remember { mutableStateOf(style == NowPlayingStyle.LYRICS) }
    val skipDirection = rememberSkipDirection(song, state.currentIndex, state.queue.size)
    // The neighbours' covers are decoded in advance, so skipping shows the new cover with the new title.
    val neighbours = remember(state.currentIndex, state.queue) {
        listOf(state.currentIndex + 1, state.currentIndex - 1).mapNotNull { state.queue.getOrNull(it)?.song?.takeIf { s -> s.hasArt }?.artwork }
    }
    PrefetchCovers(
        neighbours,
        when (style) {
            NowPlayingStyle.VISUALIZER -> listOf(800, 600)
            NowPlayingStyle.VINYL -> listOf(800)
            else -> listOf(1080)
        } + if (ui.npBackground == NpBackground.BLUR) listOf(200) else emptyList(),
    )
    PrefetchCoverColors(neighbours)
    // The record keeps turning (rather than starting over) when it moves to the other layout.
    val vinylTurn = remember { VinylTurn() }
    // Back leaves the inline lyrics view before collapsing the player.
    androidx.compose.runtime.key(backOrder) {
        // Back returns from the lyrics (or, on the lyrics style, from the cover) to what the style shows.
        BackHandler(enabled = !covered && lyricsChoice != null && lyricsChoice != lyricsDefault) { lyricsChoice = null }
        BackHandler(enabled = !covered && editing) { editing = false }
    }
    val ab by viewModel.abRepeat.collectAsStateWithLifecycle()
    val colors = LocalCoverColors.current
    val base = colors?.darkDeep ?: Color(0xFF1B1B21)
    // Dark status and navigation bar icons over a light full-screen cover or page (light icons otherwise).
    var lightBars by remember { mutableStateOf(false to false) }
    LaunchedEffect(lightBars) { onLightSystemBars(lightBars.first, lightBars.second) }
    DisposableEffect(Unit) { onDispose { onLightSystemBars(false, false) } }
    // PCM analysis runs only while something on screen reacts to the music (not while a page covers Now Playing).
    val analyze = !covered && (style == NowPlayingStyle.VISUALIZER || (ui.npBackground == NpBackground.FLOW && style != NowPlayingStyle.FULLBLEED))
    DisposableEffect(analyze) {
        if (analyze) viewModel.startVisualizer()
        onDispose { if (analyze) viewModel.stopVisualizer() }
    }

    // Swiping down drags the whole page with the finger; let go past a fifth of the screen (or flick) to close it,
    // otherwise it springs back.
    val dragY = remember { Animatable(0f) }
    val dragScope = rememberCoroutineScope()
    // With the status bar hidden, a swipe down from the top edge brings it back for a moment: that one doesn't drag
    // the page (it starts within the bar's room, give or take the distance the finger goes before a drag counts).
    val density = LocalDensity.current
    val barRoom = stableStatusBars().getTop(density) + with(density) { STATUS_SWIPE_MARGIN.roundToPx() }
    val topEdge by rememberUpdatedState(if (ui.npHideStatusBar) barRoom else 0)
    Box(
        Modifier.fillMaxSize()
            // Gesture before the offset, so the finger is measured on the screen, not on the moving page.
            .pointerInput(Unit) {
                val tracker = VelocityTracker()
                var fromEdge = false
                detectVerticalDragGestures(
                    onDragStart = { start ->
                        tracker.resetTracking()
                        fromEdge = start.y < topEdge
                    },
                    onDragEnd = {
                        val velocity = tracker.calculateVelocity().y
                        if (!fromEdge && (dragY.value > size.height * 0.2f || (velocity > 1600f && dragY.value > 0f))) onCollapse()
                        else dragScope.launch { dragY.animateTo(0f, spring(stiffness = 500f, visibilityThreshold = 0.5f)) }
                    },
                    onDragCancel = { dragScope.launch { dragY.animateTo(0f, spring(stiffness = 500f, visibilityThreshold = 0.5f)) } },
                ) { change, dy ->
                    if (fromEdge) return@detectVerticalDragGestures
                    tracker.addPosition(change.uptimeMillis, change.position)
                    change.consume()
                    dragScope.launch { dragY.snapTo((dragY.value + dy).coerceAtLeast(0f)) }
                }
            }
            .graphicsLayer {
                translationY = dragY.value
                // Only the top corners round, and as far as the page has come down: they grow with the drag and go
                // back with the page, and the bottom ones (at the screen's edge) never show what's behind.
                val radius = (dragY.value * 0.25f).coerceAtMost(28.dp.toPx())
                if (radius >= 1f) {
                    shape = RoundedCornerShape(topStart = radius, topEnd = radius)
                    clip = true
                }
            }
            .background(base),
    ) {
        // Its own scope: the flowing backdrop follows the music without recomposing the page.
        if (style != NowPlayingStyle.FULLBLEED) NpBackdrop(viewModel, ui.npBackground, ui.npBlurDp, song, state.isPlaying, base)
        val album = song.album?.takeIf { it.isNotBlank() }
        // Isolated left to right, or a right-to-left layout shows "108 / 44".
        val queuePosition = state.queue.size.takeIf { it > 1 && ui.npQueuePosition }?.let { "\u2066${state.currentIndex + 1} / $it\u2069" }
        val onAlbum = song.albumId?.let { id -> { onOpenAlbum(id) } }
        val more: @Composable () -> Unit = {
            NpMoreMenu(
                viewModel = viewModel,
                onQueue = { sheet = Sheet.QUEUE },
                onSleep = { sheet = Sheet.SLEEP },
                onInfo = { sheet = Sheet.INFO },
                onSpeed = { sheet = Sheet.SPEED },
                // A file opened from outside the library has no library entry for these to attach to.
                onLyricsOffset = { sheet = Sheet.LYRICS_OFFSET }.takeIf { song.id > 0 },
                onEditLyrics = { sheet = Sheet.LYRICS_EDITOR }.takeIf { song.id > 0 },
                onLook = { sheet = Sheet.LOOK },
                onShare = { shareLine = -1; sheet = Sheet.SHARE },
                onAddToPlaylist = { sheet = Sheet.ADD_TO_PLAYLIST }.takeIf { song.id > 0 },
                onAudioEffects = onOpenAudioEffects,
                onEditTags = song.path.takeIf { it.isNotEmpty() }?.let { { onEditTags(song.id) } },
                ab = ab,
                onAb = viewModel::cycleAbRepeat,
                onAlbum = onAlbum,
                onArtist = song.artist.takeIf { it.isNotBlank() }?.let { a -> { onOpenArtist(a.substringBefore(" / ")) } },
            )
        }
        val topBar: @Composable () -> Unit = {
            if (editing) {
                NpEditBar(onReset = { viewModel.updateUi { it.copy(npLayout = NpLayout()) } }, onDone = { editing = false })
            } else {
                NpTopBar(album, queuePosition, onCollapse, ab, viewModel::cycleAbRepeat, viewModel::clearAbRepeat, onAlbum, more, song, skipDirection)
            }
        }
        val common = NpCommon(
            viewModel = viewModel,
            song = song,
            onQueue = { sheet = Sheet.QUEUE },
            onSleep = { sheet = Sheet.SLEEP },
            onLyrics = { lyricsChoice = !(lyricsChoice ?: lyricsDefault) },
            onShareLine = { i -> shareLine = i; sheet = Sheet.SHARE },
            onSheet = { s -> if (s == Sheet.SHARE) shareLine = -1; sheet = s },
            onAudioEffects = onOpenAudioEffects,
            onCustomize = { s -> section = s; sheet = Sheet.SECTION },
            editing = editing,
            onEditSlot = { pickSlot = it },
            onEditLayout = { sheet = Sheet.NONE; editing = true },
            onOpenSettings = onOpenSettings,
            onOpenArtist = onOpenArtist,
            skipDirection = skipDirection,
            header = NpHeader(album, queuePosition, onCollapse, onAlbum, more),
            onLightBars = { status, navigation -> lightBars = status to navigation },
            vinylTurn = vinylTurn,
        )
        val swipe = rememberSwipeSkip(common)
        CompositionLocalProvider(LocalSwipeSkip provides swipe) {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                // Landscape phones, tablets and unfolded foldables get a two-pane player.
                if (maxWidth > maxHeight && maxWidth >= 560.dp) {
                    val compact = maxHeight < 600.dp
                    // Large screens have room for the lyrics beside the art, so they show them unless turned off.
                    val lyricsByDefault = style == NowPlayingStyle.LYRICS || (maxWidth >= 1000.dp && !compact)
                    SideEffect { lyricsDefault = lyricsByDefault }
                    // The buttons are rearranged with every slot on screen.
                    val lyrics = !editing && (lyricsChoice ?: lyricsByDefault)
                    WideLayout(common, topBar, style, lyrics, compact, base)
                } else {
                    // Tall tablets: keep the phone layout but don't stretch it edge to edge.
                    val lyricsByDefault = style == NowPlayingStyle.LYRICS
                    SideEffect { lyricsDefault = lyricsByDefault }
                    val lyrics = lyricsChoice ?: lyricsByDefault
                    Box(Modifier.widthIn(max = 600.dp).fillMaxHeight()) {
                        when {
                            // The full cover's lyrics stay on its page; the other styles' on their backdrop.
                            style == NowPlayingStyle.FULLBLEED && lyrics -> FullCoverLyricsLayout(common, topBar, base)
                            lyrics -> LyricsLayout(common, topBar)
                            // The lyrics style with its lyrics turned off shows the cover.
                            style == NowPlayingStyle.LYRICS || style == NowPlayingStyle.CARD -> CardLayout(common, topBar)
                            style == NowPlayingStyle.VINYL -> VinylLayout(common, topBar)
                            style == NowPlayingStyle.FULLBLEED -> FullBleedLayout(common, topBar, base)
                            style == NowPlayingStyle.VISUALIZER -> VisualizerLayout(common, topBar)
                            else -> LyricsLayout(common, topBar)
                        }
                    }
                }
            }
        }
    }

    when (sheet) {
        Sheet.QUEUE -> QueueSheet(
            viewModel, onDismiss = { sheet = Sheet.NONE },
            onOpenAlbum = { id -> sheet = Sheet.NONE; onOpenAlbum(id) },
            onOpenArtist = { name -> sheet = Sheet.NONE; onOpenArtist(name) },
        )
        Sheet.SLEEP -> SleepTimerSheet(viewModel, onDismiss = { sheet = Sheet.NONE })
        Sheet.SPEED -> SpeedSheet(viewModel, onDismiss = { sheet = Sheet.NONE })
        Sheet.INFO -> {
            val stats by remember(song.id) { viewModel.songStats(song.id) }.collectAsStateWithLifecycle(null)
            val lists by remember(song.id) { viewModel.songPlaylists(song.id) }.collectAsStateWithLifecycle(null)
            SongInfoSheet(song, stats, lists, onDismiss = { sheet = Sheet.NONE })
        }
        Sheet.LYRICS_OFFSET -> LyricsOffsetSheet(viewModel, onDismiss = { sheet = Sheet.NONE })
        Sheet.LYRICS_EDITOR -> LyricsEditorDialog(viewModel, onDismiss = { sheet = Sheet.NONE })
        Sheet.LOOK -> NpSettingsSheet(viewModel, onDismiss = { sheet = Sheet.NONE }, onEditLayout = { sheet = Sheet.NONE; editing = true })
        Sheet.OUTPUT -> OutputSheet(viewModel, onDismiss = { sheet = Sheet.NONE })
        Sheet.SECTION -> NpSectionSheet(viewModel, section, song, onDismiss = { sheet = Sheet.NONE }, onMore = { sheet = Sheet.LOOK })
        Sheet.SHARE -> {
            // The song being shared stays while the sheet is open, though the next one may start playing: the card and
            // the lines picked for it don't change under the user's hands.
            val shared = remember { song }
            val lyricsState by viewModel.lyrics.collectAsStateWithLifecycle()
            val position by viewModel.collectPosition()
            // Its lyrics are taken as they load, and kept once the next song's take their place.
            val current = (lyricsState as? LyricsState.Ready)?.takeIf { songKey(song) == songKey(shared) }
            val kept = remember { mutableStateOf<LyricsState.Ready?>(null) }
            SideEffect { if (current != null) kept.value = current }
            val ready = current ?: kept.value
            val lines = remember(ready) { ready?.lyrics?.lines?.map { ShareLine(it.text, it.translation) } }
            val initial = remember(ready) {
                val lyrics = ready?.lyrics
                when {
                    shareLine >= 0 -> setOf(shareLine)
                    lyrics?.synced == true && songKey(song) == songKey(shared) -> lyrics.indexAt(position).takeIf { it >= 0 }?.let { setOf(it) }.orEmpty()
                    else -> emptySet()
                }
            }
            SongShareSheet(shared, lines, initial, onDismiss = { sheet = Sheet.NONE })
        }
        Sheet.ADD_TO_PLAYLIST -> {
            val context = LocalContext.current
            val playlists by viewModel.playlists.collectAsStateWithLifecycle()
            val containing by remember(song.id) { viewModel.playlistsContaining(song.id) }.collectAsStateWithLifecycle(emptySet())
            AddToPlaylistSheet(
                playlists = playlists,
                containing = containing,
                onPick = { p ->
                    viewModel.addCurrentToPlaylist(p.id) { added ->
                        val res = com.luchangcs.swan.core.designsystem.R.string.ds_already_in
                        val msg = if (added == 0) context.getString(res, p.name) else context.getString(com.luchangcs.swan.core.designsystem.R.string.ds_added_to, added, p.name)
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                },
                onCreate = { name ->
                    viewModel.createPlaylistWithCurrent(name) {
                        Toast.makeText(context, context.getString(com.luchangcs.swan.core.designsystem.R.string.ds_added_to, 1, name), Toast.LENGTH_SHORT).show()
                    }
                },
                onDismiss = { sheet = Sheet.NONE },
            )
        }
        Sheet.NONE -> Unit
    }
    pickSlot?.let { slot -> NpSlotPicker(viewModel, slot, onDismiss = { pickSlot = null }) }
}

/** What the styles other than the full cover show behind the page: the flowing colors, the blurred cover or a solid color. */
@Composable
private fun NpBackdrop(viewModel: PlayerViewModel, background: NpBackground, blur: Int, song: Song, playing: Boolean, base: Color) {
    val colors = LocalCoverColors.current
    when (background) {
        NpBackground.FLOW -> {
            val bass = viewModel.bass.collectAsStateWithLifecycle()
            FlowBackground(colors, { bass.value }, Modifier.fillMaxSize(), playing = playing)
        }
        NpBackground.BLUR -> {
            // Little blur needs a sharper picture underneath, or the pixels show.
            CoverImage(
                song.artwork, song.album ?: song.title, RoundedCornerShape(0.dp),
                Modifier.fillMaxSize().then(if (blur > 0) Modifier.blur(blur.dp) else Modifier),
                sizePx = if (blur >= 40) 200 else 720, keepPrevious = true,
            )
            // Bright covers get a deeper scrim so the white text stays readable; it is lightest behind the cover
            // and darkest under the controls.
            val light = colors?.brightness ?: 0f
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.15f + 0.3f * light),
                        0.45f to Color.Black.copy(alpha = 0.1f + 0.2f * light),
                        1f to Color.Black.copy(alpha = 0.55f + 0.2f * light),
                    ),
                ),
            )
        }
        NpBackground.SOLID -> {
            // The color covering most of the cover (not its darkest tone), blending into the next song's.
            val solid = animateColorAsState(colors?.backdrop?.withMaxLuminance(0.26f) ?: base, tween(Motion.COLOR_BLEND_MS), label = "solidBg")
            val gradients = LocalSwanMetrics.current.gradients
            Box(
                Modifier.fillMaxSize().drawBehind {
                    if (gradients) drawRect(Brush.verticalGradient(listOf(lerp(solid.value, Color.White, 0.06f), lerp(solid.value, Color.Black, 0.35f))))
                    else drawRect(lerp(solid.value, Color.Black, 0.15f))
                },
            )
        }
    }
}

internal class NpCommon(
    val viewModel: PlayerViewModel,
    val song: Song,
    val onQueue: () -> Unit,
    val onSleep: () -> Unit,
    val onLyrics: () -> Unit,
    val onShareLine: (Int) -> Unit,
    val onSheet: (Sheet) -> Unit,
    val onAudioEffects: () -> Unit,
    /** Long-press on a part of Now Playing (title, lyrics, audio info, play): its settings. */
    val onCustomize: (NpSection) -> Unit,
    val editing: Boolean,
    val onEditSlot: (NpLayout.Slot) -> Unit,
    /** Long-press on a button: edit the button layout. */
    val onEditLayout: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenArtist: (String) -> Unit = {},
    /** Which way the last skip went (1 next, -1 previous), for the change of song. */
    val skipDirection: Int = 1,
    /** What the top bar shows, for layouts that place it themselves (the wide layout's header). */
    val header: NpHeader? = null,
    /** A layout with light behind the status bar or the navigation bar asks for dark system bar icons there. */
    val onLightBars: (status: Boolean, navigation: Boolean) -> Unit = { _, _ -> },
    /** The record's turning, shared by every layout that shows it. */
    val vinylTurn: VinylTurn? = null,
)

/** The top bar's content: the album, where the song is in the queue, and its buttons. */
internal class NpHeader(
    val album: String?,
    val queuePosition: String?,
    val onCollapse: () -> Unit,
    val onAlbum: (() -> Unit)?,
    val more: @Composable () -> Unit,
)

/** Below the hidden status bar's room, how far down a swipe that brings it back may start. */
private val STATUS_SWIPE_MARGIN = 24.dp
