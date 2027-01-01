package com.luchangcs.swan.feature.player

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luchangcs.swan.core.data.settings.FullCoverPage
import com.luchangcs.swan.core.data.settings.LyricsAlign
import com.luchangcs.swan.core.data.settings.NowPlayingStyle
import com.luchangcs.swan.core.data.settings.NpButton
import com.luchangcs.swan.core.data.settings.NpLayout
import com.luchangcs.swan.core.data.settings.VisualizerStyle
import com.luchangcs.swan.core.designsystem.component.AuroraWaves
import com.luchangcs.swan.core.designsystem.component.BloomPetals
import com.luchangcs.swan.core.designsystem.component.CoverImage
import com.luchangcs.swan.core.designsystem.component.FlameBars
import com.luchangcs.swan.core.designsystem.component.KaleidoStrands
import com.luchangcs.swan.core.designsystem.component.LedMatrix
import com.luchangcs.swan.core.designsystem.component.LocalCoverColors
import com.luchangcs.swan.core.designsystem.component.MistWaves
import com.luchangcs.swan.core.designsystem.component.NebulaShader
import com.luchangcs.swan.core.designsystem.component.Oscilloscope
import com.luchangcs.swan.core.designsystem.component.ParticleField
import com.luchangcs.swan.core.designsystem.component.ReflectedBars
import com.luchangcs.swan.core.designsystem.component.RingSpectrum
import com.luchangcs.swan.core.designsystem.component.RippleRings
import com.luchangcs.swan.core.designsystem.component.SpectrumBars
import com.luchangcs.swan.core.designsystem.component.inkOn
import com.luchangcs.swan.core.designsystem.component.shadersSupported
import com.luchangcs.swan.core.designsystem.component.stableStatusBars
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.designsystem.theme.Motion
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.artwork
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

// The Now Playing styles (card, vinyl, full-bleed cover, visualizer, lyrics) and the wide two-pane layout.

// ---------------- layouts ----------------

@Composable
internal fun Shell(top: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(stableStatusBars()).navigationBarsPadding().padding(horizontal = 24.dp)) {
        top()
        content()
    }
}

@Composable
internal fun CardLayout(c: NpCommon, top: @Composable () -> Unit) = Shell(top) {
    ArtSlot(Modifier.swipeToSkip(LocalSwipeSkip.current)) {
        CardCover(c, Modifier.fillMaxWidth().aspectRatio(1f, matchHeightConstraintsFirst = true))
    }
    NpControlStack(c)
}

/**
 * The card style's cover, shrinking a little while paused ([pausedScale]). [onClick]: what tapping it does (the wide
 * layout opens the lyrics).
 */
@Composable
internal fun CardCover(c: NpCommon, modifier: Modifier, pausedScale: Float = 0.86f, onClick: (() -> Unit)? = null) {
    val state by c.viewModel.state.collectAsStateWithLifecycle()
    val coverScale = animateFloatAsState(if (state.isPlaying) 1f else pausedScale, tween(Motion.PLAYBACK_STATE_MS), label = "cover")
    val shape = RoundedCornerShape(LocalSwanMetrics.current.coverRadius)
    SongSwap(c.song, c.skipDirection, shadowed = true, follow = SwipeFollow.ART) { s ->
        CoverImage(
            s.artwork, s.album ?: s.title, shape,
            modifier.graphicsLayer { scaleX = coverScale.value; scaleY = coverScale.value }.shadow(24.dp, shape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            sizePx = 1080, keepPrevious = true,
        )
    }
}

/**
 * What every style shows under its art on a phone held upright: the title and artist, the line being sung, the seek
 * bar, the playback controls and the bottom row. [aboveSeek]: something the style adds over the seek bar.
 */
@Composable
internal fun NpControlStack(c: NpCommon, bottomGap: Dp = 20.dp, aboveSeek: @Composable () -> Unit = {}) {
    NpInfo(c)
    NpLyricLine(c)
    aboveSeek()
    NpSeek(c)
    NpControls(c)
    Spacer(Modifier.height(bottomGap))
    NpBottomRow(c)
}

/**
 * The space left above the song info, holding the (square) art: it shrinks on short screens, split screen and with
 * large fonts so the controls below always stay visible.
 */
@Composable
internal fun ColumnScope.ArtSlot(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp, bottom = 24.dp).then(modifier), contentAlignment = Alignment.Center) { content() }
}

@Composable
internal fun VinylLayout(c: NpCommon, top: @Composable () -> Unit) = Shell(top) {
    val state by c.viewModel.state.collectAsStateWithLifecycle()
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    ArtSlot(Modifier.swipeToSkip(LocalSwipeSkip.current)) { Vinyl(c.song, state.isPlaying, c.skipDirection, c.vinylTurn, ui.vinylHole) }
    NpControlStack(c)
}

/** The width of the record's square that the arm is drawn for (a phone held upright). */
private val VINYL_REFERENCE_WIDTH = 360.dp

/**
 * The record's turning, kept when it moves to the other layout: the angle it has turned through, and the angle each
 * song's record started from (so a new song's record starts upright, and one moving to the other layout carries on).
 */
internal class VinylTurn {
    val spin = Animatable(0f)
    /** The records on screen, newest last: the newest turns it (both show while one layout turns into the other). */
    val copies = mutableStateListOf<Any>()
    val starts: MutableMap<String, Float> = object : LinkedHashMap<String, Float>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Float>?) = size > 8
    }
}

