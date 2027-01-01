package com.luchangcs.swan.feature.settings

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import com.luchangcs.swan.core.designsystem.component.SettingsBlock
import com.luchangcs.swan.core.designsystem.component.SettingsGroup
import com.luchangcs.swan.core.designsystem.component.settingFocus
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luchangcs.swan.core.data.settings.AppFont
import com.luchangcs.swan.core.data.settings.CornerStyle
import com.luchangcs.swan.core.data.settings.CustomFont
import com.luchangcs.swan.core.data.settings.FullCoverPage
import com.luchangcs.swan.core.data.settings.LyricsAlign
import com.luchangcs.swan.core.data.settings.LyricsSize
import com.luchangcs.swan.core.data.settings.MAX_NP_BUTTONS
import com.luchangcs.swan.core.data.settings.NowPlayingStyle
import com.luchangcs.swan.core.data.settings.NpBackground
import com.luchangcs.swan.core.data.settings.NpButton
import com.luchangcs.swan.core.data.settings.SeekBarStyle
import com.luchangcs.swan.core.data.settings.TitleAlign
import com.luchangcs.swan.core.data.settings.ThemeMode
import com.luchangcs.swan.core.data.settings.UiSettings
import com.luchangcs.swan.core.data.settings.UiStyle
import com.luchangcs.swan.core.data.settings.VisualizerStyle
import com.luchangcs.swan.core.designsystem.component.shadersSupported
import com.luchangcs.swan.core.designsystem.component.stableStatusBars
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import kotlin.math.roundToInt
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

private enum class AccentMode { COVER, WALLPAPER, CUSTOM }

private val Swatches = listOf(
    0xFF6C4BFF, 0xFF8E5CF7, 0xFFB44CE0, 0xFFE0489A, 0xFFF0507C, 0xFFE5484D, 0xFFF2763A, 0xFFE8A33B,
    0xFFC6B43A, 0xFF5DAA4E, 0xFF2FA37E, 0xFF20A2A8, 0xFF2D8CDB, 0xFF3F68E0, 0xFF5A6377, 0xFF8D6E63,
)

/** A launcher icon variant; drawables come from the app module, which owns the manifest aliases. */
data class AppIconOption(val id: String, val label: String, @androidx.annotation.DrawableRes val background: Int, @androidx.annotation.DrawableRes val foreground: Int)

