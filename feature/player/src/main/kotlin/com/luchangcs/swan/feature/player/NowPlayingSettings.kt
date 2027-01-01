package com.luchangcs.swan.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOn
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.data.settings.FullCoverPage
import com.luchangcs.swan.core.data.settings.LyricsAlign
import com.luchangcs.swan.core.data.settings.LyricsSize
import com.luchangcs.swan.core.data.settings.MAX_NP_BUTTONS
import com.luchangcs.swan.core.data.settings.NowPlayingStyle
import com.luchangcs.swan.core.data.settings.NpBackground
import com.luchangcs.swan.core.data.settings.NpButton
import com.luchangcs.swan.core.data.settings.NpLayout
import com.luchangcs.swan.core.data.settings.QualityField
import com.luchangcs.swan.core.data.settings.SeekBarStyle
import com.luchangcs.swan.core.data.settings.TitleAlign
import com.luchangcs.swan.core.data.settings.TitleSize
import com.luchangcs.swan.core.data.settings.UiSettings
import com.luchangcs.swan.core.data.settings.VisualizerStyle
import com.luchangcs.swan.core.designsystem.component.SeekStyle
import com.luchangcs.swan.core.designsystem.component.SettingsBlock
import com.luchangcs.swan.core.designsystem.component.SettingsDependents
import com.luchangcs.swan.core.designsystem.component.SettingsGroup
import com.luchangcs.swan.core.designsystem.component.SettingsSlider
import com.luchangcs.swan.core.designsystem.component.SettingsSwitch
import com.luchangcs.swan.core.designsystem.component.StyledSeekBar
import com.luchangcs.swan.core.designsystem.component.SwanIcons
import com.luchangcs.swan.core.designsystem.component.pseudoWaveform
import com.luchangcs.swan.core.designsystem.component.rememberBlockedHint
import com.luchangcs.swan.core.designsystem.component.shadersSupported
import kotlin.math.roundToInt

/** The parts of Now Playing that open their own settings on a long-press; each is a group of [NowPlayingSettings]. */
enum class NpSection { TITLE, LYRICS, QUALITY, CONTROLS }

/**
 * Every Now Playing setting, in the groups Settings › Appearance › Now Playing shows. Now Playing's own sheet shows the
 * same, so each setting has one place and one name. What belongs to one style only (the record's center hole, the full
 * cover's page, the visualizer's effect) shows under that style while it is chosen. [buttons]: the button editor of
 * the place it's shown in (a list in Settings; Now Playing edits its buttons in place). [previewPlaying]: the seek bar
 * previews move as when playing.
 */
