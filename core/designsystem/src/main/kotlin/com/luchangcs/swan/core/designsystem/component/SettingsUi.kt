package com.luchangcs.swan.core.designsystem.component

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.designsystem.R
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import kotlinx.coroutines.launch

/*
 * Shared building blocks for every settings page, so they all read the same way:
 * a colored section label above a rounded card; inside, rows with a medium-weight title and a
 * quieter one- or two-line summary; switches, sliders and chips sit in the same rows.
 *
 * Settings that depend on another one follow Android's own settings:
 * - a feature with several settings of its own gets a page of its own, opened from a [SettingsSwitchEntry] (tap the
 *   row to open it, the switch to turn the feature on or off) and starting with a [SettingsMainSwitch]; while that is
 *   off, the settings below it are greyed out and can't be changed ([SettingsDependents]);
 * - one or two settings of a switch stay right under it, greyed out while it is off (also [SettingsDependents]);
 * - settings for one choice of several (the record's center for the vinyl style) only show under that choice.
 *
 * Inside a card a faint line separates one setting from the next ([SettingsRows]); other content (a hint, a list of
 * folders, a preview) sits with the setting above it.
 */

/** Card color that stays readable on the tinted page backdrops in light and dark themes. */
@Composable
fun settingsCardColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() > 0.5f) scheme.surfaceContainerLowest.copy(alpha = 0.72f)
    else scheme.surfaceContainerHigh.copy(alpha = 0.62f)
}

/**
 * False inside [SettingsDependents] while the setting they depend on is off: the rows there can't be changed. The
 * greying is done once for the whole block, so rows don't fade it again.
 */
val LocalSettingsEnabled = compositionLocalOf { true }

/** A titled group of settings on one card. [title] null = untitled (a page with a single group). */
@Composable
fun SettingsGroup(title: String?, modifier: Modifier = Modifier, footer: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp).settingFocus(title)) {
        if (title != null) {
            Text(
                title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, top = 22.dp, bottom = 8.dp),
            )
        } else {
            Spacer(Modifier.height(12.dp))
        }
        Surface(
            shape = RoundedCornerShape(LocalSwanMetrics.current.cardRadius.coerceAtMost(28.dp)),
            color = settingsCardColor(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            SettingsRows(Modifier.padding(vertical = 6.dp), content)
        }
        if (footer != null) {
            Text(
                footer, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            )
        }
    }
}

/** The line between settings ([SettingsRows]) above this row, from [start] to [end] in from its sides. */
@Composable
fun Modifier.settingsLineAbove(start: Dp, end: Dp = 16.dp): Modifier {
    val color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = DIVIDER_ALPHA)
    return drawBehind { settingsLine(color, 0f, start.toPx(), end.toPx()) }
}

/** The line between settings at [y], [start] and [end] in from the sides (mirrored right to left). */
private fun DrawScope.settingsLine(color: Color, y: Float, start: Float, end: Float) {
    val stroke = DIVIDER_WIDTH.toPx().coerceAtLeast(1f)
    val (from, to) = if (layoutDirection == LayoutDirection.Ltr) start to size.width - end else end to size.width - start
    drawLine(color, Offset(from, y + stroke / 2), Offset(to, y + stroke / 2), stroke)
}

/** What the card's line above a setting needs to know: where it starts (under the title, past a leading icon). */
private class SettingRow(val start: Dp)

private val PlainRow = SettingRow(16.dp)
private val IconRow = SettingRow(56.dp)

/**
 * Marks a setting that is wrapped in something else in its card (a box that anchors its menu, say), so the card still
 * separates it from the one above. [icon]: it has a leading icon, which the line starts after.
 */
fun Modifier.settingRow(icon: Boolean = false): Modifier = layoutId(if (icon) IconRow else PlainRow)

/**
 * The settings of a card, one under another like a column, with a faint line above each setting (the rows below mark
 * themselves) except the first one; other content isn't separated from what's above it.
 */
