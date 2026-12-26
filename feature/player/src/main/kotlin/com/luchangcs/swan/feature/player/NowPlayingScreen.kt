package com.luchangcs.swan.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.isActive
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.luchangcs.swan.core.designsystem.component.qualityLabel
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.artwork
import com.luchangcs.swan.core.playback.RepeatMode

private enum class Sheet { NONE, QUEUE, SLEEP, SPEED, INFO, LYRICS_OFFSET, ADD_TO_PLAYLIST, LYRICS_EDITOR, LOOK, SHARE, CUSTOMIZE }

/** Full-screen immersive player with five layouts. */
@Composable
fun NowPlayingScreen(viewModel: PlayerViewModel, onCollapse: () -> Unit, onOpenAlbum: (Long) -> Unit, onOpenArtist: (String) -> Unit, onOpenAudioEffects: () -> Unit = {}, onEditTags: (Long) -> Unit = {}) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val song = state.current
    BackHandler(onBack = onCollapse)
    if (song == null) {
        Box(Modifier.fillMaxSize().background(Color.Black))
        return
    }
    var sheet by rememberSaveable { mutableStateOf(Sheet.NONE) }
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var shareLine by rememberSaveable { mutableStateOf(-1) }
    val style = ui.nowPlayingStyle
    // Back leaves the inline lyrics view before collapsing the player.
    BackHandler(enabled = showLyrics && style != NowPlayingStyle.LYRICS) { showLyrics = false }
    val ab by viewModel.abRepeat.collectAsStateWithLifecycle()
    val colors = LocalCoverColors.current
    val base = colors?.darkMuted ?: Color(0xFF1B1B21)
    // PCM analysis runs only while something on screen reacts to the music.
    val analyze = style == NowPlayingStyle.VISUALIZER || (ui.npBackground == NpBackground.FLOW && style != NowPlayingStyle.FULLBLEED)
    DisposableEffect(analyze) {
        if (analyze) viewModel.startVisualizer()
        onDispose { if (analyze) viewModel.stopVisualizer() }
    }

    Box(
        Modifier.fillMaxSize().background(base).pointerInput(Unit) {
            var total = 0f
            detectVerticalDragGestures(onDragStart = { total = 0f }, onDragEnd = { if (total > 180) onCollapse() }) { change, dy ->
                total += dy
                change.consume()
            }
        },
    ) {
        if (style != NowPlayingStyle.FULLBLEED) {
            when (ui.npBackground) {
                NpBackground.FLOW -> {
                    val bass by viewModel.bass.collectAsStateWithLifecycle()
                    FlowBackground(colors, bass, Modifier.fillMaxSize())
                }
                NpBackground.BLUR -> {
                    CoverImage(song.artwork, song.album ?: song.title, RoundedCornerShape(0.dp), Modifier.fillMaxSize().blur(80.dp), sizePx = 200)
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.6f)))))
                }
                NpBackground.SOLID -> Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(lerp(base, Color.White, 0.08f), lerp(base, Color.Black, 0.25f)))))
            }
        }
        val topBar: @Composable () -> Unit = {
            NpTopBar(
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
        Sheet.QUEUE -> QueueSheet(viewModel, onDismiss = { sheet = Sheet.NONE })
        Sheet.SLEEP -> SleepTimerSheet(viewModel, onDismiss = { sheet = Sheet.NONE })
        Sheet.SPEED -> SpeedSheet(viewModel, onDismiss = { sheet = Sheet.NONE })
        Sheet.INFO -> {
            val stats by remember(song.id) { viewModel.songStats(song.id) }.collectAsStateWithLifecycle(null)
            com.luchangcs.swan.core.designsystem.component.SongInfoSheet(song, stats, onDismiss = { sheet = Sheet.NONE })
        }
        Sheet.LYRICS_OFFSET -> LyricsOffsetSheet(viewModel, onDismiss = { sheet = Sheet.NONE })
        Sheet.LYRICS_EDITOR -> LyricsEditorDialog(viewModel, onDismiss = { sheet = Sheet.NONE })
        Sheet.LOOK -> LookSheet(viewModel, onDismiss = { sheet = Sheet.NONE }, onCustomize = { sheet = Sheet.CUSTOMIZE })
        Sheet.CUSTOMIZE -> NpCustomizeSheet(viewModel, onDismiss = { sheet = Sheet.NONE })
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
)

@Composable
private fun NpTopBar(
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
            Text(
                stringResource(R.string.player_now_playing),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.player_more), tint = Color.White) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.player_look)) }, onClick = { menu = false; onLook() })
                HorizontalDivider()
                DropdownMenuItem(text = { Text(stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_share)) }, onClick = { menu = false; onShare() })
                onAddToPlaylist?.let { DropdownMenuItem(text = { Text(stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_add_to_playlist)) }, onClick = { menu = false; it() }) }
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
                DropdownMenuItem(text = { Text(stringResource(R.string.player_speed)) }, onClick = { menu = false; onSpeed() })
                onLyricsOffset?.let { DropdownMenuItem(text = { Text(stringResource(R.string.player_lyrics_offset_menu)) }, onClick = { menu = false; it() }) }
                onEditLyrics?.let { DropdownMenuItem(text = { Text(stringResource(R.string.lyrics_editor_menu)) }, onClick = { menu = false; it() }) }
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
    val fav by c.viewModel.isFavorite.collectAsStateWithLifecycle()
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).combinedClickable(onClick = {}, onLongClick = c.onCustomize, indication = null, interactionSource = null)) {
            Text(c.song.title, style = MaterialTheme.typography.headlineSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(
                c.song.artist.ifBlank { stringResource(R.string.player_unknown_artist) },
                style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (ui.npShowFavorite && c.song.id > 0) {
            NpIconButton(onClick = c.viewModel::toggleFavorite, onLongClick = c.onCustomize) {
                Icon(
                    if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    stringResource(R.string.player_favorite),
                    tint = if (fav) Color(0xFFFF5C8A) else Color.White,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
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
    LaunchedEffect(c.song.id, real) { if (real != null) mix.animateTo(1f, tween(700)) }
    val target = real
    val waveform = if (target == null || target.size != placeholder.size) placeholder
    else FloatArray(placeholder.size) { placeholder[it] + (target[it] - placeholder[it]) * mix.value }
    val accent = LocalCoverColors.current?.vibrant
    Column(Modifier.padding(top = 14.dp)) {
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
            Spacer(Modifier.weight(1f))
            if (ui.npShowQuality) {
                Text(
                    qualityLabel(c.song), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).combinedClickable(onClick = { c.onSheet(Sheet.INFO) }, onLongClick = c.onCustomize),
                )
            }
            Spacer(Modifier.weight(1f))
            Text(formatDuration(duration), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun NpControls(c: NpCommon) {
    val state by c.viewModel.state.collectAsStateWithLifecycle()
    val playScale by animateFloatAsState(if (state.isPlaying) 1f else 0.92f, label = "playScale")
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    val extras = ui.npShowShuffleRepeat
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = if (extras) Arrangement.SpaceBetween else Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (extras) NpIconButton(onClick = c.viewModel::toggleShuffle, onLongClick = c.onCustomize) {
            Icon(Icons.Rounded.Shuffle, stringResource(R.string.player_shuffle), tint = if (state.shuffled) Color.White else Color.White.copy(alpha = 0.45f))
        }
        IconButton(onClick = c.viewModel::previous, modifier = Modifier.size(56.dp)) {
            Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.player_previous), tint = Color.White, modifier = Modifier.size(40.dp))
        }
        Box(
            Modifier.size(80.dp).scale(playScale).clip(RoundedCornerShape(if (state.isPlaying) 28.dp else 40.dp)).background(Color.White)
                .clickable(onClick = c.viewModel::togglePlay),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                stringResource(if (state.isPlaying) R.string.player_pause else R.string.player_play),
                tint = Color.Black, modifier = Modifier.size(44.dp),
            )
        }
        IconButton(onClick = c.viewModel::next, modifier = Modifier.size(56.dp)) {
            Icon(Icons.Rounded.SkipNext, stringResource(R.string.player_next), tint = Color.White, modifier = Modifier.size(40.dp))
        }
        if (extras) NpIconButton(onClick = c.viewModel::cycleRepeat, onLongClick = c.onCustomize) {
            Icon(
                if (state.repeat == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                stringResource(R.string.player_repeat),
                tint = if (state.repeat == RepeatMode.OFF) Color.White.copy(alpha = 0.45f) else Color.White,
            )
        }
    }
}

@Composable
private fun NpBottomRow(c: NpCommon, lyricsActive: Boolean = false) {
    val sleep by c.viewModel.sleepTimer.collectAsStateWithLifecycle()
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    val state by c.viewModel.state.collectAsStateWithLifecycle()
    val ab by c.viewModel.abRepeat.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val dim = Color.White.copy(alpha = 0.8f)
    val on = Color(0xFFFFC857)
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        ui.npButtons.forEach { b ->
            when (b) {
                NpButton.LYRICS -> NpIconButton(onClick = c.onLyrics, onLongClick = c.onCustomize) {
                    Icon(Icons.Rounded.Lyrics, stringResource(R.string.player_lyrics), tint = if (lyricsActive) Color.White else dim)
                }
                NpButton.DEVICE -> {
                    val device = rememberOutputDeviceName()
                    Row(
                        Modifier.weight(1f, fill = false).padding(horizontal = 4.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f))
                            .combinedClickable(onClick = { showOutputSwitcher(context) }, onLongClick = c.onCustomize).padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Speaker, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(device, style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = IntrinsicWidthLimit))
                    }
                }
                NpButton.SLEEP -> NpIconButton(onClick = c.onSleep, onLongClick = c.onCustomize) {
                    Icon(Icons.Rounded.Timer, stringResource(R.string.player_sleep_timer), tint = if (sleep != null) on else dim)
                }
                NpButton.QUEUE -> NpIconButton(onClick = c.onQueue, onLongClick = c.onCustomize) { Icon(Icons.AutoMirrored.Rounded.QueueMusic, stringResource(R.string.player_queue), tint = dim) }
                NpButton.SPEED -> NpIconButton(onClick = { c.onSheet(Sheet.SPEED) }, onLongClick = c.onCustomize) {
                    Icon(Icons.Rounded.Speed, stringResource(R.string.player_speed), tint = if (state.speed != 1f) on else dim)
                }
                NpButton.EQUALIZER -> NpIconButton(onClick = c.onAudioEffects, onLongClick = c.onCustomize) { Icon(Icons.Rounded.Equalizer, stringResource(R.string.player_audio_effects), tint = dim) }
                NpButton.SHARE -> NpIconButton(onClick = { c.onSheet(Sheet.SHARE) }, onLongClick = c.onCustomize) {
                    Icon(Icons.Rounded.Share, stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_share), tint = dim)
                }
                NpButton.AB_REPEAT -> NpIconButton(onClick = c.viewModel::cycleAbRepeat, onLongClick = c.onCustomize) {
                    Text(
                        if (ab == null) "A-B" else if (ab?.endMs == null) "A…" else "A-B",
                        style = MaterialTheme.typography.labelLarge, color = if (ab != null) on else dim,
                    )
                }
                NpButton.ADD_TO_PLAYLIST -> NpIconButton(onClick = { c.onSheet(Sheet.ADD_TO_PLAYLIST) }, onLongClick = c.onCustomize) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_add_to_playlist), tint = dim)
                }
                NpButton.INFO -> NpIconButton(onClick = { c.onSheet(Sheet.INFO) }, onLongClick = c.onCustomize) { Icon(Icons.Rounded.Info, stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_song_info), tint = dim) }
            }
        }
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
    val coverScale by animateFloatAsState(if (state.isPlaying) 1f else 0.86f, tween(400), label = "cover")
    ArtSlot {
        CoverImage(
            c.song.artwork, c.song.album ?: c.song.title, RoundedCornerShape(28.dp),
            Modifier.fillMaxWidth().aspectRatio(1f, matchHeightConstraintsFirst = true).scale(coverScale).shadow(24.dp, RoundedCornerShape(28.dp)),
            sizePx = 1080,
        )
    }
    NpInfo(c)
    NpSeek(c)
    NpControls(c)
    Spacer(Modifier.height(12.dp))
    NpBottomRow(c)
}