@Composable
fun NowPlayingSettings(
    ui: UiSettings,
    update: ((UiSettings) -> UiSettings) -> Unit,
    previewPlaying: Boolean = false,
    buttons: @Composable ColumnScope.() -> Unit,
) {
    SettingsGroup(stringResource(R.string.player_style)) {
        ChipsRow(NowPlayingStyle.entries, ui.nowPlayingStyle, { styleLabel(it) }) { v -> update { it.copy(nowPlayingStyle = v) } }
        when (ui.nowPlayingStyle) {
            NowPlayingStyle.VINYL -> SettingsSwitch(stringResource(R.string.player_vinyl_hole), null, ui.vinylHole) { v -> update { it.copy(vinylHole = v) } }
            NowPlayingStyle.FULLBLEED -> SettingsBlock(stringResource(R.string.player_full_cover_page), summary = stringResource(R.string.player_full_cover_page_hint)) {
                Chips(FullCoverPage.entries, ui.fullCoverPage, { fullCoverPageLabel(it) }) { v -> update { it.copy(fullCoverPage = v) } }
            }
            NowPlayingStyle.VISUALIZER -> SettingsBlock(stringResource(R.string.player_visualizer_style), summary = stringResource(R.string.player_visualizer_hint)) {
                Chips(VisualizerStyle.entries.filter { it != VisualizerStyle.NEBULA || shadersSupported }, ui.visualizerStyle, { visualizerLabel(it) }) { v ->
                    update { it.copy(visualizerStyle = v) }
                }
            }
            NowPlayingStyle.CARD, NowPlayingStyle.LYRICS -> Unit
        }
    }
    // The full cover has no backdrop: what shows under it is its page, chosen under the style above.
    if (ui.nowPlayingStyle != NowPlayingStyle.FULLBLEED) {
        SettingsGroup(stringResource(R.string.player_background)) {
            ChipsRow(NpBackground.entries, ui.npBackground, { backgroundLabel(it) }) { v -> update { it.copy(npBackground = v) } }
            if (ui.npBackground == NpBackground.BLUR) {
                var blur by remember(ui.npBlurDp) { mutableFloatStateOf(ui.npBlurDp.toFloat()) }
                SettingsSlider(
                    stringResource(R.string.player_blur), blur, 0f..160f, "${blur.toInt()}",
                    onChangeFinished = { update { it.copy(npBlurDp = blur.toInt()) } },
                ) { blur = (it / 10).roundToInt() * 10f }
            }
        }
    }
    NpSection.entries.forEach { NpSectionSettings(it, ui, update, previewPlaying) }
    SettingsGroup(stringResource(R.string.np_group_gestures)) {
        SettingsSwitch(stringResource(R.string.np_swipe_skip), stringResource(R.string.np_swipe_skip_desc), ui.npSwipeSkip) { v -> update { it.copy(npSwipeSkip = v) } }
        SettingsSwitch(stringResource(R.string.np_hide_status_bar), stringResource(R.string.np_hide_status_bar_desc), ui.npHideStatusBar) { v -> update { it.copy(npHideStatusBar = v) } }
    }
    SettingsGroup(stringResource(R.string.np_group_buttons), content = buttons)
}

/**
 * The settings of one part of Now Playing, as a group: all of them show in [NowPlayingSettings], and a long-press on
 * that part shows its group alone. [quality]: the audio info line as it reads now, shown with its switch.
 */
@Composable
fun NpSectionSettings(
    section: NpSection,
    ui: UiSettings,
    update: ((UiSettings) -> UiSettings) -> Unit,
    previewPlaying: Boolean = false,
    quality: String? = null,
) {
    when (section) {
        NpSection.TITLE -> SettingsGroup(stringResource(R.string.np_group_title)) {
            SettingsBlock(stringResource(R.string.player_title_align)) {
                AlignChips(TitleAlign.entries, ui.titleAlign, { it.name }) { v -> update { it.copy(titleAlign = v) } }
            }
            SettingsBlock(stringResource(R.string.player_title_size), summary = stringResource(R.string.player_title_size_desc)) {
                Chips(TitleSize.entries, ui.titleSize, { titleSizeLabel(it) }) { v -> update { it.copy(titleSize = v) } }
            }
            SettingsSwitch(stringResource(R.string.np_queue_position), stringResource(R.string.np_queue_position_desc), ui.npQueuePosition) { v ->
                update { it.copy(npQueuePosition = v) }
            }
        }
        NpSection.LYRICS -> SettingsGroup(stringResource(R.string.player_lyrics)) {
            SettingsSwitch(stringResource(R.string.np_lyric_line), stringResource(R.string.np_lyric_line_desc), ui.npLyricLine) { v -> update { it.copy(npLyricLine = v) } }
            SettingsSwitch(stringResource(R.string.np_lyrics_karaoke), stringResource(R.string.np_lyrics_karaoke_desc), ui.lyricsWordByWord) { v ->
                update { it.copy(lyricsWordByWord = v) }
            }
            SettingsBlock(stringResource(R.string.player_lyrics_size)) {
                Chips(LyricsSize.entries, ui.lyricsSize, { lyricsSizeLabel(it) }) { v -> update { it.copy(lyricsSize = v) } }
            }
            SettingsBlock(stringResource(R.string.player_lyrics_align)) {
                AlignChips(LyricsAlign.entries, ui.lyricsAlign, { it.name }) { v -> update { it.copy(lyricsAlign = v) } }
            }
        }
        NpSection.QUALITY -> SettingsGroup(stringResource(R.string.np_quality_title)) {
            val name = stringResource(R.string.np_show_quality)
            SettingsSwitch(name, quality?.takeIf { ui.npShowQuality } ?: stringResource(R.string.np_show_quality_desc), ui.npShowQuality) { v ->
                update { it.copy(npShowQuality = v) }
            }
            SettingsDependents(ui.npShowQuality, rememberBlockedHint(name)) {
                SettingsBlock(stringResource(R.string.np_quality_fields)) {
                    QualityFieldChips(ui.npQualityFields) { f -> update { it.copy(npQualityFields = f) } }
                }
            }
        }
        NpSection.CONTROLS -> SettingsGroup(stringResource(R.string.np_group_controls)) {
            SettingsSwitch(stringResource(R.string.np_play_filled), null, ui.npPlayButtonFilled) { v -> update { it.copy(npPlayButtonFilled = v) } }
            SettingsBlock(stringResource(R.string.player_seek_style)) {
                SeekStylePreviews(ui.seekBarStyle, previewPlaying) { v -> update { it.copy(seekBarStyle = v) } }
            }
        }
    }
}

