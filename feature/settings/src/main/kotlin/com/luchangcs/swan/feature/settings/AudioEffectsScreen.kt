package com.luchangcs.swan.feature.settings

import android.content.Intent
import android.media.audiofx.AudioEffect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.luchangcs.swan.core.data.settings.AudioSettings
import com.luchangcs.swan.core.data.settings.EqPresets
import com.luchangcs.swan.core.data.settings.EqProfile
import com.luchangcs.swan.core.data.settings.NotificationButton
import com.luchangcs.swan.core.data.settings.ReplayGainMode
import com.luchangcs.swan.core.data.settings.SettingsRepository
import com.luchangcs.swan.core.designsystem.component.ProvideSettingsFocus
import com.luchangcs.swan.core.designsystem.component.SettingsBlock
import com.luchangcs.swan.core.designsystem.component.SettingsDependents
import com.luchangcs.swan.core.designsystem.component.SettingsEntry
import com.luchangcs.swan.core.designsystem.component.SettingsFocusScroll
import com.luchangcs.swan.core.designsystem.component.SettingsGroup
import com.luchangcs.swan.core.designsystem.component.SettingsItem
import com.luchangcs.swan.core.designsystem.component.SettingsMainSwitch
import com.luchangcs.swan.core.designsystem.component.SettingsPageScaffold
import com.luchangcs.swan.core.designsystem.component.SettingsSlider
import com.luchangcs.swan.core.designsystem.component.SettingsSwitch
import com.luchangcs.swan.core.designsystem.component.SettingsSwitchEntry
import com.luchangcs.swan.core.designsystem.component.SwanDropdownMenu
import com.luchangcs.swan.core.designsystem.component.SwanIcons
import com.luchangcs.swan.core.designsystem.component.rememberBlockedHint
import com.luchangcs.swan.core.designsystem.component.rememberSettingsMainSwitchState
import com.luchangcs.swan.core.designsystem.component.stableStatusBars
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.playback.AudioOutput
import com.luchangcs.swan.core.playback.AudioOutputTracker
import com.luchangcs.swan.core.playback.OutputKind
import com.luchangcs.swan.core.playback.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt

@HiltViewModel
class AudioEffectsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    outputs: AudioOutputTracker,
    private val player: PlayerController,
) : ViewModel() {
    val audio: StateFlow<AudioSettings> = settings.audio.stateIn(viewModelScope, SharingStarted.Eagerly, AudioSettings())
    val output: StateFlow<AudioOutput> = outputs.output

    /** Unsaved EQ edits for an output key; shown immediately while DataStore catches up. */
    private val draft = MutableStateFlow<Pair<String, EqProfile>?>(null)

    val profile: StateFlow<EqProfile> = combine(audio, output, draft) { a, o, d ->
        d?.takeIf { it.first == o.key }?.second ?: a.profileFor(o.key)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, EqProfile())

    val audioSessionId: Int get() = player.audioSessionId

    init {
        outputs.refresh()
        viewModelScope.launch {
            draft.filterNotNull().conflate().collect { (key, p) -> settings.updateAudio { it.withProfile(key, p) } }
        }
    }

    fun updateProfile(transform: (EqProfile) -> EqProfile) {
        draft.value = output.value.key to transform(profile.value)
    }

    fun update(transform: (AudioSettings) -> AudioSettings) = viewModelScope.launch { settings.updateAudio(transform) }
}

@Composable
fun AudioEffectsScreen(
    viewModel: AudioEffectsViewModel,
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    focus: String? = null,
    onOpenPage: (SettingsPage) -> Unit = {},
) = ProvideSettingsFocus(focus) { AudioEffectsContent(viewModel, onBack, contentPadding, onOpenPage) }

