package com.luchangcs.swan.feature.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luchangcs.swan.core.designsystem.component.AlbumCard
import com.luchangcs.swan.core.designsystem.component.ArtistRow
import com.luchangcs.swan.core.designsystem.component.EmptyState
import com.luchangcs.swan.core.designsystem.component.LocalSongRowOptions
import com.luchangcs.swan.core.designsystem.component.LocalTextHighlighter
import com.luchangcs.swan.core.designsystem.component.SongRow
import com.luchangcs.swan.core.designsystem.component.rememberUndoNotice
import com.luchangcs.swan.core.designsystem.component.stableStatusBars
import com.luchangcs.swan.core.model.Song

@Composable
fun SearchScreen(viewModel: LibraryViewModel, nav: LibraryNav, contentPadding: PaddingValues, autoFocus: Boolean = true) {
    val queueReplaced = rememberUndoNotice(stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_queue_replaced))
    val query by viewModel.query.collectAsStateWithLifecycle()
    val searched by viewModel.searchResults.collectAsStateWithLifecycle()
    val results = searched.value
    val current by viewModel.currentSongId.collectAsStateWithLifecycle()
    val recent by viewModel.recentSearches.collectAsStateWithLifecycle()
    val lyricsSearched by viewModel.lyricsResults.collectAsStateWithLifecycle()
    val lyricHits = lyricsSearched.value
    // Until both searches have answered the current text, keep showing what's there instead of "nothing found".
    val settled = searched.query == query && lyricsSearched.query == query
    // The field keeps its own cursor (at the end when coming back), and follows the query when it changes elsewhere
    // (a recent search picked, cleared).
    var field by remember { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }
    // Compared with the latest query, not the collected one: while typing fast the collected value can lag a letter
    // behind, and putting it back into the field dropped the letter just typed.
    LaunchedEffect(query) {
        val latest = viewModel.query.value
        if (latest != field.text) field = TextFieldValue(latest, TextRange(latest.length))
    }
    val keyboard = LocalSoftwareKeyboardController.current
    var actions by remember { mutableStateOf<Song?>(null) }
    val focus = remember { FocusRequester() }
    // The keyboard comes up for a new search, not when coming back to results (from an album, or Now Playing on top).
    var focusedOnce by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (autoFocus && (!focusedOnce || query.isBlank())) runCatching { focus.requestFocus() }
        focusedOnce = true
    }
    ProvideCollectionMenu(viewModel, nav) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(stableStatusBars())) {
        OutlinedTextField(
            value = field,
            onValueChange = { field = it; viewModel.query.value = it.text },
            modifier = Modifier.fillMaxWidth().padding(16.dp).focusRequester(focus),
            placeholder = { Text(stringResource(R.string.search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { viewModel.query.value = "" }) { Icon(Icons.Rounded.Close, stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_clear)) } },
            singleLine = true,
            shape = RoundedCornerShape(50),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { viewModel.rememberQuery(); keyboard?.hide() }),
        )
        // Keep the empty state above both the keyboard and the mini player / bottom bar.
        val emptyInsets = Modifier.windowInsetsPadding(WindowInsets.ime.union(WindowInsets(bottom = contentPadding.calculateBottomPadding())))
        when {
            query.isBlank() && recent.isNotEmpty() -> RecentSearches(
                recent,
                onPick = { viewModel.query.value = it },
                onRemove = viewModel::removeRecentSearch,
                onClear = viewModel::clearRecentSearches,
            )
            query.isBlank() -> EmptyState(Icons.Rounded.Search, stringResource(R.string.search_start), stringResource(R.string.search_tip), emptyInsets)
            results.isEmpty && lyricHits.isEmpty() && settled -> EmptyState(Icons.Rounded.Search, stringResource(R.string.search_empty, query), stringResource(R.string.search_tip), emptyInsets)
            results.isEmpty && lyricHits.isEmpty() -> Spacer(Modifier.fillMaxSize())
            else -> CompositionLocalProvider(
                LocalTextHighlighter provides remember(searched.query) { viewModel.highlighter(searched.query) },
            ) { LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp)) {
                if (results.artists.isNotEmpty()) {
                    item { SectionLabel(stringResource(R.string.search_artists)) }
                    items(results.artists.take(5), key = { "ar${it.id}" }) { a ->
                        ArtistRow(a, "${pluralStringResource(com.luchangcs.swan.core.designsystem.R.plurals.ds_albums, a.albumCount, a.albumCount)} · ${pluralStringResource(com.luchangcs.swan.core.designsystem.R.plurals.ds_songs, a.songCount, a.songCount)}", onClick = { viewModel.rememberQuery(); nav.openArtist(a.id) }, onLongClick = collectionLongPress { a.target() })
                    }
                }
                if (results.albums.isNotEmpty()) {
                    item {
                        SectionLabel(stringResource(R.string.search_albums))
                        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                            items(results.albums, key = { "al${it.id}" }) { a -> AlbumCard(a, onClick = { viewModel.rememberQuery(); nav.openAlbum(a.id) }, modifier = Modifier.width(150.dp), onLongClick = collectionLongPress { a.target() }) }
                        }
                    }
                }
                if (results.songs.isNotEmpty()) {
                    item { SectionLabel(stringResource(R.string.search_songs)) }
                    items(results.songs.size, key = { "s${results.songs[it].id}" }) { i ->
                        val s = results.songs[i]
                        val highlighter = LocalTextHighlighter.current
                        val showAlbum = LocalSongRowOptions.current.album
                        val subtitle = remember(s, highlighter, showAlbum) { highlighter?.let { songSubtitle(s, showAlbum, it) } }
                        SongRow(s, playing = s.id == current, subtitle = subtitle, onClick = { viewModel.rememberQuery(); viewModel.playTapped(results.songs, i) { u -> queueReplaced { u.undo() } } }, onMore = { actions = s }, trailingEndPadding = false)
                    }
                }
                if (lyricHits.isNotEmpty()) {
                    item { SectionLabel(stringResource(R.string.search_lyrics)) }
                    items(lyricHits.size, key = { "l${lyricHits[it].song.id}" }) { i ->
                        val hit = lyricHits[i]
                        SongRow(
                            hit.song, playing = hit.song.id == current, trailingEndPadding = false,
                            subtitle = "♪ ${lyricExcerpt(hit.line, lyricsSearched.query)}",
                            onClick = { viewModel.rememberQuery(); viewModel.playTapped(lyricHits.map { it.song }, i) { u -> queueReplaced { u.undo() } } },
                            onMore = { actions = hit.song },
                        )
                    }
                }
            } }
        }
    }
    }
    actions?.let { SongActionsSheet(it, viewModel, nav, onDismiss = { actions = null }) }
}