/**
 * The bottom row's buttons as a list to reorder, remove from and add to (the buttons beside the title and the play
 * controls are chosen on Now Playing itself).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NpButtonsList(layout: NpLayout, onLayout: (NpLayout) -> Unit) {
    val buttons = layout.bottom
    fun onChange(list: List<NpButton>) = onLayout(layout.copy(bottom = list))
    SettingsBlock(stringResource(R.string.np_buttons_bottom, MAX_NP_BUTTONS), summary = stringResource(R.string.np_buttons_hint)) {
        buttons.forEachIndexed { i, b ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(npButtonIcon(b), null, Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text(npButtonName(b), Modifier.weight(1f))
                IconButton(onClick = { onChange(buttons.toMutableList().apply { add(i - 1, removeAt(i)) }) }, enabled = i > 0) {
                    Icon(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.np_btn_up))
                }
                IconButton(onClick = { onChange(buttons.toMutableList().apply { add(i + 1, removeAt(i)) }) }, enabled = i < buttons.lastIndex) {
                    Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.np_btn_down))
                }
                IconButton(onClick = { onChange(buttons - b) }, enabled = buttons.size > 1) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.np_btn_remove))
                }
            }
        }
        val available = NpButton.entries - buttons.toSet() - setOfNotNull(layout.title, layout.left, layout.right)
        if (available.isNotEmpty() && buttons.size < MAX_NP_BUTTONS) {
            Text(stringResource(R.string.np_buttons_available), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                available.forEach { b ->
                    AssistChip(onClick = { onChange(buttons + b) }, label = { Text(npButtonName(b)) }, leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)) })
                }
            }
        }
        if (layout != NpLayout()) {
            OutlinedButton(onClick = { onLayout(NpLayout()) }, modifier = Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.np_customize_reset)) }
        }
    }
}

/** What the audio info line under the seek bar shows. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QualityFieldChips(fields: Set<QualityField>, onChange: (Set<QualityField>) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        QualityField.entries.forEach { field ->
            val on = field in fields
            FilterChip(selected = on, onClick = { onChange(if (on) fields - field else fields + field) }, label = { Text(qualityFieldLabel(field)) })
        }
    }
}

@Composable
private fun qualityFieldLabel(f: QualityField) = stringResource(
    when (f) {
        QualityField.FORMAT -> R.string.np_quality_format
        QualityField.BIT_DEPTH -> R.string.np_quality_bit_depth
        QualityField.SAMPLE_RATE -> R.string.np_quality_sample_rate
        QualityField.BITRATE -> R.string.np_quality_bitrate
        QualityField.OUTPUT -> R.string.np_quality_output
    },
)

@Composable
private fun SeekStylePreviews(selected: SeekBarStyle, playing: Boolean, onPick: (SeekBarStyle) -> Unit) {
    val waveform = remember { pseudoWaveform(7) }
    SeekBarStyle.entries.forEach { st ->
        val on = selected == st
        Column(
            Modifier.padding(vertical = 3.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable { onPick(st) }
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Text(seekStyleLabel(st), style = MaterialTheme.typography.labelLarge, color = if (on) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface)
            StyledSeekBar(
                style = SeekStyle.valueOf(st.name),
                progress = 0.42f, onSeek = {}, playing = playing, amplitudes = waveform, height = 32.dp, interactive = false,
                playedColor = MaterialTheme.colorScheme.primary, remainingColor = MaterialTheme.colorScheme.outlineVariant,
            )
        }
    }
}

/** Chips right under a group's title, with the same inset as a row's content. */
@Composable
private fun <T> ChipsRow(options: List<T>, selected: T, label: @Composable (T) -> String, onPick: (T) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { Chips(options, selected, label, onPick) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Chips(options: List<T>, selected: T, label: @Composable (T) -> String, onPick: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> FilterChip(selected = o == selected, onClick = { onPick(o) }, label = { Text(label(o)) }) }
    }
}

