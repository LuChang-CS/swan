package com.luchangcs.swan.feature.player

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luchangcs.swan.core.data.repository.WaveformRepository
import com.luchangcs.swan.core.data.settings.LyricsAlign
import com.luchangcs.swan.core.data.settings.MAX_NP_BUTTONS
import com.luchangcs.swan.core.data.settings.NpButton
import com.luchangcs.swan.core.data.settings.NpLayout
import com.luchangcs.swan.core.data.settings.QualityField
import com.luchangcs.swan.core.data.settings.SeekBarStyle
import com.luchangcs.swan.core.designsystem.component.CoverImage
import com.luchangcs.swan.core.designsystem.component.LocalCoverColors
import com.luchangcs.swan.core.designsystem.component.MenuDivider
import com.luchangcs.swan.core.designsystem.component.SeekStyle
import com.luchangcs.swan.core.designsystem.component.StyledSeekBar
import com.luchangcs.swan.core.designsystem.component.SwanDropdownMenu
import com.luchangcs.swan.core.designsystem.component.SwanIcons
import com.luchangcs.swan.core.designsystem.component.formatDuration
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.designsystem.theme.Motion
import com.luchangcs.swan.core.model.ArtworkRef
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.playback.AbRepeat
import com.luchangcs.swan.core.playback.RepeatMode
import com.luchangcs.swan.core.playback.SleepTimer
import kotlinx.coroutines.delay

// Pieces of Now Playing shared by its layouts: top bar, title, seek bar, controls, the customisable button rows.

/**
 * The color of Now Playing's text and icons (dimmed parts use it with less alpha): white, or dark on the light page of
 * a full-screen cover.
 */
internal val LocalNpInk = compositionLocalOf { Color.White }

/** [LocalNpInk] is dark: the page under it is light. */
@Composable
internal fun npInkIsDark() = LocalNpInk.current.luminance() < 0.5f

/**
 * A soft halo behind the text and icons of Now Playing's top bar where it's laid over a full-screen cover, in a color
 * that sets them off from whatever part of the picture is behind them (null: none).
 */
internal val LocalNpGlow = compositionLocalOf<Color?> { null }

/** [style] with the [LocalNpGlow] halo, if any. */
@Composable
internal fun glowing(style: TextStyle): TextStyle =
    LocalNpGlow.current?.let { style.copy(shadow = Shadow(it, Offset.Zero, blurRadius = 22f)) } ?: style

/** An icon with the [LocalNpGlow] halo behind it (blurred by the GPU, so from Android 12; the shade alone before). */
@Composable
internal fun NpGlowIcon(icon: ImageVector, description: String?, tint: Color, modifier: Modifier = Modifier) {
    val glow = LocalNpGlow.current
    Box(contentAlignment = Alignment.Center) {
        if (glow != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Twice: once is too faint around thin strokes.
            repeat(2) { Icon(icon, null, tint = glow, modifier = modifier.blur(5.dp, BlurredEdgeTreatment.Unbounded)) }
        }
        Icon(icon, description, tint = tint, modifier = modifier)
    }
}

/** How Now Playing's title and artist line up, as set. */
@Composable
internal fun rememberTitleAlign(c: NpCommon): LyricsAlignment {
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    return rememberLyricsAlign(LyricsAlign.valueOf(ui.titleAlign.name))
}

/** The amber of a button that is on (sleep timer, speed, floating lyrics), deeper on a light page. */
@Composable
internal fun npOnColor() = if (npInkIsDark()) Color(0xFF704300) else Color(0xFFFFC857)

/** Top bar while the button layout is edited. */
@Composable
internal fun NpEditBar(onReset: () -> Unit, onDone: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.np_edit_layout), style = MaterialTheme.typography.titleMedium, color = LocalNpInk.current,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
            TextButton(onClick = onReset) { Text(stringResource(R.string.np_customize_reset), color = LocalNpInk.current) }
            FilledTonalButton(onClick = onDone) { Text(stringResource(R.string.np_edit_done)) }
        }
        Text(
            stringResource(R.string.np_edit_hint), style = MaterialTheme.typography.bodySmall, color = LocalNpInk.current.copy(alpha = 0.7f),
            modifier = Modifier.padding(start = 8.dp, top = 2.dp),
        )
    }
}

