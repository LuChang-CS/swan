package com.luchangcs.swan.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import com.luchangcs.swan.core.designsystem.theme.Motion
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.basicMarquee
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.Dp
import androidx.compose.material.icons.rounded.Add
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.data.settings.NpLayout
import com.luchangcs.swan.core.data.settings.QualityField
import com.luchangcs.swan.core.data.settings.MAX_NP_BUTTONS
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luchangcs.swan.core.data.settings.NowPlayingStyle
import com.luchangcs.swan.core.data.settings.NpBackground
import com.luchangcs.swan.core.data.settings.NpButton
import com.luchangcs.swan.core.data.settings.VisualizerStyle
import com.luchangcs.swan.core.designsystem.component.FlowBackground
import com.luchangcs.swan.core.designsystem.component.NebulaShader
import com.luchangcs.swan.core.designsystem.component.Oscilloscope
import com.luchangcs.swan.core.designsystem.component.ParticleField
import com.luchangcs.swan.core.designsystem.component.ReflectedBars
import com.luchangcs.swan.core.designsystem.component.shadersSupported
import com.luchangcs.swan.core.designsystem.component.CoverImage
import com.luchangcs.swan.core.designsystem.component.LocalCoverColors
import com.luchangcs.swan.core.designsystem.component.RingSpectrum
import com.luchangcs.swan.core.designsystem.component.SpectrumBars
import com.luchangcs.swan.core.designsystem.component.SeekStyle
import com.luchangcs.swan.core.designsystem.component.StyledSeekBar
import com.luchangcs.swan.core.designsystem.component.formatDuration
import com.luchangcs.swan.core.designsystem.component.withMaxLuminance
import com.luchangcs.swan.core.designsystem.component.BloomPetals
import com.luchangcs.swan.core.designsystem.component.FlameBars
import com.luchangcs.swan.core.designsystem.component.KaleidoStrands
import com.luchangcs.swan.core.designsystem.component.MistWaves
import com.luchangcs.swan.core.designsystem.component.AuroraWaves
import com.luchangcs.swan.core.designsystem.component.RippleRings
import com.luchangcs.swan.core.designsystem.component.LedMatrix
import com.luchangcs.swan.core.designsystem.component.qualityLabel
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.artwork
import com.luchangcs.swan.core.playback.RepeatMode