/** Start / center / end, labelled left and right as they look (right to left, the start is on the right). */
@Composable
private fun <T> AlignChips(options: List<T>, selected: T, name: (T) -> String, onPick: (T) -> Unit) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Chips(options, selected, {
        stringResource(
            when (name(it)) {
                "START" -> if (rtl) R.string.player_lyrics_align_end else R.string.player_lyrics_align_start
                "END" -> if (rtl) R.string.player_lyrics_align_start else R.string.player_lyrics_align_end
                else -> R.string.player_lyrics_align_center
            },
        )
    }, onPick)
}

@Composable
fun styleLabel(st: NowPlayingStyle) = stringResource(
    when (st) {
        NowPlayingStyle.CARD -> R.string.player_style_card
        NowPlayingStyle.VINYL -> R.string.player_style_vinyl
        NowPlayingStyle.FULLBLEED -> R.string.player_style_fullbleed
        NowPlayingStyle.VISUALIZER -> R.string.player_style_visualizer
        NowPlayingStyle.LYRICS -> R.string.player_style_lyrics
    },
)

@Composable
fun seekStyleLabel(st: SeekBarStyle) = stringResource(
    when (st) {
        SeekBarStyle.WAVEFORM -> R.string.seek_waveform
        SeekBarStyle.CLASSIC -> R.string.seek_classic
        SeekBarStyle.SQUIGGLE -> R.string.seek_squiggle
        SeekBarStyle.PILL -> R.string.seek_pill
        SeekBarStyle.DOTS -> R.string.seek_dots
        SeekBarStyle.GLOW -> R.string.seek_glow
    },
)

@Composable
private fun fullCoverPageLabel(p: FullCoverPage) = stringResource(
    when (p) {
        FullCoverPage.COVER -> R.string.player_full_cover_page_cover
        FullCoverPage.THEME -> R.string.player_full_cover_page_theme
        FullCoverPage.DARK -> R.string.player_full_cover_page_dark
    },
)

@Composable
fun backgroundLabel(b: NpBackground) = stringResource(
    when (b) {
        NpBackground.FLOW -> R.string.bg_flow
        NpBackground.BLUR -> R.string.bg_blur
        NpBackground.SOLID -> R.string.bg_solid
    },
)