@Composable
private fun AudioEffectsContent(viewModel: AudioEffectsViewModel, onBack: () -> Unit, contentPadding: PaddingValues, onOpenPage: (SettingsPage) -> Unit) {
    val audio by viewModel.audio.collectAsStateWithLifecycle()
    val output by viewModel.output.collectAsStateWithLifecycle()
    val eq by viewModel.profile.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().windowInsetsPadding(stableStatusBars())) {
    // The title bar stays put, like on the other settings pages.
    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.settings_back)) }
        Text(stringResource(R.string.audio_title), style = MaterialTheme.typography.headlineSmall)
    }
    val listState = rememberLazyListState()
    // Which list item holds each searchable setting (by title), so the page can scroll there before it flashes.
    val groups = listOf(
        listOf(R.string.audio_group_effects, R.string.audio_eq, R.string.audio_replaygain),
        listOf(R.string.audio_playback, R.string.audio_fade, R.string.audio_fade_length, R.string.audio_crossfade, R.string.audio_crossfade_albums, R.string.audio_previous_restarts, R.string.audio_more),
        listOf(R.string.audio_focus_title, R.string.audio_resume_connect, R.string.audio_resume_interrupt, R.string.audio_resume_other_apps, R.string.audio_duck),
        listOf(R.string.notif_buttons_title),
    ).map { g -> g.map { stringResource(it) } }
    SettingsFocusScroll(listState) { f -> groups.indexOfFirst { f in it }.takeIf { it >= 0 } }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 24.dp)) {
        // The equalizer and ReplayGain have pages of their own; their switches are right here too.
        item {
            SettingsGroup(stringResource(R.string.audio_group_effects)) {
                SettingsSwitchEntry(
                    stringResource(R.string.audio_eq),
                    if (eq.enabled) presetLabel(eq.preset) + " · " + outputName(output) else stringResource(R.string.audio_off),
                    eq.enabled, { v -> viewModel.updateProfile { it.copy(enabled = v) } },
                ) { onOpenPage(SettingsPage.EQUALIZER) }
                SettingsSwitchEntry(
                    stringResource(R.string.audio_replaygain),
                    if (audio.replayGain != ReplayGainMode.OFF) replayGainLabel(audio.replayGain) + " · " + db(audio.rgPreampDb) else stringResource(R.string.audio_off),
                    audio.replayGain != ReplayGainMode.OFF, { v -> viewModel.update { it.withReplayGain(v) } },
                ) { onOpenPage(SettingsPage.REPLAY_GAIN) }
            }
        }

        // ---- playback
        item {
            SettingsGroup(stringResource(R.string.audio_playback)) {
            val fade = stringResource(R.string.audio_fade)
            ToggleRow(fade, stringResource(R.string.audio_fade_desc), audio.fadeOnPause) { v -> viewModel.update { it.copy(fadeOnPause = v) } }
            SettingsDependents(audio.fadeOnPause, rememberBlockedHint(fade)) {
                LabeledSlider(stringResource(R.string.audio_fade_length), audio.fadeMs.toFloat(), 100f..1_000f, "${audio.fadeMs} ms") { v -> viewModel.update { it.copy(fadeMs = (v / 50).roundToInt() * 50) } }
            }
            val crossfade = stringResource(R.string.audio_crossfade)
            LabeledSlider(
                crossfade, audio.crossfadeSec.toFloat(), 0f..12f,
                if (audio.crossfadeSec == 0) stringResource(R.string.audio_crossfade_off) else stringResource(R.string.audio_crossfade_seconds, audio.crossfadeSec),
            ) { v -> viewModel.update { it.copy(crossfadeSec = v.roundToInt()) } }
            SettingsDependents(audio.crossfadeSec > 0, rememberBlockedHint(crossfade)) {
                ToggleRow(stringResource(R.string.audio_crossfade_albums), stringResource(R.string.audio_crossfade_albums_desc), audio.crossfadeKeepAlbums) { v -> viewModel.update { it.copy(crossfadeKeepAlbums = v) } }
            }
            ToggleRow(stringResource(R.string.audio_previous_restarts), stringResource(R.string.audio_previous_restarts_desc), audio.previousRestarts) { v -> viewModel.update { it.copy(previousRestarts = v) } }
            // Settings few people change, one tap further.
            SettingsEntry(
                stringResource(R.string.audio_more),
                listOf(R.string.audio_skip_silence, R.string.audio_mono, R.string.audio_balance, R.string.audio_long_audio_short).map { stringResource(it) }.joinToString(stringResource(R.string.audio_list_separator)),
            ) { onOpenPage(SettingsPage.PLAYBACK_MORE) }
            }
        }
        item {
            SettingsGroup(stringResource(R.string.audio_focus_title)) {
            ToggleRow(stringResource(R.string.audio_resume_connect), stringResource(R.string.audio_resume_connect_desc), audio.resumeOnConnect) { v -> viewModel.update { it.copy(resumeOnConnect = v) } }
            ToggleRow(stringResource(R.string.audio_resume_interrupt), stringResource(R.string.audio_resume_interrupt_desc), audio.resumeAfterInterruption) { v -> viewModel.update { it.copy(resumeAfterInterruption = v) } }
            ToggleRow(stringResource(R.string.audio_resume_other_apps), stringResource(R.string.audio_resume_other_apps_desc), audio.resumeAfterOtherApps) { v -> viewModel.update { it.copy(resumeAfterOtherApps = v) } }
            ToggleRow(stringResource(R.string.audio_duck), stringResource(R.string.audio_duck_desc), audio.pauseForShortSounds) { v -> viewModel.update { it.copy(pauseForShortSounds = v) } }
            }
        }
        item {
            SettingsGroup(stringResource(R.string.notif_buttons_title), footer = stringResource(R.string.notif_buttons_desc)) {
                val chosen = audio.notificationButtons
                chosen.forEachIndexed { slot, button ->
                    NotificationButtonRow(stringResource(if (slot == 0) R.string.notif_slot_1 else R.string.notif_slot_2), button) { picked ->
                        viewModel.update { a ->
                            // Picking what the other slot shows swaps them, so the same button never shows twice.
                            val other = 1 - slot
                            val swapped = if (picked != NotificationButton.NONE && a.notificationButtons[other] == picked) a.withNotificationButton(other, a.notificationButtons[slot]) else a
                            swapped.withNotificationButton(slot, picked)
                        }
                    }
                }
            }
        }
    }
    }
}