private enum class Sheet { NONE, QUEUE, SLEEP, SPEED, INFO, LYRICS_OFFSET, ADD_TO_PLAYLIST, LYRICS_EDITOR, LOOK, SHARE, CUSTOMIZE, QUALITY }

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
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var shareLine by rememberSaveable { mutableStateOf(-1) }
    // Layout editing: slots get dashed frames; tapping one picks its button.
    var editing by rememberSaveable { mutableStateOf(false) }
    var pickSlot by remember { mutableStateOf<NpLayout.Slot?>(null) }
    val style = ui.nowPlayingStyle
    // The neighbours' covers are decoded in advance, so skipping shows the new cover with the new title.
    val neighbours = remember(state.currentIndex, state.queue) {
        listOf(state.currentIndex + 1, state.currentIndex - 1).mapNotNull { state.queue.getOrNull(it)?.song?.takeIf { s -> s.hasArt }?.artwork }
    }
    com.luchangcs.swan.core.designsystem.component.PrefetchCovers(
        neighbours,
        when (style) {
            NowPlayingStyle.VISUALIZER -> listOf(800, 600)
            NowPlayingStyle.VINYL -> listOf(800)
            else -> listOf(1080)
        } + if (ui.npBackground == NpBackground.BLUR) listOf(200) else emptyList(),
    )
    // Back leaves the inline lyrics view before collapsing the player.
    androidx.compose.runtime.key(backOrder) {
        BackHandler(enabled = !covered && showLyrics && style != NowPlayingStyle.LYRICS) { showLyrics = false }
        BackHandler(enabled = !covered && editing) { editing = false }
    }
    val ab by viewModel.abRepeat.collectAsStateWithLifecycle()
    val colors = LocalCoverColors.current
    val base = colors?.darkDeep ?: Color(0xFF1B1B21)
    // PCM analysis runs only while something on screen reacts to the music (not while a page covers Now Playing).
    val analyze = !covered && (style == NowPlayingStyle.VISUALIZER || (ui.npBackground == NpBackground.FLOW && style != NowPlayingStyle.FULLBLEED))
    DisposableEffect(analyze) {
        if (analyze) viewModel.startVisualizer()
        onDispose { if (analyze) viewModel.stopVisualizer() }
    }

    // Swiping down drags the whole page with the finger; let go past a fifth of the screen (or flick) to close it,
    // otherwise it springs back.
    val dragY = remember { androidx.compose.animation.core.Animatable(0f) }
    val dragScope = androidx.compose.runtime.rememberCoroutineScope()
    Box(
        Modifier.fillMaxSize()
            // Gesture before the offset, so the finger is measured on the screen, not on the moving page.
            .pointerInput(Unit) {
                val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                detectVerticalDragGestures(
                    onDragStart = { tracker.resetTracking() },
                    onDragEnd = {
                        val velocity = tracker.calculateVelocity().y
                        if (dragY.value > size.height * 0.2f || (velocity > 1600f && dragY.value > 0f)) onCollapse()
                        else dragScope.launch { dragY.animateTo(0f, androidx.compose.animation.core.spring(stiffness = 500f)) }
                    },
                    onDragCancel = { dragScope.launch { dragY.animateTo(0f) } },
                ) { change, dy ->
                    tracker.addPosition(change.uptimeMillis, change.position)
                    change.consume()
                    dragScope.launch { dragY.snapTo((dragY.value + dy).coerceAtLeast(0f)) }
                }
            }
            .graphicsLayer {
                translationY = dragY.value
                if (dragY.value > 0f) {
                    shape = RoundedCornerShape(28.dp)
                    clip = true
                }
            }
            .background(base),
    ) {
        if (style != NowPlayingStyle.FULLBLEED) {
            when (ui.npBackground) {
                NpBackground.FLOW -> {
                    val bass by viewModel.bass.collectAsStateWithLifecycle()
                    FlowBackground(colors, bass, Modifier.fillMaxSize(), playing = state.isPlaying)
                }
                NpBackground.BLUR -> {
                    // Little blur needs a sharper picture underneath, or the pixels show.
                    val blur = ui.npBlurDp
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
                    // The cover's main color (not its darkest tone), blending into the next song's.
                    val solid = androidx.compose.animation.animateColorAsState(colors?.dominant?.withMaxLuminance(0.26f) ?: base, tween(Motion.COLOR_BLEND_MS), label = "solidBg")
                    Box(
                        Modifier.fillMaxSize().drawBehind {
                            drawRect(Brush.verticalGradient(listOf(lerp(solid.value, Color.White, 0.06f), lerp(solid.value, Color.Black, 0.35f))))
                        },
                    )
                }
            }
        }
        val topBar: @Composable () -> Unit = {
          if (editing) {
            NpEditBar(onReset = { viewModel.updateUi { it.copy(npLayout = NpLayout()) } }, onDone = { editing = false })
          } else {
            NpTopBar(
                viewModel = viewModel,
                onQueue = { sheet = Sheet.QUEUE },
                onSleep = { sheet = Sheet.SLEEP },
                album = song.album?.takeIf { it.isNotBlank() },
                queuePosition = state.queue.size.takeIf { it > 1 }?.let { "${state.currentIndex + 1} / $it" },
                onCollapse = onCollapse,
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
                onAbClear = viewModel::clearAbRepeat,
                onAlbum = song.albumId?.let { id -> { onOpenAlbum(id) } },
                onArtist = song.artist.takeIf { it.isNotBlank() }?.let { a -> { onOpenArtist(a.substringBefore(" / ")) } },
            )
          }
        }
        val common = NpCommon(
            viewModel = viewModel,
            song = song,
            onQueue = { sheet = Sheet.QUEUE },
            onSleep = { sheet = Sheet.SLEEP },
            onLyrics = { showLyrics = !showLyrics },
            onShareLine = { i -> shareLine = i; sheet = Sheet.SHARE },
            onSheet = { s -> if (s == Sheet.SHARE) shareLine = -1; sheet = s },
            onAudioEffects = onOpenAudioEffects,
            onCustomize = { sheet = Sheet.CUSTOMIZE },
            editing = editing,
            onEditSlot = { pickSlot = it },
            onEditLayout = { sheet = Sheet.NONE; editing = true },
            onOpenSettings = onOpenSettings,
            onOpenArtist = onOpenArtist,
        )
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            // Landscape phones, tablets and unfolded foldables get a two-pane player.
            if (maxWidth > maxHeight && maxWidth >= 560.dp) {
                WideLayout(common, topBar, style, showLyrics || style == NowPlayingStyle.LYRICS || maxWidth >= 1000.dp)
            } else {
                // Tall tablets: keep the phone layout but don't stretch it edge to edge.
                Box(Modifier.widthIn(max = 600.dp).fillMaxHeight()) {
                    when {
                        showLyrics && style != NowPlayingStyle.LYRICS -> LyricsLayout(common, topBar)
                        style == NowPlayingStyle.CARD -> CardLayout(common, topBar)
                        style == NowPlayingStyle.VINYL -> VinylLayout(common, topBar)
                        style == NowPlayingStyle.FULLBLEED -> FullBleedLayout(common, topBar, base)
                        style == NowPlayingStyle.VISUALIZER -> VisualizerLayout(common, topBar)
                        else -> LyricsLayout(common, topBar)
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
            com.luchangcs.swan.core.designsystem.component.SongInfoSheet(song, stats, lists, onDismiss = { sheet = Sheet.NONE })
        }
        Sheet.LYRICS_OFFSET -> LyricsOffsetSheet(viewModel, onDismiss = { sheet = Sheet.NONE })
        Sheet.LYRICS_EDITOR -> LyricsEditorDialog(viewModel, onDismiss = { sheet = Sheet.NONE })
        Sheet.LOOK -> LookSheet(viewModel, onDismiss = { sheet = Sheet.NONE }, onCustomize = { sheet = Sheet.CUSTOMIZE })
        Sheet.QUALITY -> QualitySheet(viewModel, song, onDismiss = { sheet = Sheet.NONE })
        Sheet.CUSTOMIZE -> NpCustomizeSheet(viewModel, onDismiss = { sheet = Sheet.NONE }, onEditLayout = { sheet = Sheet.NONE; editing = true })
        Sheet.SHARE -> {
            val lyricsState by viewModel.lyrics.collectAsStateWithLifecycle()
            val position by viewModel.position.collectAsStateWithLifecycle()
            val ready = lyricsState as? LyricsState.Ready
            val lines = remember(ready) { ready?.lyrics?.lines?.map { com.luchangcs.swan.core.designsystem.component.ShareLine(it.text, it.translation) } }
            val initial = remember(ready) {
                when {
                    shareLine >= 0 -> setOf(shareLine)
                    ready?.lyrics?.synced == true -> ready.lyrics.indexAt(position).takeIf { it >= 0 }?.let { setOf(it) }.orEmpty()
                    else -> emptySet()
                }
            }
            com.luchangcs.swan.core.designsystem.component.SongShareSheet(song, lines, initial, onDismiss = { sheet = Sheet.NONE })
        }
        Sheet.ADD_TO_PLAYLIST -> {
            val context = androidx.compose.ui.platform.LocalContext.current
            val playlists by viewModel.playlists.collectAsStateWithLifecycle()
            val containing by remember(song.id) { viewModel.playlistsContaining(song.id) }.collectAsStateWithLifecycle(emptySet())
            com.luchangcs.swan.core.designsystem.component.AddToPlaylistSheet(
                playlists = playlists,
                containing = containing,
                onPick = { p ->
                    viewModel.addCurrentToPlaylist(p.id) { added ->
                        val res = com.luchangcs.swan.core.designsystem.R.string.ds_already_in
                        val msg = if (added == 0) context.getString(res, p.name) else context.getString(com.luchangcs.swan.core.designsystem.R.string.ds_added_to, added, p.name)
                        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                onCreate = { name ->
                    viewModel.createPlaylistWithCurrent(name) {
                        android.widget.Toast.makeText(context, context.getString(com.luchangcs.swan.core.designsystem.R.string.ds_added_to, 1, name), android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                onDismiss = { sheet = Sheet.NONE },
            )
        }
        Sheet.NONE -> Unit
    }
    pickSlot?.let { slot -> NpSlotPicker(viewModel, slot, onDismiss = { pickSlot = null }) }
}

private class NpCommon(
    val viewModel: PlayerViewModel,
    val song: Song,
    val onQueue: () -> Unit,
    val onSleep: () -> Unit,
    val onLyrics: () -> Unit,
    val onShareLine: (Int) -> Unit,
    val onSheet: (Sheet) -> Unit,
    val onAudioEffects: () -> Unit,
    /** Long-press on most elements: choose what Now Playing shows. */
    val onCustomize: () -> Unit,
    val editing: Boolean,
    val onEditSlot: (NpLayout.Slot) -> Unit,
    /** Long-press on a button: edit the button layout. */
    val onEditLayout: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenArtist: (String) -> Unit = {},
)

/** Top bar while the button layout is edited. */
@Composable
private fun NpEditBar(onReset: () -> Unit, onDone: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.np_edit_layout), style = MaterialTheme.typography.titleMedium, color = Color.White,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
            androidx.compose.material3.TextButton(onClick = onReset) { Text(stringResource(R.string.np_customize_reset), color = Color.White) }
            androidx.compose.material3.FilledTonalButton(onClick = onDone) { Text(stringResource(R.string.np_edit_done)) }
        }
        Text(
            stringResource(R.string.np_edit_hint), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f),
            modifier = Modifier.padding(start = 8.dp, top = 2.dp),
        )
    }
}

/** A button slot: its button, or (while editing) a dashed frame that picks one. */
@Composable
private fun NpSlotView(c: NpCommon, slot: NpLayout.Slot, iconSize: Dp = 24.dp, keepSpace: Boolean = false, lyricsActive: Boolean = false) {
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    val button = ui.npLayout[slot]
    when {
        c.editing -> EditFrame(onClick = { c.onEditSlot(slot) }) {
            if (button != null) NpAction(c, button, compact = true, iconSize = iconSize, lyricsActive = lyricsActive) else EmptySlot()
        }
        button != null -> NpAction(c, button, compact = true, iconSize = iconSize, lyricsActive = lyricsActive)
        keepSpace -> Spacer(Modifier.size(48.dp))
    }
}

@Composable
private fun EmptySlot() {
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Add, stringResource(R.string.np_slot_add), tint = Color.White.copy(alpha = 0.75f))
    }
}

