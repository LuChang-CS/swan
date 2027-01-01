package com.luchangcs.swan.feature.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.luchangcs.swan.core.data.repository.StatsRepository
import com.luchangcs.swan.core.data.repository.WrappedPeriod
import com.luchangcs.swan.core.data.repository.WrappedPeriods
import com.luchangcs.swan.core.designsystem.component.SettingsPageScaffold
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.designsystem.theme.flatColor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class WrappedArchiveViewModel @Inject constructor(stats: StatsRepository) : ViewModel() {
    val periods: StateFlow<WrappedPeriods?> = stats.wrappedPeriods().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/**
 * Every year and month in review there is, newest first: each year's review, and under it the months of that year
 * with something in them. A list that grows downwards, however many years it holds.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WrappedArchiveScreen(viewModel: WrappedArchiveViewModel, onBack: () -> Unit, contentPadding: PaddingValues, onOpen: (WrappedPeriod, Int) -> Unit) {
    val periods by viewModel.periods.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    val thisMonth = YearMonth.from(today)
    SettingsPageScaffold(stringResource(R.string.stats_wrapped_past), onBack, contentPadding) {
        val p = periods ?: return@SettingsPageScaffold
        p.years.forEach { year ->
            YearCard(stringResource(R.string.stats_wrapped_year, year.toString())) { onOpen(WrappedPeriod.YEAR, today.year - year) }
            val months = p.months.filter { it.year == year }.sortedDescending()
            FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                months.forEach { month ->
                    FilterChip(
                        selected = false,
                        onClick = { onOpen(WrappedPeriod.MONTH, ChronoUnit.MONTHS.between(month, thisMonth).toInt()) },
                        label = { Text(monthLabel(month)) },
                    )
                }
            }
        }
    }
}

/** A year's review: a slim bar in the colors of the Stats page's year banner. */
@Composable
private fun YearCard(title: String, onClick: () -> Unit) {
    val colors = listOf(Color(0xFF6750F5), Color(0xFFE5487D))
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp).clip(RoundedCornerShape(LocalSwanMetrics.current.cardRadius * 0.75f))
            .background(if (LocalSwanMetrics.current.gradients) Brush.linearGradient(colors) else SolidColor(flatColor(colors)))
            .clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White)
        Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 12.dp))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Color.White)
    }
}

/** "12 月" / "Dec": the month alone, the year being the heading above it. */
private fun monthLabel(month: YearMonth): String {
    val locale = Locale.getDefault()
    return if (locale.language == "zh") "${month.monthValue} 月" else month.month.getDisplayName(TextStyle.SHORT, locale)
}
