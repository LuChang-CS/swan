package com.luchangcs.swan.core.designsystem.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.luchangcs.swan.core.designsystem.R
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.designsystem.theme.SwanStyle
import com.luchangcs.swan.core.model.Album
import com.luchangcs.swan.core.model.Artist
import com.luchangcs.swan.core.model.ArtworkRef
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.artwork

fun formatDuration(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

fun qualityLabel(song: Song): String = listOfNotNull(
    song.format.takeIf { it.isNotBlank() },
    song.bitDepth?.let { "$it bit" },
    song.sampleRate?.let { if (it % 1000 == 0) "${it / 1000} kHz" else "%.1f kHz".format(it / 1000f) },
    song.bitrate?.takeIf { !song.lossless }?.let { "$it kbps" },
).joinToString(" · ")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(
    song: Song,
    playing: Boolean,
    onClick: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    favorite: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailingEndPadding: Boolean = true,
    /** Second line; by default the artist (and the album, if rows show it). */
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    /** Non-null while the list is in multi-select mode. */
    selected: Boolean? = null,
) {
    val metrics = LocalSwanMetrics.current
    val style = metrics.style
    val options = LocalSongRowOptions.current
    val secondLine = subtitle ?: listOf(song.artist, song.album.orEmpty().takeIf { options.album }.orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
    // Compact: the cover is exactly as tall as the two text lines (24 + 20), so their edges line up.
    val coverSize = if (options.compact) with(androidx.compose.ui.platform.LocalDensity.current) { 44.sp.toDp() }.coerceAtMost(60.dp) else metrics.listCoverSize
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                // Grows with large font sizes instead of clipping the second line.
                .heightIn(min = if (options.compact) 56.dp else if (!options.cover) 52.dp else metrics.listRowHeight)
                .padding(start = 12.dp, end = if (trailingEndPadding) 18.dp else 8.dp)
                .clip(RoundedCornerShape(metrics.cardRadius / 1.6f))
                .then(
                    when {
                        selected == true -> Modifier.background(MaterialTheme.colorScheme.secondaryContainer)
                        playing && style != SwanStyle.MINIMAL -> Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.09f))
                        else -> Modifier
                    },
                )
                .combinedClickable(onClick = onClick, onLongClick = onMore)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(14.dp))
            } else if (options.cover) {
                CoverImage(song.artwork, song.album ?: song.title, RoundedCornerShape(metrics.listCoverRadius), Modifier.size(coverSize))
                Spacer(Modifier.width(14.dp))
            } else {
                Spacer(Modifier.width(4.dp))
            }
            // The length sits on the title's line, and the menu button at the top, level with the title.
            val showDuration = options.duration && selected == null && trailing == null && style != SwanStyle.MINIMAL
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        song.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (showDuration) {
                        Text(formatDuration(song.durationMs), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
                    }
                }
                if (!options.compact) Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (favorite) {
                        Icon(Icons.Rounded.Favorite, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    // Badges sit on the same baseline as the artist text (centering them looked a little high).
                    if (options.quality && song.lossless && style != SwanStyle.MINIMAL) {
                        QualityBadge(if ((song.sampleRate ?: 0) > 48_000 || (song.bitDepth ?: 0) > 16) "Hi-Res" else "SQ", modifier = Modifier.alignByBaseline())
                        Spacer(Modifier.width(6.dp))
                    }
                    if (options.format && song.format.isNotBlank()) {
                        QualityBadge(song.format, MaterialTheme.colorScheme.secondary, Modifier.alignByBaseline())
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        secondLine,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.alignByBaseline(),
                    )
                }
            }
            when {
                selected != null -> androidx.compose.material3.Checkbox(checked = selected, onCheckedChange = null, modifier = Modifier.padding(horizontal = 12.dp))
                trailing != null -> trailing()
                playing -> Icon(Icons.Rounded.GraphicEq, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 12.dp).size(22.dp))
                style == SwanStyle.MINIMAL -> Text(
                    formatDuration(song.durationMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                else -> IconButton(onClick = onMore, modifier = Modifier.align(Alignment.Top)) {
                    Icon(Icons.Rounded.MoreVert, stringResource(R.string.ds_more), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
            }
        }
        if (metrics.useDividers) {
            HorizontalDivider(Modifier.padding(start = 20.dp + (if (options.cover) coverSize + 14.dp else 4.dp), end = 26.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
fun QualityBadge(text: String, color: Color = MaterialTheme.colorScheme.tertiary, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        modifier = modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp),
    )
}

/** What song rows show (chosen by the user for all song lists). */
data class SongRowOptions(
    val compact: Boolean = false,
    val cover: Boolean = true,
    val album: Boolean = true,
    val quality: Boolean = true,
    val format: Boolean = false,
    val duration: Boolean = false,
)

val LocalSongRowOptions = androidx.compose.runtime.staticCompositionLocalOf { SongRowOptions() }

@Composable
fun IndexHeader(label: String, modifier: Modifier = Modifier) {
    val style = LocalSwanMetrics.current.style
    val bg = if (style == SwanStyle.VIVID) Color.Transparent else MaterialTheme.colorScheme.surface
    Box(modifier.fillMaxWidth().background(bg).padding(start = if (style == SwanStyle.VIVID) 10.dp else 20.dp, top = 10.dp, bottom = 4.dp)) {
        when (style) {
            SwanStyle.EXPRESSIVE -> Box(
                Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(label.take(4), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            // Vivid has no solid row behind the sticky letter (the backdrop is a gradient): a small pill keeps it
            // readable over the rows scrolling under it.
            SwanStyle.VIVID -> Text(
                label,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
                    .padding(horizontal = 10.dp, vertical = 1.dp),
            )
            else -> Text(
                label,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumCard(album: Album, onClick: () -> Unit, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null) {
    val metrics = LocalSwanMetrics.current
    Column(modifier.clip(RoundedCornerShape(metrics.cardRadius * 0.6f)).combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(6.dp)) {
        CoverImage(album.cover, album.title, RoundedCornerShape(metrics.cardRadius * 0.6f), Modifier.fillMaxWidth().aspectRatio(1f), sizePx = 420)
        Spacer(Modifier.height(8.dp))
        Text(album.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            listOfNotNull(album.artist.ifBlank { null }?.let { artistDisplayName(it) }, album.year?.toString()).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** An artist in a grid: round picture with the name below. */
@Composable
fun ArtistCard(artist: Artist, subtitle: String, onClick: () -> Unit, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).combinedClickableCompat(onClick, onLongClick).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CoverImage(artist.cover, artist.name, LocalSwanMetrics.current.artistShape, Modifier.fillMaxWidth().aspectRatio(1f), sizePx = 320)
        Spacer(Modifier.height(8.dp))
        Text(artistDisplayName(artist.name), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun ArtistRow(artist: Artist, subtitle: String, onClick: () -> Unit, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null) {
    val metrics = LocalSwanMetrics.current
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().height(metrics.listRowHeight + 4.dp).padding(start = 12.dp, end = 26.dp)
                .clip(RoundedCornerShape(metrics.cardRadius / 1.6f))
                .combinedClickableCompat(onClick, onLongClick)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverImage(artist.cover, artist.name, metrics.artistShape, Modifier.size(metrics.listCoverSize + 4.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(artistDisplayName(artist.name), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (metrics.useDividers) HorizontalDivider(Modifier.padding(start = 20.dp + metrics.listCoverSize + 18.dp, end = 26.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Songs without an artist tag are grouped under an internal placeholder name; show it in the user's language. */
@Composable
fun artistDisplayName(name: String): String = when (name) {
    "<unknown>" -> androidx.compose.ui.res.stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_unknown_artist)
    // Album artist of compilations and of albums whose tracks have different artists.
    "Various Artists" -> androidx.compose.ui.res.stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_various_artists)
    else -> name
}

@Composable
fun SimpleRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cover: ArtworkRef? = null,
    icon: ImageVector = Icons.Rounded.Folder,
    accent: Color? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val metrics = LocalSwanMetrics.current
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().height(metrics.listRowHeight).padding(start = 12.dp, end = 26.dp)
                .clip(RoundedCornerShape(metrics.cardRadius / 1.6f))
                .combinedClickableCompat(onClick, onLongClick)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (cover != null) {
                CoverImage(cover, title, RoundedCornerShape(metrics.listCoverRadius), Modifier.size(metrics.listCoverSize))
            } else {
                Box(
                    Modifier.size(metrics.listCoverSize).clip(RoundedCornerShape(metrics.listCoverRadius))
                        .background(accent ?: MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) { Icon(icon, null, tint = if (accent != null) Color.White else MaterialTheme.colorScheme.onSecondaryContainer) }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (metrics.useDividers) HorizontalDivider(Modifier.padding(start = 20.dp + metrics.listCoverSize + 14.dp, end = 26.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit, onLongClick: (() -> Unit)? = null): Modifier =
    this.combinedClickable(onClick = onClick, onLongClick = onLongClick)

@Composable
fun EmptyState(icon: ImageVector, title: String, message: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(88.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            action()
        }
    }
}