/** Dashed frame for a slot in edit mode; it takes the taps so the button inside doesn't act. */
@Composable
private fun EditFrame(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.08f)).drawBehind {
            val w = 1.5.dp.toPx()
            drawRoundRect(
                Color.White.copy(alpha = 0.7f),
                topLeft = Offset(w / 2, w / 2),
                size = Size(size.width - w, size.height - w),
                cornerRadius = CornerRadius(14.dp.toPx()),
                style = Stroke(width = w, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
            )
        }.padding(2.dp),
        contentAlignment = Alignment.Center,
    ) {
        content()
        Box(Modifier.matchParentSize().clickable(onClick = onClick))
    }
}

/** One Now Playing action. [compact] shows the output device as an icon instead of a labelled pill. */
@Composable
private fun NpAction(c: NpCommon, b: NpButton, compact: Boolean, modifier: Modifier = Modifier, iconSize: Dp = 24.dp, lyricsActive: Boolean = false) {
    val sleep by c.viewModel.sleepTimer.collectAsStateWithLifecycle()
    val state by c.viewModel.state.collectAsStateWithLifecycle()
    val ab by c.viewModel.abRepeat.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val dim = Color.White.copy(alpha = 0.8f)
    val on = Color(0xFFFFC857)
    val long = c.onEditLayout

    @Composable
    fun button(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color, onClick: () -> Unit) =
        NpIconButton(onClick = onClick, onLongClick = long, modifier = modifier) { Icon(icon, label, tint = tint, modifier = Modifier.size(iconSize)) }

    when (b) {
        NpButton.LYRICS -> button(com.luchangcs.swan.core.designsystem.component.SwanIcons.Lyrics, stringResource(R.string.player_lyrics), if (lyricsActive) Color.White else dim, c.onLyrics)
        // An icon like the other buttons (headphones, Bluetooth, USB or speaker); the name can go in the audio info line.
        NpButton.DEVICE -> {
            val device = rememberOutputDevice()
            button(device.icon, stringResource(R.string.np_btn_output) + " · " + device.name, dim) { showOutputSwitcher(context) }
        }
        NpButton.SLEEP -> button(Icons.Rounded.Timer, stringResource(R.string.player_sleep_timer), if (sleep != null) on else dim, c.onSleep)
        NpButton.QUEUE -> button(Icons.AutoMirrored.Rounded.QueueMusic, stringResource(R.string.player_queue), dim, c.onQueue)
        NpButton.SPEED -> button(Icons.Rounded.Speed, stringResource(R.string.player_speed), if (state.speed != 1f) on else dim) { c.onSheet(Sheet.SPEED) }
        NpButton.EQUALIZER -> button(Icons.Rounded.Equalizer, stringResource(R.string.player_audio_effects), dim, c.onAudioEffects)
        NpButton.SHARE -> button(Icons.Rounded.Share, stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_share), dim) { c.onSheet(Sheet.SHARE) }
        NpButton.AB_REPEAT -> NpIconButton(onClick = c.viewModel::cycleAbRepeat, onLongClick = long, modifier = modifier) {
            Text(
                if (ab == null) "A-B" else if (ab?.endMs == null) "A…" else "A-B",
                style = MaterialTheme.typography.labelLarge, color = if (ab != null) on else dim,
            )
        }
        NpButton.ADD_TO_PLAYLIST -> button(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_add_to_playlist), dim) {
            c.onSheet(Sheet.ADD_TO_PLAYLIST)
        }
        NpButton.INFO -> button(Icons.Rounded.Info, stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_song_info), dim) { c.onSheet(Sheet.INFO) }
        NpButton.FAVORITE -> {
            val fav by c.viewModel.isFavorite.collectAsStateWithLifecycle()
            // A file opened from outside the library can't be a favorite.
            val tint = when {
                c.song.id <= 0 -> Color.White.copy(alpha = 0.3f)
                fav -> Color(0xFFFF5C8A)
                else -> Color.White
            }
            button(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, stringResource(R.string.player_favorite), tint, c.viewModel::toggleFavorite)
        }
        NpButton.SHUFFLE -> button(Icons.Rounded.Shuffle, stringResource(if (state.shuffled) R.string.player_a11y_shuffle_on else R.string.player_a11y_shuffle_off), if (state.shuffled) Color.White else Color.White.copy(alpha = 0.45f), c.viewModel::toggleShuffle)
        NpButton.REPEAT -> button(
            if (state.repeat == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            stringResource(
                when (state.repeat) {
                    RepeatMode.OFF -> R.string.player_a11y_repeat_off
                    RepeatMode.ALL -> R.string.player_a11y_repeat_all
                    RepeatMode.ONE -> R.string.player_a11y_repeat_one
                },
            ),
            if (state.repeat == RepeatMode.OFF) Color.White.copy(alpha = 0.45f) else Color.White,
            c.viewModel::cycleRepeat,
        )
        NpButton.LOOK -> button(Icons.Rounded.Palette, stringResource(R.string.player_look), dim) { c.onSheet(Sheet.LOOK) }
        NpButton.SETTINGS -> button(Icons.Rounded.Settings, stringResource(R.string.np_btn_settings), dim, c.onOpenSettings)
        NpButton.DESKTOP_LYRICS -> {
            val desktop = rememberDesktopLyricsToggle(c.viewModel)
            button(Icons.Rounded.Subtitles, stringResource(R.string.player_desktop_lyrics), if (desktop.on) on else dim, desktop.toggle)
        }
        NpButton.SPACE -> if (c.editing) {
            Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.np_btn_space_short), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.6f))
            }
        } else {
            Spacer(modifier.size(48.dp))
        }
    }
}

