package com.luchangcs.swan.feature.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import com.luchangcs.swan.core.designsystem.theme.Motion
import kotlinx.coroutines.isActive
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.basicMarquee
import androidx.compose.material.icons.rounded.Subtitles
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.data.settings.NpLayout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luchangcs.swan.core.data.settings.NowPlayingStyle
import com.luchangcs.swan.core.data.settings.NpButton
import com.luchangcs.swan.core.data.settings.VisualizerStyle
import com.luchangcs.swan.core.designsystem.component.NebulaShader
import com.luchangcs.swan.core.designsystem.component.Oscilloscope
import com.luchangcs.swan.core.designsystem.component.ParticleField
import com.luchangcs.swan.core.designsystem.component.ReflectedBars
import com.luchangcs.swan.core.designsystem.component.shadersSupported
import com.luchangcs.swan.core.designsystem.component.CoverImage
import com.luchangcs.swan.core.designsystem.component.LocalCoverColors
import com.luchangcs.swan.core.designsystem.component.RingSpectrum
import com.luchangcs.swan.core.designsystem.component.SpectrumBars
import com.luchangcs.swan.core.designsystem.component.BloomPetals
import com.luchangcs.swan.core.designsystem.component.FlameBars
import com.luchangcs.swan.core.designsystem.component.KaleidoStrands
import com.luchangcs.swan.core.designsystem.component.MistWaves
import com.luchangcs.swan.core.designsystem.component.AuroraWaves
import com.luchangcs.swan.core.designsystem.component.RippleRings
import com.luchangcs.swan.core.designsystem.component.LedMatrix
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.artwork

// The Now Playing styles (card, vinyl, full-bleed cover, visualizer, lyrics) and the wide two-pane layout.
internal val IntrinsicWidthLimit = 150.dp

// ---------------- layouts ----------------

@Composable
internal fun Shell(top: @Composable () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp)) {
        top()
        content()
    }
}

@Composable
internal fun CardLayout(c: NpCommon, top: @Composable () -> Unit) = Shell(top) {
    val state by c.viewModel.state.collectAsStateWithLifecycle()
    val coverScale = animateFloatAsState(if (state.isPlaying) 1f else 0.86f, tween(Motion.PLAYBACK_STATE_MS), label = "cover")
    ArtSlot {
        SongSwap(c.song, c.skipDirection) { s ->
            CoverImage(
                s.artwork, s.album ?: s.title, RoundedCornerShape(LocalSwanMetrics.current.coverRadius),
                Modifier.fillMaxWidth().aspectRatio(1f, matchHeightConstraintsFirst = true)
                    .graphicsLayer { scaleX = coverScale.value; scaleY = coverScale.value }.shadow(24.dp, RoundedCornerShape(LocalSwanMetrics.current.coverRadius)),
                sizePx = 1080, keepPrevious = true,
            )
        }
    }
    NpInfo(c)
    NpLyricLine(c)
    NpSeek(c)
    NpControls(c)
    Spacer(Modifier.height(20.dp))
    NpBottomRow(c)
}

/**
 * The space left above the song info, holding the (square) art: it shrinks on short screens, split screen and with
 * large fonts so the controls below always stay visible.
 */
@Composable
internal fun androidx.compose.foundation.layout.ColumnScope.ArtSlot(content: @Composable () -> Unit) {
    Box(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp, bottom = 24.dp), contentAlignment = Alignment.Center) { content() }
}

@Composable
internal fun VinylLayout(c: NpCommon, top: @Composable () -> Unit) = Shell(top) {
    val state by c.viewModel.state.collectAsStateWithLifecycle()
    ArtSlot { Vinyl(c.song, state.isPlaying, c.skipDirection) }
    NpInfo(c)
    NpLyricLine(c)
    NpSeek(c)
    NpControls(c)
    Spacer(Modifier.height(20.dp))
    NpBottomRow(c)
}

/** The width of the record's square that the arm is drawn for (a phone held upright). */
private val VINYL_REFERENCE_WIDTH = 360.dp