@Composable
internal fun Vinyl(song: Song, playing: Boolean, direction: Int = 1, shared: VinylTurn? = null, hole: Boolean = true) {
    val own = remember { VinylTurn() }
    val turn = shared ?: own
    val spin = turn.spin
    // While the record moves to the other layout there are two copies: the newest one turns it, and when it goes the
    // one that stays takes over (a quick change back and forth used to leave the record standing still).
    val me = remember { Any() }
    DisposableEffect(turn) {
        turn.copies += me
        onDispose { turn.copies -= me }
    }
    LaunchedEffect(playing, turn) {
        if (!playing) return@LaunchedEffect
        snapshotFlow { turn.copies.lastOrNull() === me }.collectLatest { driving ->
            while (driving) {
                spin.animateTo(spin.value + 360f, tween(24_000, easing = LinearEasing))
                spin.snapTo(spin.value % 360f)
            }
        }
    }
    // The arm lifts off while one record is swapped for the next, then sets down again.
    val key = songKey(song)
    // A new song's record starts upright; one this record showed before it moved here from the other layout carries on.
    val seen = remember { arrayOfNulls<String>(1) }
    val start = remember(key) {
        val carriedOver = seen[0] == null && key in turn.starts
        seen[0] = key
        if (carriedOver) turn.starts.getValue(key) else spin.value.also { turn.starts[key] = it }
    }
    var shownKey by remember { mutableStateOf(key) }
    var swapping by remember { mutableStateOf(false) }
    LaunchedEffect(key) {
        if (key == shownKey) return@LaunchedEffect
        shownKey = key
        swapping = true
        delay(SWAP_MS.toLong())
        swapping = false
    }
    val armAngle = animateFloatAsState(if (playing && !swapping) 0f else -22f, tween(if (swapping) 300 else 600), label = "arm")
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f, matchHeightConstraintsFirst = true)) {
        val d = maxWidth * 0.9f
        // The arm, the shadow and the spindle are drawn for a record about the width of a phone; a smaller one (beside
        // the lyrics, in split screen) gets a smaller arm instead of one that covers half of it.
        val k = (maxWidth / VINYL_REFERENCE_WIDTH).coerceIn(0.35f, 1.4f)
        SongSwap(song, direction, Modifier.align(Alignment.Center), shift = 0.45f, enterScale = 0.85f, exitScale = 0.85f, shadowed = true, follow = SwipeFollow.ART) { s ->
            // The record a swipe leads to sits upright until it plays.
            val still = LocalSwipePeek.current
            val sKey = songKey(s)
            // Rotated in the layer: spinning must not recompose the record 60 times a second.
            Box(Modifier.size(d).graphicsLayer { rotationZ = if (still) 0f else spin.value - (if (sKey == key) start else turn.starts[sKey] ?: start) }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().shadow(30.dp * k, CircleShape)) {
                    drawCircle(Brush.radialGradient(listOf(Color(0xFF2A2A2E), Color(0xFF0B0B0D))))
                    val r = size.minDimension / 2
                    var rr = r * 0.97f
                    while (rr > r * 0.42f) {
                        drawCircle(Color.White.copy(alpha = 0.035f), radius = rr, style = Stroke(width = 1f))
                        rr -= r * 0.022f
                    }
                    drawArc(
                        Brush.sweepGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.10f), Color.Transparent, Color.White.copy(alpha = 0.08f), Color.Transparent)),
                        0f, 360f, true,
                    )
                }
                CoverImage(s.artwork, s.album ?: s.title, CircleShape, Modifier.size(d * 0.62f), sizePx = 800, keepPrevious = true)
                if (hole) Box(Modifier.size(12.dp * k).clip(CircleShape).background(Color(0xFF111111)))
            }
        }
        Canvas(Modifier.align(Alignment.TopEnd).offset(x = (-8).dp * k).size(width = 90.dp * k, height = 200.dp * k).graphicsLayer { rotationZ = armAngle.value }) {
            val pivot = Offset(size.width * 0.72f, size.height * 0.08f)
            val tip = Offset(size.width * 0.18f, size.height * 0.9f)
            val u = k.dp.toPx()
            drawLine(Color(0xFFDADADF), pivot, tip, strokeWidth = 7 * u, cap = StrokeCap.Round)
            drawCircle(Color(0xFFEDEDF2), radius = 16 * u, center = pivot)
            drawCircle(Color(0xFF9A9AA2), radius = 7 * u, center = pivot)
            drawRoundRect(Color(0xFFBDBDC4), topLeft = Offset(tip.x - 12 * u, tip.y - 6 * u), size = Size(24 * u, 26 * u), cornerRadius = CornerRadius(4 * u))
        }
    }
}

@Composable
internal fun FullBleedLayout(c: NpCommon, top: @Composable () -> Unit, base: Color) {
    val colors = LocalCoverColors.current
    // The page continues the cover's bottom edge rather than its darkest color, which may be a small detail.
    val lightPages = fullCoverLightPages(c)
    val target = remember(colors, lightPages, base) { colors?.page(lightPages) ?: base }
    val targetInk = remember(target) { target.inkOn() }
    val page by animateColorAsState(target, tween(Motion.COLOR_BLEND_MS), label = "fullCoverPage")
    val ink by animateColorAsState(targetInk, tween(Motion.COLOR_BLEND_MS), label = "fullCoverInk")
    // The buttons at the top are over the cover: dark (under a light haze) where its top is light, white (over a shade)
    // where it isn't.
    val topDark = lightPages && (colors?.topLuminance ?: 0f) > LIGHT_TOP
    val topInk by animateColorAsState(if (topDark) DARK_TOP_INK else Color.White, tween(Motion.COLOR_BLEND_MS), label = "fullCoverTopInk")
    LightBars(c, status = topDark, navigation = targetInk != Color.White)
    // Everything that depends on the cover's colors changes along with the page, not at once when they are known.
    val edgeTarget = colors?.bottomEdge ?: target
    val edge by animateColorAsState(edgeTarget, tween(Motion.COLOR_BLEND_MS), label = "fullCoverEdge")
    // A light bottom edge fades over a longer stretch (into a dark page it has further to go).
    val fadeFrom by animateFloatAsState(0.7f - 0.25f * edgeTarget.luminance(), tween(Motion.COLOR_BLEND_MS), label = "fullCoverFade")
    // At the top: a light haze under dark buttons, or a shade under white ones, deeper the lighter the cover is there.
    // Each button and line of text also gets a soft halo of the same kind, for a busy picture behind it.
    val topLight = colors?.topLuminance ?: colors?.brightness ?: 0f
    val shade by animateColorAsState(
        if (topDark) Color.White.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.4f + 0.35f * topLight), tween(Motion.COLOR_BLEND_MS), label = "fullCoverTop",
    )
    val glow by animateColorAsState(
        if (topDark) Color.White.copy(alpha = 0.9f) else Color.Black.copy(alpha = 0.85f), tween(Motion.COLOR_BLEND_MS), label = "fullCoverGlow",
    )
    Box(Modifier.fillMaxSize().background(page)) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.86f).swipeToSkip(LocalSwipeSkip.current)) {
            // The new cover fades in over the old one, settling from slightly larger (kept inside the fades meanwhile).
            SongSwap(c.song, c.skipDirection, Modifier.fillMaxSize().clipToBounds(), shift = 0f, enterScale = 1.06f, keepExiting = true, follow = SwipeFollow.ART) { s ->
                CoverImage(s.artwork, s.album ?: s.title, RoundedCornerShape(0.dp), Modifier.fillMaxSize(), sizePx = 1080, keepPrevious = true)
            }
            // Full strength down past the buttons, then easing off.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0f to shade, 0.18f to shade.copy(alpha = shade.alpha * 0.8f), 0.34f to shade.copy(alpha = shade.alpha * 0.25f), fadeFrom.coerceAtLeast(0.4f) to Color.Transparent),
                ),
            )
            CoverFade(c, page, edge, fadeFrom, vertical = true)
        }
        CompositionLocalProvider(LocalNpInk provides ink) { FullBleedContent(c, top, topInk, glow) }
    }
}

/**
 * The lyrics of the full-cover style held upright: on the same page as the cover (the background doesn't change when
 * they open), with its text color.
 */
