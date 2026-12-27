package com.luchangcs.swan.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

val DefaultIndexAlphabet: List<String> = ('A'..'Z').map { it.toString() } + "#"

/**
 * Section information for a list whose items are grouped by index labels (pinyin initials, A–Z, #).
 *
 * @param labels index label of every item in the lazy list (headers included), in display order.
 */
@Stable
class IndexSections(val labels: List<String?>) {
    /** First item index of each label present in the list. */
    val starts: Map<String, Int> = buildMap {
        labels.forEachIndexed { i, label -> if (label != null && label !in this) put(label, i) }
    }

    fun labelAt(index: Int): String? =
        if (labels.isEmpty()) null else labels[index.coerceIn(0, labels.lastIndex)]

    /** Same list without letters: the thumb still scrolls, but shows no bubble (sorts that aren't by name). */
    fun withoutLabels(): IndexSections = IndexSections(List(labels.size) { null })

    /** Item to jump to for [label]; a missing label resolves to the next present label in [alphabet]. */
    fun targetFor(label: String, alphabet: List<String>): Int? {
        starts[label]?.let { return it }
        val from = alphabet.indexOf(label)
        if (from < 0) return null
        return alphabet.drop(from + 1).firstNotNullOfOrNull { starts[it] }
            ?: alphabet.take(from).asReversed().firstNotNullOfOrNull { starts[it] }
    }
}

enum class BubbleShape { TEARDROP, CIRCLE, SQUIRCLE }

/**
 * Overlay for a lazy list that provides:
 * - a draggable scroll thumb which shows the index label of the current position in a bubble, and
 * - an always-visible A–Z index bar (optional) that jumps to sections while touching / dragging.
 *
 * Place it in a `Box` on top of the list.
 */
@Composable
fun FastScroller(
    listState: LazyListState,
    sections: IndexSections,
    modifier: Modifier = Modifier,
    alphabet: List<String> = DefaultIndexAlphabet,
    showIndexBar: Boolean = true,
    bubbleShape: BubbleShape = BubbleShape.TEARDROP,
    bubbleBrush: Brush? = null,
    /** For screenshots / previews: keeps the bubble visible with this label. */
    forcedBubble: String? = null,
) {
    val scope = rememberCoroutineScope()
    val header = LocalCollapsingHeader.current
    val revealNavBar = LocalRevealNavBar.current
    fun jump(target: Int) {
        scope.launch { listState.scrollToItem(target) }
    }
    // Jumps don't scroll, so the collapsing title above the list is folded / unfolded to match by hand — once the finger
    // lifts: resizing the list mid-gesture would shift the letters under the finger.
    fun settle(target: Int?) {
        if (target == null) return
        if (target == 0) {
            header?.expand()
            revealNavBar()
        } else {
            header?.collapse()
        }
    }
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    var bubbleLabel by remember { mutableStateOf<String?>(null) }
    var bubbleY by remember { mutableFloatStateOf(0f) }
    var thumbDragging by remember { mutableStateOf(false) }
    var indexTouching by remember { mutableStateOf(false) }

    val currentLabel by remember(sections) {
        derivedStateOf { sections.labelAt(listState.firstVisibleItemIndex) }
    }
    val totalItems by remember { derivedStateOf { listState.layoutInfo.totalItemsCount } }
    val visibleItems by remember { derivedStateOf { listState.layoutInfo.visibleItemsInfo.size } }
    val scrollFraction by remember {
        derivedStateOf {
            val max = (totalItems - visibleItems).coerceAtLeast(1)
            (listState.firstVisibleItemIndex.toFloat() / max).coerceIn(0f, 1f)
        }
    }

    var thumbVisible by remember { mutableStateOf(false) }
    LaunchedEffect(listState.isScrollInProgress, thumbDragging, forcedBubble) {
        if (listState.isScrollInProgress || thumbDragging || forcedBubble != null) {
            thumbVisible = true
        } else {
            delay(1200)
            thumbVisible = false
        }
    }
    val thumbAlpha by animateFloatAsState(if (thumbVisible) 1f else 0f, tween(250), label = "thumbAlpha")

    fun announce(label: String?) {
        if (label != null && label != bubbleLabel) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        bubbleLabel = label
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val heightPx = with(density) { maxHeight.toPx() }
        val indexBarWidth = if (showIndexBar) 22.dp else 0.dp
        val thumbHeight = 44.dp
        val thumbHeightPx = with(density) { thumbHeight.toPx() }
        val bubbleSize = 72.dp
        val bubbleSizePx = with(density) { bubbleSize.toPx() }
        val thumbTop = (heightPx - thumbHeightPx) * scrollFraction
        val dragging = thumbDragging || forcedBubble != null

        if (totalItems > visibleItems && visibleItems > 0) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset { IntOffset(-indexBarWidth.roundToPx(), thumbTop.roundToInt()) }
                    .alpha(if (dragging) 1f else thumbAlpha)
                    .size(width = 28.dp, height = thumbHeight)
                    .pointerInput(sections, heightPx, totalItems) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            thumbDragging = true
                            var last: Int? = null
                            try {
                                var y = (heightPx - thumbHeightPx) * scrollFraction + down.position.y
                                down.consume()
                                do {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull() ?: break
                                    y += change.positionChange().y
                                    change.consume()
                                    val fraction = ((y - thumbHeightPx / 2) / (heightPx - thumbHeightPx)).coerceIn(0f, 1f)
                                    val target = (fraction * (totalItems - 1)).roundToInt()
                                    bubbleY = (heightPx - thumbHeightPx) * fraction + thumbHeightPx / 2
                                    announce(sections.labelAt(target))
                                    jump(target)
                                    last = target
                                } while (change.pressed)
                            } finally {
                                thumbDragging = false
                                bubbleLabel = null
                                settle(last)
                            }
                        }
                    },
                contentAlignment = Alignment.CenterEnd,
            ) {
                Box(
                    Modifier
                        .padding(end = 4.dp)
                        .size(width = if (dragging) 8.dp else 5.dp, height = thumbHeight)
                        .background(
                            if (dragging) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            RoundedCornerShape(50),
                        ),
                )
            }
        }

        if (showIndexBar) {
            IndexBar(
                alphabet = alphabet,
                present = sections.starts.keys,
                // While touching, the letter under the finger: a short last section (#) can't scroll to the top,
                // so the list position alone would never mark it.
                current = if (indexTouching) bubbleLabel ?: currentLabel else currentLabel,
                active = indexTouching,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(indexBarWidth)
                    .fillMaxHeight()
                    .pointerInput(sections, alphabet) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            indexTouching = true
                            var last: Int? = null
                            fun handle(y: Float) {
                                // Same geometry as IndexBar: letters of at most INDEX_SLOT each, centered in the bar.
                                val slot = minOf(INDEX_SLOT.toPx(), size.height.toFloat() / alphabet.size)
                                val top = (size.height - slot * alphabet.size) / 2
                                val i = ((y - top) / slot).toInt().coerceIn(0, alphabet.lastIndex)
                                val label = alphabet[i]
                                bubbleY = top + (i + 0.5f) * slot
                                if (label != bubbleLabel) {
                                    announce(label)
                                    sections.targetFor(label, alphabet)?.let { jump(it); last = it }
                                }
                            }
                            try {
                                handle(down.position.y)
                                down.consume()
                                do {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull() ?: break
                                    handle(change.position.y)
                                    change.consume()
                                } while (change.pressed)
                            } finally {
                                indexTouching = false
                                bubbleLabel = null
                                settle(last)
                            }
                        }
                    },
            )
        }

        val shownLabel = forcedBubble ?: bubbleLabel
        val shownY = if (forcedBubble != null) thumbTop + thumbHeightPx / 2 else bubbleY
        AnimatedVisibility(
            visible = shownLabel != null,
            enter = fadeIn(tween(90)) + scaleIn(initialScale = 0.6f),
            exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.8f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset {
                    IntOffset(
                        x = -(indexBarWidth + 40.dp).roundToPx(),
                        y = (shownY - bubbleSizePx / 2).coerceIn(0f, heightPx - bubbleSizePx).roundToInt(),
                    )
                },
        ) {
            LetterBubble(shownLabel.orEmpty(), bubbleShape, bubbleBrush, bubbleSize)
        }
    }
}

