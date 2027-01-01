package com.luchangcs.swan.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luchangcs.swan.core.data.settings.AppFont
import com.luchangcs.swan.core.data.settings.CornerStyle
import com.luchangcs.swan.core.data.settings.CustomFont
import com.luchangcs.swan.core.data.settings.UiSettings
import com.luchangcs.swan.core.designsystem.component.ProvideSettingsFocus
import com.luchangcs.swan.core.designsystem.component.SettingsGroup
import com.luchangcs.swan.core.designsystem.component.SettingsPageScaffold
import com.luchangcs.swan.core.designsystem.component.SettingsSwitch
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.designsystem.theme.SwanStyle
import com.luchangcs.swan.core.designsystem.theme.metricsFor
import kotlin.math.roundToInt

/** Settings › Appearance › Font: the app's font, a custom one picked from the phone, and how it reads. */
@Composable
fun FontSettingsScreen(viewModel: SettingsViewModel, onBack: () -> Unit, contentPadding: PaddingValues, focus: String? = null) = ProvideSettingsFocus(focus) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { viewModel.importFont(context, it) } }
    val update: ((UiSettings) -> UiSettings) -> Unit = { t -> viewModel.updateUi(t) }
    SettingsPageScaffold(stringResource(R.string.appearance_font), onBack, contentPadding) {
        SettingsGroup(null) {
            Section(stringResource(R.string.appearance_font)) {
                val hasCustom = remember(ui.appFont) { CustomFont.exists(context) }
                val fonts = if (hasCustom) AppFont.entries else listOf(AppFont.SYSTEM, AppFont.SERIF)
                Chips(fonts, ui.appFont, { fontLabel(it) }) { v -> update { it.copy(appFont = v) } }
                TextButton(onClick = { fontPicker.launch(arrayOf("font/*", "application/x-font-ttf", "application/x-font-otf", "application/octet-stream")) }) {
                    Text(stringResource(R.string.font_pick))
                }
                Text(stringResource(R.string.font_preview), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
            }
        }
    }
}

/** Settings › Appearance › Corners: how round covers, cards and the mini player are, with a preview of each. */
@Composable
fun CornerSettingsScreen(viewModel: SettingsViewModel, onBack: () -> Unit, contentPadding: PaddingValues, focus: String? = null) = ProvideSettingsFocus(focus) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val update: ((UiSettings) -> UiSettings) -> Unit = { t -> viewModel.updateUi(t) }
    SettingsPageScaffold(stringResource(R.string.appearance_corner), onBack, contentPadding) {
        SettingsGroup(null) {
            Section(stringResource(R.string.appearance_corner)) {
                var scale by remember(ui.cornerScale) { mutableFloatStateOf(ui.cornerScale) }
                val cornerLabel = stringResource(R.string.appearance_corner)
                val m = metricsFor(LocalSwanMetrics.current.style, scale, ui.roundArtists)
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
                else SolidColor(MaterialTheme.colorScheme.primary)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(m.listCoverSize).clip(RoundedCornerShape(m.listCoverRadius)).background(brush))
                    Box(Modifier.size(m.listCoverSize).clip(m.artistShape).background(brush))
                    Box(Modifier.weight(1f).height(m.listCoverSize).clip(RoundedCornerShape(m.cardRadius)).background(MaterialTheme.colorScheme.primaryContainer))
                }
                if (m.style != SwanStyle.MINIMAL) {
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
            }
            SettingsSwitch(stringResource(R.string.corner_round_artists), stringResource(R.string.corner_round_artists_summary), ui.roundArtists) { v ->
                update { it.copy(roundArtists = v) }
            }
        }
    }
}

/** The name of [font] as the font page lists it. */
@Composable
internal fun fontLabel(font: AppFont): String = when (font) {
    AppFont.SYSTEM -> stringResource(R.string.font_system)
    AppFont.SERIF -> stringResource(R.string.font_serif)
    AppFont.CUSTOM -> CustomFont.name(LocalContext.current) ?: stringResource(R.string.font_custom)
}

/** The corner page's summary: the cards' radius. */
@Composable
internal fun cornerSummary(ui: UiSettings): String =
    "${metricsFor(LocalSwanMetrics.current.style, ui.cornerScale, ui.roundArtists).cardRadius.value.roundToInt()} dp"
