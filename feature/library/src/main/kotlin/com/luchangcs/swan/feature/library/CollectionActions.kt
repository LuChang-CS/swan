package com.luchangcs.swan.feature.library

import com.luchangcs.swan.core.designsystem.component.sheetMaxHeight
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.designsystem.component.CoverImage
import com.luchangcs.swan.core.model.Album
import com.luchangcs.swan.core.model.Artist
import com.luchangcs.swan.core.model.ArtworkRef
import com.luchangcs.swan.core.model.Folder
import com.luchangcs.swan.core.model.Genre
import com.luchangcs.swan.core.model.Playlist
import com.luchangcs.swan.core.model.PlayContext
import com.luchangcs.swan.core.model.PlayContextKind
import com.luchangcs.swan.core.model.Song

/** What a long-press on an album, artist, playlist, genre or folder acts on. */
data class CollectionTarget(val context: PlayContext, val title: String, val subtitle: String?, val cover: ArtworkRef?)

fun Album.target() = CollectionTarget(PlayContext.album(id), title, artist.ifBlank { null }, cover)
fun Artist.target() = CollectionTarget(PlayContext.artist(id), name, null, cover)
fun Genre.target() = CollectionTarget(PlayContext.genre(id), name, null, cover)
fun Folder.target() = CollectionTarget(PlayContext.folder(path), name, path, cover)
fun Playlist.target() = CollectionTarget(PlayContext.playlist(id), name, null, cover)

/** Opens the collection long-press menu; null where no menu is provided. */
val LocalCollectionMenu = staticCompositionLocalOf<((CollectionTarget) -> Unit)?> { null }

/** Long-press handler for [target], or null when the screen has no collection menu. */
@Composable
fun collectionLongPress(target: () -> CollectionTarget): (() -> Unit)? = LocalCollectionMenu.current?.let { open -> { open(target()) } }

@Composable
fun ProvideCollectionMenu(viewModel: SongActionsViewModel, nav: LibraryNav, content: @Composable () -> Unit) {
    var target by remember { mutableStateOf<CollectionTarget?>(null) }
    CompositionLocalProvider(LocalCollectionMenu provides { target = it }) { content() }
    target?.let { CollectionActionsSheet(it, viewModel, nav, onDismiss = { target = null }) }
}

/** Long-press menu for a whole collection: play, shuffle, queue, add to a playlist, open. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionActionsSheet(target: CollectionTarget, viewModel: SongActionsViewModel, nav: LibraryNav, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val songs by produceState<List<Song>?>(null, target.context) { value = viewModel.songsOf(target.context) }
    var addTo by remember { mutableStateOf(false) }
    songs?.takeIf { addTo }?.let {
        AddToPlaylistFlow(it, viewModel, onDismiss)
        return
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.sheetMaxHeight().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Row(Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val shape = if (target.context.kind == PlayContextKind.ARTIST) com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics.current.artistShape else RoundedCornerShape(com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics.current.listCoverRadius)
                CoverImage(target.cover, target.title, shape, Modifier.size(56.dp))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(target.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val count = songs?.size
                    val sub = listOfNotNull(
                        target.subtitle?.takeIf { it.isNotBlank() },
                        count?.let { pluralStringResource(com.luchangcs.swan.core.designsystem.R.plurals.ds_songs, it, it) },
                    ).joinToString(" · ")
                    if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            val ready = !songs.isNullOrEmpty()

            @Composable
            fun action(icon: ImageVector, label: String, enabled: Boolean = ready, dismiss: Boolean = true, onClick: () -> Unit) = ListItem(
                headlineContent = { Text(label, color = if (enabled) Color.Unspecified else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)) },
                leadingContent = { Icon(icon, null, tint = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable(enabled = enabled) { onClick(); if (dismiss) onDismiss() },
            )
            action(Icons.Rounded.PlayArrow, stringResource(R.string.library_play_all)) { viewModel.playContext(target.context) }
            action(Icons.Rounded.Shuffle, stringResource(R.string.library_shuffle)) { viewModel.playContext(target.context, shuffle = true) }
            action(Icons.AutoMirrored.Rounded.PlaylistPlay, stringResource(R.string.action_play_next)) {
                val list = songs.orEmpty()
                viewModel.playNext(list)
                Toast.makeText(context, context.resources.getQuantityString(R.plurals.collection_play_next_done, list.size, list.size), Toast.LENGTH_SHORT).show()
            }
            action(Icons.AutoMirrored.Rounded.QueueMusic, stringResource(R.string.action_add_to_queue)) {
                val list = songs.orEmpty()
                viewModel.addToQueue(list)
                Toast.makeText(context, context.resources.getQuantityString(R.plurals.collection_queued, list.size, list.size), Toast.LENGTH_SHORT).show()
            }
            action(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.action_add_to_playlist), dismiss = false) { addTo = true }
            action(Icons.AutoMirrored.Rounded.OpenInNew, stringResource(openLabel(target.context.kind)), enabled = true) { nav.open(target) }
            Spacer(Modifier.height(16.dp))
        }
    }
}

private fun openLabel(kind: PlayContextKind) = when (kind) {
    PlayContextKind.ALBUM -> R.string.action_go_album
    PlayContextKind.ARTIST -> R.string.action_go_artist
    PlayContextKind.PLAYLIST -> R.string.collection_open_playlist
    PlayContextKind.GENRE -> R.string.collection_open_genre
    PlayContextKind.FOLDER -> R.string.collection_open_folder
}

fun LibraryNav.open(target: CollectionTarget) {
    val c = target.context
    when (c.kind) {
        PlayContextKind.ALBUM -> openAlbum(c.id)
        PlayContextKind.ARTIST -> openArtist(c.id)
        PlayContextKind.PLAYLIST -> openPlaylist(c.id)
        PlayContextKind.GENRE -> openGenre(c.id, target.title)
        PlayContextKind.FOLDER -> openFolder(c.key)
    }
}