@Composable
private fun IndexBar(
    alphabet: List<String>,
    present: Set<String>,
    current: String?,
    active: Boolean,
    modifier: Modifier,
) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // Sized in dp, not scaled by the font size setting, and shrunk to fit short screens (landscape): every letter
        // must be visible and sit where the touch handling expects it.
        val slot = minOf(INDEX_SLOT, maxHeight / alphabet.size.coerceAtLeast(1))
        val density = androidx.compose.ui.platform.LocalDensity.current
        val fontSize = with(density) { (slot * 0.72f).toSp() }
        Column(
            Modifier
                .background(
                    if (active) MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f) else Color.Transparent,
                    RoundedCornerShape(50),
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            alphabet.forEach { label ->
                val isCurrent = label == current
                Text(
                    text = label,
                    fontSize = fontSize,
                    lineHeight = with(density) { slot.toSp() },
                    fontWeight = if (isCurrent) FontWeight.Black else FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    color = when {
                        isCurrent -> MaterialTheme.colorScheme.primary
                        label in present -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                    },
                    modifier = Modifier.width(20.dp).height(slot),
                )
            }
        }
    }
}

@Composable
private fun LetterBubble(label: String, shape: BubbleShape, brush: Brush?, size: Dp) {
    val composeShape: Shape = when (shape) {
        // A rounded "pin" whose point faces the scrollbar after rotating by -45°.
        BubbleShape.TEARDROP -> RoundedCornerShape(topStartPercent = 50, topEndPercent = 50, bottomEndPercent = 6, bottomStartPercent = 50)
        BubbleShape.CIRCLE -> CircleShape
        BubbleShape.SQUIRCLE -> RoundedCornerShape(32)
    }
    val rotation = if (shape == BubbleShape.TEARDROP) -45f else 0f
    val fill = brush ?: Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primary))
    Box(
        Modifier
            .size(size)
            .rotate(rotation)
            .shadow(10.dp, composeShape)
            .clip(composeShape)
            .background(fill),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 34.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.rotate(-rotation),
        )
    }
}

/** Height of one letter in the A–Z index bar (when there is room). */
private val INDEX_SLOT = 14.5.dp