/** A button slot: its button, or (while editing) a dashed frame that picks one. */
@Composable
internal fun NpSlotView(c: NpCommon, slot: NpLayout.Slot, iconSize: Dp = 24.dp, keepSpace: Boolean = false, lyricsActive: Boolean = false, buttonSize: Dp = 48.dp) {
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    val button = ui.npLayout[slot]
    when {
        c.editing -> EditFrame(onClick = { c.onEditSlot(slot) }) {
            if (button != null) NpAction(c, button, compact = true, iconSize = iconSize, lyricsActive = lyricsActive) else EmptySlot()
        }
        button != null -> NpAction(c, button, compact = true, iconSize = iconSize, lyricsActive = lyricsActive, buttonSize = buttonSize)
        keepSpace -> Spacer(Modifier.size(48.dp))
    }
}

@Composable
internal fun EmptySlot() {
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Add, stringResource(R.string.np_slot_add), tint = LocalNpInk.current.copy(alpha = 0.75f))
    }
}

/** Dashed frame for a slot in edit mode; it takes the taps so the button inside doesn't act. */
@Composable
internal fun EditFrame(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val ink = LocalNpInk.current
    Box(
        modifier.clip(RoundedCornerShape(14.dp)).background(ink.copy(alpha = 0.08f)).drawBehind {
            val w = 1.5.dp.toPx()
            drawRoundRect(
                ink.copy(alpha = 0.7f),
                topLeft = Offset(w / 2, w / 2),
                size = Size(size.width - w, size.height - w),
                cornerRadius = CornerRadius(14.dp.toPx()),
                style = Stroke(width = w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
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
internal fun NpAction(c: NpCommon, b: NpButton, compact: Boolean, modifier: Modifier = Modifier, iconSize: Dp = 24.dp, lyricsActive: Boolean = false, buttonSize: Dp = 48.dp) {
    val sleep by c.viewModel.sleepTimer.collectAsStateWithLifecycle()
    val state by c.viewModel.state.collectAsStateWithLifecycle()
    val ab by c.viewModel.abRepeat.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val dim = LocalNpInk.current.copy(alpha = 0.8f)
    val on = npOnColor()
    val long = c.onEditLayout

    @Composable
    fun button(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) =
        NpIconButton(onClick = onClick, onLongClick = long, modifier = modifier, size = buttonSize) { Icon(icon, label, tint = tint, modifier = Modifier.size(iconSize)) }

    when (b) {
        // On, it is lit and sits in a disc, so it's plain whether the lyrics are open.
        NpButton.LYRICS -> NpIconButton(
            onClick = c.onLyrics, onLongClick = long, size = buttonSize,
            modifier = modifier.semantics { selected = lyricsActive },
        ) {
            val ink = LocalNpInk.current
            Box(
                Modifier.size(iconSize + 16.dp).clip(CircleShape).then(if (lyricsActive) Modifier.background(ink.copy(alpha = 0.22f)) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                Icon(SwanIcons.Lyrics, stringResource(R.string.player_lyrics), tint = if (lyricsActive) ink else dim, modifier = Modifier.size(iconSize))
            }
        }
        // An icon like the other buttons (headphones, Bluetooth, USB or speaker); the name can go in the audio info line.
        NpButton.DEVICE -> {
            val device = rememberOutputDevice(c.viewModel)
            button(device.icon, stringResource(R.string.np_btn_output) + " · " + device.name, dim) { c.onSheet(Sheet.OUTPUT) }
        }
        NpButton.SLEEP -> button(Icons.Rounded.Timer, stringResource(R.string.player_sleep_timer), if (sleep != null) on else dim, c.onSleep)
        NpButton.QUEUE -> button(Icons.AutoMirrored.Rounded.QueueMusic, stringResource(R.string.player_queue), dim, c.onQueue)
        NpButton.SPEED -> button(Icons.Rounded.Speed, stringResource(R.string.player_speed), if (state.speed != 1f) on else dim) { c.onSheet(Sheet.SPEED) }
        NpButton.EQUALIZER -> button(Icons.Rounded.Equalizer, stringResource(R.string.player_audio_effects), dim, c.onAudioEffects)
        NpButton.SHARE -> button(Icons.Rounded.Share, stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_share), dim) { c.onSheet(Sheet.SHARE) }
        NpButton.AB_REPEAT -> NpIconButton(onClick = c.viewModel::cycleAbRepeat, onLongClick = long, modifier = modifier, size = buttonSize) {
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
                c.song.id <= 0 -> LocalNpInk.current.copy(alpha = 0.3f)
                fav -> if (npInkIsDark()) Color(0xFFAD1457) else Color(0xFFFF5C8A)
                else -> LocalNpInk.current
            }
            button(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, stringResource(R.string.player_favorite), tint, c.viewModel::toggleFavorite)
        }
        NpButton.SHUFFLE -> button(Icons.Rounded.Shuffle, stringResource(if (state.shuffled) R.string.player_a11y_shuffle_on else R.string.player_a11y_shuffle_off), if (state.shuffled) LocalNpInk.current else LocalNpInk.current.copy(alpha = 0.45f), c.viewModel::toggleShuffle)
        NpButton.REPEAT -> button(
            if (state.repeat == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            stringResource(
                when (state.repeat) {
                    RepeatMode.OFF -> R.string.player_a11y_repeat_off
                    RepeatMode.ALL -> R.string.player_a11y_repeat_all
                    RepeatMode.ONE -> R.string.player_a11y_repeat_one
                },
            ),
            if (state.repeat == RepeatMode.OFF) LocalNpInk.current.copy(alpha = 0.45f) else LocalNpInk.current,
            c.viewModel::cycleRepeat,
        )
        NpButton.LOOK -> button(Icons.Rounded.Palette, stringResource(R.string.player_look), dim) { c.onSheet(Sheet.LOOK) }
        NpButton.SETTINGS -> button(Icons.Rounded.Settings, stringResource(R.string.np_btn_settings), dim, c.onOpenSettings)
        NpButton.DESKTOP_LYRICS -> {
            val desktop = rememberDesktopLyricsToggle(c.viewModel)
            button(Icons.Rounded.Subtitles, stringResource(R.string.player_desktop_lyrics), if (desktop.on) on else dim, desktop.toggle)
        }
        NpButton.SPACE -> if (c.editing) {
            Box(modifier.size(buttonSize), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.np_btn_space_short), style = MaterialTheme.typography.labelMedium, color = LocalNpInk.current.copy(alpha = 0.6f))
            }
        } else {
            Spacer(modifier.size(buttonSize))
        }
    }
}

@Composable
internal fun NpTopBar(
    album: String?,
    queuePosition: String?,
    onCollapse: () -> Unit,
    ab: AbRepeat?,
    onAb: () -> Unit,
    onAbClear: () -> Unit,
    onAlbum: (() -> Unit)?,
    more: @Composable () -> Unit,
    song: Song? = null,
    direction: Int = 1,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).reachOut(start = iconInset(48.dp, 32.dp, CHEVRON_GLYPH_INSET), end = iconInset(48.dp, 24.dp, MENU_GLYPH_INSET)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NpCollapseButton(onCollapse)
        if (ab != null) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { AbRepeatChip(ab, onAb, onAbClear) }
        } else {
            // The album (tap to open it) and where this song is in the queue.
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .then(if (album != null && onAlbum != null) Modifier.clickable(onClick = onAlbum) else Modifier)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val albumText: @Composable (String?) -> Unit = { name ->
                    Text(
                        name ?: stringResource(R.string.player_now_playing),
                        style = glowing(MaterialTheme.typography.labelLarge),
                        color = LocalNpInk.current.copy(alpha = 0.9f),
                        maxLines = 1,
                        modifier = Modifier.basicMarquee(initialDelayMillis = 2_000),
                    )
                }
                // Changes with the song like its title does (and goes along with a swipe on the art).
                if (song != null) {
                    SongSwap(song, direction, shift = 0.15f, enterScale = 1f, exitScale = 1f, follow = SwipeFollow.TEXT) { s -> albumText(s.album?.takeIf { it.isNotBlank() }) }
                } else {
                    albumText(album)
                }
                if (queuePosition != null) {
                    Text(queuePosition, style = glowing(MaterialTheme.typography.labelSmall), color = LocalNpInk.current.copy(alpha = 0.6f), maxLines = 1)
                }
            }
        }
        more()
    }
}