@Composable
private fun NpTopBar(
    viewModel: PlayerViewModel,
    onQueue: () -> Unit,
    onSleep: () -> Unit,
    album: String?,
    queuePosition: String?,
    onCollapse: () -> Unit,
    onInfo: () -> Unit,
    onSpeed: () -> Unit,
    onLyricsOffset: (() -> Unit)?,
    onEditLyrics: (() -> Unit)?,
    onLook: () -> Unit,
    onShare: () -> Unit,
    onAddToPlaylist: (() -> Unit)?,
    onAudioEffects: () -> Unit,
    onEditTags: (() -> Unit)?,
    ab: com.luchangcs.swan.core.playback.AbRepeat?,
    onAb: () -> Unit,
    onAbClear: () -> Unit,
    onAlbum: (() -> Unit)?,
    onArtist: (() -> Unit)?,
) {
    var menu by remember { mutableStateOf(false) }
    val sleep by viewModel.sleepTimer.collectAsStateWithLifecycle()
    val desktop = rememberDesktopLyricsToggle(viewModel)
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onCollapse) { Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.player_close), tint = Color.White, modifier = Modifier.size(32.dp)) }
        if (ab != null) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.18f)).clickable(onClick = onAb).padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "A ${formatDuration(ab.startMs)} → B ${ab.endMs?.let { formatDuration(it) } ?: "…"}",
                        style = MaterialTheme.typography.labelLarge, color = Color.White,
                    )
                    IconButton(onClick = onAbClear, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.player_ab_clear), tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
        } else {
            // The album (tap to open it) and where this song is in the queue.
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .then(if (album != null && onAlbum != null) Modifier.clickable(onClick = onAlbum) else Modifier)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    album ?: stringResource(R.string.player_now_playing),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(initialDelayMillis = 2_000),
                )
                if (queuePosition != null) {
                    Text(queuePosition, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
                }
            }
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.player_more), tint = Color.White) }
            // Every action is here, grouped (playback, lyrics, this song), whatever the buttons on the page are set to.
            com.luchangcs.swan.core.designsystem.component.SwanDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.player_look)) }, onClick = { menu = false; onLook() })
                com.luchangcs.swan.core.designsystem.component.MenuDivider()
                DropdownMenuItem(text = { Text(stringResource(R.string.player_queue)) }, onClick = { menu = false; onQueue() })
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.player_sleep_timer)) },
                    trailingIcon = sleep?.let { t -> { SleepRemaining(t) } },
                    onClick = { menu = false; onSleep() },
                )
                DropdownMenuItem(text = { Text(stringResource(R.string.player_speed)) }, onClick = { menu = false; onSpeed() })
                DropdownMenuItem(text = { Text(stringResource(R.string.player_audio_effects)) }, onClick = { menu = false; onAudioEffects() })
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(
                                when {
                                    ab == null -> R.string.player_ab_set_a
                                    ab.endMs == null -> R.string.player_ab_set_b
                                    else -> R.string.player_ab_clear
                                },
                            ),
                        )
                    },
                    onClick = { menu = false; onAb() },
                )
                com.luchangcs.swan.core.designsystem.component.MenuDivider()
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.player_desktop_lyrics)) },
                    trailingIcon = { androidx.compose.material3.Switch(checked = desktop.on, onCheckedChange = null, modifier = Modifier.scale(0.8f)) },
                    onClick = { menu = false; desktop.toggle() },
                )
                onLyricsOffset?.let { DropdownMenuItem(text = { Text(stringResource(R.string.player_lyrics_offset_menu)) }, onClick = { menu = false; it() }) }
                onEditLyrics?.let { DropdownMenuItem(text = { Text(stringResource(R.string.lyrics_editor_menu)) }, onClick = { menu = false; it() }) }
                com.luchangcs.swan.core.designsystem.component.MenuDivider()
                onAddToPlaylist?.let { DropdownMenuItem(text = { Text(stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_add_to_playlist)) }, onClick = { menu = false; it() }) }
                DropdownMenuItem(text = { Text(stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_share)) }, onClick = { menu = false; onShare() })
                DropdownMenuItem(text = { Text(stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_song_info)) }, onClick = { menu = false; onInfo() })
                onEditTags?.let { DropdownMenuItem(text = { Text(stringResource(R.string.player_edit_tags)) }, onClick = { menu = false; it() }) }
                onAlbum?.let { DropdownMenuItem(text = { Text(stringResource(R.string.player_go_album)) }, onClick = { menu = false; it() }) }
                onArtist?.let { DropdownMenuItem(text = { Text(stringResource(R.string.player_go_artist)) }, onClick = { menu = false; it() }) }
            }
        }
    }
}