@Composable
internal fun Vinyl(song: Song, playing: Boolean, direction: Int = 1) {
    val spin = remember { Animatable(0f) }
    LaunchedEffect(playing) {
        while (playing && isActive) {
            spin.animateTo(spin.value + 360f, tween(24_000, easing = LinearEasing))
            spin.snapTo(spin.value % 360f)
        }
    }
    // The arm lifts off while one record is swapped for the next, then sets down again.
    val key = songKey(song)
    var shownKey by remember { mutableStateOf(key) }
    var swapping by remember { mutableStateOf(false) }
    LaunchedEffect(key) {
        if (key == shownKey) return@LaunchedEffect
        shownKey = key
        swapping = true
        kotlinx.coroutines.delay(SWAP_MS.toLong())
        swapping = false
    }
    val armAngle = animateFloatAsState(if (playing && !swapping) 0f else -22f, tween(if (swapping) 300 else 600), label = "arm")
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f, matchHeightConstraintsFirst = true)) {
        val d = maxWidth * 0.9f
        // The arm, the shadow and the spindle are drawn for a record about the width of a phone; a smaller one (beside
        // the lyrics, in split screen) gets a smaller arm instead of one that covers half of it.
        val k = (maxWidth / VINYL_REFERENCE_WIDTH).coerceIn(0.35f, 1.4f)
        SongSwap(song, direction, Modifier.align(Alignment.Center), shift = 0.45f, enterScale = 0.85f, exitScale = 0.85f) { s ->
            // Rotated in the layer: spinning must not recompose the record 60 times a second.
            Box(Modifier.size(d).graphicsLayer { rotationZ = spin.value }, contentAlignment = Alignment.Center) {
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
                Box(Modifier.size(12.dp * k).clip(CircleShape).background(Color(0xFF111111)))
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
    val page by androidx.compose.animation.animateColorAsState(colors?.bottomDeep ?: base, tween(Motion.COLOR_BLEND_MS), label = "fullCoverPage")
    // A light bottom edge darkens over a longer stretch, so the change of brightness stays gradual.
    val fadeFrom = 0.7f - 0.25f * (colors?.bottomEdge?.luminance() ?: 0f)
    Box(Modifier.fillMaxSize().background(page)) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.86f)) {
            // The new cover fades in over the old one, settling from slightly larger.
            SongSwap(c.song, c.skipDirection, Modifier.fillMaxSize(), shift = 0f, enterScale = 1.06f, keepExiting = true) { s ->
                CoverImage(s.artwork, s.album ?: s.title, RoundedCornerShape(0.dp), Modifier.fillMaxSize(), sizePx = 1080, keepPrevious = true)
            }
            val light = colors?.brightness ?: 0f
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.35f + 0.35f * light), 0.25f to Color.Black.copy(alpha = 0.25f * light), fadeFrom to Color.Transparent, 1f to page)))
        }
        Shell(top) {
            Spacer(Modifier.weight(1f))
            // Same title and artist as the other layouts (tap the artist, long titles scroll).
            NpInfo(c)
            NpLyricLine(c)
            NpSeek(c)
            NpControls(c)
            Spacer(Modifier.height(16.dp))
            NpBottomRow(c)
        }
    }
}

@Composable
internal fun VisualizerLayout(c: NpCommon, top: @Composable () -> Unit) = Shell(top) {
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    val bands by c.viewModel.spectrumBands.collectAsStateWithLifecycle()
    val accent = LocalCoverColors.current?.vibrant ?: Color(0xFFB9A8FF)
    ArtSlot { VisualizerStage(c, Modifier.fillMaxWidth().aspectRatio(1f, matchHeightConstraintsFirst = true)) }
    NpInfo(c)
    NpLyricLine(c)
    // The small spectrum above the seek bar is part of this layout, whatever effect the big visual shows.
    SpectrumBars(bands, accent, Modifier.fillMaxWidth().height(56.dp).padding(top = 10.dp))
    NpSeek(c)
    NpControls(c)
    Spacer(Modifier.height(20.dp))
    NpBottomRow(c)
}