@Composable
internal fun NpCollapseButton(onCollapse: () -> Unit, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    IconButton(onClick = onCollapse, modifier = modifier.size(size)) {
        NpGlowIcon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.player_close), tint = LocalNpInk.current, modifier = Modifier.size(32.dp * (size / 48.dp)))
    }
}

/** The A-B loop being set or played: tap moves it on (set B, clear), × clears it. */
@Composable
internal fun AbRepeatChip(ab: AbRepeat, onAb: () -> Unit, onAbClear: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(LocalNpInk.current.copy(alpha = 0.18f)).clickable(onClick = onAb).padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "A ${formatDuration(ab.startMs)} → B ${ab.endMs?.let { formatDuration(it) } ?: "…"}",
            style = MaterialTheme.typography.labelLarge, color = LocalNpInk.current, maxLines = 1,
        )
        IconButton(onClick = onAbClear, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Rounded.Close, stringResource(R.string.player_ab_clear), tint = LocalNpInk.current, modifier = Modifier.size(18.dp))
        }
    }
}

/** The ⋮ menu of Now Playing: every action, grouped (playback, lyrics, this song), whatever buttons the page shows. */
@Composable
internal fun NpMoreMenu(
    viewModel: PlayerViewModel,
    onQueue: () -> Unit,
    onSleep: () -> Unit,
    onInfo: () -> Unit,
    onSpeed: () -> Unit,
    onLyricsOffset: (() -> Unit)?,
    onEditLyrics: (() -> Unit)?,
    onLook: () -> Unit,
    onShare: () -> Unit,
    onAddToPlaylist: (() -> Unit)?,
    onAudioEffects: () -> Unit,
    onEditTags: (() -> Unit)?,
    ab: AbRepeat?,
    onAb: () -> Unit,
    onAlbum: (() -> Unit)?,
    onArtist: (() -> Unit)?,
) {
    var menu by remember { mutableStateOf(false) }
    val sleep by viewModel.sleepTimer.collectAsStateWithLifecycle()
    val desktop = rememberDesktopLyricsToggle(viewModel)
    Box {
        IconButton(onClick = { menu = true }) { NpGlowIcon(Icons.Rounded.MoreVert, stringResource(R.string.player_more), tint = LocalNpInk.current) }
        SwanDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.player_look)) }, onClick = { menu = false; onLook() })
            MenuDivider()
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
            MenuDivider()
            DropdownMenuItem(
                text = { Text(stringResource(R.string.player_desktop_lyrics)) },
                trailingIcon = { Switch(checked = desktop.on, onCheckedChange = null, modifier = Modifier.scale(0.8f)) },
                onClick = { menu = false; desktop.toggle() },
            )
            onLyricsOffset?.let { DropdownMenuItem(text = { Text(stringResource(R.string.player_lyrics_offset_menu)) }, onClick = { menu = false; it() }) }
            onEditLyrics?.let { DropdownMenuItem(text = { Text(stringResource(R.string.lyrics_editor_menu)) }, onClick = { menu = false; it() }) }
            MenuDivider()
            onAddToPlaylist?.let { DropdownMenuItem(text = { Text(stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_add_to_playlist)) }, onClick = { menu = false; it() }) }
            DropdownMenuItem(text = { Text(stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_share)) }, onClick = { menu = false; onShare() })
            DropdownMenuItem(text = { Text(stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_song_info)) }, onClick = { menu = false; onInfo() })
            onEditTags?.let { DropdownMenuItem(text = { Text(stringResource(R.string.player_edit_tags)) }, onClick = { menu = false; it() }) }
            onAlbum?.let { DropdownMenuItem(text = { Text(stringResource(R.string.player_go_album)) }, onClick = { menu = false; it() }) }
            onArtist?.let { DropdownMenuItem(text = { Text(stringResource(R.string.player_go_artist)) }, onClick = { menu = false; it() }) }
        }
    }
}