@Composable
internal fun FullCoverLyricsLayout(c: NpCommon, top: @Composable () -> Unit, base: Color) {
    val colors = LocalCoverColors.current
    val lightPages = fullCoverLightPages(c)
    val target = remember(colors, lightPages, base) { colors?.page(lightPages) ?: base }
    val targetInk = remember(target) { target.inkOn() }
    val page by animateColorAsState(target, tween(Motion.COLOR_BLEND_MS), label = "fullCoverLyricsPage")
    val ink by animateColorAsState(targetInk, tween(Motion.COLOR_BLEND_MS), label = "fullCoverLyricsInk")
    LightBars(c, status = targetInk != Color.White, navigation = targetInk != Color.White)
    Box(Modifier.fillMaxSize().background(page)) {
        CompositionLocalProvider(LocalNpInk provides ink) { LyricsLayout(c, top) }
    }
}

/** Over a full cover's top that is at least this light (average luminance), the buttons are dark. */
private const val LIGHT_TOP = 0.45f
private val DARK_TOP_INK = Color(0xFF16161A)

/** Asks for dark status / navigation bar icons while this is shown; light ones again when it goes. */
@Composable
private fun LightBars(c: NpCommon, status: Boolean, navigation: Boolean) {
    DisposableEffect(status, navigation) {
        c.onLightBars(status, navigation)
        onDispose { c.onLightBars(false, false) }
    }
}

/** Whether full-cover pages may be light, as set: beside a light cover edge, or only in a light theme. */
@Composable
private fun fullCoverLightPages(c: NpCommon): Boolean {
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    return when (ui.fullCoverPage) {
        FullCoverPage.COVER -> true
        FullCoverPage.THEME -> MaterialTheme.colorScheme.surface.luminance() > 0.5f
        FullCoverPage.DARK -> false
    }
}

@Composable
private fun FullBleedContent(c: NpCommon, top: @Composable () -> Unit, topInk: Color, glow: Color) {
    Shell({ CompositionLocalProvider(LocalNpInk provides topInk, LocalNpGlow provides glow) { top() } }) {
        Spacer(Modifier.weight(1f))
        // Same title and artist as the other layouts (tap the artist, long titles scroll).
        NpControlStack(c, bottomGap = 16.dp)
    }
}

@Composable
internal fun VisualizerLayout(c: NpCommon, top: @Composable () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    // Screens shorter than 2:1 (16:9 phones, split screen) leave the visual little height: it gets the small
    // spectrum's room, and its cover a bigger share of it.
    val short = maxHeight < maxWidth * 2f
    Shell(top) {
        ArtSlot(Modifier.swipeToSkip(LocalSwipeSkip.current)) { VisualizerStage(c, Modifier.fillMaxWidth().aspectRatio(1f, matchHeightConstraintsFirst = true), short) }
        // The small spectrum above the seek bar is part of this layout, whatever effect the big visual shows.
        NpControlStack(c) { if (!short) NpSpectrum(c, Modifier.fillMaxWidth().height(56.dp).padding(top = 10.dp)) }
    }
}

/** The small spectrum above the seek bar, in a scope of its own: it changes every frame. */
@Composable
private fun NpSpectrum(c: NpCommon, modifier: Modifier) {
    val bands by c.viewModel.spectrumBands.collectAsStateWithLifecycle()
    SpectrumBars(bands, LocalCoverColors.current?.vibrant ?: Color(0xFFB9A8FF), modifier)
}

/**
 * The square visual of the visualizer layout: selected effect plus the pulsing cover; tap to cycle effects. [small]:
 * the stage is small for the screen, and the cover in its middle takes a bigger share of it.
 */
