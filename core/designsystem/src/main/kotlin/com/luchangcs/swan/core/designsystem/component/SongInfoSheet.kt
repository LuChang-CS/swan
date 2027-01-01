package com.luchangcs.swan.core.designsystem.component

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.designsystem.R
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.SongPlayStats
import com.luchangcs.swan.core.model.artwork
import java.text.DateFormatSymbols
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Calendar

/**
 * One song's details: audio information first, then the user's playlists it is in (folded until tapped), then its
 * listening history (plays, rank, months, time of day). [playlists] null = still loading.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongInfoSheet(song: Song, stats: SongPlayStats?, playlists: List<String>? = null, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.sheetMaxHeight().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoverImage(song.artwork, song.album ?: song.title, RoundedCornerShape(12.dp), Modifier.size(56.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(song.artist.takeIf { it.isNotBlank() }, song.album).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // The main tags beyond title, artist and album (shown above), so they can be checked without the tag editor.
            val context = LocalContext.current
            val tags = listOfNotNull(
                song.albumArtist?.takeIf { it.isNotBlank() && it != song.artist }?.let { R.string.ds_info_album_artist to it },
                song.year?.takeIf { it > 0 }?.let { R.string.ds_info_year to it.toString() },
                song.trackNumber?.takeIf { it > 0 }?.let { R.string.ds_info_track to it.toString() },
                song.discNumber?.takeIf { it > 0 }?.let { R.string.ds_info_disc to it.toString() },
                song.genre?.takeIf { it.isNotBlank() }?.let { R.string.ds_info_genre to it },
                song.addedAt.takeIf { it > 0 }?.let { R.string.ds_info_added to DateUtils.formatDateTime(context, it, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR) },
            )
            if (tags.isNotEmpty()) {
                SectionTitle(stringResource(R.string.ds_tag_info))
                tags.forEach { (label, value) -> InfoRow(stringResource(label), value) }
            }
            SectionTitle(stringResource(R.string.ds_audio_info))
            val rows = listOfNotNull(
                R.string.ds_info_format to song.format + if (song.lossless) stringResource(R.string.ds_info_lossless) else "",
                song.sampleRate?.let { R.string.ds_info_sample_rate to "%,d Hz".format(it) },
                song.bitDepth?.let { R.string.ds_info_bit_depth to "$it bit" },
                song.bitrate?.let { R.string.ds_info_bitrate to "$it kbps" },
                R.string.ds_info_duration to formatDuration(song.durationMs),
                song.takeIf { it.isCueTrack }?.let { R.string.ds_info_cue to "${formatDuration(it.startMs)} – ${it.endMs?.let(::formatDuration) ?: "…"}" },
                R.string.ds_info_path to song.path,
            )
            rows.forEach { (label, value) -> InfoRow(stringResource(label), value) }
            // In playlists: folded by default (it can be long), one tap shows the names.
            var listsOpen by rememberSaveable { mutableStateOf(false) }
            val count = playlists?.size
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(12.dp))
                    .then(if ((count ?: 0) > 0) Modifier.clickable { listsOpen = !listsOpen } else Modifier)
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.ds_in_playlists), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                Text(
                    when (count) {
                        null -> "…"
                        0 -> stringResource(R.string.ds_in_no_playlists)
                        else -> count.toString()
                    },
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if ((count ?: 0) > 0) {
                    Icon(
                        if (listsOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
            AnimatedVisibility(listsOpen && !playlists.isNullOrEmpty()) {
                Column {
                    playlists.orEmpty().forEach { name ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.AutoMirrored.Rounded.QueueMusic, null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            SectionTitle(stringResource(R.string.ds_play_stats))
            val s = stats ?: SongPlayStats.EMPTY
            if (s.playCount == 0 && s.skipCount == 0) {
                Text(stringResource(R.string.ds_not_played), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile(stringResource(R.string.ds_label_plays), s.playCount.toString(), Modifier.weight(1f))
                    StatTile(stringResource(R.string.ds_label_time), listenTime(s.totalPlayedMs), Modifier.weight(1f))
                    StatTile(stringResource(R.string.ds_label_rank), s.rank?.let { stringResource(R.string.ds_rank_value, it) } ?: "—", Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                val lines = listOfNotNull(
                    s.firstPlayedAt?.let { stringResource(R.string.ds_first_played, DateUtils.formatDateTime(context, it, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR)) },
                    s.lastPlayedAt?.let { stringResource(R.string.ds_last_played, DateUtils.getRelativeTimeSpanString(it).toString()) },
                    s.skipCount.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.ds_skips, it, it) },
                    s.completion?.let { stringResource(R.string.ds_completion, it) },
                )
                Text(lines.joinToString("  ·  "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                SectionTitle(stringResource(R.string.ds_by_month))
                val monthLabels = remember(s.firstMonthStart) { monthInitials(s.firstMonthStart, s.monthlyPlays.size) }
                Bars(s.monthlyPlays, monthLabels)
                SectionTitle(stringResource(R.string.ds_by_hour))
                Bars(s.hourlyPlays, List(24) { h -> if (h % 6 == 0) h.toString() else "" })
                SectionTitle(stringResource(R.string.ds_by_weekday))
                val locale = LocalConfiguration.current.locales[0]
                Bars(s.weekdayPlays, DayOfWeek.entries.map { it.getDisplayName(TextStyle.NARROW, locale) })
                if (s.recent.isNotEmpty()) {
                    SectionTitle(stringResource(R.string.ds_recent_plays))
                    s.recent.forEach { p ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                DateUtils.formatDateTime(context, p.startedAt, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL),
                                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                            )
                            if (p.skipped) Text(stringResource(R.string.ds_skipped), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

        }
    }
}

/** A label and its value on one baseline (the label used a larger style before and sat lower than the value). */
@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(
            label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp).alignByBaseline(),
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).alignByBaseline())
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(12.dp)) {
        Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Bars(values: List<Int>, labels: List<String>) {
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    val bar = MaterialTheme.colorScheme.primary
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    Canvas(Modifier.fillMaxWidth().height(72.dp)) {
        val gap = 4.dp.toPx()
        val w = (size.width - gap * (values.size - 1)) / values.size
        values.forEachIndexed { i, v ->
            val h = if (v == 0) 3.dp.toPx() else (size.height * v / max).coerceAtLeast(6.dp.toPx())
            drawRoundRect(
                if (v == 0) empty else bar,
                topLeft = Offset(i * (w + gap), size.height - h), size = Size(w, h), cornerRadius = CornerRadius(minOf(w / 3, 6.dp.toPx())),
            )
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        labels.forEach { l ->
            Text(l, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun listenTime(ms: Long): String {
    val minutes = ms / 60_000
    return if (minutes >= 60) stringResource(R.string.ds_hours_minutes, (minutes / 60).toInt(), (minutes % 60).toInt())
    else stringResource(R.string.ds_minutes, minutes.coerceAtLeast(if (ms > 0) 1 else 0).toInt())
}

private fun monthInitials(firstMonthStart: Long, count: Int): List<String> {
    val names = DateFormatSymbols.getInstance().shortMonths
    val cal = Calendar.getInstance().apply { timeInMillis = firstMonthStart }
    return List(count) { i ->
        val label = if (i % 3 == 0 || i == count - 1) names[cal.get(Calendar.MONTH)] else ""
        cal.add(Calendar.MONTH, 1)
        label
    }
}

