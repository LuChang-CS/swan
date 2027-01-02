package com.luchangcs.swan.feature.settings

import android.graphics.Typeface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luchangcs.swan.core.data.settings.AppFont
import com.luchangcs.swan.core.data.settings.CornerStyle
import com.luchangcs.swan.core.data.settings.CustomFont
import com.luchangcs.swan.core.data.settings.PhoneFonts
import com.luchangcs.swan.core.data.settings.UiSettings
import com.luchangcs.swan.core.designsystem.component.ProvideSettingsFocus
import com.luchangcs.swan.core.designsystem.component.SettingsGroup
import com.luchangcs.swan.core.designsystem.component.SettingsPageScaffold
import com.luchangcs.swan.core.designsystem.component.SettingsSwitch
import com.luchangcs.swan.core.designsystem.component.settingFocus
import com.luchangcs.swan.core.designsystem.component.settingRow
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.designsystem.theme.SwanStyle
import com.luchangcs.swan.core.designsystem.theme.metricsFor
import com.luchangcs.swan.core.designsystem.theme.weightedFontFamily
import kotlin.math.roundToInt

/**
 * Settings › Appearance › Font: a preview, then the fonts to pick from, each written in itself, as a phone's own font
 * settings list them: the phone's font, serif, the other fonts on the phone, and a font file of one's own.
 */
@Composable
fun FontSettingsScreen(viewModel: SettingsViewModel, onBack: () -> Unit, contentPadding: PaddingValues, focus: String? = null) = ProvideSettingsFocus(focus) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { viewModel.importFont(context, it) } }
    val update: ((UiSettings) -> UiSettings) -> Unit = { t -> viewModel.updateUi(t) }
    SettingsPageScaffold(stringResource(R.string.appearance_font), onBack, contentPadding) {
        SettingsGroup(null) {
            Text(stringResource(R.string.font_preview), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp))
        }
        val locale = LocalConfiguration.current.locales[0]
        val phoneFonts = remember { PhoneFonts.fonts }
        SettingsGroup(stringResource(R.string.font_group_phone)) {
            FontRow(stringResource(R.string.font_system), stringResource(R.string.font_system_desc), FontFamily.Default, ui.appFont == AppFont.SYSTEM) {
                update { it.copy(appFont = AppFont.SYSTEM) }
            }
            val serif = remember(locale) { PhoneFonts.serif(locale)?.let(::weightedFontFamily) ?: FontFamily.Serif }
            FontRow(fontLabel(ui.copy(appFont = AppFont.SERIF)), stringResource(R.string.font_serif_no_cjk).takeIf { !PhoneFonts.hasCjkSerif }, serif, ui.appFont == AppFont.SERIF) {
                update { it.copy(appFont = AppFont.SERIF) }
            }
            phoneFonts.forEach { font ->
                val family = remember(font.key) { PhoneFonts.typeface(font.key)?.let(::weightedFontFamily) }
                val selected = ui.appFont == AppFont.PHONE && ui.appFontFamily == font.key
                FontRow(font.name, stringResource(R.string.font_phone_latin_only).takeIf { selected }, family, selected) {
                    update { it.copy(appFont = AppFont.PHONE, appFontFamily = font.key) }
                }
            }
        }
        SettingsGroup(stringResource(R.string.font_group_file)) {
            if (remember(ui.appFont, ui.appFontFamily) { CustomFont.exists(context) }) {
                val family = remember(ui.appFont) {
                    runCatching { Typeface.createFromFile(CustomFont.file(context)) }.getOrNull()?.let(::weightedFontFamily)
                }
                FontRow(fontLabel(ui.copy(appFont = AppFont.CUSTOM)), null, family, ui.appFont == AppFont.CUSTOM) {
                    update { it.copy(appFont = AppFont.CUSTOM) }
                }
            }
            TextButton(
                onClick = { fontPicker.launch(arrayOf("font/*", "application/x-font-ttf", "application/x-font-otf", "application/octet-stream")) },
                modifier = Modifier.padding(horizontal = 4.dp),
            ) { Text(stringResource(R.string.font_pick)) }
        }
    }
}

/** A font to pick, its name written in it ([family]; null: the app's). [summary]: a note about it under the name. */
@Composable
private fun FontRow(name: String, summary: String?, family: FontFamily?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.settingRow().settingFocus(name).fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleLarge.let { s -> if (family != null) s.copy(fontFamily = family) else s })
            if (summary != null) {
                Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
            }
        }
        RadioButton(selected = selected, onClick = onClick)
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

/** The name of the font [ui] uses, as the font page lists it. */
@Composable
internal fun fontLabel(ui: UiSettings): String = when (ui.appFont) {
    AppFont.SYSTEM -> stringResource(R.string.font_system)
    AppFont.SERIF -> stringResource(if (PhoneFonts.hasCjkSerif) R.string.font_serif else R.string.font_serif_latin)
    AppFont.PHONE -> PhoneFonts.displayName(ui.appFontFamily)
    AppFont.CUSTOM -> CustomFont.name(LocalContext.current) ?: stringResource(R.string.font_custom)
}

/** The corner page's summary: the cards' radius. */
@Composable
internal fun cornerSummary(ui: UiSettings): String =
    "${metricsFor(LocalSwanMetrics.current.style, ui.cornerScale, ui.roundArtists).cardRadius.value.roundToInt()} dp"