@Composable
internal fun VisualizerStage(c: NpCommon, modifier: Modifier, small: Boolean = false) {
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    val bands by c.viewModel.spectrumBands.collectAsStateWithLifecycle()
    val bass by c.viewModel.bass.collectAsStateWithLifecycle()
    val playing = c.viewModel.state.collectAsStateWithLifecycle().value.isPlaying
    val cover = LocalCoverColors.current
    val accent = cover?.vibrant ?: Color(0xFFB9A8FF)
    val styles = remember { VisualizerStyle.entries.filter { it != VisualizerStyle.NEBULA || shadersSupported } }
    val vis = ui.visualizerStyle.takeIf { it in styles } ?: VisualizerStyle.RING
    var labelShown by remember { mutableStateOf(false) }
    LaunchedEffect(vis, labelShown) { if (labelShown) { delay(1400); labelShown = false } }
    BoxWithConstraints(
        modifier.clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null,
        ) {
            val next = styles[(styles.indexOf(vis) + 1) % styles.size]
            c.viewModel.updateUi { it.copy(visualizerStyle = next) }
            labelShown = true
        },
        contentAlignment = Alignment.Center,
    ) {
        val d = maxWidth
        val mid = remember(bands) { bands.avg(10, 28) }
        val treble = remember(bands) { bands.avg(30, bands.size) }
        // Bright tones only: dark particles read as dust on the dark backdrop.
        val palette = listOf(lerp(accent, Color.White, 0.15f), cover?.lightMuted ?: Color.White, lerp(cover?.dominant ?: Color(0xFFF0507C), Color.White, 0.35f))
        val coverSize = when (vis) {
            VisualizerStyle.BARS, VisualizerStyle.DOTS, VisualizerStyle.FLAMES, VisualizerStyle.MIST -> 0.5f
            VisualizerStyle.SCOPE, VisualizerStyle.NEBULA, VisualizerStyle.BLOOM -> 0.46f
            VisualizerStyle.KALEIDO -> 0.4f
            VisualizerStyle.RIPPLE -> 0.5f
            else -> 0.56f
        } * (if (small) SMALL_STAGE_COVER else 1f)
        // Spectrum styles drawn under a small cover at the top; it ends at 38 % of the stage.
        val coverOnTop = vis in setOf(VisualizerStyle.BARS, VisualizerStyle.DOTS, VisualizerStyle.FLAMES, VisualizerStyle.MIST)
        when (vis) {
            VisualizerStyle.RING -> RingSpectrum(bands.copyOfRange(0, bands.size.coerceAtMost(40)), accent, Modifier.fillMaxSize(), innerRatio = coverSize / 2 + 0.05f)
            VisualizerStyle.BARS -> ReflectedBars(bands.copyOfRange(0, bands.size.coerceAtMost(32)), accent, Modifier.fillMaxSize(), topRatio = 0.43f)
            VisualizerStyle.DOTS -> LedMatrix(bands.copyOfRange(0, bands.size.coerceAtMost(40)), accent, Modifier.fillMaxSize(), topRatio = 0.43f, playing = playing)
            VisualizerStyle.RIPPLE -> RippleRings(bass, accent, Modifier.fillMaxSize(), innerRatio = coverSize / 2, playing = playing)
            VisualizerStyle.AURORA -> AuroraWaves(bands, palette, Modifier.fillMaxSize(), playing = playing)
            VisualizerStyle.BLOOM -> BloomPetals(bands, accent, cover?.lightMuted ?: Color.White, Modifier.fillMaxSize(), innerRatio = coverSize / 2 * 0.98f, playing = playing)
            VisualizerStyle.FLAMES -> FlameBars(bands, Modifier.fillMaxSize(), topRatio = 0.43f, playing = playing)
            VisualizerStyle.MIST -> MistWaves(bands, Modifier.fillMaxSize(), topRatio = 0.43f, playing = playing)
            VisualizerStyle.KALEIDO -> KaleidoStrands(bands, bass, Modifier.fillMaxSize(), innerRatio = coverSize / 2 * 0.9f, playing = playing)
            VisualizerStyle.SCOPE -> {
                val wave by c.viewModel.wave.collectAsStateWithLifecycle()
                Oscilloscope(wave, accent, Modifier.fillMaxWidth().height(d * 0.7f))
            }
            VisualizerStyle.PARTICLES -> ParticleField(bass, treble, palette, Modifier.fillMaxSize(), innerRatio = coverSize * 0.98f, playing = playing)
            VisualizerStyle.NEBULA -> if (shadersSupported) {
                val neb = listOf(accent, cover?.dominant ?: Color(0xFF6C4BFF), lerp(accent, Color.White, 0.4f))
                NebulaShader(bass, mid, treble, neb, Modifier.fillMaxSize(), playing = playing)
            }
        }
        // Only the cover changes with the song; the effect around it carries on.
        if (!coverOnTop) {
            SongSwap(c.song, c.skipDirection, shift = 0.15f, enterScale = 0.7f, exitScale = 0.7f, shadowed = true, follow = SwipeFollow.ART) { s ->
                CoverImage(
                    s.artwork, s.album ?: s.title, CircleShape,
                    Modifier.size(d * coverSize).scale(1f + bass * 0.06f).shadow(20.dp, CircleShape), sizePx = 800, keepPrevious = true,
                )
            }
        } else {
            SongSwap(c.song, c.skipDirection, Modifier.align(Alignment.TopCenter).padding(top = d * 0.04f), shift = 0.3f, shadowed = true, follow = SwipeFollow.ART) { s ->
                CoverImage(
                    s.artwork, s.album ?: s.title, RoundedCornerShape(LocalSwanMetrics.current.coverRadius * 0.72f),
                    Modifier.size(d * 0.34f * (if (small) SMALL_STAGE_TOP_COVER else 1f)).scale(1f + bass * 0.05f).shadow(16.dp, RoundedCornerShape(LocalSwanMetrics.current.coverRadius * 0.72f)), sizePx = 600, keepPrevious = true,
                )
            }
        }
        // Top left corner: the one spot no effect draws into (spectrum styles fill the bottom, round ones the middle).
        AnimatedVisibility(labelShown, Modifier.align(Alignment.TopStart).padding(8.dp), enter = fadeIn(), exit = fadeOut()) {
            Text(
                visualizerLabel(vis), style = MaterialTheme.typography.labelLarge, color = Color.White,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}

/** How much bigger the visualizer's cover is on a small stage: in the middle, and on top of a spectrum. */
private const val SMALL_STAGE_COVER = 1.15f
private const val SMALL_STAGE_TOP_COVER = 1.12f

internal fun FloatArray.avg(from: Int, to: Int): Float {
    val end = to.coerceAtMost(size)
    if (end <= from) return 0f
    var sum = 0f
    for (i in from until end) sum += this[i]
    return sum / (end - from)
}

/**
 * Two panes side by side: landscape phones, tablets and unfolded foldables.
 *
 * - Without [lyrics], the art takes the whole height on the left (the full cover edge to edge, the other styles' art
 *   as big as fits); on the right a column with the header's buttons, the title, a few lines of the lyrics around the
 *   one being sung, the seek bar and the playback controls. Every style has the same column.
 * - With [lyrics], a header runs across the top (title, artist · album, the queue position, the bottom row's buttons in
 *   the user's order, the title button and the menu); below it the art (smaller) with the seek bar and the controls
 *   under it on the left, and the lyrics on the right, so the record or the visualizer keep playing beside the words.
 * Opening the lyrics moves the buttons and the title up into the header, the art shrinks, the seek bar and the
 * controls move under it, and the few lines grow into the full lyrics. [compact]: a short screen (a phone on its side),
 * where the art and the controls beside the lyrics are made smaller to fit.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun WideLayout(c: NpCommon, top: @Composable () -> Unit, style: NowPlayingStyle, lyrics: Boolean, compact: Boolean, base: Color) {
    val fullCover = style == NowPlayingStyle.FULLBLEED
    // The full-cover style has no backdrop: its page continues the cover's right edge, with or without the lyrics
    // (drawn under both, so it doesn't flicker while they swap).
    val colors = LocalCoverColors.current
    val lightPages = fullCoverLightPages(c)
    val target = remember(colors, lightPages, base) { colors?.page(lightPages) ?: base }
    val targetInk = remember(target, fullCover) { if (fullCover) target.inkOn() else Color.White }
    val page by animateColorAsState(target, tween(Motion.COLOR_BLEND_MS), label = "wideCoverPage")
    val ink by animateColorAsState(targetInk, tween(Motion.COLOR_BLEND_MS), label = "wideCoverInk")
    // The status bar and the navigation bar are over the page (only the clock is over the cover, under a haze).
    LightBars(c, status = targetInk != Color.White, navigation = targetInk != Color.White)
    // Each arrangement lays out its header itself: in the column beside the art, or across the top with the lyrics. Only
    // rearranging the buttons keeps the usual top bar.
    val ownHeader = !c.editing
    SharedTransitionLayout(Modifier.fillMaxSize().then(if (fullCover) Modifier.background(page) else Modifier)) {
        // Every wide header's buttons are the size of those beside the full cover, so they don't jump in size when the
        // lyrics open or the style changes.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val headerButton = wideCoverColumn(c, maxWidth, maxHeight).buttonSize
            CompositionLocalProvider(LocalNpInk provides ink) {
                Column(Modifier.fillMaxSize()) {
                    if (!ownHeader) {
                        // Above the content: lyrics scrolled past the top would otherwise cover its buttons for TalkBack.
                        Box(Modifier.zIndex(1f).windowInsetsPadding(stableStatusBars()).displayCutoutPadding().windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal)).padding(horizontal = 24.dp)) {
                            if (c.editing) top() else WideHeader(c, lyrics, buttonSize = headerButton)
                        }
                    }
                    AnimatedContent(
                        WideContent(lyrics, style, c.editing), Modifier.weight(1f).fillMaxWidth(),
                        // A new style alone swaps the art in place; the content changes only when the lyrics open or close.
                        // Each side keeps the style it was shown with, so the art going away doesn't turn into the new one.
                        contentKey = { it.lyrics to it.editing },
                        transitionSpec = { fadeIn(tween(WIDE_SWAP_MS, delayMillis = WIDE_SWAP_MS / 4)) togetherWith fadeOut(tween(WIDE_SWAP_MS / 2)) },
                        label = "wideLyrics",
                    ) { content ->
                        val motion = WideMotion(this@SharedTransitionLayout, this@AnimatedContent)
                        when {
                            content.editing -> WideEditing(c, content.style, motion)
                            content.lyrics -> Column(Modifier.fillMaxSize()) {
                                Box(Modifier.zIndex(1f).windowInsetsPadding(stableStatusBars()).displayCutoutPadding().windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal)).padding(horizontal = 24.dp)) { WideHeader(c, true, motion, headerButton) }
                                Box(Modifier.weight(1f)) { WideLyrics(c, content.style, compact, motion) }
                            }
                            content.style == NowPlayingStyle.FULLBLEED -> WideFullCover(c, motion, page, target, lightPage = targetInk != Color.White)
                            else -> WideArtColumn(c, content.style, motion)
                        }
                    }
                }
            }
        }
    }
}

private data class WideContent(val lyrics: Boolean, val style: NowPlayingStyle, val editing: Boolean)

private const val WIDE_SWAP_MS = 420

/** Moves an element to its place in the other arrangement of the wide layout instead of fading it out and in. */
@OptIn(ExperimentalSharedTransitionApi::class)
internal class WideMotion(
    private val shared: SharedTransitionScope,
    private val visibility: AnimatedVisibilityScope,
) {
    /** The same thing in both places (the art), at another size. */
    @Composable
    fun Modifier.movingElement(key: String): Modifier = with(shared) {
        this@movingElement.sharedElement(rememberSharedContentState(key), visibility, boundsTransform = { _, _ -> tween(WIDE_SWAP_MS) })
    }

    /** A different look of the same thing (the lyrics, the seek bar, the controls): its bounds move, the looks cross-fade. */
    @Composable
    fun Modifier.movingBounds(
        key: String,
        enter: EnterTransition = fadeIn(),
        exit: ExitTransition = fadeOut(),
    ): Modifier = with(shared) {
        this@movingBounds.sharedBounds(rememberSharedContentState(key), visibility, enter = enter, exit = exit, boundsTransform = { _, _ -> tween(WIDE_SWAP_MS) })
    }

    /**
     * The full cover becoming the card beside the lyrics (or back): its fades and the card's corners and shadow can't
     * morph into each other, so while its bounds move the new look fades in over the old one, which then fades away.
     */
    @Composable
    fun Modifier.movingCover(): Modifier = movingBounds(
        "art",
        enter = fadeIn(tween(WIDE_SWAP_MS / 2)),
        exit = fadeOut(tween(WIDE_SWAP_MS / 2, delayMillis = WIDE_SWAP_MS / 2)),
    )
}

/**
 * Without lyrics, the styles other than the full cover: their art as big as the height allows on the left, and the
 * same column as beside the full cover on the right. The art is centered between the screen's edge and the column, so
 * the space on its two sides looks the same: a camera hole or navigation bar at that edge only widens both sides
 * (the art keeps clear of it), instead of leaving more space on one side than on the other.
 */
@Composable
private fun WideArtColumn(c: NpCommon, style: NowPlayingStyle, motion: WideMotion) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val column = wideCoverColumn(c, maxWidth, maxHeight)
        val density = LocalDensity.current
        val direction = LocalLayoutDirection.current
        val sides = WindowInsets.navigationBars.union(WindowInsets.displayCutout)
        val edge = with(density) { (if (direction == LayoutDirection.Ltr) sides.getLeft(density, direction) else sides.getRight(density, direction)).toDp() }
        val gap = maxOf(WIDE_ART_GAP, edge + WIDE_ART_EDGE_CLEARANCE)
        BoxWithConstraints(
            Modifier.fillMaxHeight().width(column.start)
                .windowInsetsPadding(stableStatusBars())
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                .padding(bottom = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            WideArt(c, style, minOf(maxWidth - gap * 2, maxHeight), motion)
        }
        WideControls(c, motion, column, maxWidth)
    }
}

/** The least space either side of the art beside the column. */
private val WIDE_ART_GAP = 24.dp

/** Between the art and a camera hole or navigation bar at the screen's edge. */
private val WIDE_ART_EDGE_CLEARANCE = 12.dp

/** The lines being sung, the seek bar and the playback controls, at full size. */
@Composable
private fun WidePlayer(c: NpCommon, motion: WideMotion, modifier: Modifier) {
    Column(modifier) {
        NpLyricLines(c, Modifier.weight(1f).fillMaxWidth().then(with(motion) { Modifier.movingBounds("lyrics") }))
        NpSeek(c, with(motion) { Modifier.movingBounds("seek") })
        NpControls(c, with(motion) { Modifier.movingBounds("controls") })
    }
}

/** The art of the wide layout: the cover, the record or the visualizer, [side] wide; tapping the cover shows the lyrics. */
@Composable
private fun WideArt(c: NpCommon, style: NowPlayingStyle, side: Dp, motion: WideMotion) {
    val state by c.viewModel.state.collectAsStateWithLifecycle()
    val moving = with(motion) { if (style == NowPlayingStyle.FULLBLEED) Modifier.movingCover() else Modifier.movingElement("art") }
    Box(moving.size(side).scaledFrom(side).swipeToSkip(LocalSwipeSkip.current), contentAlignment = Alignment.Center) {
        when (style) {
            NowPlayingStyle.VINYL -> Vinyl(c.song, state.isPlaying, c.skipDirection, c.vinylTurn, c.viewModel.ui.collectAsStateWithLifecycle().value.vinylHole)
            NowPlayingStyle.VISUALIZER -> VisualizerStage(c, Modifier.fillMaxSize())
            else -> CardCover(c, Modifier.fillMaxSize(), pausedScale = 0.9f, onClick = c.onLyrics)
        }
    }
}

/**
 * The full-cover style on its side: the cover, edge to edge, fills the whole height on the left and runs on into a
 * page of the color along its right edge. On the right: the header's buttons, the title (smaller than on a phone held
 * upright), a few lines of the lyrics, the seek bar and the controls. Nothing is laid over the cover but the status bar.
 */
@Composable
private fun WideFullCover(c: NpCommon, motion: WideMotion, page: Color, pageTarget: Color, lightPage: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxHeight
        WideCover(c, page, pageTarget, lightPage, motion, Modifier.fillMaxHeight().width(width))
        WideControls(c, motion, wideCoverColumn(c, maxWidth, maxHeight), maxWidth)
    }
}