/**
 * Settings › Playback › Equalizer: the output it's set for (each output can have its own), its main switch, and the
 * presets, curve and preamp, greyed out while it's off.
 */
@Composable
fun EqualizerScreen(viewModel: AudioEffectsViewModel, onBack: () -> Unit, contentPadding: PaddingValues, focus: String? = null) = ProvideSettingsFocus(focus) {
    val audio by viewModel.audio.collectAsStateWithLifecycle()
    val output by viewModel.output.collectAsStateWithLifecycle()
    val eq by viewModel.profile.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val systemPanel = remember {
        Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).takeIf { it.resolveActivity(context.packageManager) != null }
    }
    val main = rememberSettingsMainSwitchState()
    val mainTitle = stringResource(R.string.audio_eq_enable)
    SettingsPageScaffold(stringResource(R.string.audio_eq), onBack, contentPadding) {
        OutputCard(output, audio.perDevice) { v -> viewModel.update { it.copy(perDevice = v) } }
        SettingsMainSwitch(mainTitle, eq.enabled, { v -> viewModel.updateProfile { it.copy(enabled = v) } }, state = main)
        SettingsDependents(eq.enabled, rememberBlockedHint(mainTitle, main)) {
            SettingsGroup(null) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EqPresets.ALL.forEach { (id, gains) ->
                        FilterChip(
                            selected = eq.preset == id,
                            onClick = { viewModel.updateProfile { it.copy(preset = id, gainsDb = gains) } },
                            label = { Text(presetLabel(id)) },
                        )
                    }
                    if (eq.preset == EqPresets.CUSTOM) FilterChip(selected = true, onClick = {}, label = { Text(presetLabel(EqPresets.CUSTOM)) })
                }
                EqCurveEditor(
                    gains = eq.gainsDb,
                    enabled = eq.enabled,
                    onChange = { band, db ->
                        viewModel.updateProfile { p ->
                            val g = p.gainsDb.toMutableList().also { it[band] = db }
                            p.copy(gainsDb = g, preset = EqPresets.ALL.firstOrNull { it.second == g }?.first ?: EqPresets.CUSTOM)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(260.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                )
                LabeledSlider(
                    stringResource(R.string.audio_preamp), eq.preampDb, -12f..6f, db(eq.preampDb),
                    onChange = { v -> viewModel.updateProfile { it.copy(preampDb = (v * 2).roundToInt() / 2f) } },
                )
                Row(Modifier.padding(horizontal = 4.dp)) {
                    TextButton(onClick = { viewModel.updateProfile { it.copy(preset = EqPresets.FLAT, gainsDb = List(EqPresets.BANDS) { 0f }, preampDb = 0f) } }) {
                        Text(stringResource(R.string.audio_reset))
                    }
                    Spacer(Modifier.weight(1f))
                    if (systemPanel != null) {
                        TextButton(onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(systemPanel)
                                        .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, viewModel.audioSessionId)
                                        .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                                        .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC),
                                )
                            }
                        }) { Text(stringResource(R.string.audio_system_eq)) }
                    }
                }
            }
        }
    }
}

