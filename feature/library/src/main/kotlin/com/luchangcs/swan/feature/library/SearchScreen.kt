package com.luchangcs.swan.feature.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luchangcs.swan.core.designsystem.component.AlbumCard
import com.luchangcs.swan.core.designsystem.component.ArtistRow
import com.luchangcs.swan.core.designsystem.component.EmptyState
import com.luchangcs.swan.core.designsystem.component.SongRow
import com.luchangcs.swan.core.model.Song

@Composable
fun SearchScreen(viewModel: LibraryViewModel, nav: LibraryNav, contentPadding: PaddingValues, autoFocus: Boolean = true) {
    val queueReplaced = com.luchangcs.swan.core.designsystem.component.rememberUndoNotice(androidx.compose.ui.res.stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_queue_replaced))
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
    var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(query, androidx.compose.ui.text.TextRange(query.length))) }
    LaunchedEffect(query) { if (query != field.text) field = androidx.compose.ui.text.input.TextFieldValue(query, androidx.compose.ui.text.TextRange(query.length)) }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    var actions by remember { mutableStateOf<Song?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (autoFocus) runCatching { focus.requestFocus() } }
    ProvideCollectionMenu(viewModel, nav) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        OutlinedTextField(
            value = field,
            onValueChange = { field = it; viewModel.query.value = it.text },
            modifier = Modifier.fillMaxWidth().padding(16.dp).focusRequester(focus),
            placeholder = { Text(stringResource(R.string.search_hint), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { viewModel.query.value = "" }) { Icon(Icons.Rounded.Close, androidx.compose.ui.res.stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_clear)) } },
            singleLine = true,
            shape = RoundedCornerShape(50),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { viewModel.rememberQuery(); keyboard?.hide() }),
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
            else -> androidx.compose.runtime.CompositionLocalProvider(
                com.luchangcs.swan.core.designsystem.component.LocalTextHighlighter provides remember(searched.query) { viewModel.highlighter(searched.query) },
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
                        SongRow(s, playing = s.id == current, onClick = { viewModel.rememberQuery(); viewModel.playTapped(results.songs, i) { u -> queueReplaced { u.undo() } } }, onMore = { actions = s }, trailingEndPadding = false)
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

/** A long lyric line starts shortly before the match, so the highlighted words aren't cut off at the end. */
private fun lyricExcerpt(line: String, query: String): String {
    val trimmed = line.trim()
    val at = trimmed.indexOf(query.trim(), ignoreCase = true)
    if (at <= 10) return trimmed
    // Keep a few words of context, starting at a word boundary when there is one.
    var start = at - 8
    val before = trimmed.lastIndexOf(' ', start)
    val after = trimmed.indexOf(' ', start)
    when {
        before >= 0 && start - before <= 6 -> start = before + 1
        after in start until at -> start = after + 1
    }
    if (Character.isLowSurrogate(trimmed[start])) start--
    return "…" + trimmed.substring(start)
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun RecentSearches(recent: List<String>, onPick: (String) -> Unit, onRemove: (String) -> Unit, onClear: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(stringResource(R.string.search_recent), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = 4.dp))
            androidx.compose.material3.TextButton(onClick = onClear) { Text(stringResource(R.string.search_recent_clear)) }
        }
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            recent.forEach { q ->
                androidx.compose.material3.InputChip(
                    selected = false,
                    onClick = { onPick(q) },
                    label = { Text(q, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                    trailingIcon = {
                        Icon(
                            Icons.Rounded.Close, stringResource(R.string.search_recent_remove, q),
                            Modifier.size(18.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable { onRemove(q) },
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
