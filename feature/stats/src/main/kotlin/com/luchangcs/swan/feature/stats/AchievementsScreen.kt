package com.luchangcs.swan.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luchangcs.swan.core.data.repository.Achievement
import com.luchangcs.swan.core.data.repository.AchievementId
import com.luchangcs.swan.core.designsystem.component.stableStatusBars
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal data class AchievementMeta(val icon: ImageVector, val color: Color, val title: Int, val desc: Int)

internal fun achievementMeta(id: AchievementId): AchievementMeta = when (id) {
    AchievementId.FIRST_PLAY -> AchievementMeta(Icons.Rounded.PlayCircle, Color(0xFF10B981), R.string.ach_first_play, R.string.ach_first_play_desc)
    AchievementId.PLAYS_100 -> AchievementMeta(Icons.Rounded.Headphones, Color(0xFF3B82F6), R.string.ach_plays_100, R.string.ach_plays_100_desc)
    AchievementId.PLAYS_1000 -> AchievementMeta(Icons.Rounded.MilitaryTech, Color(0xFFEAB308), R.string.ach_plays_1000, R.string.ach_plays_1000_desc)
    AchievementId.STREAK_7 -> AchievementMeta(Icons.Rounded.LocalFireDepartment, Color(0xFFF97316), R.string.ach_streak_7, R.string.ach_streak_7_desc)
    AchievementId.STREAK_30 -> AchievementMeta(Icons.Rounded.Whatshot, Color(0xFFEF4444), R.string.ach_streak_30, R.string.ach_streak_30_desc)
    AchievementId.NIGHT_OWL -> AchievementMeta(Icons.Rounded.Bedtime, Color(0xFF8B5CF6), R.string.ach_night_owl, R.string.ach_night_owl_desc)
    AchievementId.EARLY_BIRD -> AchievementMeta(Icons.Rounded.WbSunny, Color(0xFFF59E0B), R.string.ach_early_bird, R.string.ach_early_bird_desc)
    AchievementId.ON_REPEAT -> AchievementMeta(Icons.Rounded.Repeat, Color(0xFFE5487D), R.string.ach_on_repeat, R.string.ach_on_repeat_desc)
    AchievementId.EXPLORER -> AchievementMeta(Icons.Rounded.Explore, Color(0xFF06B6D4), R.string.ach_explorer, R.string.ach_explorer_desc)
    AchievementId.ARTISTS_50 -> AchievementMeta(Icons.Rounded.Groups, Color(0xFF14B8A6), R.string.ach_artists_50, R.string.ach_artists_50_desc)
    AchievementId.MARATHON -> AchievementMeta(Icons.Rounded.DirectionsRun, Color(0xFF84CC16), R.string.ach_marathon, R.string.ach_marathon_desc)
    AchievementId.FULL_MONTH -> AchievementMeta(Icons.Rounded.CalendarMonth, Color(0xFF6366F1), R.string.ach_full_month, R.string.ach_full_month_desc)
    AchievementId.HI_RES -> AchievementMeta(Icons.Rounded.GraphicEq, Color(0xFFD946EF), R.string.ach_hi_res, R.string.ach_hi_res_desc)
    AchievementId.COLLECTOR -> AchievementMeta(Icons.Rounded.Favorite, Color(0xFFF43F5E), R.string.ach_collector, R.string.ach_collector_desc)
    AchievementId.CURATOR -> AchievementMeta(Icons.AutoMirrored.Rounded.QueueMusic, Color(0xFF0EA5E9), R.string.ach_curator, R.string.ach_curator_desc)
}

@Composable
fun AchievementsScreen(viewModel: StatsViewModel, onBack: () -> Unit, contentPadding: PaddingValues) {
    val list by viewModel.achievements.collectAsStateWithLifecycle()
    val sorted = list.sortedWith(compareByDescending<Achievement> { it.unlocked }.thenByDescending { it.fraction })
    val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    LazyVerticalGrid(
        GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize().windowInsetsPadding(stableStatusBars()),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(span = { GridItemSpan(3) }) {
            Column {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
                    Text(stringResource(R.string.ach_title), style = MaterialTheme.typography.headlineSmall)
                }
                Text(
                    stringResource(R.string.stats_achievements_sub, list.count { it.unlocked }, list.size),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
                )
            }
        }
        items(sorted, key = { it.id }) { a ->
            val meta = achievementMeta(a.id)
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 4.dp)) {
                AchievementBadge(a, 84.dp)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(meta.title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                Text(stringResource(meta.desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Text(
                    when {
                        a.unlockedAt != null -> stringResource(R.string.ach_unlocked_on, Instant.ofEpochMilli(a.unlockedAt!!).atZone(ZoneId.systemDefault()).toLocalDate().format(formatter))
                        a.unlocked -> stringResource(R.string.ach_unlocked)
                        else -> stringResource(R.string.ach_locked, a.progress, a.id.target)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (a.unlocked) meta.color else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