/**
 * The column beside the art, [column]'s width of a [width] wide screen: the header's buttons, the title, a few lines of
 * the lyrics, the seek bar and the controls.
 */
@Composable
private fun WideControls(c: NpCommon, motion: WideMotion, column: WideCoverColumn, width: Dp) {
    val (start, end, size, leaveOut) = column
    Column(
        Modifier.fillMaxHeight().padding(start = start, end = width - end).windowInsetsPadding(stableStatusBars())
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
            .padding(bottom = 8.dp),
    ) {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides size) {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).reachOut(wideHeaderStartReach(size), wideHeaderEndReach(size)), verticalAlignment = Alignment.CenterVertically) {
                c.header?.let { NpCollapseButton(it.onCollapse, with(motion) { Modifier.movingElement("collapse") }, size) }
                Spacer(Modifier.weight(1f))
                WideHeaderButtons(c, lyrics = false, with(motion) { Modifier.movingElement("buttons") }, buttonSize = size, leaveOut = leaveOut)
            }
        }
        WideTitle(c, with(motion) { Modifier.movingBounds("title") }.padding(top = 4.dp), large = true)
        WidePlayer(c, motion, Modifier.weight(1f).fillMaxWidth())
    }
}

/** Where the column beside the art starts and ends, and the size of its header's buttons (see [wideCoverColumn]). */
private data class WideCoverColumn(val start: Dp, val end: Dp, val buttonSize: Dp, val leaveOut: Int)