/** Settings › Playback › ReplayGain: what it does, its main switch, and its mode and gains (greyed out while off). */
@Composable
fun ReplayGainScreen(viewModel: AudioEffectsViewModel, onBack: () -> Unit, contentPadding: PaddingValues, focus: String? = null) = ProvideSettingsFocus(focus) {
    val audio by viewModel.audio.collectAsStateWithLifecycle()
    val on = audio.replayGain != ReplayGainMode.OFF
    val main = rememberSettingsMainSwitchState()
    val mainTitle = stringResource(R.string.audio_rg_use)
    SettingsPageScaffold(stringResource(R.string.audio_replaygain), onBack, contentPadding) {
        Text(
            stringResource(R.string.audio_replaygain_desc), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
        )
        SettingsMainSwitch(mainTitle, on, { v -> viewModel.update { it.withReplayGain(v) } }, state = main)
        SettingsDependents(on, rememberBlockedHint(mainTitle, main)) {
            SettingsGroup(null) {
                SettingsBlock(stringResource(R.string.audio_rg_mode), summary = stringResource(R.string.audio_rg_mode_desc)) {
                    val modes = listOf(ReplayGainMode.TRACK, ReplayGainMode.ALBUM, ReplayGainMode.SMART)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        modes.forEachIndexed { i, m ->
                            SegmentedButton(
                                selected = audio.replayGainChoice == m, onClick = { viewModel.update { it.withReplayGainMode(m) } },
                                shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                            ) { Text(replayGainLabel(m), maxLines = 1) }
                        }
                    }
                }
                LabeledSlider(stringResource(R.string.audio_rg_preamp), audio.rgPreampDb, -6f..6f, db(audio.rgPreampDb)) { v -> viewModel.update { it.copy(rgPreampDb = (v * 2).roundToInt() / 2f) } }
                LabeledSlider(stringResource(R.string.audio_rg_untagged), audio.noRgPreampDb, -12f..0f, db(audio.noRgPreampDb)) { v -> viewModel.update { it.copy(noRgPreampDb = (v * 2).roundToInt() / 2f) } }
                ToggleRow(stringResource(R.string.audio_rg_clipping), stringResource(R.string.audio_rg_clipping_desc), audio.preventClipping) { v -> viewModel.update { it.copy(preventClipping = v) } }
            }
        }
    }
}

