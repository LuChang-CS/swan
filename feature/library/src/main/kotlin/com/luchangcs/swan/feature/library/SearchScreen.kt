package com.luchangcs.swan.feature.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.searchResults.collectAsStateWithLifecycle()
    val current by viewModel.currentSongId.collectAsStateWithLifecycle()
    var actions by remember { mutableStateOf<Song?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (autoFocus) runCatching { focus.requestFocus() } }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        OutlinedTextField(
            value = query,
            onValueChange = { viewModel.query.value = it },
            modifier = Modifier.fillMaxWidth().padding(16.dp).focusRequester(focus),
            placeholder = { Text(stringResource(R.string.search_hint)) },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { viewModel.query.value = "" }) { Icon(Icons.Rounded.Close, null) } },
            singleLine = true,
            shape = RoundedCornerShape(50),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        )
        when {
            query.isBlank() -> EmptyState(Icons.Rounded.Search, stringResource(R.string.search_songs), stringResource(R.string.search_tip))
            results.isEmpty -> EmptyState(Icons.Rounded.Search, stringResource(R.string.search_empty, query), stringResource(R.string.search_tip))
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp)) {
                if (results.artists.isNotEmpty()) {
                    item { SectionLabel(stringResource(R.string.search_artists)) }
                    items(results.artists.take(5), key = { "ar${it.id}" }) { a ->
                        ArtistRow(a, "${pluralStringResource(com.luchangcs.swan.core.designsystem.R.plurals.ds_albums, a.albumCount, a.albumCount)} · ${pluralStringResource(com.luchangcs.swan.core.designsystem.R.plurals.ds_songs, a.songCount, a.songCount)}", onClick = { nav.openArtist(a.id) })
                    }
                }
                if (results.albums.isNotEmpty()) {
                    item {
                        SectionLabel(stringResource(R.string.search_albums))
                        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                            items(results.albums, key = { "al${it.id}" }) { a -> AlbumCard(a, onClick = { nav.openAlbum(a.id) }, modifier = Modifier.width(150.dp)) }
                        }
                    }
                }
                if (results.songs.isNotEmpty()) {
                    item { SectionLabel(stringResource(R.string.search_songs)) }
                    items(results.songs.size, key = { "s${results.songs[it].id}" }) { i ->
                        val s = results.songs[i]
                        SongRow(s, playing = s.id == current, onClick = { viewModel.play(results.songs, i) }, onMore = { actions = s }, trailingEndPadding = false)
                    }
                }
            }
        }
    }
    actions?.let { SongActionsSheet(it, viewModel, nav, onDismiss = { actions = null }) }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp))
}