/**
 * The column beside the art on a [width] by [height] screen, for every style: the full cover is a square as high as the
 * screen, and the other styles' art fits in the same room. It keeps some room from the cover: its header's buttons get
 * smaller first (down to 36 dp); only if they still wouldn't fit does it start earlier, over the cover's faded end,
 * where the page has nearly taken over, and only on a very narrow screen does the header leave out buttons the menu
 * also has. The header above the lyrics uses the same button size, so the buttons don't change size between them.
 */
@Composable
private fun wideCoverColumn(c: NpCommon, width: Dp, height: Dp): WideCoverColumn {
    // The system bars and the camera cutout at the sides (the cover goes under them, the controls don't).
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val sides = WindowInsets.navigationBars.union(WindowInsets.displayCutout)
    val left = with(density) { sides.getLeft(density, direction).toDp() }
    val right = with(density) { sides.getRight(density, direction).toDp() }
    val ltr = direction == LayoutDirection.Ltr
    val buttons = wideHeaderButtonCount(c)
    val cover = height
    val end = width - (if (ltr) right else left) - WIDE_END_PADDING
    val needed = maxOf(WIDE_CONTROLS_MIN_WIDTH, WIDE_HEADER_MIN_BUTTON * buttons)
    val start = minOf(end - needed, cover + WIDE_COVER_GAP).coerceAtLeast(maxOf(cover * WIDE_COVER_OVERLAP, if (ltr) left else right))
    val room = end - start
    val leaveOut = (buttons - (room / WIDE_HEADER_MIN_BUTTON).toInt()).coerceAtLeast(0)
    val size = (room / (buttons - leaveOut).coerceAtLeast(1)).coerceIn(WIDE_HEADER_MIN_BUTTON, WIDE_HEADER_BUTTON)
    return WideCoverColumn(start, end, size, leaveOut)
}

/** Buttons that are also in Now Playing's menu. */
private val ALSO_IN_MENU = setOf(
    NpButton.DESKTOP_LYRICS, NpButton.QUEUE, NpButton.SLEEP, NpButton.SPEED, NpButton.EQUALIZER, NpButton.LOOK,
    NpButton.AB_REPEAT, NpButton.ADD_TO_PLAYLIST, NpButton.SHARE, NpButton.INFO,
)

/** How many buttons wide the wide layout's header is: collapse, its buttons and the menu (a set A-B loop counts two). */
@Composable
private fun wideHeaderButtonCount(c: NpCommon): Int {
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    val ab by c.viewModel.abRepeat.collectAsStateWithLifecycle()
    return (if (c.header != null) 2 else 0) +
        ui.npLayout.bottom.count { it != NpButton.SPACE } +
        (if (ui.npLayout[NpLayout.Slot.Title] != null) 1 else 0) +
        (if (ab != null) 2 else 0)
}

/** The full cover, from the top of the screen to the bottom, fading into [page] on its right. */
@Composable
private fun WideCover(c: NpCommon, page: Color, pageTarget: Color, lightPage: Boolean, motion: WideMotion, modifier: Modifier) {
    val colors = LocalCoverColors.current
    val light = colors?.brightness ?: 0f
    // Right to left, the cover's left edge meets the page: only its right edge's color is known, so the picture isn't
    // shaded towards it there (it still blurs and fades into the page).
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // Everything that depends on the cover's colors changes along with the page, not at once when they are known.
    val edgeTarget = (if (rtl) null else colors?.rightEdge ?: colors?.bottomEdge) ?: pageTarget
    val edge by animateColorAsState(edgeTarget, tween(Motion.COLOR_BLEND_MS), label = "wideCoverEdge")
    // A light edge fades over a longer stretch (into a dark page it has further to go).
    val fadeFrom by animateFloatAsState(0.65f - 0.2f * edgeTarget.luminance(), tween(Motion.COLOR_BLEND_MS), label = "wideCoverFade")
    // Just enough shade at the top for the status bar's clock over the cover: a haze of the page for dark icons.
    val top by animateColorAsState(
        if (lightPage) pageTarget.copy(alpha = 0.7f) else Color.Black.copy(alpha = 0.2f + 0.25f * light), tween(Motion.COLOR_BLEND_MS), label = "wideCoverTop",
    )
    // Becomes the cover beside the lyrics when they open, fades and all.
    Box(with(motion) { modifier.movingCover() }.swipeToSkip(LocalSwipeSkip.current)) {
        SongSwap(c.song, c.skipDirection, Modifier.fillMaxSize().clipToBounds(), shift = 0f, enterScale = 1.06f, keepExiting = true, follow = SwipeFollow.ART) { s ->
            CoverImage(s.artwork, s.album ?: s.title, RoundedCornerShape(0.dp), Modifier.fillMaxSize().clickable(onClick = c.onLyrics), sizePx = 1080, keepPrevious = true)
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to top, 0.14f to Color.Transparent)))
        CoverFade(c, page, edge.takeUnless { rtl }, fadeFrom, vertical = false)
    }
}

/**
 * Where a full-screen cover runs into [page] (at its bottom, or on its right when [vertical] is false): the last part
 * of the cover softens into a blurred copy, the picture is shaded (or lightened, for a lighter page) towards the page's
 * color from [fadeFrom] on, as if the light changed, and only at the very end does the page cover it. Shading keeps the
 * picture's detail, instead of washing it out in a haze; easing in and out leaves no line where the fade starts or ends.
 * [edge]: the cover's color along that edge, which the shading brings to the page's color.
 */