@Composable
internal fun NpInfo(c: NpCommon) {
    val align = rememberTitleAlign(c)
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    val end = align.text == TextAlign.End
    // The title's button reaches out like the rows of buttons do (the title itself stays in line).
    val button = c.editing || ui.npLayout[NpLayout.Slot.Title] != null
    val reach = if (button) iconInset(48.dp, 28.dp) else 0.dp
    // Centered, the space balancing the button reaches out as far, so the title stays in the middle.
    val centered = align.text == TextAlign.Center
    Row(Modifier.reachOut(start = if (end || centered) reach else 0.dp, end = if (end) 0.dp else reach), verticalAlignment = Alignment.CenterVertically) {
        // Lined up at the end, the title button moves to the start; centered, the title stays in the middle of the page.
        if (end) {
            NpSlotView(c, NpLayout.Slot.Title, iconSize = 28.dp)
        } else if (align.text == TextAlign.Center && (c.editing || ui.npLayout[NpLayout.Slot.Title] != null)) {
            Spacer(Modifier.size(48.dp))
        }
        SongSwap(c.song, c.skipDirection, Modifier.weight(1f), shift = 0.15f, enterScale = 1f, exitScale = 1f, contentAlignment = align.box, follow = SwipeFollow.TEXT) { song ->
            Column(
                Modifier.fillMaxWidth().combinedClickable(onClick = {}, onLongClick = { c.onCustomize(NpSection.TITLE) }, indication = null, interactionSource = null),
                horizontalAlignment = align.horizontal,
            ) {
                // Long titles scroll instead of being cut off.
                Text(
                    song.title, style = MaterialTheme.typography.headlineSmall.scaled(ui.titleSize.scale), color = LocalNpInk.current, maxLines = 1,
                    modifier = Modifier.basicMarquee(initialDelayMillis = 2_000),
                )
                Spacer(Modifier.height(2.dp))
                NpArtist(c, song, MaterialTheme.typography.titleMedium.scaled(ui.titleSize.scale))
            }
        }
        if (!end) NpSlotView(c, NpLayout.Slot.Title, iconSize = 28.dp)
    }
}