@Composable
private fun NpInfo(c: NpCommon) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).combinedClickable(onClick = {}, onLongClick = c.onCustomize, indication = null, interactionSource = null)) {
            // Long titles scroll instead of being cut off.
            Text(c.song.title, style = MaterialTheme.typography.headlineSmall, color = Color.White, maxLines = 1, modifier = Modifier.basicMarquee(initialDelayMillis = 2_000))
            Spacer(Modifier.height(2.dp))
            // Tap the artist to open their page; with several artists, pick one.
            val artists = remember(c.song.artist) { c.song.artist.split(" / ").map { it.trim() }.filter { it.isNotEmpty() && it != "<unknown>" } }
            var pick by remember { mutableStateOf(false) }
            Box {
                Text(
                    c.song.artist.ifBlank { stringResource(R.string.player_unknown_artist) },
                    style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).combinedClickable(
                        enabled = artists.isNotEmpty() && !c.editing,
                        onClick = { if (artists.size == 1) c.onOpenArtist(artists[0]) else pick = true },
                        onLongClick = c.onCustomize,
                    ),
                )
                com.luchangcs.swan.core.designsystem.component.SwanDropdownMenu(expanded = pick, onDismissRequest = { pick = false }) {
                    val artistCover by c.viewModel.artistCover.collectAsStateWithLifecycle()
                    artists.forEach { name ->
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = { ArtistAvatar(artistCover(name), name) },
                            onClick = { pick = false; c.onOpenArtist(name) },
                        )
                    }
                }
            }
        }
        NpSlotView(c, NpLayout.Slot.Title, iconSize = 28.dp)
    }
}