/**
 * A long lyric line starts shortly before the match, so the highlighted words aren't cut off at the end. Lines whose
 * match already fits (about 28 Latin letters or 14 CJK characters in) are shown whole.
 */
private fun lyricExcerpt(line: String, query: String): String {
    val trimmed = line.trim()
    val needle = query.trim()
    val at = trimmed.indexOf(needle, ignoreCase = true)
    return if (at < 0) trimmed else excerptAt(trimmed, at, at + needle.length)
}

/**
 * The second line of a song found by its artist or album: when the match is past where the line gets cut off, it starts
 * shortly before the match (the album is included when it matched, even if rows normally hide it). Null keeps the
 * usual line.
 */
private fun songSubtitle(song: Song, showAlbum: Boolean, ranges: (String) -> List<IntRange>): String? {
    if (ranges(song.title).isNotEmpty()) return null
    val album = song.album.orEmpty()
    val albumMatched = album.isNotBlank() && ranges(album).isNotEmpty()
    val line = listOf(song.artist, album.takeIf { showAlbum || albumMatched }.orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
    val first = ranges(line).firstOrNull() ?: return null
    return excerptAt(line, first.first, first.last + 1)
}

private fun excerptAt(trimmed: String, at: Int, matchEnd: Int): String {
    fun width(c: Char) = if (c.code >= 0x2E80) 2 else 1
    if (trimmed.substring(0, matchEnd.coerceAtMost(trimmed.length)).sumOf(::width) <= FITS_WIDTH) return trimmed
    // Walk back from the match until there is room for some context, then start at a word boundary when there is one.
    var start = at
    var room = CONTEXT_WIDTH
    while (start > 0 && room - width(trimmed[start - 1]) >= 0) {
        room -= width(trimmed[start - 1])
        start--
    }
    trimmed.indexOf(' ', start).takeIf { it in start until at }?.let { start = it + 1 }
    if (start > 0 && Character.isLowSurrogate(trimmed[start])) start--
    return if (start <= 0) trimmed else "…" + trimmed.substring(start)
}

private const val FITS_WIDTH = 28
private const val CONTEXT_WIDTH = 10

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecentSearches(recent: List<String>, onPick: (String) -> Unit, onRemove: (String) -> Unit, onClear: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.search_recent), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = 4.dp))
            TextButton(onClick = onClear) { Text(stringResource(R.string.search_recent_clear)) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            recent.forEach { q ->
                InputChip(
                    selected = false,
                    onClick = { onPick(q) },
                    label = { Text(q, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingIcon = {
                        Icon(
                            Icons.Rounded.Close, stringResource(R.string.search_recent_remove, q),
                            Modifier.size(18.dp).clip(CircleShape).clickable { onRemove(q) },
                        )
                    },
                    modifier = Modifier.widthIn(max = 240.dp),
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp))
}