@Composable
private fun CoverFade(c: NpCommon, page: Color, edge: Color?, fadeFrom: Float, vertical: Boolean) {
    // Beside the page (not under it), right to left the page is on the cover's left.
    val mirrored = !vertical && LocalLayoutDirection.current == LayoutDirection.Rtl
    fun eased(from: Float, to: Float, color: (Float) -> Color): Brush {
        val stops = Array(FADE_STOPS + 1) { i ->
            val t = i / FADE_STOPS.toFloat()
            from + (to - from) * t to color(t * t * (3 - 2 * t))
        }
        return when {
            vertical -> Brush.verticalGradient(*stops)
            mirrored -> Brush.horizontalGradient(*stops, startX = Float.POSITIVE_INFINITY, endX = 0f)
            else -> Brush.horizontalGradient(*stops)
        }
    }
    val blurMask = remember(vertical, mirrored) { eased(BLUR_FROM, BLUR_TO) { Color.Black.copy(alpha = it) } }
    // Blurred by the GPU where it can (Android 12); a small decode stretched up is soft enough before that.
    val blurred = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    SongSwap(
        c.song, c.skipDirection,
        Modifier.fillMaxSize().clipToBounds().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent { drawContent(); drawRect(blurMask, blendMode = BlendMode.DstIn) },
        shift = 0f, enterScale = 1.06f, keepExiting = true, follow = SwipeFollow.ART,
    ) { s ->
        CoverImage(
            s.artwork, s.album ?: s.title, RoundedCornerShape(0.dp),
            Modifier.fillMaxSize().then(if (blurred) Modifier.blur(16.dp) else Modifier), sizePx = if (blurred) 96 else 32, keepPrevious = true,
        )
    }
    if (edge != null) {
        // Per channel, multiplying by page ÷ edge (where the page is darker) or screening (where it is lighter) turns the
        // edge into the page's color; the rest of the picture darkens or lightens alike.
        fun darken(p: Float, e: Float) = if (e <= p) 1f else p / e
        fun lighten(p: Float, e: Float) = if (e >= p) 0f else 1f - (1f - p) / (1f - e)
        val shade = Color(darken(page.red, edge.red), darken(page.green, edge.green), darken(page.blue, edge.blue))
        val lift = Color(lighten(page.red, edge.red), lighten(page.green, edge.green), lighten(page.blue, edge.blue))
        val from = (fadeFrom - SHADE_LEAD).coerceAtLeast(0f)
        val shadeBrush = eased(from, 1f) { lerp(Color.White, shade, it) }
        val liftBrush = eased(from, 1f) { lerp(Color.Black, lift, it) }
        Box(
            Modifier.fillMaxSize().drawBehind {
                drawRect(shadeBrush, blendMode = BlendMode.Multiply)
                drawRect(liftBrush, blendMode = BlendMode.Screen)
            },
        )
    }
    Box(Modifier.fillMaxSize().background(eased(COVER_FROM, 1f) { page.copy(alpha = it) }))
}

/** Gradient stops sampling the eased fades (linear in between). */
private const val FADE_STOPS = 8

/** Where (as a share of the cover) it blurs, and where the page itself covers it. */
private const val BLUR_FROM = 0.72f
private const val BLUR_TO = 0.98f
private const val COVER_FROM = 0.8f

/** The shading starts this much (a share of the cover) before the page's fade would: being gentle, it can be long. */
private const val SHADE_LEAD = 0.3f

/**
 * Lays the art out at its own [side] and scales it to the size it's given. Moving to the other layout, the shared art
 * is given its animated size, but the record, the visualizer and the cover inside it keep the size they settle at
 * (their layouts look ahead to it), so it would jump to the new size and only then move.
 */
private fun Modifier.scaledFrom(side: Dp) = layout { measurable, constraints ->
    val px = side.roundToPx()
    val placeable = measurable.measure(Constraints.fixed(px, px))
    val w = if (constraints.hasFixedWidth) constraints.maxWidth else px
    val h = if (constraints.hasFixedHeight) constraints.maxHeight else px
    layout(w, h) {
        placeable.placeWithLayer((w - px) / 2, (h - px) / 2) {
            val scale = minOf(w, h) / px.toFloat()
            scaleX = scale
            scaleY = scale
        }
    }
}

/** Between the full cover and the controls beside it, when there is room. */
private val WIDE_COVER_GAP = 40.dp

/** Short of room, the controls may start this far across the full cover (its last part is mostly the page). */
private const val WIDE_COVER_OVERLAP = 0.85f

private val WIDE_END_PADDING = 24.dp

/** The header's buttons beside the full cover: a little smaller than elsewhere, and the smallest they get. */
private val WIDE_HEADER_BUTTON = 44.dp
private val WIDE_HEADER_MIN_BUTTON = 36.dp

private val WIDE_CONTROLS_MIN_WIDTH = 340.dp

/** The wide header reaches out to its collapse chevron on one side… */
private fun wideHeaderStartReach(size: Dp): Dp = iconInset(size, 32.dp * (size / 48.dp), CHEVRON_GLYPH_INSET)

/** …and to its menu's icon on the other. */
private fun wideHeaderEndReach(size: Dp): Dp = iconInset(size, 24.dp, MENU_GLYPH_INSET)

/** The height of the names' row under the wide title, in the names' font size (room for Chinese and Latin alike). */
private const val NAMES_ROW_EM = 1.5f

/** With lyrics: the art with the seek bar and the controls under it on the left, the lyrics on the right. */
@Composable
private fun WideLyrics(c: NpCommon, style: NowPlayingStyle, compact: Boolean, motion: WideMotion) {
    Row(Modifier.fillMaxSize().navigationBarsPadding().displayCutoutPadding().padding(horizontal = 24.dp)) {
        Column(Modifier.weight(0.45f).fillMaxHeight().padding(bottom = if (compact) 4.dp else 12.dp)) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                // The full-cover style shows its cover like the card style here: the screen is the lyrics'.
                WideArt(c, style, minOf(maxWidth, maxHeight) * 0.94f, motion)
            }
            NpSeek(c, with(motion) { Modifier.movingBounds("seek") }, compact)
            NpControls(c, with(motion) { Modifier.movingBounds("controls") }, compact)
        }
        Spacer(Modifier.width(24.dp))
        LyricsView(c.viewModel, Modifier.weight(0.55f).fillMaxHeight().then(with(motion) { Modifier.movingBounds("lyrics") }), onLongPressLine = c.onShareLine)
    }
}

/**
 * While the buttons are rearranged: the art on the left, and on the right every slot as on a phone held upright (the
 * title's, either side of the controls, and the bottom row), with the bottom row's editor.
 */
@Composable
private fun WideEditing(c: NpCommon, style: NowPlayingStyle, motion: WideMotion) {
    Row(Modifier.fillMaxSize().navigationBarsPadding().displayCutoutPadding().padding(start = 24.dp, end = 24.dp, bottom = 4.dp)) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
            WideArt(c, style, minOf(maxWidth, maxHeight) * 0.9f, motion)
        }
        Spacer(Modifier.width(32.dp))
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
            NpInfo(c)
            NpSeek(c, compact = true)
            NpControls(c, compact = true)
            Spacer(Modifier.height(8.dp))
            NpBottomRow(c)
        }
    }
}

/**
 * The wide layout's header: collapse, the title over "artist · album" and the queue position, then the header's
 * buttons. [lyrics]: the lyrics are shown (their button is lit). [motion]: inside the lyrics swap (full-cover style),
 * where its parts move from their places beside the cover.
 */
@Composable
private fun WideHeader(c: NpCommon, lyrics: Boolean, motion: WideMotion? = null, buttonSize: Dp = WIDE_HEADER_BUTTON) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides buttonSize) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).reachOut(wideHeaderStartReach(buttonSize), wideHeaderEndReach(buttonSize)), verticalAlignment = Alignment.CenterVertically) {
            c.header?.let { NpCollapseButton(it.onCollapse, motion?.let { m -> with(m) { Modifier.movingElement("collapse") } } ?: Modifier, buttonSize) }
            WideTitle(c, Modifier.weight(1f).padding(start = 4.dp).then(motion?.let { m -> with(m) { Modifier.movingBounds("title") } } ?: Modifier), large = false)
            WideHeaderButtons(c, lyrics, motion?.let { m -> with(m) { Modifier.movingElement("buttons") } } ?: Modifier, buttonSize = buttonSize)
        }
    }
}