@Composable
private fun SettingsRows(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = DIVIDER_ALPHA)
    // Where the lines go, found while placing the rows: (y, start) pairs in px.
    var lines by remember { mutableStateOf(IntArray(0)) }
    Column(modifier) {
        val scope = this
        Layout(
            content = { scope.content() },
            modifier = Modifier.fillMaxWidth().drawBehind {
                for (i in lines.indices step 2) settingsLine(color, lines[i].toFloat(), lines[i + 1].toFloat(), 16.dp.toPx())
            },
        ) { measurables, constraints ->
            var remaining = constraints.maxHeight
            val placeables = measurables.map { m ->
                m.measure(Constraints(maxWidth = constraints.maxWidth, maxHeight = remaining)).also {
                    if (remaining != Constraints.Infinity) remaining = (remaining - it.height).coerceAtLeast(0)
                }
            }
            val width = if (constraints.hasBoundedWidth) constraints.maxWidth else placeables.maxOfOrNull { it.width } ?: 0
            val height = placeables.sumOf { it.height }.coerceIn(constraints.minHeight, constraints.maxHeight)
            layout(width, height) {
                val found = ArrayList<Int>()
                var y = 0
                var above = false
                placeables.forEachIndexed { i, p ->
                    val row = measurables[i].layoutId as? SettingRow
                    if (p.height > 0) {
                        if (row != null && above) { found += y; found += row.start.roundToPx() }
                        above = true
                    }
                    p.placeRelative(0, y)
                    y += p.height
                }
                val next = found.toIntArray()
                if (!next.contentEquals(lines)) lines = next
            }
        }
    }
}