/** Settings › Playback › More playback options: settings few people change. */
@Composable
fun PlaybackMoreScreen(viewModel: AudioEffectsViewModel, onBack: () -> Unit, contentPadding: PaddingValues, focus: String? = null) = ProvideSettingsFocus(focus) {
    val audio by viewModel.audio.collectAsStateWithLifecycle()
    SettingsPageScaffold(stringResource(R.string.audio_more), onBack, contentPadding) {
        SettingsGroup(null) {
            ToggleRow(stringResource(R.string.audio_skip_silence), stringResource(R.string.audio_skip_silence_desc), audio.skipSilence) { v -> viewModel.update { it.copy(skipSilence = v) } }
            ToggleRow(stringResource(R.string.audio_mono), stringResource(R.string.audio_mono_desc), audio.mono) { v -> viewModel.update { it.copy(mono = v) } }
            val balance = when {
                abs(audio.balance) < 0.02f -> stringResource(R.string.audio_balance_center)
                audio.balance < 0 -> "L ${(-audio.balance * 100).roundToInt()}%"
                else -> "R ${(audio.balance * 100).roundToInt()}%"
            }
            LabeledSlider(stringResource(R.string.audio_balance), audio.balance, -1f..1f, balance) { v ->
                viewModel.update { it.copy(balance = if (abs(v) < 0.04f) 0f else (v * 50).roundToInt() / 50f) }
            }
        }
        SettingsGroup(null) {
            val longAudio = stringResource(R.string.audio_long_audio)
            ToggleRow(longAudio, stringResource(R.string.audio_long_audio_desc, audio.longAudioMinutes), audio.resumeLongAudio) { v -> viewModel.update { it.copy(resumeLongAudio = v) } }
            SettingsDependents(audio.resumeLongAudio, rememberBlockedHint(longAudio)) {
                Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(10, 20, 30, 60).forEach { m ->
                        FilterChip(selected = audio.longAudioMinutes == m, onClick = { viewModel.update { it.copy(longAudioMinutes = m) } }, label = { Text(stringResource(R.string.audio_minutes, m)) })
                    }
                }
            }
        }
    }
}

@Composable
private fun replayGainLabel(m: ReplayGainMode) = stringResource(
    when (m) {
        ReplayGainMode.OFF -> R.string.audio_rg_off
        ReplayGainMode.TRACK -> R.string.audio_rg_track
        ReplayGainMode.ALBUM -> R.string.audio_rg_album
        ReplayGainMode.SMART -> R.string.audio_rg_smart
    },
)

private fun db(v: Float): String = (if (v > 0) "+" else "") + (if (v == v.toInt().toFloat()) v.toInt().toString() else "%.1f".format(v)) + " dB"

/** The output's name as the equalizer shows it. */
@Composable
private fun outputName(output: AudioOutput): String = when (output.kind) {
    OutputKind.SPEAKER -> stringResource(R.string.audio_output_speaker)
    OutputKind.WIRED -> stringResource(R.string.audio_output_wired)
    OutputKind.BLUETOOTH -> output.name ?: stringResource(R.string.audio_output_bluetooth)
    OutputKind.USB -> output.name ?: stringResource(R.string.audio_output_usb)
    OutputKind.CAST -> stringResource(R.string.audio_output_cast)
    OutputKind.OTHER -> output.name ?: stringResource(R.string.audio_output_other)
}

@Composable
private fun OutputCard(output: AudioOutput, perDevice: Boolean, onPerDevice: (Boolean) -> Unit) {
    val icon = when (output.kind) {
        OutputKind.SPEAKER -> Icons.Rounded.PhoneAndroid
        OutputKind.WIRED -> Icons.Rounded.Headphones
        OutputKind.BLUETOOTH -> Icons.Rounded.Bluetooth
        OutputKind.USB -> Icons.Rounded.Usb
        OutputKind.CAST -> Icons.Rounded.Cast
        OutputKind.OTHER -> Icons.Rounded.Speaker
    }
    val name = outputName(output)
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(
                if (LocalSwanMetrics.current.gradients) {
                    Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.tertiaryContainer))
                } else {
                    SolidColor(MaterialTheme.colorScheme.primaryContainer)
                },
            )
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimary)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.audio_output_now), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(Modifier.padding(top = 8.dp).clickable { onPerDevice(!perDevice) }, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.audio_per_device), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.weight(1f))
            Switch(checked = perDevice, onCheckedChange = onPerDevice)
        }
    }
}