/** The square visual of the visualizer layout: selected effect plus the pulsing cover; tap to cycle effects. */
@Composable
internal fun VisualizerStage(c: NpCommon, modifier: Modifier) {
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    val bands by c.viewModel.spectrumBands.collectAsStateWithLifecycle()
    val bass by c.viewModel.bass.collectAsStateWithLifecycle()
    val playing = c.viewModel.state.collectAsStateWithLifecycle().value.isPlaying
    val cover = LocalCoverColors.current
    val accent = cover?.vibrant ?: Color(0xFFB9A8FF)
    val styles = remember { VisualizerStyle.entries.filter { it != VisualizerStyle.NEBULA || shadersSupported } }
    val vis = ui.visualizerStyle.takeIf { it in styles } ?: VisualizerStyle.RING
    var labelShown by remember { mutableStateOf(false) }
    LaunchedEffect(vis, labelShown) { if (labelShown) { kotlinx.coroutines.delay(1400); labelShown = false } }
    BoxWithConstraints(
        modifier.clickable(
            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null,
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
        }
        // Spectrum styles drawn under a small cover at the top; it ends at 38 % of the stage.
        val coverOnTop = vis in setOf(VisualizerStyle.BARS, VisualizerStyle.DOTS, VisualizerStyle.FLAMES, VisualizerStyle.MIST)
        when (vis) {
            VisualizerStyle.RING -> RingSpectrum(bands.copyOfRange(0, bands.size.coerceAtMost(40)), accent, Modifier.fillMaxSize())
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
            SongSwap(c.song, c.skipDirection, shift = 0.15f, enterScale = 0.7f, exitScale = 0.7f) { s ->
                CoverImage(
                    s.artwork, s.album ?: s.title, CircleShape,
                    Modifier.size(d * coverSize).scale(1f + bass * 0.06f).shadow(20.dp, CircleShape), sizePx = 800, keepPrevious = true,
                )
            }
        } else {
            SongSwap(c.song, c.skipDirection, Modifier.align(Alignment.TopCenter).padding(top = d * 0.04f), shift = 0.3f) { s ->
                CoverImage(
                    s.artwork, s.album ?: s.title, RoundedCornerShape(LocalSwanMetrics.current.coverRadius * 0.72f),
                    Modifier.size(d * 0.34f).scale(1f + bass * 0.05f).shadow(16.dp, RoundedCornerShape(LocalSwanMetrics.current.coverRadius * 0.72f)), sizePx = 600, keepPrevious = true,
                )
            }
        }
        // Top left corner: the one spot no effect draws into (spectrum styles fill the bottom, round ones the middle).
        androidx.compose.animation.AnimatedVisibility(labelShown, Modifier.align(Alignment.TopStart).padding(8.dp), enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut()) {
            Text(
                visualizerLabel(vis), style = MaterialTheme.typography.labelLarge, color = Color.White,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}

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
 * Without lyrics: the art on the left, the title and every control on the right, as on a phone held upright.
 * With [lyrics]: the lyrics take the right side under a header that runs the full width (title, artist, album, the
 * queue position and the bottom row's buttons), and the art stays on the left, above the seek bar and the playback
 * controls, so the record or the visualizer keep playing beside the words. [compact]: a short screen (a phone on its
 * side), where the art and the controls are made smaller to fit.
 *
 * The art, the seek bar, the controls and the title move to their new places when the lyrics open or close.
 */
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
internal fun WideLayout(c: NpCommon, top: @Composable () -> Unit, style: NowPlayingStyle, lyrics: Boolean, compact: Boolean, base: Color) {
    val fullCover = style == NowPlayingStyle.FULLBLEED
    // The full-cover style has no backdrop: its page continues the cover's right edge, with or without the lyrics
    // (drawn under both, so it doesn't flicker while they swap).
    val colors = LocalCoverColors.current
    val page by androidx.compose.animation.animateColorAsState(colors?.rightDeep ?: base, tween(Motion.COLOR_BLEND_MS), label = "wideCoverPage")
    androidx.compose.animation.SharedTransitionLayout(Modifier.fillMaxSize().then(if (fullCover) Modifier.background(page) else Modifier)) {
        AnimatedContent(
            lyrics, Modifier.fillMaxSize(),
            transitionSpec = { fadeIn(tween(WIDE_SWAP_MS, delayMillis = WIDE_SWAP_MS / 4)) togetherWith fadeOut(tween(WIDE_SWAP_MS / 2)) },
            label = "wideLyrics",
        ) { open ->
            val motion = WideMotion(this@SharedTransitionLayout, this@AnimatedContent)
            when {
                open -> WideLyrics(c, style, compact, motion)
                fullCover -> WideFullCover(c, top, motion, page)
                else -> WideArtMode(c, top, style, motion)
            }
        }
    }
}

private const val WIDE_SWAP_MS = 420

/** About the height of the title, the artist and the line being sung under them. */
private val INFO_AND_LINE_HEIGHT = 96.dp

/** Moves an element to its place in the other arrangement of the wide layout instead of fading it out and in. */
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
internal class WideMotion(
    private val shared: androidx.compose.animation.SharedTransitionScope,
    private val visibility: androidx.compose.animation.AnimatedVisibilityScope,
) {
    /** The same thing in both places (the art), at another size. */
    @Composable
    fun Modifier.movingElement(key: String): Modifier = with(shared) {
        this@movingElement.sharedElement(rememberSharedContentState(key), visibility, boundsTransform = { _, _ -> tween(WIDE_SWAP_MS) })
    }

    /** A different look of the same thing (the seek bar, the controls): its bounds move, the looks cross-fade. */
    @Composable
    fun Modifier.movingBounds(key: String): Modifier = with(shared) {
        this@movingBounds.sharedBounds(rememberSharedContentState(key), visibility, boundsTransform = { _, _ -> tween(WIDE_SWAP_MS) })
    }
}

/** Without lyrics: the art on the left, the title and the controls on the right. */
@Composable
private fun WideArtMode(c: NpCommon, top: @Composable () -> Unit, style: NowPlayingStyle, motion: WideMotion) {
    Row(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().displayCutoutPadding().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
            WideArt(c, style, minOf(maxWidth, maxHeight) * 0.9f, motion)
        }
        Spacer(Modifier.width(32.dp))
        WideControls(c, top, motion, Modifier.weight(1f).fillMaxHeight())
    }
}

/** The right side without lyrics: top bar, title (and the line being sung, if it fits), seek bar and buttons. */
@Composable
private fun WideControls(c: NpCommon, top: @Composable () -> Unit, motion: WideMotion, modifier: Modifier) {
    Column(modifier) {
        top()
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomStart) {
            val room = maxHeight
            Column {
                NpInfo(c)
                if (room >= INFO_AND_LINE_HEIGHT) NpLyricLine(c)
            }
        }
        NpSeek(c, with(motion) { Modifier.movingBounds("seek") })
        NpControls(c, with(motion) { Modifier.movingBounds("controls") })
        Spacer(Modifier.height(4.dp))
        NpBottomRow(c)
    }
}

/** The art of the wide layout: the cover, the record or the visualizer, [side] wide; tapping the cover shows the lyrics. */
@Composable
private fun WideArt(c: NpCommon, style: NowPlayingStyle, side: androidx.compose.ui.unit.Dp, motion: WideMotion) {
    val state by c.viewModel.state.collectAsStateWithLifecycle()
    Box(with(motion) { Modifier.movingElement("art") }.size(side), contentAlignment = Alignment.Center) {
        when (style) {
            NowPlayingStyle.VINYL -> Vinyl(c.song, state.isPlaying, c.skipDirection)
            NowPlayingStyle.VISUALIZER -> VisualizerStage(c, Modifier.fillMaxSize())
            else -> {
                val coverScale = animateFloatAsState(if (state.isPlaying) 1f else 0.9f, tween(Motion.PLAYBACK_STATE_MS), label = "cover")
                SongSwap(c.song, c.skipDirection, Modifier.fillMaxSize()) { s ->
                    CoverImage(
                        s.artwork, s.album ?: s.title, RoundedCornerShape(LocalSwanMetrics.current.coverRadius),
                        Modifier.fillMaxSize().graphicsLayer { scaleX = coverScale.value; scaleY = coverScale.value }
                            .shadow(24.dp, RoundedCornerShape(LocalSwanMetrics.current.coverRadius)).clickable(onClick = c.onLyrics),
                        sizePx = 1080, keepPrevious = true,
                    )
                }
            }
        }
    }
}

/**
 * The full-cover style on its side: the cover fills the screen's height on the left, edge to edge, and runs on into
 * a page of the color along its right edge, where the title and the controls are.
 */
@Composable
private fun WideFullCover(c: NpCommon, top: @Composable () -> Unit, motion: WideMotion, page: Color) {
    val colors = LocalCoverColors.current
    val light = colors?.brightness ?: 0f
    // A light edge fades into the (dark) page over a longer stretch, so the change of brightness stays gradual.
    val fadeFrom = 0.65f - 0.2f * ((colors?.rightEdge ?: colors?.bottomEdge)?.luminance() ?: 0f)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val coverWidth = maxHeight
        Box(Modifier.fillMaxHeight().width(coverWidth)) {
            SongSwap(c.song, c.skipDirection, Modifier.fillMaxSize(), shift = 0f, enterScale = 1.06f, keepExiting = true) { s ->
                CoverImage(s.artwork, s.album ?: s.title, RoundedCornerShape(0.dp), Modifier.fillMaxSize().clickable(onClick = c.onLyrics), sizePx = 1080, keepPrevious = true)
            }
            // The status bar stays readable over a light cover, and the cover's right side fades into the page.
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.25f + 0.3f * light), 0.2f to Color.Transparent)))
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(fadeFrom to Color.Transparent, 1f to page)))
        }
        Row(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().displayCutoutPadding().padding(end = 24.dp)) {
            // The controls start where the cover has faded, or earlier if that leaves them too little room.
            Spacer(Modifier.width(minOf(coverWidth, this@BoxWithConstraints.maxWidth - WIDE_CONTROLS_MIN_WIDTH).coerceAtLeast(0.dp)))
            WideControls(c, top, motion, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

private val WIDE_CONTROLS_MIN_WIDTH = 360.dp

/** With lyrics: a header across the whole width, then the art with the seek bar and the controls on the left and the lyrics on the right. */
@Composable
private fun WideLyrics(c: NpCommon, style: NowPlayingStyle, compact: Boolean, motion: WideMotion) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().displayCutoutPadding().padding(horizontal = 24.dp)) {
        // Above the lyrics: lines scrolled past the top would otherwise cover its buttons for TalkBack.
        Box(Modifier.zIndex(1f)) { WideHeader(c, motion) }
        Row(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.weight(0.45f).fillMaxHeight().padding(bottom = if (compact) 4.dp else 12.dp)) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    // The full-cover style shows its cover like the card style here: the screen is the lyrics'.
                    WideArt(c, if (style == NowPlayingStyle.FULLBLEED) NowPlayingStyle.CARD else style, minOf(maxWidth, maxHeight) * 0.94f, motion)
                }
                NpSeek(c, with(motion) { Modifier.movingBounds("seek") }, compact)
                NpControls(c, with(motion) { Modifier.movingBounds("controls") }, compact)
            }
            Spacer(Modifier.width(24.dp))
            LyricsView(c.viewModel, Modifier.weight(0.55f).fillMaxHeight(), onLongPressLine = c.onShareLine)
        }
    }
}