@Composable
fun visualizerLabel(v: VisualizerStyle) = stringResource(
    when (v) {
        VisualizerStyle.RING -> R.string.vis_ring
        VisualizerStyle.BARS -> R.string.vis_bars
        VisualizerStyle.SCOPE -> R.string.vis_scope
        VisualizerStyle.PARTICLES -> R.string.vis_particles
        VisualizerStyle.NEBULA -> R.string.vis_nebula
        VisualizerStyle.DOTS -> R.string.vis_dots
        VisualizerStyle.RIPPLE -> R.string.vis_ripple
        VisualizerStyle.AURORA -> R.string.vis_aurora
        VisualizerStyle.BLOOM -> R.string.vis_bloom
        VisualizerStyle.FLAMES -> R.string.vis_flames
        VisualizerStyle.MIST -> R.string.vis_mist
        VisualizerStyle.KALEIDO -> R.string.vis_kaleido
    },
)

@Composable
private fun titleSizeLabel(s: TitleSize) = stringResource(
    when (s) {
        TitleSize.SMALL -> R.string.player_lyrics_small
        TitleSize.MEDIUM -> R.string.player_lyrics_medium
        TitleSize.LARGE -> R.string.player_lyrics_large
        TitleSize.XLARGE -> R.string.player_size_xlarge
    },
)

@Composable
private fun lyricsSizeLabel(s: LyricsSize) = stringResource(
    when (s) {
        LyricsSize.SMALL -> R.string.player_lyrics_small
        LyricsSize.MEDIUM -> R.string.player_lyrics_medium
        LyricsSize.LARGE -> R.string.player_lyrics_large
    },
)

internal fun npButtonIcon(b: NpButton): ImageVector = when (b) {
    NpButton.LYRICS -> SwanIcons.Lyrics
    NpButton.DEVICE -> Icons.Rounded.Speaker
    NpButton.SLEEP -> Icons.Rounded.Timer
    NpButton.QUEUE -> Icons.AutoMirrored.Rounded.QueueMusic
    NpButton.SPEED -> Icons.Rounded.Speed
    NpButton.EQUALIZER -> Icons.Rounded.Equalizer
    NpButton.SHARE -> Icons.Rounded.Share
    NpButton.AB_REPEAT -> Icons.Rounded.RepeatOn
    NpButton.ADD_TO_PLAYLIST -> Icons.AutoMirrored.Rounded.PlaylistAdd
    NpButton.INFO -> Icons.Rounded.Info
    NpButton.FAVORITE -> Icons.Rounded.Favorite
    NpButton.SHUFFLE -> Icons.Rounded.Shuffle
    NpButton.REPEAT -> Icons.Rounded.Repeat
    NpButton.LOOK -> Icons.Rounded.Palette
    NpButton.SETTINGS -> Icons.Rounded.Settings
    NpButton.DESKTOP_LYRICS -> Icons.Rounded.Subtitles
    NpButton.SPACE -> Icons.Rounded.SpaceBar
}

@Composable
internal fun npButtonName(b: NpButton): String = when (b) {
    NpButton.LYRICS -> stringResource(R.string.player_lyrics)
    NpButton.DEVICE -> stringResource(R.string.np_btn_output)
    NpButton.SLEEP -> stringResource(R.string.player_sleep_timer)
    NpButton.QUEUE -> stringResource(R.string.player_queue)
    NpButton.SPEED -> stringResource(R.string.player_speed)
    NpButton.EQUALIZER -> stringResource(R.string.player_audio_effects)
    NpButton.SHARE -> stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_share)
    NpButton.AB_REPEAT -> stringResource(R.string.np_btn_ab)
    NpButton.ADD_TO_PLAYLIST -> stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_add_to_playlist)
    NpButton.INFO -> stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_song_info)
    NpButton.FAVORITE -> stringResource(R.string.player_favorite)
    NpButton.SHUFFLE -> stringResource(R.string.player_shuffle)
    NpButton.REPEAT -> stringResource(R.string.player_repeat)
    NpButton.LOOK -> stringResource(R.string.player_look)
    NpButton.SETTINGS -> stringResource(R.string.np_btn_settings)
    NpButton.DESKTOP_LYRICS -> stringResource(R.string.player_desktop_lyrics)
    NpButton.SPACE -> stringResource(R.string.np_btn_space)
}