/** The song's artist: tap to open their page; with several artists, pick one. */
@Composable
internal fun NpArtist(c: NpCommon, song: Song, style: TextStyle, modifier: Modifier = Modifier) {
    val artists = remember(song.artist) { song.artist.split(" / ").map { it.trim() }.filter { it.isNotEmpty() && it != "<unknown>" } }
    var pick by remember { mutableStateOf(false) }
    Box(modifier) {
        Text(
            song.artist.ifBlank { stringResource(R.string.player_unknown_artist) },
            style = style, color = LocalNpInk.current.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).combinedClickable(
                enabled = artists.isNotEmpty() && !c.editing,
                onClick = { if (artists.size == 1) c.onOpenArtist(artists[0]) else pick = true },
                onLongClick = { c.onCustomize(NpSection.TITLE) },
            ),
        )
        SwanDropdownMenu(expanded = pick, onDismissRequest = { pick = false }) {
            val artistCover by c.viewModel.artistCover.collectAsStateWithLifecycle()
            artists.forEach { name ->
                DropdownMenuItem(
                    text = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { ArtistAvatar(artistCover(name), name) },
                    onClick = { pick = false; c.onOpenArtist(name) },
                )
            }
        }
    }
}

/** Icon button that also opens the "what to show" sheet on long-press. */
@Composable
internal fun NpIconButton(onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 48.dp, content: @Composable () -> Unit) {
    Box(
        modifier.size(size).clip(CircleShape).combinedClickable(onClick = onClick, onLongClick = onLongClick, role = Role.Button),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** [compact]: a thinner bar closer to what is above it, for short screens (a phone on its side with lyrics shown). */
@Composable
internal fun NpSeek(c: NpCommon, modifier: Modifier = Modifier, compact: Boolean = false) {
    val state by c.viewModel.state.collectAsStateWithLifecycle()
    val position by c.viewModel.collectPosition()
    val duration = state.durationMs.coerceAtLeast(1)
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    val real by c.viewModel.waveform.collectAsStateWithLifecycle()
    // Low placeholder bars rise into the real envelope once it has been computed (cached after the first play).
    val placeholder = remember { FloatArray(WaveformRepository.POINTS) { 0.12f } }
    val mix = remember(c.song.id) { Animatable(0f) }
    LaunchedEffect(c.song.id, real) { if (real != null) mix.animateTo(1f, tween(Motion.COLOR_BLEND_MS)) }
    val target = real
    val waveform = if (target == null || target.size != placeholder.size) placeholder
    else FloatArray(placeholder.size) { placeholder[it] + (target[it] - placeholder[it]) * mix.value }
    val accent = LocalCoverColors.current?.vibrant
    // Time runs left to right whatever the language: the bar and its times aren't mirrored.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Column(modifier.padding(top = if (compact) 4.dp else 16.dp)) {
        StyledSeekBar(
            style = runCatching { SeekStyle.valueOf(ui.seekBarStyle.name) }.getOrDefault(SeekStyle.WAVEFORM),
            amplitudes = waveform,
            progress = (position.toFloat() / duration).coerceIn(0f, 1f),
            onSeek = { c.viewModel.seekTo((it * duration).toLong()) },
            playing = state.isPlaying,
            height = if (compact) 32.dp else 40.dp,
            playedColor = if (ui.seekBarStyle == SeekBarStyle.GLOW && accent != null) lerp(accent, LocalNpInk.current, 0.35f) else LocalNpInk.current,
            remainingColor = LocalNpInk.current.copy(alpha = 0.28f),
        )
        // The waveform's tallest bars reach the bottom of the bar, where the other styles leave room under their line.
        val gap = if (ui.seekBarStyle == SeekBarStyle.WAVEFORM) (if (compact) 8.dp else 10.dp) else 4.dp
        Row(Modifier.fillMaxWidth().padding(top = gap)) {
            Text(formatDuration(position), style = MaterialTheme.typography.labelMedium, color = LocalNpInk.current.copy(alpha = 0.7f))
            Box(Modifier.weight(1f).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                if (ui.npShowQuality) {
                    val output = if (QualityField.OUTPUT in ui.npQualityFields) rememberOutputDevice(c.viewModel).name else null
                    Text(
                        qualityText(c.song, ui.npQualityFields, output).ifEmpty { " " }, style = MaterialTheme.typography.labelMedium, color = LocalNpInk.current.copy(alpha = 0.55f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        // Long-press: choose what this line shows.
                        modifier = Modifier.clip(RoundedCornerShape(6.dp))
                            .combinedClickable(onClick = { c.onSheet(Sheet.INFO) }, onLongClick = { c.onCustomize(NpSection.QUALITY) }),
                    )
                }
            }
            Text(formatDuration(duration), style = MaterialTheme.typography.labelMedium, color = LocalNpInk.current.copy(alpha = 0.7f))
        }
    }
    }
}

/** Previous, play / pause, next and the two side slots. [compact]: smaller, for short screens. */
@Composable
internal fun NpControls(c: NpCommon, modifier: Modifier = Modifier, compact: Boolean = false) {
    val state by c.viewModel.state.collectAsStateWithLifecycle()
    // Read in the layer (not during composition), so the animation doesn't recompose the controls every frame.
    val playScale = animateFloatAsState(if (state.isPlaying) 1f else 0.92f, label = "playScale")
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    val sides = c.editing || ui.npLayout.left != null || ui.npLayout.right != null
    val skip = if (compact) 48.dp else 56.dp
    val skipIcon = if (compact) 34.dp else 44.dp
    val filled = ui.npPlayButtonFilled
    val play = when {
        !filled -> skip
        compact -> 60.dp
        else -> 80.dp
    }
    // Like the seek bar, previous and next keep their places right to left.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Row(
        modifier.fillMaxWidth().padding(top = if (compact) 4.dp else 14.dp).then(if (sides) Modifier.reachOut(iconInset(48.dp, 24.dp)) else Modifier),
        horizontalArrangement = if (sides) Arrangement.SpaceBetween else Arrangement.spacedBy(if (compact) 20.dp else 28.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (sides) NpSlotView(c, NpLayout.Slot.Left, keepSpace = true)
        IconButton(onClick = c.viewModel::previous, modifier = Modifier.size(skip)) {
            Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.player_previous), tint = LocalNpInk.current, modifier = Modifier.size(skipIcon))
        }
        Box(
            Modifier.size(play).graphicsLayer { if (filled) { scaleX = playScale.value; scaleY = playScale.value } }
                .clip(if (filled) RoundedCornerShape(if (state.isPlaying) play * 0.35f else play / 2) else CircleShape)
                .then(if (filled) Modifier.background(LocalNpInk.current) else Modifier)
                .combinedClickable(onClick = c.viewModel::togglePlay, onLongClick = { c.onCustomize(NpSection.CONTROLS) }),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                stringResource(if (state.isPlaying) R.string.player_pause else R.string.player_play),
                // Without a backdrop, play / pause matches previous and next instead of towering over them.
                tint = if (!filled) LocalNpInk.current else if (npInkIsDark()) LocalNpInk.current else Color.Black, modifier = Modifier.size(skipIcon),
            )
        }
        IconButton(onClick = c.viewModel::next, modifier = Modifier.size(skip)) {
            Icon(Icons.Rounded.SkipNext, stringResource(R.string.player_next), tint = LocalNpInk.current, modifier = Modifier.size(skipIcon))
        }
        if (sides) NpSlotView(c, NpLayout.Slot.Right, keepSpace = true)
    }
    }
}

