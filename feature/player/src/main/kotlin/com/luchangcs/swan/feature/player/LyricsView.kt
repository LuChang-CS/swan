package com.luchangcs.swan.feature.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luchangcs.swan.core.data.settings.LyricsAlign
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.math.abs

/**
 * Apple Music style scrolling lyrics: the active line is large and bright, others dim and slightly blurred (sharp while
 * the user scrolls through them).
 */
@Composable
fun LyricsView(viewModel: PlayerViewModel, modifier: Modifier = Modifier, onLongPressLine: (Int) -> Unit = {}) {
    val lyricsState by viewModel.lyrics.collectAsStateWithLifecycle()
    when (val l = lyricsState) {
        LyricsState.Loading -> Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator(color = LocalNpInk.current) }
        LyricsState.None -> Box(modifier.padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.player_no_lyrics), color = LocalNpInk.current, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.player_no_lyrics_hint), color = LocalNpInk.current.copy(alpha = 0.6f), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            }
        }
        is LyricsState.Ready -> SyncedLyrics(viewModel, l, modifier, onLongPressLine)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SyncedLyrics(viewModel: PlayerViewModel, state: LyricsState.Ready, modifier: Modifier, onLongPressLine: (Int) -> Unit) {
    val position by viewModel.collectPosition()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val size = ui.lyricsSize.sp
    val align = rememberLyricsAlign(ui.lyricsAlign)
    val lyrics = state.lyrics
    val current = if (lyrics.synced) lyrics.indexAt(position) else -1
    // In a long instrumental break (the line's end is marked well before the next line) nothing is lit.
    val inBreak = lyrics.lines.getOrNull(current)?.let { l ->
        val end = l.endMs
        val next = lyrics.lines.getOrNull(current + 1)?.startMs
        end != null && next != null && next - end >= BREAK_MS && position >= end
    } == true
    val player by viewModel.state.collectAsStateWithLifecycle()
    // The line being sung lights up character by character: follow the clock every frame between the 200 ms position
    // updates.
    val lit = ui.lyricsWordByWord && lyrics.synced && lyrics.lines.getOrNull(current)?.text?.isNotBlank() == true
    val wordPosition = smoothPosition(position, lit && player.isPlaying && !inBreak, player.speed)
    val sung = remember(lyrics) { lyrics.sungRange() }
    val listState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    // Scrolling through the lyrics by hand: every line becomes sharp and readable, and the list stays where the user
    // put it until a few seconds after the scroll ends, then returns to the current line.
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    var browsing by remember { mutableStateOf(false) }
    LaunchedEffect(dragged) {
        if (dragged) {
            browsing = true
        } else if (browsing) {
            snapshotFlow { listState.isScrollInProgress }.first { !it }
            delay(BROWSE_HOLD_MS)
            browsing = false
        }
    }
    LaunchedEffect(current, lyrics, browsing) {
        if (current >= 0 && !browsing) listState.animateScrollToItem((current - 1).coerceAtLeast(0), scrollOffset = -80)
    }
    LazyColumn(
        state = listState,
        // Lines fade out at the top and bottom edges instead of being cut off there.
        modifier = modifier
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                val fade = 28.dp.toPx() / this.size.height
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Transparent, fade to Color.Black, (1f - fade * 1.5f) to Color.Black, 1f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            },
        contentPadding = PaddingValues(top = 24.dp, bottom = 240.dp),
        verticalArrangement = Arrangement.spacedBy((size * 0.6f).dp),
    ) {
        itemsIndexed(lyrics.lines, key = { i, l -> "$i-${l.startMs}" }) { i, line ->
            if (i !in sung || line.isSpeaker) {
                // Credits ("作词：…", "Composer: …") and "who sings next" markers ("女：") are shown quietly and never
                // become the highlighted line.
                Text(
                    line.text,
                    fontSize = (size * 0.6f).sp,
                    lineHeight = (size * 0.85f).sp,
                    fontWeight = FontWeight.Medium,
                    color = LocalNpInk.current.copy(alpha = 0.45f),
                    textAlign = align.text,
                    modifier = Modifier.fillMaxWidth().combinedClickable(
                        onClick = { viewModel.seekTo(line.startMs) },
                        onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongPressLine(i) },
                    ),
                )
                return@itemsIndexed
            }
            val active = i == current && !inBreak
            val distance = if (current < 0) 0 else abs(i - current)
            val scale by animateFloatAsState(if (active) 1f else 0.94f, tween(300), label = "lineScale")
            Column(
                Modifier
                    .fillMaxWidth()
                    // Lines shrink towards the side they are aligned to, so their edge stays in line with the current one.
                    .graphicsLayer { scaleX = scale; scaleY = scale; transformOrigin = align.origin }
                    // A light blur that grows with the distance from the current line, so it stays readable.
                    .then(if (lyrics.synced && !active && distance > 0 && !browsing) Modifier.blur((distance.coerceAtMost(3) * 0.4f).dp) else Modifier)
                    .combinedClickable(
                        onClick = { if (lyrics.synced) viewModel.seekTo(line.startMs) },
                        onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongPressLine(i) },
                    ),
                horizontalAlignment = align.horizontal,
            ) {
                Text(
                    text = if (active && lit) karaoke(line.text, lyrics.sungFraction(i, wordPosition.value), LocalNpInk.current) else AnnotatedString(line.text),
                    fontSize = size.sp,
                    lineHeight = (size * 1.32f).sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (active || !lyrics.synced) LocalNpInk.current else LocalNpInk.current.copy(alpha = if (browsing) 0.7f else 0.4f),
                    textAlign = align.text,
                )
                line.translation?.let {
                    Text(
                        it, fontSize = (size * 0.66f).sp, lineHeight = (size * 0.92f).sp, color = LocalNpInk.current.copy(alpha = if (active) 0.8f else 0.3f),
                        textAlign = align.text, modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

/**
 * The line being sung, on one line under the title (on the layouts other than the lyrics one). It moves up as the
 * next line starts, lights word-timed lines word by word, and opens the full lyrics when tapped. It keeps its space
 * when there's nothing to sing (no or unsynced lyrics, an intro or a break), so the page doesn't shift between songs.
 */
@Composable
internal fun NpLyricLine(c: NpCommon) {
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    if (!ui.npLyricLine) return
    val lyricsState by c.viewModel.lyrics.collectAsStateWithLifecycle()
    // Credits and "who sings next" markers never take the line.
    val lyrics = remember(lyricsState) { (lyricsState as? LyricsState.Ready)?.lyrics?.takeIf { it.synced }?.withoutCredits() }
    val position by c.viewModel.collectPosition()
    val index = lyrics?.indexAt(position) ?: -1
    val line = lyrics?.lines?.getOrNull(index)?.takeIf { l ->
        val end = l.endMs
        val next = lyrics.lines.getOrNull(index + 1)?.startMs
        l.text.isNotBlank() && !(end != null && next != null && next - end >= BREAK_MS && position >= end)
    }
    val player by c.viewModel.state.collectAsStateWithLifecycle()
    val wordPosition = smoothPosition(position, ui.lyricsWordByWord && line != null && player.isPlaying, player.speed)
    // Lined up like the lyrics page.
    val align = rememberLyricsAlign(ui.lyricsAlign)
    Box(
        Modifier.fillMaxWidth().padding(top = 8.dp).height(26.dp).clip(RoundedCornerShape(6.dp))
            .combinedClickable(enabled = !c.editing, onClick = c.onLyrics, onLongClick = { c.onCustomize(NpSection.LYRICS) }),
        contentAlignment = align.box,
    ) {
        AnimatedContent(
            targetState = Triple(songKey(c.song), index, line),
            contentAlignment = align.box,
            transitionSpec = {
                (slideInVertically(tween(LINE_MS)) { it } + fadeIn(tween(LINE_MS))) togetherWith
                    (slideOutVertically(tween(LINE_MS)) { -it } + fadeOut(tween(LINE_MS / 2)))
            },
            label = "lyricLine",
        ) { (_, i, l) ->
            if (l != null) {
                BasicText(
                    // The line on its way out after a song change isn't in the new lyrics: it's shown as it was, lit.
                    if (ui.lyricsWordByWord && lyrics != null && lyrics.lines.getOrNull(i) === l) karaoke(l.text, lyrics.sungFraction(i, wordPosition.value), LocalNpInk.current)
                    else AnnotatedString(l.text),
                    style = TextStyle(color = LocalNpInk.current.copy(alpha = 0.92f), fontWeight = FontWeight.SemiBold, textAlign = align.text),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // Long lines shrink a little before they are cut short.
                    autoSize = TextAutoSize.StepBased(minFontSize = 13.sp, maxFontSize = 16.sp, stepSize = 0.5.sp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * A few lines of the lyrics around the one being sung, for the wide layout without the full lyrics: the line before
 * (dim), the line being sung (bright, word by word) and the next one (dim), as many as fit in its height, aligned as
 * the lyrics are. They move up as the song goes on; tapping them opens the full lyrics. Nothing shows without synced
 * lyrics, or with the line being sung turned off.
 */
@Composable
internal fun NpLyricLines(c: NpCommon, modifier: Modifier = Modifier) {
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    val lyricsState by c.viewModel.lyrics.collectAsStateWithLifecycle()
    val lyrics = remember(lyricsState) { (lyricsState as? LyricsState.Ready)?.lyrics?.takeIf { it.synced }?.withoutCredits() }
    BoxWithConstraints(modifier) {
        // As many lines as fit with some room left above them (a third line squeezed in ran into the names).
        val count = ((maxHeight - LINES_MIN_TOP) / LINES_ROW).toInt().coerceAtMost(3)
        // The room left is shared so the lines look as far from the names above as from the seek bar below, whose
        // line is well inside its own top: only what's left beyond that goes under the lines.
        val below = ((maxHeight - LINES_ROW * count - LINES_SEEK_INSET) / 2).coerceAtLeast(0.dp)
        if (!ui.npLyricLine || lyrics == null || lyrics.lines.isEmpty() || count < 1) return@BoxWithConstraints
        val position by c.viewModel.collectPosition()
        val index = lyrics.indexAt(position)
        val inBreak = lyrics.lines.getOrNull(index)?.let { l ->
            val end = l.endMs
            val next = lyrics.lines.getOrNull(index + 1)?.startMs
            end != null && next != null && next - end >= BREAK_MS && position >= end
        } == true
        val player by c.viewModel.state.collectAsStateWithLifecycle()
        val lit = ui.lyricsWordByWord && lyrics.lines.getOrNull(index)?.text?.isNotBlank() == true
        val wordPosition = smoothPosition(position, lit && player.isPlaying && !inBreak, player.speed)
        val align = rememberLyricsAlign(ui.lyricsAlign)
        // With the line before the one being sung on top, that line fades out upwards, as lines do at the edge of the
        // lyrics page: it reads as lyrics on their way out, not as one more line of the names above it.
        val fadeTop = count >= 3
        AnimatedContent(
            targetState = songKey(c.song) to index,
            modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(bottom = below).clip(RoundedCornerShape(8.dp))
                .then(
                    if (!fadeTop) {
                        Modifier
                    } else {
                        Modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
                            drawContent()
                            val row = LINES_ROW.toPx() / size.height
                            drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.15f), row * 0.9f to Color.Black), blendMode = BlendMode.DstIn)
                        }
                    },
                )
                .combinedClickable(enabled = !c.editing, onClick = c.onLyrics, onLongClick = { c.onCustomize(NpSection.LYRICS) }),
            transitionSpec = {
                (slideInVertically(tween(LINE_MS)) { it / count } + fadeIn(tween(LINE_MS))) togetherWith
                    (slideOutVertically(tween(LINE_MS)) { -it / count } + fadeOut(tween(LINE_MS / 2)))
            },
            label = "lyricLines",
        ) { (_, i) ->
            // With three lines the one being sung is in the middle; with fewer, the coming line matters more.
            val first = if (count >= 3) i - 1 else i
            Column(Modifier.fillMaxWidth()) {
                for (k in 0 until count) {
                    val at = first + k
                    val line = lyrics.lines.getOrNull(at)
                    val active = at == i && !inBreak
                    Box(Modifier.fillMaxWidth().height(LINES_ROW), contentAlignment = align.box) {
                        if (line != null && line.text.isNotBlank()) {
                            BasicText(
                                if (active && lit) karaoke(line.text, lyrics.sungFraction(at, wordPosition.value), LocalNpInk.current) else AnnotatedString(line.text),
                                style = TextStyle(
                                    color = LocalNpInk.current.copy(alpha = if (active) 0.95f else 0.45f),
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = if (active) 18.sp else 15.sp,
                                    textAlign = align.text,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                autoSize = if (active) TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 18.sp, stepSize = 0.5.sp) else null,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The height of one line in [NpLyricLines]. */
private val LINES_ROW = 34.dp

/** The least room above the lines of [NpLyricLines]. */
private val LINES_MIN_TOP = 12.dp

/** How much further the seek bar's line is below the lines than the names are above them, with no room around. */
private val LINES_SEEK_INSET = 34.dp

/**
 * [position] advanced every frame while [running], so per-word highlighting moves smoothly. Read it only where the
 * highlighted line is drawn: whatever reads it recomposes every frame.
 */
@Composable
private fun smoothPosition(position: Long, running: Boolean, speed: Float): State<Long> {
    val value = remember { mutableLongStateOf(position) }
    LaunchedEffect(position, running) {
        // Don't step back when a tick lands slightly behind the extrapolated value.
        val base = if (running && value.longValue - position in 0..250) value.longValue else position
        value.longValue = base
        if (!running) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (true) withFrameMillis { t -> value.longValue = base + ((t - start) * speed).toLong() }
    }
    return value
}

/**
 * [text] sung as far as [fraction] of its characters: those bright, the rest dim, and the character being sung
 * brightening in between.
 */
private fun karaoke(text: String, fraction: Float, ink: Color): AnnotatedString = buildAnnotatedString {
    val chars = fraction.coerceIn(0f, 1f) * text.length
    val cut = chars.toInt().coerceIn(0, text.length)
    withStyle(SpanStyle(color = ink)) { append(text, 0, cut) }
    if (cut < text.length) {
        withStyle(SpanStyle(color = ink.copy(alpha = UNSUNG_ALPHA + (1f - UNSUNG_ALPHA) * (chars - cut)))) { append(text[cut]) }
        withStyle(SpanStyle(color = ink.copy(alpha = UNSUNG_ALPHA))) { append(text, cut + 1, text.length) }
    }
}

private const val UNSUNG_ALPHA = 0.4f
private const val BROWSE_HOLD_MS = 3_000L
/** The single lyric line moving on to the next. */
private const val LINE_MS = 320
/** A gap this long between a line's end and the next line is a break, not just a pause between lines. */
private const val BREAK_MS = 3_000L

/** [LyricsAlign] as text alignment, column alignment and the point lines scale around. */
internal class LyricsAlignment(val text: TextAlign, val horizontal: Alignment.Horizontal, val box: Alignment, val origin: TransformOrigin)

@Composable
internal fun rememberLyricsAlign(align: LyricsAlign): LyricsAlignment {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return remember(align, rtl) {
        val startX = if (rtl) 1f else 0f
        when (align) {
            LyricsAlign.START -> LyricsAlignment(TextAlign.Start, Alignment.Start, Alignment.CenterStart, TransformOrigin(startX, 0.5f))
            LyricsAlign.CENTER -> LyricsAlignment(TextAlign.Center, Alignment.CenterHorizontally, Alignment.Center, TransformOrigin(0.5f, 0.5f))
            LyricsAlign.END -> LyricsAlignment(TextAlign.End, Alignment.End, Alignment.CenterEnd, TransformOrigin(1f - startX, 0.5f))
        }
    }
}
