package com.luchangcs.swan.feature.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.data.repository.Achievement
import com.luchangcs.swan.core.data.repository.Insights
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.designsystem.theme.SwanStyle
import com.luchangcs.swan.core.designsystem.theme.flatColor
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import kotlin.math.roundToInt

@Composable
internal fun durationText(ms: Long): String {
    val m = (ms / 60_000).toInt()
    return if (m >= 60) stringResource(R.string.duration_hm, m / 60, m % 60) else stringResource(R.string.duration_m, m)
}

@Composable
internal fun InsightsCard(i: Insights, style: SwanStyle) {
    val locale = LocalConfiguration.current.locales[0]
    val lines = buildList<Triple<ImageVector, Color, String>> {
        val pct = { f: Float -> (f * 100).roundToInt() }
        when {
            i.nightShare >= 0.2f -> add(Triple(Icons.Rounded.Bedtime, Color(0xFF8B5CF6), stringResource(R.string.insight_night, pct(i.nightShare))))
            i.morningShare >= 0.2f -> add(Triple(Icons.Rounded.WbSunny, Color(0xFFF59E0B), stringResource(R.string.insight_morning, pct(i.morningShare))))
        }
        i.busiestWeekday?.let { add(Triple(Icons.Rounded.CalendarMonth, Color(0xFF3B82F6), stringResource(R.string.insight_weekday, it.getDisplayName(TextStyle.FULL, locale)))) }
        if (i.activeDays > 0) add(Triple(Icons.Rounded.Timer, Color(0xFF10B981), stringResource(R.string.insight_avg, durationText(i.avgActiveDayMs))))
        i.repeatSong?.let { r ->
            val day = i.repeatDay?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)).orEmpty()
            add(Triple(Icons.Rounded.Repeat, Color(0xFFE5487D), stringResource(R.string.insight_repeat, r.title, r.plays, day)))
        }
        if (i.newSongsShare > 0f) add(Triple(Icons.Rounded.Explore, Color(0xFF06B6D4), stringResource(R.string.insight_new, pct(i.newSongsShare))))
        if (i.newArtists > 0) add(Triple(Icons.Rounded.Groups, Color(0xFF14B8A6), stringResource(R.string.insight_new_artists, i.newArtists)))
        if (i.longestStreak > 1) add(Triple(Icons.Rounded.LocalFireDepartment, Color(0xFFF97316), stringResource(R.string.insight_streak_best, i.longestStreak)))
        add(Triple(Icons.Rounded.CheckCircle, Color(0xFF64748B), stringResource(R.string.insight_completion, pct(i.completionRate))))
    }
    Card(style, stringResource(R.string.stats_insights), null) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            lines.forEach { (icon, color, text) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(color.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                        Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(text, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
internal fun WrappedBanner(title: String, subtitle: String, colors: List<Color>, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(LocalSwanMetrics.current.cardRadius))
            .background(if (LocalSwanMetrics.current.gradients) Brush.linearGradient(colors) else SolidColor(flatColor(colors)))
            .clickable(onClick = onClick).padding(18.dp),
    ) {
        Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White)
        Spacer(Modifier.size(10.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
    }
}

@Composable
internal fun AchievementsPreview(list: List<Achievement>, style: SwanStyle, onClick: () -> Unit) {
    val unlocked = list.count { it.unlocked }
    Column(Modifier.clickable(onClick = onClick)) {
        Card(style, stringResource(R.string.stats_achievements), stringResource(R.string.stats_achievements_sub, unlocked, list.size)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val shown = (list.filter { it.unlocked }.sortedByDescending { it.unlockedAt ?: 0 } + list.filter { !it.unlocked }.sortedByDescending { it.fraction }).take(5)
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    shown.forEach { AchievementBadge(it, 48.dp) }
                }
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Round badge with a progress ring; colored once unlocked. */
@Composable
internal fun AchievementBadge(a: Achievement, size: Dp) {
    val meta = achievementMeta(a.id)
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = size.toPx() * 0.07f
            drawArc(track, 0f, 360f, false, topLeft = Offset(stroke / 2, stroke / 2), size = Size(this.size.width - stroke, this.size.height - stroke), style = Stroke(stroke))
            if (a.fraction > 0f) drawArc(meta.color, -90f, 360f * a.fraction, false, topLeft = Offset(stroke / 2, stroke / 2), size = Size(this.size.width - stroke, this.size.height - stroke), style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Box(
            Modifier.size(size * 0.74f).clip(CircleShape)
                .background(if (a.unlocked) Brush.linearGradient(listOf(meta.color, meta.color.copy(alpha = 0.65f))) else Brush.linearGradient(listOf(track, track))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(meta.icon, null, tint = if (a.unlocked) Color.White else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), modifier = Modifier.size(size * 0.38f))
        }
    }
}