/**
 * The space left above the song info, holding the (square) art: it shrinks on short screens, split screen and with
 * large fonts so the controls below always stay visible.
 */
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.ArtSlot(content: @Composable () -> Unit) {
    Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun VinylLayout(c: NpCommon, top: @Composable () -> Unit) = Shell(top) {
    val state by c.viewModel.state.collectAsStateWithLifecycle()
    ArtSlot { Vinyl(c.song, state.isPlaying) }
    NpInfo(c)
    NpSeek(c)
    NpControls(c)
    Spacer(Modifier.height(12.dp))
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
    val rotation = spin.value
    val armAngle by animateFloatAsState(if (playing) 0f else -22f, tween(600), label = "arm")
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f, matchHeightConstraintsFirst = true)) {
        val d = maxWidth * 0.9f
        Box(Modifier.align(Alignment.Center).size(d).rotate(rotation), contentAlignment = Alignment.Center) {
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
            CoverImage(song.artwork, song.album ?: song.title, CircleShape, Modifier.size(d * 0.62f), sizePx = 800)
            Box(Modifier.size(12.dp).clip(CircleShape).background(Color(0xFF111111)))
        }
        Canvas(Modifier.align(Alignment.TopEnd).offset(x = (-8).dp).size(width = 90.dp, height = 200.dp).rotate(armAngle)) {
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
            CoverImage(c.song.artwork, c.song.album ?: c.song.title, RoundedCornerShape(0.dp), Modifier.fillMaxSize(), sizePx = 1080)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.35f), 0.25f to Color.Transparent, 0.7f to Color.Transparent, 1f to base)))
        }
        Shell(top) {
            Spacer(Modifier.weight(1f))
            Text(c.song.title, style = MaterialTheme.typography.displaySmall, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(c.song.artist, style = MaterialTheme.typography.titleLarge, color = Color.White.copy(alpha = 0.72f), maxLines = 1)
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
    if (ui.visualizerStyle != VisualizerStyle.BARS) SpectrumBars(bands, accent, Modifier.fillMaxWidth().height(56.dp).padding(top = 10.dp))
    NpSeek(c)
    NpControls(c)
    Spacer(Modifier.height(12.dp))
    NpBottomRow(c)
}

/** The square visual of the visualizer layout: selected effect plus the pulsing cover; tap to cycle effects. */
@Composable
private fun VisualizerStage(c: NpCommon, modifier: Modifier) {
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    val bands by c.viewModel.spectrumBands.collectAsStateWithLifecycle()
    val bass by c.viewModel.bass.collectAsStateWithLifecycle()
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
            VisualizerStyle.BARS -> 0.5f
            VisualizerStyle.SCOPE, VisualizerStyle.NEBULA -> 0.46f
            else -> 0.56f
        }
        when (vis) {
            VisualizerStyle.RING -> RingSpectrum(bands.copyOfRange(0, bands.size.coerceAtMost(40)), accent, Modifier.fillMaxSize())
            VisualizerStyle.BARS -> ReflectedBars(bands.copyOfRange(0, bands.size.coerceAtMost(32)), accent, Modifier.fillMaxSize())
            VisualizerStyle.SCOPE -> {
                val wave by c.viewModel.wave.collectAsStateWithLifecycle()
                Oscilloscope(wave, accent, Modifier.fillMaxWidth().height(d * 0.7f))
            }
            VisualizerStyle.PARTICLES -> ParticleField(bass, treble, palette, Modifier.fillMaxSize(), innerRatio = coverSize * 0.98f)
            VisualizerStyle.NEBULA -> if (shadersSupported) {
                val neb = listOf(accent, cover?.dominant ?: Color(0xFF6C4BFF), lerp(accent, Color.White, 0.4f))
                NebulaShader(bass, mid, treble, neb, Modifier.fillMaxSize())
            }
        }
        if (vis != VisualizerStyle.BARS) {
            CoverImage(
                c.song.artwork, c.song.album ?: c.song.title, CircleShape,
                Modifier.size(d * coverSize).scale(1f + bass * 0.06f).shadow(20.dp, CircleShape), sizePx = 800,
            )
        } else {
            CoverImage(
                c.song.artwork, c.song.album ?: c.song.title, RoundedCornerShape(20.dp),
                Modifier.align(Alignment.TopCenter).padding(top = d * 0.04f).size(d * 0.34f).scale(1f + bass * 0.05f).shadow(16.dp, RoundedCornerShape(20.dp)), sizePx = 600,
            )
        }
        androidx.compose.animation.AnimatedVisibility(labelShown, Modifier.align(Alignment.BottomCenter), enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut()) {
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
                    val coverScale by animateFloatAsState(if (state.isPlaying) 1f else 0.9f, tween(400), label = "cover")
                    CoverImage(
                        c.song.artwork, c.song.album ?: c.song.title, RoundedCornerShape(28.dp),
                        Modifier.size(side).scale(coverScale).shadow(24.dp, RoundedCornerShape(28.dp)).clickable(onClick = c.onLyrics),
                        sizePx = 1080,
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
    val fav by c.viewModel.isFavorite.collectAsStateWithLifecycle()
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
        CoverImage(c.song.artwork, c.song.album ?: c.song.title, RoundedCornerShape(12.dp), Modifier.size(56.dp).clickable(onClick = c.onLyrics))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(c.song.title, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(c.song.artist, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f), maxLines = 1)
        }
        if (ui.npShowFavorite && c.song.id > 0) NpIconButton(onClick = c.viewModel::toggleFavorite, onLongClick = c.onCustomize) {
            Icon(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, stringResource(R.string.player_favorite), tint = if (fav) Color(0xFFFF5C8A) else Color.White)
        }
    }
    LyricsView(c.viewModel, Modifier.weight(1f).fillMaxWidth(), onLongPressLine = c.onShareLine)
    NpSeek(c)
    NpControls(c)
    NpBottomRow(c, lyricsActive = true)
}