/** Everything about how Swan looks, applied live as the user taps. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    icons: List<AppIconOption> = emptyList(),
    currentIcon: String = "default",
    onIcon: (String) -> Unit = {},
    focus: String? = null,
) = com.luchangcs.swan.core.designsystem.component.ProvideSettingsFocus(focus) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { viewModel.importFont(context, it) } }
    val update: ((UiSettings) -> UiSettings) -> Unit = { t -> viewModel.updateUi(t) }

    Column(Modifier.fillMaxSize().windowInsetsPadding(stableStatusBars())) {
    // The title bar stays put, like on the other settings pages.
    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.settings_back)) }
        Text(stringResource(R.string.appearance_title), style = MaterialTheme.typography.headlineSmall)
    }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val uiGroup = listOf(R.string.settings_style, R.string.settings_theme, R.string.appearance_accent, R.string.appearance_gradients, R.string.appearance_font, R.string.appearance_corner).map { stringResource(it) }
    val npGroup = listOf(
        R.string.appearance_np, R.string.settings_player_style, R.string.settings_vinyl_hole, R.string.settings_np_background, R.string.settings_full_cover_page, R.string.settings_visualizer,
        R.string.settings_seek_style, R.string.settings_lyrics_size, R.string.settings_lyrics_align, R.string.settings_title_align,
        R.string.settings_np_swipe_skip, R.string.settings_np_hide_status_bar,
    ).map { stringResource(it) }
    com.luchangcs.swan.core.designsystem.component.SettingsFocusScroll(listState) { f ->
        when (f) {
            in uiGroup -> 1
            in npGroup -> 2
            else -> 0
        }
    }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 32.dp)) {
        item {
            SettingsGroup(stringResource(R.string.appearance_group_skin)) {
                SkinsSection(viewModel, ui, currentIcon, onIcon)
                if (icons.isNotEmpty()) IconSection(icons, currentIcon, onIcon)
            }
        }
        item {
            SettingsGroup(stringResource(R.string.appearance_group_ui)) {
            Section(stringResource(R.string.settings_style)) {
                Chips(UiStyle.entries, ui.style, { styleLabel(it) }) { v -> update { it.copy(style = v) } }
            }
            Section(stringResource(R.string.settings_theme)) {
                Chips(ThemeMode.entries, ui.themeMode, { themeLabel(it) }) { v -> update { it.copy(themeMode = v) } }
            }
            AccentSection(ui, update)
            com.luchangcs.swan.core.designsystem.component.SettingsSwitch(
                stringResource(R.string.appearance_gradients), stringResource(R.string.appearance_gradients_desc), ui.gradients,
            ) { v -> update { it.copy(gradients = v) } }
            Section(stringResource(R.string.appearance_font)) {
                val hasCustom = remember(ui.appFont) { CustomFont.exists(context) }
                val fonts = if (hasCustom) AppFont.entries else listOf(AppFont.SYSTEM, AppFont.SERIF)
                Chips(fonts, ui.appFont, {
                    when (it) {
                        AppFont.SYSTEM -> stringResource(R.string.font_system)
                        AppFont.SERIF -> stringResource(R.string.font_serif)
                        AppFont.CUSTOM -> CustomFont.name(context) ?: stringResource(R.string.font_custom)
                    }
                }) { v -> update { it.copy(appFont = v) } }
                TextButton(onClick = { fontPicker.launch(arrayOf("font/*", "application/x-font-ttf", "application/x-font-otf", "application/octet-stream")) }) {
                    Text(stringResource(R.string.font_pick))
                }
                Text(stringResource(R.string.font_preview), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
            }
            Section(stringResource(R.string.appearance_corner)) {
                var scale by remember(ui.cornerScale) { mutableFloatStateOf(ui.cornerScale) }
                val cornerLabel = stringResource(R.string.appearance_corner)
                val m = com.luchangcs.swan.core.designsystem.theme.metricsFor(LocalSwanMetrics.current.style, scale, ui.roundArtists)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Slider(
                        value = scale,
                        onValueChange = { scale = CornerStyle.snap(it) },
                        onValueChangeFinished = { update { it.copy(cornerScale = scale) } },
                        valueRange = CornerStyle.MIN..CornerStyle.MAX,
                        modifier = Modifier.weight(1f).semantics { contentDescription = cornerLabel },
                    )
                    Text(
                        "${m.cardRadius.value.roundToInt()} dp", style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp).width(48.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(CornerStyle.SMALL to R.string.corner_small, CornerStyle.MEDIUM to R.string.corner_medium, CornerStyle.LARGE to R.string.corner_large).forEach { (c, label) ->
                        FilterChip(
                            selected = scale == c.scale,
                            onClick = { scale = c.scale; update { it.copy(cornerScale = c.scale) } },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
                // Live preview: list cover, artist, card and the floating mini player.
                val brush = if (ui.gradients) Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary))
                else androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(m.listCoverSize).clip(RoundedCornerShape(m.listCoverRadius)).background(brush))
                    Box(Modifier.size(m.listCoverSize).clip(m.artistShape).background(brush))
                    Box(Modifier.weight(1f).height(m.listCoverSize).clip(RoundedCornerShape(m.cardRadius)).background(MaterialTheme.colorScheme.primaryContainer))
                }
                if (m.style != com.luchangcs.swan.core.designsystem.theme.SwanStyle.MINIMAL) {
                    Row(
                        Modifier.padding(top = 10.dp).fillMaxWidth().height(56.dp).clip(RoundedCornerShape(m.miniPlayerRadius))
                            .background(MaterialTheme.colorScheme.primaryContainer).padding(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape((m.miniPlayerRadius - 6.dp).coerceIn(0.dp, 13.dp))).background(brush))
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.corner_mini_player), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Row(
                    Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .toggleable(ui.roundArtists, role = androidx.compose.ui.semantics.Role.Switch) { v -> update { it.copy(roundArtists = v) } }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.corner_round_artists), style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(R.string.corner_round_artists_summary), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = ui.roundArtists, onCheckedChange = null)
                }
            }
            }
        }
        item {
            SettingsGroup(stringResource(R.string.appearance_np)) {
            Section(stringResource(R.string.settings_player_style)) {
                Chips(NowPlayingStyle.entries, ui.nowPlayingStyle, { playerLabel(it) }) { v -> update { it.copy(nowPlayingStyle = v) } }
            }
            com.luchangcs.swan.core.designsystem.component.SettingsSwitch(
                stringResource(R.string.settings_vinyl_hole), stringResource(R.string.settings_vinyl_hole_desc), ui.vinylHole,
            ) { v -> update { it.copy(vinylHole = v) } }
            Section(stringResource(R.string.settings_np_background)) {
                Chips(NpBackground.entries, ui.npBackground, { npBackgroundLabel(it) }) { v -> update { it.copy(npBackground = v) } }
                if (ui.npBackground == NpBackground.BLUR) {
                    var blur by remember(ui.npBlurDp) { mutableFloatStateOf(ui.npBlurDp.toFloat()) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.appearance_blur), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 12.dp))
                        Slider(
                            value = blur, onValueChange = { blur = (it / 10).roundToInt() * 10f },
                            onValueChangeFinished = { update { it.copy(npBlurDp = blur.toInt()) } },
                            valueRange = 0f..160f, modifier = Modifier.weight(1f),
                        )
                        Text("${blur.toInt()}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp).width(32.dp))
                    }
                }
            }
            Section(stringResource(R.string.settings_full_cover_page)) {
                Chips(FullCoverPage.entries, ui.fullCoverPage, { fullCoverPageLabel(it) }) { v -> update { it.copy(fullCoverPage = v) } }
                Text(stringResource(R.string.settings_full_cover_page_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Section(stringResource(R.string.settings_visualizer)) {
                Chips(VisualizerStyle.entries.filter { it != VisualizerStyle.NEBULA || shadersSupported }, ui.visualizerStyle, { visualizerLabel(it) }) { v -> update { it.copy(visualizerStyle = v) } }
            }
            Section(stringResource(R.string.settings_seek_style)) {
                Chips(SeekBarStyle.entries, ui.seekBarStyle, { seekLabel(it) }) { v -> update { it.copy(seekBarStyle = v) } }
            }
            Section(stringResource(R.string.settings_lyrics_size)) {
                Chips(LyricsSize.entries, ui.lyricsSize, { lyricsSizeLabel(it) }) { v -> update { it.copy(lyricsSize = v) } }
            }
            Section(stringResource(R.string.settings_lyrics_align)) {
                Chips(LyricsAlign.entries, ui.lyricsAlign, { lyricsAlignLabel(it) }) { v -> update { it.copy(lyricsAlign = v) } }
            }
            Section(stringResource(R.string.settings_title_align)) {
                Chips(TitleAlign.entries, ui.titleAlign, { lyricsAlignLabel(LyricsAlign.valueOf(it.name)) }) { v -> update { it.copy(titleAlign = v) } }
            }
            com.luchangcs.swan.core.designsystem.component.SettingsSwitch(
                stringResource(R.string.settings_np_swipe_skip), stringResource(R.string.settings_np_swipe_skip_desc), ui.npSwipeSkip,
            ) { v -> update { it.copy(npSwipeSkip = v) } }
            com.luchangcs.swan.core.designsystem.component.SettingsSwitch(
                stringResource(R.string.settings_np_hide_status_bar), stringResource(R.string.settings_np_hide_status_bar_desc), ui.npHideStatusBar,
            ) { v -> update { it.copy(npHideStatusBar = v) } }
            NpButtonsSection(ui.npLayout) { layout -> update { it.copy(npLayout = layout) } }
            }
        }
    }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentSection(ui: UiSettings, update: ((UiSettings) -> UiSettings) -> Unit) {
    val mode = when {
        ui.customAccent != null -> AccentMode.CUSTOM
        ui.wallpaperColors -> AccentMode.WALLPAPER
        else -> AccentMode.COVER
    }
    val modes = AccentMode.entries.filter { it != AccentMode.WALLPAPER || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S }
    Section(stringResource(R.string.appearance_accent)) {
        Chips(modes, mode, {
            stringResource(
                when (it) {
                    AccentMode.COVER -> R.string.accent_cover
                    AccentMode.WALLPAPER -> R.string.accent_wallpaper
                    AccentMode.CUSTOM -> R.string.accent_custom
                },
            )
        }) { m ->
            update {
                when (m) {
                    AccentMode.COVER -> it.copy(coverColors = true, wallpaperColors = false, customAccent = null)
                    AccentMode.WALLPAPER -> it.copy(coverColors = false, wallpaperColors = true, customAccent = null)
                    AccentMode.CUSTOM -> it.copy(coverColors = false, wallpaperColors = false, customAccent = it.customAccent ?: Swatches.first())
                }
            }
        }
        if (mode == AccentMode.CUSTOM) {
            val current = ui.customAccent ?: Swatches.first()
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Swatches.forEach { argb ->
                    val selected = argb == current
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(Color(argb.toInt()))
                            .border(if (selected) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            .clickable { update { it.copy(customAccent = argb) } },
                        contentAlignment = Alignment.Center,
                    ) { if (selected) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
                }
            }
            var hue by remember(current) { mutableFloatStateOf(hueOf(current)) }
            Text(stringResource(R.string.appearance_hue), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
            Box(contentAlignment = Alignment.Center) {
                Box(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(10.dp).clip(RoundedCornerShape(50))
                        .background(Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360f, 0.65f, 0.88f) })),
                )
                Slider(
                    value = hue, valueRange = 0f..359f,
                    onValueChange = { hue = it },
                    onValueChangeFinished = { update { s -> s.copy(customAccent = Color.hsv(hue, 0.65f, 0.88f).toArgb().toLong() and 0xFFFFFFFFL) } },
                    colors = SliderDefaults.colors(activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent, thumbColor = Color.hsv(hue, 0.65f, 0.88f)),
                )
            }
        }
    }
}

private fun hueOf(argb: Long): Float {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(argb.toInt(), hsv)
    return hsv[0]
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NpButtonsSection(layout: com.luchangcs.swan.core.data.settings.NpLayout, onLayout: (com.luchangcs.swan.core.data.settings.NpLayout) -> Unit) {
    val buttons = layout.bottom
    fun onChange(list: List<NpButton>) = onLayout(layout.copy(bottom = list))
    Section(stringResource(R.string.appearance_np_buttons, MAX_NP_BUTTONS)) {
        Text(stringResource(R.string.np_buttons_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
        buttons.forEachIndexed { i, b ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(npButtonIcon(b), null, Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text(npButtonLabel(b), Modifier.weight(1f))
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
        // Buttons shown beside the title or the play controls are managed on Now Playing itself.
        val available = NpButton.entries - buttons.toSet() - setOfNotNull(layout.title, layout.left, layout.right)
        if (available.isNotEmpty() && buttons.size < MAX_NP_BUTTONS) {
            Text(stringResource(R.string.np_buttons_available), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                available.forEach { b ->
                    AssistChip(onClick = { onChange(buttons + b) }, label = { Text(npButtonLabel(b)) }, leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)) })
                }
            }
        }
        if (layout != com.luchangcs.swan.core.data.settings.NpLayout()) {
            OutlinedButton(onClick = { onLayout(com.luchangcs.swan.core.data.settings.NpLayout()) }, modifier = Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.np_buttons_reset)) }
        }
    }
}

@Composable
internal fun npButtonLabel(b: NpButton) = stringResource(
    when (b) {
        NpButton.LYRICS -> R.string.np_btn_lyrics
        NpButton.DEVICE -> R.string.np_btn_device
        NpButton.SLEEP -> R.string.np_btn_sleep
        NpButton.QUEUE -> R.string.np_btn_queue
        NpButton.SPEED -> R.string.np_btn_speed
        NpButton.EQUALIZER -> R.string.np_btn_equalizer
        NpButton.SHARE -> R.string.np_btn_share
        NpButton.AB_REPEAT -> R.string.np_btn_ab
        NpButton.ADD_TO_PLAYLIST -> R.string.np_btn_add
        NpButton.INFO -> R.string.np_btn_info
        NpButton.FAVORITE -> R.string.np_btn_favorite
        NpButton.SHUFFLE -> R.string.np_btn_shuffle
        NpButton.REPEAT -> R.string.np_btn_repeat
        NpButton.LOOK -> R.string.np_btn_look
        NpButton.SETTINGS -> R.string.np_btn_settings
        NpButton.DESKTOP_LYRICS -> R.string.np_btn_desktop_lyrics
        NpButton.SPACE -> R.string.np_btn_space
    },
)

private fun npButtonIcon(b: NpButton): ImageVector = when (b) {
    NpButton.LYRICS -> com.luchangcs.swan.core.designsystem.component.SwanIcons.Lyrics
    NpButton.DEVICE -> Icons.Rounded.Speaker
    NpButton.SLEEP -> Icons.Rounded.Timer
    NpButton.QUEUE -> Icons.AutoMirrored.Rounded.QueueMusic
    NpButton.SPEED -> Icons.Rounded.Speed
    NpButton.EQUALIZER -> Icons.Rounded.Equalizer
    NpButton.SHARE -> Icons.Rounded.Share
    NpButton.AB_REPEAT -> Icons.Rounded.Repeat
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
private fun Section(title: String, content: @Composable () -> Unit) {
    SettingsBlock(title) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Chips(options: List<T>, selected: T, label: @Composable (T) -> String, onPick: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> FilterChip(selected = o == selected, onClick = { onPick(o) }, label = { Text(label(o)) }) }
    }
}

@Composable
private fun SkinsSection(viewModel: SettingsViewModel, ui: UiSettings, currentIcon: String, onIcon: (String) -> Unit) {
    val context = LocalContext.current
    val imported by viewModel.importedSkins.collectAsStateWithLifecycle()
    val chinese = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "zh"
    val apply: (com.luchangcs.swan.core.data.skin.Skin) -> Unit = { skin ->
        viewModel.applySkin(skin)
        skin.icon?.let { if (it != currentIcon) onIcon(it) }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.importSkin(context, it, apply) }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri?.let { viewModel.exportSkin(context, it, currentIcon) }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        val skinTitle = stringResource(R.string.skin_title)
        Text(skinTitle, style = MaterialTheme.typography.titleMedium, modifier = Modifier.settingFocus(skinTitle).padding(start = 16.dp, bottom = 10.dp))
        androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(viewModel.builtInSkins.size) { i ->
                val skin = viewModel.builtInSkins[i]
                SkinCard(skin, skin.displayName(chinese), skin.matches(ui), onClick = { apply(skin) })
            }
            items(imported.size) { i ->
                val skin = imported[i]
                SkinCard(skin, skin.displayName(chinese), skin.matches(ui), onClick = { apply(skin) }, onDelete = { viewModel.deleteSkin(skin.id) })
            }
        }
        Row(Modifier.padding(horizontal = 8.dp).padding(top = 4.dp)) {
            TextButton(onClick = { importer.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.skin_import)) }
            TextButton(onClick = { exporter.launch("my-skin.${com.luchangcs.swan.core.data.skin.Skin.EXTENSION}") }) { Text(stringResource(R.string.skin_export)) }
        }
    }
}

/** A tiny mock of the Now Playing card in the skin's colors and corner style. */
@Composable
private fun SkinCard(skin: com.luchangcs.swan.core.data.skin.Skin, name: String, selected: Boolean, onClick: () -> Unit, onDelete: (() -> Unit)? = null) {
    val accent = skin.accentArgb?.let { Color(it.toInt()) } ?: when (skin.accent?.lowercase()) {
        "none" -> Color(0xFF5A5A66)
        "wallpaper" -> MaterialTheme.colorScheme.primary
        else -> Color(0xFF8E5CF7)
    }
    val dark = when (skin.theme?.uppercase()) {
        "DARK", "BLACK" -> true
        "LIGHT" -> false
        else -> androidx.compose.foundation.isSystemInDarkTheme()
    }
    val surface = when (skin.theme?.uppercase()) {
        "BLACK" -> Color.Black
        else -> if (dark) Color(0xFF1C1B22) else Color(0xFFF7F4FB)
    }
    val radius = when (skin.corners?.uppercase()) { "SMALL" -> 6.dp; "LARGE" -> 18.dp; else -> 12.dp }
    val shape = RoundedCornerShape(radius + 4.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(104.dp).clip(RoundedCornerShape(radius + 4.dp)).clickable(onClick = onClick),
    ) {
        Box(
            Modifier.size(width = 104.dp, height = 132.dp).clip(shape).background(surface)
                .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape),
        ) {
            Column(Modifier.fillMaxSize().padding(10.dp)) {
                Box(
                    Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(radius))
                        .background(Brush.linearGradient(listOf(accent, androidx.compose.ui.graphics.lerp(accent, if (dark) Color.Black else Color.White, 0.45f)))),
                )
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth(0.8f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(if (dark) Color.White.copy(alpha = 0.8f) else Color.Black.copy(alpha = 0.75f)))
                Spacer(Modifier.height(5.dp))
                Box(Modifier.fillMaxWidth(0.5f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (dark) Color.White.copy(alpha = 0.4f) else Color.Black.copy(alpha = 0.35f)))
                Spacer(Modifier.weight(1f))
                Box(Modifier.align(Alignment.CenterHorizontally).size(22.dp).clip(RoundedCornerShape(radius.coerceAtMost(11.dp))).background(accent))
            }
            if (onDelete != null) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(4.dp).size(24.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)).clickable(onClick = onDelete),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Close, stringResource(R.string.skin_delete), tint = Color.White, modifier = Modifier.size(14.dp)) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

@Composable
private fun IconSection(icons: List<AppIconOption>, current: String, onIcon: (String) -> Unit) {
    Section(stringResource(R.string.icon_title)) {
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(icons.size) { i ->
                val icon = icons[i]
                val selected = icon.id == current
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onIcon(icon.id) }) {
                    // Adaptive icons show the middle 72/108 of their layers.
                    Box(
                        Modifier.size(56.dp).clip(CircleShape)
                            .border(if (selected) 3.dp else 0.dp, MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(icon.background), null, Modifier.requiredSize(84.dp))
                        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(icon.foreground), null, Modifier.requiredSize(84.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(icon.label, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Text(
            stringResource(R.string.icon_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