/** One setting: title, optional summary, optional leading / trailing content; tappable when [onClick] is set. */
@Composable
fun SettingsItem(
    title: String,
    summary: String? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val active = enabled && LocalSettingsEnabled.current
    Row(
        modifier.layoutId(if (leading != null) IconRow else PlainRow).settingFocus(title).fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(enabled = active, onClick = onClick) else Modifier)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (!summary.isNullOrEmpty()) {
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

@Composable
fun SettingsSwitch(title: String, summary: String?, checked: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    // Greyed out as part of [SettingsDependents], the switch keeps showing its value; it just can't be changed.
    val active = LocalSettingsEnabled.current
    SettingsItem(title, summary, modifier, enabled, onClick = { onChange(!checked) }) {
        Switch(checked = checked, onCheckedChange = onChange.takeIf { active }, enabled = enabled)
    }
}

/** A setting whose control sits below its title (chips, sliders, swatches…). */
@Composable
fun SettingsBlock(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    value: String? = null,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.layoutId(PlainRow).settingFocus(title).fillMaxWidth().alpha(if (enabled) 1f else DISABLED_ALPHA).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (value != null) Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        if (!summary.isNullOrEmpty()) {
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
        }
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
    }
}

@Composable
fun SettingsSlider(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    onChangeFinished: (() -> Unit)? = null,
    onChange: (Float) -> Unit,
) {
    val active = LocalSettingsEnabled.current
    SettingsBlock(title, modifier, summary, valueLabel, enabled) {
        Slider(value = value, onValueChange = { if (active) onChange(it) }, valueRange = range, enabled = enabled, onValueChangeFinished = onChangeFinished)
    }
}

/** A row that opens another page: title, the current state or what's there, and an arrow. */
@Composable
fun SettingsEntry(title: String, summary: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    SettingsItem(title, summary, modifier, onClick = onClick) {
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * The row of a feature that has a page of its own: tapping the row opens the page ([onClick]); the switch beside the
 * line turns the feature on or off without going there.
 */
@Composable
fun SettingsSwitchEntry(title: String, summary: String?, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(modifier.layoutId(PlainRow).settingFocus(title).fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).fillMaxHeight().clickable(onClick = onClick).padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (!summary.isNullOrEmpty()) {
                    Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                }
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        VerticalDivider(Modifier.padding(vertical = 14.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Box(Modifier.fillMaxHeight().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

/** Lets a page draw attention to its [SettingsMainSwitch] when a setting under it is tapped while it is off. */
@Stable
class SettingsMainSwitchState {
    internal val flash = Animatable(0f)

    suspend fun pulse() {
        repeat(2) {
            flash.animateTo(1f, tween(180))
            flash.animateTo(0f, tween(260))
        }
    }
}

@Composable
fun rememberSettingsMainSwitchState() = remember { SettingsMainSwitchState() }

/**
 * The switch at the top of a feature's own page (like Android's "Use Wi-Fi"): large, filled with the accent color when
 * on. The settings under it are [SettingsDependents] of it.
 */
@Composable
fun SettingsMainSwitch(title: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, state: SettingsMainSwitchState? = null) {
    val scheme = MaterialTheme.colorScheme
    val container by animateColorAsState(if (checked) scheme.primary else scheme.primaryContainer, label = "mainSwitch")
    val content = if (checked) scheme.onPrimary else scheme.onPrimaryContainer
    val flash = state?.flash?.value ?: 0f
    Row(
        modifier.settingFocus(title).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .graphicsLayer { scaleX = 1f + 0.02f * flash; scaleY = 1f + 0.02f * flash }
            .clip(RoundedCornerShape(50)).background(lerp(container, scheme.tertiary, 0.35f * flash))
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(start = 24.dp, end = 16.dp, top = 18.dp, bottom = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = content, modifier = Modifier.weight(1f))
        Switch(
            checked = checked, onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = scheme.onPrimary, checkedThumbColor = scheme.primary, checkedBorderColor = scheme.onPrimary),
        )
    }
}

/**
 * Settings that only apply while another one is on. While [enabled] is false they stay in view with their values,
 * greyed out, and can't be changed; tapping them calls [onBlocked] (see [rememberBlockedHint]).
 */
@Composable
fun SettingsDependents(enabled: Boolean, onBlocked: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    // A setting itself as far as the lines go (its first row is one), and its own rows are separated too.
    Box(modifier.layoutId(PlainRow).fillMaxWidth().semantics { if (!enabled) disabled() }) {
        CompositionLocalProvider(LocalSettingsEnabled provides enabled) {
            SettingsRows(Modifier.fillMaxWidth().alpha(if (enabled) 1f else DISABLED_ALPHA), content)
        }
        if (!enabled) {
            // Over the rows, so custom controls (chips, color swatches, the EQ curve) can't be changed either.
            Box(
                Modifier.matchParentSize().pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false).consume()
                        val up = waitForUpOrCancellation()
                        if (up != null) {
                            up.consume()
                            onBlocked()
                        }
                    }
                },
            )
        }
    }
}

/** What tapping a greyed-out setting does: says which switch to turn on first, and makes that switch pulse. */
@Composable
fun rememberBlockedHint(mainSwitch: String, state: SettingsMainSwitchState? = null): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val text = stringResource(R.string.ds_turn_on_first, mainSwitch)
    return remember(text, state) {
        {
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            state?.let { scope.launch { it.pulse() } }
        }
    }
}

/** A settings page: its title beside the back button, which stays put, and [content] scrolling under it. */
@Composable
fun SettingsPageScaffold(title: String, onBack: () -> Unit, contentPadding: PaddingValues, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(stableStatusBars())) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.ds_back)) }
            Text(title, style = MaterialTheme.typography.headlineSmall)
        }
        Column(
            // The viewport ends above the mini player, so a highlighted setting is scrolled fully into sight.
            Modifier.fillMaxWidth().weight(1f).padding(bottom = contentPadding.calculateBottomPadding())
                .verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            content = content,
        )
    }
}

/** How faint settings that can't be changed are. */
private const val DISABLED_ALPHA = 0.4f

/** The lines between settings: thin and faint, just enough to tell the rows apart. */
private const val DIVIDER_ALPHA = 0.45f
private val DIVIDER_WIDTH = 0.6.dp