@Composable
internal fun NpBottomRow(c: NpCommon, lyricsActive: Boolean = false) {
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    if (c.editing) {
        NpBottomRowEditor(c, ui.npLayout.bottom)
        return
    }
    Row(
        Modifier.fillMaxWidth().padding(bottom = 12.dp).reachOut(iconInset(48.dp, 24.dp)),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
    ) {
        ui.npLayout.bottom.forEach { b -> NpAction(c, b, compact = false, lyricsActive = lyricsActive) }
    }
}

/** Bottom row in edit mode: drag a button to reorder, tap it to change it, + adds one (up to five). */
@Composable
internal fun NpBottomRowEditor(c: NpCommon, buttons: List<NpButton>) {
    var items by remember(buttons) { mutableStateOf(buttons) }
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        BoxWithConstraints(Modifier.weight(1f)) {
            // Spread out like the row they edit, but as an explicit gap: the buttons a dragged one passes step aside by
            // its width plus the gap, a whole slot, so nothing jumps when it's dropped (with "space between" they moved
            // by its width alone, then leapt the rest of the way).
            val gap = if (items.size > 1) ((maxWidth - EDIT_SLOT * items.size) / (items.size - 1)).coerceAtLeast(0.dp) else 0.dp
            sh.calvin.reorderable.ReorderableRow(
                list = items,
                onSettle = { from, to ->
                    items = items.toMutableList().apply { add(to, removeAt(from)) }
                    c.viewModel.updateUi { it.copy(npLayout = it.npLayout.moveBottom(from, to)) }
                },
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.CenterVertically,
            ) { index, b, _ ->
                androidx.compose.runtime.key(b, if (b == NpButton.SPACE) index else -1) {
                    ReorderableItem(Modifier.width(EDIT_SLOT)) {
                        EditFrame(onClick = { c.onEditSlot(NpLayout.Slot.Bottom(index)) }, modifier = Modifier.draggableHandle()) {
                            NpAction(c, b, compact = true)
                        }
                    }
                }
            }
        }
        if (items.size < MAX_NP_BUTTONS) EditFrame(onClick = { c.onEditSlot(NpLayout.Slot.Bottom(items.size)) }, modifier = Modifier.padding(start = 8.dp)) { EmptySlot() }
    }
}