/**
 * The wide layout's header while the lyrics are shown: collapse, the title over "artist · album" and the queue
 * position, then the bottom row's buttons (in the user's order; spaces left out), the title button and the menu.
 */
@Composable
private fun WideHeader(c: NpCommon, motion: WideMotion) {
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    val ab by c.viewModel.abRepeat.collectAsStateWithLifecycle()
    val header = c.header
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        header?.let { NpCollapseButton(it.onCollapse) }
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            SongSwap(c.song, c.skipDirection, Modifier.fillMaxWidth(), shift = 0.15f, enterScale = 1f, exitScale = 1f, contentAlignment = Alignment.CenterStart) { s ->
                Text(s.title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, modifier = Modifier.basicMarquee(initialDelayMillis = 2_000))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val small = MaterialTheme.typography.bodySmall.copy(fontSize = androidx.compose.ui.unit.TextUnit(13f, androidx.compose.ui.unit.TextUnitType.Sp))
                // The names give way (they are cut short) before the queue position does.
                NpArtist(c, c.song, small, Modifier.weight(1f, fill = false))
                header?.album?.let { album ->
                    Text(" · ", style = small, color = Color.White.copy(alpha = 0.5f))
                    Text(
                        album, style = small, color = Color.White.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).clip(RoundedCornerShape(6.dp))
                            .then(header.onAlbum?.let { Modifier.clickable(onClick = it) } ?: Modifier),
                    )
                }
                header?.queuePosition?.let { position ->
                    Text(
                        position, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f), maxLines = 1,
                        modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.16f))
                            .clickable(onClick = c.onQueue).padding(horizontal = 8.dp, vertical = 1.dp),
                    )
                }
            }
        }
        ab?.let { Box(Modifier.padding(horizontal = 4.dp)) { AbRepeatChip(it, c.viewModel::cycleAbRepeat, c.viewModel::clearAbRepeat) } }
        ui.npLayout.bottom.filter { it != NpButton.SPACE }.forEach { b -> NpAction(c, b, compact = true, lyricsActive = true) }
        // Floating lyrics belong with the lyrics: switch them here too (unless the page already has that button).
        if (ui.npLayout.slotOf(NpButton.DESKTOP_LYRICS) == null) {
            val desktop = rememberDesktopLyricsToggle(c.viewModel)
            IconButton(onClick = desktop.toggle) {
                Icon(Icons.Rounded.Subtitles, stringResource(R.string.player_desktop_lyrics), tint = if (desktop.on) Color(0xFFFFC857) else Color.White.copy(alpha = 0.8f))
            }
        }
        NpSlotView(c, NpLayout.Slot.Title, lyricsActive = true)
        header?.more?.invoke()
    }
}