/** Icon button that also opens the "what to show" sheet on long-press. */
@Composable
private fun NpIconButton(onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 48.dp, content: @Composable () -> Unit) {
    Box(
        modifier.size(size).clip(CircleShape).combinedClickable(onClick = onClick, onLongClick = onLongClick, role = androidx.compose.ui.semantics.Role.Button),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun NpSeek(c: NpCommon) {
    val state by c.viewModel.state.collectAsStateWithLifecycle()
    val position by c.viewModel.position.collectAsStateWithLifecycle()
    val duration = state.durationMs.coerceAtLeast(1)
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    val real by c.viewModel.waveform.collectAsStateWithLifecycle()
    // Low placeholder bars rise into the real envelope once it has been computed (cached after the first play).
    val placeholder = remember { FloatArray(com.luchangcs.swan.core.data.repository.WaveformRepository.POINTS) { 0.12f } }
    val mix = remember(c.song.id) { Animatable(0f) }
    LaunchedEffect(c.song.id, real) { if (real != null) mix.animateTo(1f, tween(Motion.COLOR_BLEND_MS)) }
    val target = real
    val waveform = if (target == null || target.size != placeholder.size) placeholder
    else FloatArray(placeholder.size) { placeholder[it] + (target[it] - placeholder[it]) * mix.value }
    val accent = LocalCoverColors.current?.vibrant
    Column(Modifier.padding(top = 16.dp)) {
        StyledSeekBar(
            style = runCatching { SeekStyle.valueOf(ui.seekBarStyle.name) }.getOrDefault(SeekStyle.WAVEFORM),
            amplitudes = waveform,
            progress = (position.toFloat() / duration).coerceIn(0f, 1f),
            onSeek = { c.viewModel.seekTo((it * duration).toLong()) },
            playing = state.isPlaying,
            height = 40.dp,
            playedColor = if (ui.seekBarStyle == com.luchangcs.swan.core.data.settings.SeekBarStyle.GLOW && accent != null) lerp(accent, Color.White, 0.35f) else Color.White,
            remainingColor = Color.White.copy(alpha = 0.28f),
        )
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(formatDuration(position), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
            Box(Modifier.weight(1f).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                if (ui.npShowQuality) {
                    val output = if (QualityField.OUTPUT in ui.npQualityFields) rememberOutputDevice().name else null
                    Text(
                        qualityText(c.song, ui.npQualityFields, output).ifEmpty { " " }, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.55f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        // Long-press: choose what this line shows.
                        modifier = Modifier.clip(RoundedCornerShape(6.dp))
                            .combinedClickable(onClick = { c.onSheet(Sheet.INFO) }, onLongClick = { c.onSheet(Sheet.QUALITY) }),
                    )
                }
            }
            Text(formatDuration(duration), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun NpControls(c: NpCommon) {
    val state by c.viewModel.state.collectAsStateWithLifecycle()
    // Read in the layer (not during composition), so the animation doesn't recompose the controls every frame.
    val playScale = animateFloatAsState(if (state.isPlaying) 1f else 0.92f, label = "playScale")
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    val sides = c.editing || ui.npLayout.left != null || ui.npLayout.right != null
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp),
        horizontalArrangement = if (sides) Arrangement.SpaceBetween else Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (sides) NpSlotView(c, NpLayout.Slot.Left, keepSpace = true)
        IconButton(onClick = c.viewModel::previous, modifier = Modifier.size(56.dp)) {
            Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.player_previous), tint = Color.White, modifier = Modifier.size(44.dp))
        }
        val filled = ui.npPlayButtonFilled
        Box(
            Modifier.size(if (filled) 80.dp else 56.dp).graphicsLayer { if (filled) { scaleX = playScale.value; scaleY = playScale.value } }
                .clip(if (filled) RoundedCornerShape(if (state.isPlaying) 28.dp else 40.dp) else CircleShape)
                .then(if (filled) Modifier.background(Color.White) else Modifier)
                .combinedClickable(onClick = c.viewModel::togglePlay, onLongClick = c.onCustomize),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                stringResource(if (state.isPlaying) R.string.player_pause else R.string.player_play),
                // Without a backdrop, play / pause matches previous and next instead of towering over them.
                tint = if (filled) Color.Black else Color.White, modifier = Modifier.size(44.dp),
            )
        }
        IconButton(onClick = c.viewModel::next, modifier = Modifier.size(56.dp)) {
            Icon(Icons.Rounded.SkipNext, stringResource(R.string.player_next), tint = Color.White, modifier = Modifier.size(44.dp))
        }
        if (sides) NpSlotView(c, NpLayout.Slot.Right, keepSpace = true)
    }
}

@Composable
private fun NpBottomRow(c: NpCommon, lyricsActive: Boolean = false) {
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    if (c.editing) {
        NpBottomRowEditor(c, ui.npLayout.bottom)
        return
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        ui.npLayout.bottom.forEach { b -> NpAction(c, b, compact = false, lyricsActive = lyricsActive) }
    }
}

/** Bottom row in edit mode: drag a button to reorder, tap it to change it, + adds one (up to five). */
@Composable
private fun NpBottomRowEditor(c: NpCommon, buttons: List<NpButton>) {
    var items by remember(buttons) { mutableStateOf(buttons) }
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        sh.calvin.reorderable.ReorderableRow(
            list = items,
            onSettle = { from, to ->
                items = items.toMutableList().apply { add(to, removeAt(from)) }
                c.viewModel.updateUi { it.copy(npLayout = it.npLayout.moveBottom(from, to)) }
            },
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) { index, b, _ ->
            androidx.compose.runtime.key(b, if (b == NpButton.SPACE) index else -1) {
                ReorderableItem {
                    EditFrame(onClick = { c.onEditSlot(NpLayout.Slot.Bottom(index)) }, modifier = Modifier.draggableHandle()) {
                        NpAction(c, b, compact = true)
                    }
                }
            }
        }
        if (items.size < MAX_NP_BUTTONS) EditFrame(onClick = { c.onEditSlot(NpLayout.Slot.Bottom(items.size)) }, modifier = Modifier.padding(start = 8.dp)) { EmptySlot() }
    }
}