/** A button in its edit frame: the 48 dp button and the frame's padding. */
private val EDIT_SLOT = 52.dp

internal class DesktopLyricsToggle(val on: Boolean, val toggle: () -> Unit)

/**
 * Floating lyrics on / off from Now Playing. They stay hidden over Now Playing itself, so a toast says where they
 * appear; without the "display over other apps" permission its settings page opens first.
 */
@Composable
internal fun rememberDesktopLyricsToggle(viewModel: PlayerViewModel): DesktopLyricsToggle {
    val on by viewModel.desktopLyrics.collectAsStateWithLifecycle()
    val context = LocalContext.current
    return DesktopLyricsToggle(on) {
        when {
            on -> {
                viewModel.setDesktopLyrics(false)
                Toast.makeText(context, R.string.player_desktop_off, Toast.LENGTH_SHORT).show()
            }
            !android.provider.Settings.canDrawOverlays(context) -> {
                // Switched on now (as in Settings), so they appear as soon as the permission is granted.
                viewModel.setDesktopLyrics(true)
                Toast.makeText(context, R.string.player_overlay_permission, Toast.LENGTH_LONG).show()
                runCatching {
                    context.startActivity(
                        Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
                    )
                }
            }
            else -> {
                viewModel.setDesktopLyrics(true)
                Toast.makeText(context, R.string.player_desktop_on, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

/** Time left on the sleep timer, ticking each second. */
@Composable
internal fun SleepRemaining(timer: SleepTimer) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(timer) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    Text(formatDuration((timer.endsAt - now).coerceAtLeast(0)), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
}

/** Small artist picture for menus that list several artists, so they can be told apart at a glance. */
@Composable
internal fun ArtistAvatar(cover: ArtworkRef?, name: String) {
    CoverImage(
        cover, name, LocalSwanMetrics.current.artistShape, Modifier.size(28.dp), sizePx = 96,
    )
}

/**
 * [PlayerViewModel.position] starting from the player's actual position: the shared state can still hold an old
 * value (0 on a cold start) for the first frames, which made the time and the seek bar jump once.
 */
@Composable
internal fun PlayerViewModel.collectPosition(): State<Long> {
    val initial = remember { positionNow() }
    return position.collectAsStateWithLifecycle(initialValue = initial)
}

/** [this] with its size (and line height) multiplied by [factor]. */
internal fun TextStyle.scaled(factor: Float): TextStyle =
    if (factor == 1f) this else copy(fontSize = fontSize * factor, lineHeight = if (lineHeight.isSp) lineHeight * factor else lineHeight)

/**
 * Lets a row of buttons reach [start] and [end] past the edges of the column it's in, so that the icons at its ends,
 * not their larger touch areas, line up with the title, the lyrics and the seek bar above and below them.
 */
internal fun Modifier.reachOut(start: Dp, end: Dp = start): Modifier = layout { measurable, constraints ->
    val s = start.roundToPx()
    val e = end.roundToPx()
    if (!constraints.hasBoundedWidth || s + e == 0) {
        val p = measurable.measure(constraints)
        return@layout layout(p.width, p.height) { p.place(0, 0) }
    }
    val p = measurable.measure(constraints.copy(minWidth = constraints.minWidth + s + e, maxWidth = constraints.maxWidth + s + e))
    layout((p.width - s - e).coerceIn(constraints.minWidth, constraints.maxWidth), p.height) { p.placeRelative(-s, 0) }
}

/** How far a [size] icon button's own padding keeps its icon from its edge ([icon] wide, drawn [glyph] of it in). */
internal fun iconInset(size: Dp, icon: Dp, glyph: Float = ICON_GLYPH_INSET): Dp = (size - icon) / 2 + icon * glyph

/** Most icons leave about a twelfth of their width clear at the sides. */
internal const val ICON_GLYPH_INSET = 1f / 12
/** The collapse chevron is narrower: nearly a third of its width is clear at each side. */
internal const val CHEVRON_GLYPH_INSET = 0.3f
/** The menu's three dots are a narrow column in the middle of their icon. */
internal const val MENU_GLYPH_INSET = 0.35f