@Composable
internal fun LyricsLayout(c: NpCommon, top: @Composable () -> Unit) = Shell(top) {
    // Above the lyrics: lines scrolled past the top would otherwise cover its buttons for TalkBack.
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.zIndex(1f).padding(vertical = 8.dp)) {
        CoverImage(c.song.artwork, c.song.album ?: c.song.title, RoundedCornerShape(LocalSwanMetrics.current.listCoverRadius), Modifier.size(56.dp).clickable(onClick = c.onLyrics), keepPrevious = true)
        Spacer(Modifier.width(14.dp))
        SongSwap(c.song, c.skipDirection, Modifier.weight(1f), shift = 0.15f, enterScale = 1f, exitScale = 1f, contentAlignment = Alignment.CenterStart) { s ->
            Column(Modifier.fillMaxWidth()) {
                Text(s.title, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1, modifier = Modifier.basicMarquee(initialDelayMillis = 2_000))
                Text(
                    s.artist.ifBlank { stringResource(R.string.player_unknown_artist) },
                    style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // Floating lyrics belong with the lyrics: switch them here (unless the page already has that button).
        val layout by c.viewModel.ui.collectAsStateWithLifecycle()
        if (layout.npLayout.slotOf(NpButton.DESKTOP_LYRICS) == null) {
            val desktop = rememberDesktopLyricsToggle(c.viewModel)
            IconButton(onClick = desktop.toggle) {
                Icon(Icons.Rounded.Subtitles, stringResource(R.string.player_desktop_lyrics), tint = if (desktop.on) Color(0xFFFFC857) else Color.White.copy(alpha = 0.8f))
            }
        }
        NpSlotView(c, NpLayout.Slot.Title, lyricsActive = true)
    }
    LyricsView(c.viewModel, Modifier.weight(1f).fillMaxWidth(), onLongPressLine = c.onShareLine)
    NpSeek(c)
    NpControls(c)
    NpBottomRow(c, lyricsActive = true)
}