private val IntrinsicWidthLimit = 150.dp

// ---------------- layouts ----------------

@Composable
private fun Shell(top: @Composable () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp)) {
        top()
        content()
    }
}

@Composable
private fun CardLayout(c: NpCommon, top: @Composable () -> Unit) = Shell(top) {
    val state by c.viewModel.state.collectAsStateWithLifecycle()
    val coverScale = animateFloatAsState(if (state.isPlaying) 1f else 0.86f, tween(Motion.PLAYBACK_STATE_MS), label = "cover")
    ArtSlot {
        CoverImage(
            c.song.artwork, c.song.album ?: c.song.title, RoundedCornerShape(LocalSwanMetrics.current.coverRadius),
            Modifier.fillMaxWidth().aspectRatio(1f, matchHeightConstraintsFirst = true)
                .graphicsLayer { scaleX = coverScale.value; scaleY = coverScale.value }.shadow(24.dp, RoundedCornerShape(LocalSwanMetrics.current.coverRadius)),
            sizePx = 1080, keepPrevious = true,
        )
    }
    NpInfo(c)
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
private fun androidx.compose.foundation.layout.ColumnScope.ArtSlot(content: @Composable () -> Unit) {
    Box(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp, bottom = 24.dp), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun VinylLayout(c: NpCommon, top: @Composable () -> Unit) = Shell(top) {
    val state by c.viewModel.state.collectAsStateWithLifecycle()
    ArtSlot { Vinyl(c.song, state.isPlaying) }
    NpInfo(c)
    NpSeek(c)
    NpControls(c)
    Spacer(Modifier.height(20.dp))
    NpBottomRow(c)
}

@Composable
private fun Vinyl(song: Song, playing: Boolean) {
    val spin = remember { Animatable(0f) }
    LaunchedEffect(playing) {
        while (playing && isActive) {
            spin.animateTo(spin.value + 360f, tween(24_000, easing = LinearEasing))
            spin.snapTo(spin.value % 360f)
        }
    }
    val armAngle = animateFloatAsState(if (playing) 0f else -22f, tween(600), label = "arm")
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f, matchHeightConstraintsFirst = true)) {
        val d = maxWidth * 0.9f
        // Rotated in the layer: spinning must not recompose the record 60 times a second.
        Box(Modifier.align(Alignment.Center).size(d).graphicsLayer { rotationZ = spin.value }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().shadow(30.dp, CircleShape)) {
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
            CoverImage(song.artwork, song.album ?: song.title, CircleShape, Modifier.size(d * 0.62f), sizePx = 800, keepPrevious = true)
            Box(Modifier.size(12.dp).clip(CircleShape).background(Color(0xFF111111)))
        }
        Canvas(Modifier.align(Alignment.TopEnd).offset(x = (-8).dp).size(width = 90.dp, height = 200.dp).graphicsLayer { rotationZ = armAngle.value }) {
            val pivot = Offset(size.width * 0.72f, size.height * 0.08f)
            val tip = Offset(size.width * 0.18f, size.height * 0.9f)
            drawLine(Color(0xFFDADADF), pivot, tip, strokeWidth = 7.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(Color(0xFFEDEDF2), radius = 16.dp.toPx(), center = pivot)
            drawCircle(Color(0xFF9A9AA2), radius = 7.dp.toPx(), center = pivot)
            drawRoundRect(Color(0xFFBDBDC4), topLeft = Offset(tip.x - 12.dp.toPx(), tip.y - 6.dp.toPx()), size = Size(24.dp.toPx(), 26.dp.toPx()), cornerRadius = CornerRadius(4.dp.toPx()))
        }
    }
}

@Composable
private fun FullBleedLayout(c: NpCommon, top: @Composable () -> Unit, base: Color) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.86f)) {
            CoverImage(c.song.artwork, c.song.album ?: c.song.title, RoundedCornerShape(0.dp), Modifier.fillMaxSize(), sizePx = 1080, keepPrevious = true)
            val light = LocalCoverColors.current?.brightness ?: 0f
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.35f + 0.35f * light), 0.25f to Color.Black.copy(alpha = 0.25f * light), 0.7f to Color.Transparent, 1f to base)))
        }
        Shell(top) {
            Spacer(Modifier.weight(1f))
            // Same title and artist as the other layouts (tap the artist, long titles scroll).
            NpInfo(c)
            NpSeek(c)
            NpControls(c)
            Spacer(Modifier.height(16.dp))
            NpBottomRow(c)
        }
    }
}

@Composable
private fun VisualizerLayout(c: NpCommon, top: @Composable () -> Unit) = Shell(top) {
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    val bands by c.viewModel.spectrumBands.collectAsStateWithLifecycle()
    val accent = LocalCoverColors.current?.vibrant ?: Color(0xFFB9A8FF)
    ArtSlot { VisualizerStage(c, Modifier.fillMaxWidth().aspectRatio(1f, matchHeightConstraintsFirst = true)) }
    NpInfo(c)
    // The small spectrum above the seek bar is part of this layout, whatever effect the big visual shows.
    SpectrumBars(bands, accent, Modifier.fillMaxWidth().height(56.dp).padding(top = 10.dp))
    NpSeek(c)
    NpControls(c)
    Spacer(Modifier.height(20.dp))
    NpBottomRow(c)
}