/**
 * The title over "artist · album" and the queue position. [large]: beside the art, with room of its own, lined up and
 * sized as the user chose; otherwise in the header over the lyrics, by the collapse button whatever the alignment.
 */
@Composable
private fun WideTitle(c: NpCommon, modifier: Modifier, large: Boolean) {
    val header = c.header
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    val align = if (large) rememberTitleAlign(c) else rememberLyricsAlign(LyricsAlign.START)
    val scale = if (large) ui.titleSize.scale else 1f
    val small = MaterialTheme.typography.bodySmall.copy(fontSize = TextUnit(if (large) 14f else 13f, TextUnitType.Sp)).scaled(scale)
    Column(modifier, horizontalAlignment = align.horizontal) {
        SongSwap(c.song, c.skipDirection, Modifier.fillMaxWidth(), shift = 0.15f, enterScale = 1f, exitScale = 1f, contentAlignment = align.box, follow = SwipeFollow.TEXT) { s ->
            Box(Modifier.fillMaxWidth(), contentAlignment = align.box) {
                Text(
                    s.title, style = (if (large) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium).scaled(scale), color = LocalNpInk.current, maxLines = 1,
                    modifier = Modifier.basicMarquee(initialDelayMillis = 2_000),
                )
            }
        }
        // A fixed height: lined up on their baselines, names in another script (Chinese beside the Latin queue position)
        // made the row a few pixels taller, which could cost the lyrics under it a line, depending on the song.
        val rowHeight = with(LocalDensity.current) { (small.fontSize * NAMES_ROW_EM).toDp() }
        Row(
            Modifier.fillMaxWidth().padding(top = if (large) 2.dp else 0.dp).height(rowHeight), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = when (align.text) {
                TextAlign.Center -> Arrangement.Center
                TextAlign.End -> Arrangement.End
                else -> Arrangement.Start
            },
        ) {
            // The names give way (they are cut short) before the queue position does.
            // Lined up on the text's baseline: the names and the smaller queue position sit on one line.
            SongSwap(
                c.song, c.skipDirection, Modifier.weight(1f, fill = false).alignByBaseline(), shift = 0.15f, enterScale = 1f, exitScale = 1f,
                contentAlignment = align.box, follow = SwipeFollow.TEXT,
            ) { s ->
                Row {
                    NpArtist(c, s, small, Modifier.weight(1f, fill = false).alignByBaseline())
                    s.album?.takeIf { it.isNotBlank() && header != null }?.let { album ->
                        Text(" · ", style = small, color = LocalNpInk.current.copy(alpha = 0.5f), modifier = Modifier.alignByBaseline())
                        Text(
                            album, style = small, color = LocalNpInk.current.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false).alignByBaseline().clip(RoundedCornerShape(6.dp))
                                .then(header?.onAlbum?.let { Modifier.clickable(onClick = it) } ?: Modifier),
                        )
                    }
                }
            }
            header?.queuePosition?.let { position ->
                Text(
                    position, style = MaterialTheme.typography.labelSmall, color = LocalNpInk.current.copy(alpha = 0.85f), maxLines = 1,
                    modifier = Modifier.alignByBaseline().padding(start = 8.dp).clip(RoundedCornerShape(50)).background(LocalNpInk.current.copy(alpha = 0.16f))
                        .clickable(onClick = c.onQueue).padding(horizontal = 8.dp, vertical = 1.dp),
                )
            }
        }
    }
}

/**
 * The header's buttons: the A-B loop being set, the bottom row's buttons (in the user's order; spaces left out), the
 * title button and the menu.
 */
@Composable
private fun WideHeaderButtons(c: NpCommon, lyrics: Boolean, modifier: Modifier, buttonSize: Dp = 48.dp, leaveOut: Int = 0) {
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    val ab by c.viewModel.abRepeat.collectAsStateWithLifecycle()
    val icon = (buttonSize / 2).coerceAtLeast(20.dp)
    // Short of room, buttons the menu also has go first, from the row's end.
    val row = ui.npLayout.bottom.filter { it != NpButton.SPACE }.toMutableList()
    var spare = leaveOut
    while (spare > 0) {
        val i = row.indexOfLast { it in ALSO_IN_MENU }
        if (i < 0) break
        row.removeAt(i)
        spare--
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        ab?.let { Box(Modifier.padding(horizontal = 4.dp)) { AbRepeatChip(it, c.viewModel::cycleAbRepeat, c.viewModel::clearAbRepeat) } }
        row.forEach { b -> NpAction(c, b, compact = true, iconSize = icon, lyricsActive = lyrics, buttonSize = buttonSize) }
        NpSlotView(c, NpLayout.Slot.Title, iconSize = icon, lyricsActive = lyrics, buttonSize = buttonSize)
        c.header?.more?.let { more -> Box(Modifier.size(buttonSize), contentAlignment = Alignment.Center) { more() } }
    }
}

@Composable
internal fun LyricsLayout(c: NpCommon, top: @Composable () -> Unit) = Shell(top) {
    // Above the lyrics: lines scrolled past the top would otherwise cover its buttons for TalkBack.
    val titleButton = c.viewModel.ui.collectAsStateWithLifecycle().value.npLayout[NpLayout.Slot.Title] != null
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.zIndex(1f).padding(vertical = 8.dp).reachOut(start = 0.dp, end = if (titleButton) iconInset(48.dp, 24.dp) else 0.dp),
    ) {
        CoverImage(c.song.artwork, c.song.album ?: c.song.title, RoundedCornerShape(LocalSwanMetrics.current.listCoverRadius), Modifier.size(56.dp).clickable(onClick = c.onLyrics), keepPrevious = true)
        Spacer(Modifier.width(14.dp))
        SongSwap(c.song, c.skipDirection, Modifier.weight(1f), shift = 0.15f, enterScale = 1f, exitScale = 1f, contentAlignment = Alignment.CenterStart) { s ->
            Column(Modifier.fillMaxWidth()) {
                Text(s.title, style = MaterialTheme.typography.titleLarge, color = LocalNpInk.current, maxLines = 1, modifier = Modifier.basicMarquee(initialDelayMillis = 2_000))
                Text(
                    s.artist.ifBlank { stringResource(R.string.player_unknown_artist) },
                    style = MaterialTheme.typography.bodyMedium, color = LocalNpInk.current.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        NpSlotView(c, NpLayout.Slot.Title, lyricsActive = true)
    }
    LyricsView(c.viewModel, Modifier.weight(1f).fillMaxWidth(), onLongPressLine = c.onShareLine)
    NpSeek(c)
    NpControls(c)
    NpBottomRow(c, lyricsActive = true)
}