/** Ten draggable band knobs joined by a smooth curve; ±12 dB, snapping to 0.5 dB. */
@Composable
private fun EqCurveEditor(gains: List<Float>, enabled: Boolean, onChange: (Int, Float) -> Unit, modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val currentGains by rememberUpdatedState(gains)
    val currentOnChange by rememberUpdatedState(onChange)
    var active by remember { mutableIntStateOf(-1) }
    val labels = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
    val maxDb = 12f
    Column(modifier) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Canvas(
                Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        val pad = 20.dp.toPx()
                        fun band(x: Float) = (((x - pad) / (size.width - 2 * pad)) * (currentGains.size - 1)).roundToInt().coerceIn(0, currentGains.size - 1)
                        fun dbAt(y: Float): Float {
                            val half = size.height / 2f - pad
                            val raw = ((size.height / 2f - y) / half * maxDb).coerceIn(-maxDb, maxDb)
                            return (raw * 2).roundToInt() / 2f
                        }
                        fun yOf(db: Float) = size.height / 2f - db / maxDb * (size.height / 2f - pad)
                        val grab = 36.dp.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val b = band(down.position.x)
                            // Only a touch on (or near) a band's point drags it: a swipe elsewhere on the graph scrolls
                            // the page instead of changing the band it happened to start on.
                            if (abs(yOf(currentGains[b]) - down.position.y) > grab) return@awaitEachGesture
                            val start = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                                ?: return@awaitEachGesture
                            active = b
                            currentOnChange(b, dbAt(start.position.y))
                            verticalDrag(start.id) { change ->
                                currentOnChange(b, dbAt(change.position.y))
                                change.consume()
                            }
                            active = -1
                        }
                    }
                    .pointerInput(Unit) {
                        val pad = 20.dp.toPx()
                        detectTapGestures { o ->
                            val b = (((o.x - pad) / (size.width - 2 * pad)) * (currentGains.size - 1)).roundToInt().coerceIn(0, currentGains.size - 1)
                            val half = size.height / 2f - pad
                            currentOnChange(b, (((size.height / 2f - o.y) / half * maxDb).coerceIn(-maxDb, maxDb) * 2).roundToInt() / 2f)
                        }
                    },
            ) {
                val pad = 20.dp.toPx()
                val half = size.height / 2f - pad
                fun x(i: Int) = pad + i * (size.width - 2 * pad) / (gains.size - 1)
                fun y(db: Float) = size.height / 2f - db / maxDb * half
                listOf(-12f, -6f, 0f, 6f, 12f).forEach { d ->
                    drawLine(
                        grid, Offset(0f, y(d)), Offset(size.width, y(d)), strokeWidth = if (d == 0f) 2f else 1f,
                        pathEffect = if (d == 0f) null else PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                    )
                }
                val points = gains.mapIndexed { i, g -> Offset(x(i), y(g)) }
                val curve = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (i in 0 until points.size - 1) {
                        val p0 = points.getOrElse(i - 1) { points[i] }
                        val p1 = points[i]
                        val p2 = points[i + 1]
                        val p3 = points.getOrElse(i + 2) { p2 }
                        cubicTo(
                            p1.x + (p2.x - p0.x) / 6f, p1.y + (p2.y - p0.y) / 6f,
                            p2.x - (p3.x - p1.x) / 6f, p2.y - (p3.y - p1.y) / 6f,
                            p2.x, p2.y,
                        )
                    }
                }
                val fill = Path().apply {
                    addPath(curve)
                    lineTo(points.last().x, y(0f))
                    lineTo(points.first().x, y(0f))
                    close()
                }
                val color = if (enabled) primary else labelColor
                drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), color.copy(alpha = 0.05f), color.copy(alpha = 0.35f))))
                drawPath(curve, color, style = Stroke(width = 3.dp.toPx()))
                points.forEachIndexed { i, p ->
                    val r = if (i == active) 11.dp.toPx() else 7.dp.toPx()
                    drawCircle(Color.White, r + 2.dp.toPx(), p)
                    drawCircle(color, r, p)
                }
            }
            if (active >= 0) {
                Text(
                    db(gains[active]),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.align(Alignment.TopCenter).clip(RoundedCornerShape(50)).background(primary).padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            labels.forEach { l ->
                Text(l, style = MaterialTheme.typography.labelSmall, color = labelColor, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun LabeledSlider(title: String, value: Float, range: ClosedFloatingPointRange<Float>, valueLabel: String, onChange: (Float) -> Unit) {
    SettingsSlider(title, value, range, valueLabel, onChange = onChange)
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    SettingsSwitch(title, subtitle, checked, onChange = onChange)
}

@Composable
private fun presetLabel(id: String) = stringResource(
    when (id) {
        "bass" -> R.string.eq_bass
        "treble" -> R.string.eq_treble
        "vocal" -> R.string.eq_vocal
        "pop" -> R.string.eq_pop
        "rock" -> R.string.eq_rock
        "jazz" -> R.string.eq_jazz
        "classical" -> R.string.eq_classical
        "electronic" -> R.string.eq_electronic
        "acoustic" -> R.string.eq_acoustic
        "night" -> R.string.eq_night
        EqPresets.CUSTOM -> R.string.eq_custom
        else -> R.string.eq_flat
    },
)

@Composable
private fun NotificationButtonRow(title: String, button: NotificationButton, onPick: (NotificationButton) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        SettingsItem(
            title, notificationButtonLabel(button), onClick = { open = true },
            leading = { Icon(notificationButtonIcon(button), null, tint = MaterialTheme.colorScheme.primary) },
        )
        SwanDropdownMenu(expanded = open, onDismissRequest = { open = false }, offset = DpOffset(56.dp, 0.dp)) {
            NotificationButton.entries.forEach { b ->
                DropdownMenuItem(
                    text = { Text(notificationButtonLabel(b)) },
                    leadingIcon = { Icon(notificationButtonIcon(b), null) },
                    trailingIcon = { if (b == button) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary) },
                    onClick = { open = false; onPick(b) },
                )
            }
        }
    }
}

@Composable
private fun notificationButtonLabel(b: NotificationButton) = stringResource(
    when (b) {
        NotificationButton.NONE -> R.string.notif_btn_none
        NotificationButton.FAVORITE -> R.string.notif_btn_favorite
        NotificationButton.DESKTOP_LYRICS -> R.string.notif_btn_lyrics
        NotificationButton.SHUFFLE -> R.string.notif_btn_shuffle
        NotificationButton.REPEAT -> R.string.notif_btn_repeat
        NotificationButton.REWIND_10 -> R.string.notif_btn_rewind
        NotificationButton.FORWARD_10 -> R.string.notif_btn_forward
    },
)

private fun notificationButtonIcon(b: NotificationButton): ImageVector = when (b) {
    NotificationButton.NONE -> Icons.Rounded.Block
    NotificationButton.FAVORITE -> Icons.Rounded.FavoriteBorder
    NotificationButton.DESKTOP_LYRICS -> SwanIcons.Lyrics
    NotificationButton.SHUFFLE -> Icons.Rounded.Shuffle
    NotificationButton.REPEAT -> Icons.Rounded.Repeat
    NotificationButton.REWIND_10 -> Icons.Rounded.Replay10
    NotificationButton.FORWARD_10 -> Icons.Rounded.Forward10
}