/** The square visual of the visualizer layout: selected effect plus the pulsing cover; tap to cycle effects. */
@Composable
private fun VisualizerStage(c: NpCommon, modifier: Modifier) {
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
        if (!coverOnTop) {
            CoverImage(
                c.song.artwork, c.song.album ?: c.song.title, CircleShape,
                Modifier.size(d * coverSize).scale(1f + bass * 0.06f).shadow(20.dp, CircleShape), sizePx = 800, keepPrevious = true,
            )
        } else {
            CoverImage(
                c.song.artwork, c.song.album ?: c.song.title, RoundedCornerShape(LocalSwanMetrics.current.coverRadius * 0.72f),
                Modifier.align(Alignment.TopCenter).padding(top = d * 0.04f).size(d * 0.34f).scale(1f + bass * 0.05f).shadow(16.dp, RoundedCornerShape(LocalSwanMetrics.current.coverRadius * 0.72f)), sizePx = 600, keepPrevious = true,
            )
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

private fun FloatArray.avg(from: Int, to: Int): Float {
    val end = to.coerceAtMost(size)
    if (end <= from) return 0f
    var sum = 0f
    for (i in from until end) sum += this[i]
    return sum / (end - from)
}

@Composable
private fun WideLayout(c: NpCommon, top: @Composable () -> Unit, style: NowPlayingStyle, lyricsPane: Boolean) {
    val state by c.viewModel.state.collectAsStateWithLifecycle()
    Row(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight) * 0.9f
            when (style) {
                NowPlayingStyle.VINYL -> Box(Modifier.size(side)) { Vinyl(c.song, state.isPlaying) }
                NowPlayingStyle.VISUALIZER -> VisualizerStage(c, Modifier.size(side))
                else -> {
                    val coverScale = animateFloatAsState(if (state.isPlaying) 1f else 0.9f, tween(Motion.PLAYBACK_STATE_MS), label = "cover")
                    CoverImage(
                        c.song.artwork, c.song.album ?: c.song.title, RoundedCornerShape(LocalSwanMetrics.current.coverRadius),
                        Modifier.size(side).graphicsLayer { scaleX = coverScale.value; scaleY = coverScale.value }
                            .shadow(24.dp, RoundedCornerShape(LocalSwanMetrics.current.coverRadius)).clickable(onClick = c.onLyrics),
                        sizePx = 1080, keepPrevious = true,
                    )
                }
            }
        }
        Spacer(Modifier.width(32.dp))
        Column(Modifier.weight(1f).fillMaxHeight()) {
            top()
            if (lyricsPane) {
                NpInfo(c)
                LyricsView(c.viewModel, Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp), onLongPressLine = c.onShareLine)
            } else {
                Spacer(Modifier.weight(1f))
                NpInfo(c)
            }
            NpSeek(c)
            NpControls(c)
            Spacer(Modifier.height(4.dp))
            NpBottomRow(c, lyricsActive = lyricsPane)
        }
    }
}

@Composable
private fun LyricsLayout(c: NpCommon, top: @Composable () -> Unit) = Shell(top) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
        CoverImage(c.song.artwork, c.song.album ?: c.song.title, RoundedCornerShape(LocalSwanMetrics.current.listCoverRadius), Modifier.size(56.dp).clickable(onClick = c.onLyrics), keepPrevious = true)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(c.song.title, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1, modifier = Modifier.basicMarquee(initialDelayMillis = 2_000))
            Text(
                c.song.artist.ifBlank { stringResource(R.string.player_unknown_artist) },
                style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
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

internal class DesktopLyricsToggle(val on: Boolean, val toggle: () -> Unit)

/**
 * Floating lyrics on / off from Now Playing. They stay hidden over Now Playing itself, so a toast says where they
 * appear; without the "display over other apps" permission its settings page opens first.
 */
@Composable
internal fun rememberDesktopLyricsToggle(viewModel: PlayerViewModel): DesktopLyricsToggle {
    val on by viewModel.desktopLyrics.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    return DesktopLyricsToggle(on) {
        when {
            on -> {
                viewModel.setDesktopLyrics(false)
                android.widget.Toast.makeText(context, R.string.player_desktop_off, android.widget.Toast.LENGTH_SHORT).show()
            }
            !android.provider.Settings.canDrawOverlays(context) -> {
                android.widget.Toast.makeText(context, R.string.player_overlay_permission, android.widget.Toast.LENGTH_LONG).show()
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${context.packageName}")),
                    )
                }
            }
            else -> {
                viewModel.setDesktopLyrics(true)
                android.widget.Toast.makeText(context, R.string.player_desktop_on, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
}

/** Time left on the sleep timer, ticking each second. */
@Composable
private fun SleepRemaining(timer: com.luchangcs.swan.core.playback.SleepTimer) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(timer) {
        while (true) {
            now = System.currentTimeMillis()
            kotlinx.coroutines.delay(1_000)
        }
    }
    Text(formatDuration((timer.endsAt - now).coerceAtLeast(0)), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
}

/** Small artist picture for menus that list several artists, so they can be told apart at a glance. */
@Composable
internal fun ArtistAvatar(cover: com.luchangcs.swan.core.model.ArtworkRef?, name: String) {
    com.luchangcs.swan.core.designsystem.component.CoverImage(
        cover, name, com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics.current.artistShape, Modifier.size(28.dp), sizePx = 96,
    )
}
