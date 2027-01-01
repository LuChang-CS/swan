package com.luchangcs.swan.feature.library

import android.app.Activity
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.luchangcs.swan.core.data.tags.EditableSong
import com.luchangcs.swan.core.data.tags.SaveResult
import com.luchangcs.swan.core.data.tags.TagEditorRepository
import com.luchangcs.swan.core.designsystem.component.stableStatusBars
import com.luchangcs.swan.core.metadata.tags.CoverEdit
import com.luchangcs.swan.core.metadata.tags.TagEdit
import com.luchangcs.swan.core.playback.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject

/** Text form of the editable fields; multi-valued fields are joined with "; ". */
data class TagForm(
    val title: String = "", val artists: String = "", val album: String = "", val albumArtists: String = "",
    val date: String = "", val track: String = "", val trackTotal: String = "", val disc: String = "", val discTotal: String = "",
    val genres: String = "", val composers: String = "", val lyricists: String = "", val comment: String = "", val lyrics: String = "",
) {
    /** True when a number field has text that isn't a number (it would otherwise be silently erased). */
    val hasInvalidNumbers: Boolean
        get() = listOf(track, trackTotal, disc, discTotal).any { it.isNotBlank() && number(it) == null }

    fun toEdit(cover: CoverEdit): TagEdit {
        fun multi(s: String) = s.split(';', '；').map { it.trim() }.filter { it.isNotEmpty() }
        fun opt(s: String) = s.trim().ifEmpty { null }
        // "3/12" typed into the track field also fills in the total.
        fun total(field: String, totalField: String) = number(totalField) ?: field.substringAfter('/', "").let(::number)
        return TagEdit(
            title = opt(title), artists = multi(artists), album = opt(album), albumArtists = multi(albumArtists), date = opt(date),
            trackNumber = number(track), trackTotal = total(track, trackTotal),
            discNumber = number(disc), discTotal = total(disc, discTotal),
            genres = multi(genres), composers = multi(composers), lyricists = multi(lyricists), comment = opt(comment), lyrics = opt(lyrics), cover = cover,
        )
    }

    companion object {
        private fun number(s: String): Int? = s.trim().substringBefore('/').trim().toIntOrNull()?.takeIf { it >= 0 }

        fun from(t: TagEdit) = TagForm(
            title = t.title.orEmpty(), artists = t.artists.joinToString("; "), album = t.album.orEmpty(), albumArtists = t.albumArtists.joinToString("; "),
            date = t.date.orEmpty(), track = t.trackNumber?.toString().orEmpty(), trackTotal = t.trackTotal?.toString().orEmpty(),
            disc = t.discNumber?.toString().orEmpty(), discTotal = t.discTotal?.toString().orEmpty(), genres = t.genres.joinToString("; "),
            composers = t.composers.joinToString("; "), lyricists = t.lyricists.joinToString("; "), comment = t.comment.orEmpty(), lyrics = t.lyrics.orEmpty(),
        )
    }
}

@HiltViewModel
class TagEditorViewModel @Inject constructor(
    private val repository: TagEditorRepository,
    private val player: PlayerController,
    savedState: SavedStateHandle,
) : ViewModel() {
    private val songId: Long = savedState.get<String>("id")?.toLongOrNull() ?: -1
    private val _song = MutableStateFlow<EditableSong?>(null)
    val song: StateFlow<EditableSong?> = _song
    val form = MutableStateFlow(TagForm())
    val cover = MutableStateFlow<ByteArray?>(null)
    var coverEdit: CoverEdit = CoverEdit.Keep
        private set
    val saving = MutableStateFlow(false)
    /** False while loading; true with [song] still null when the song no longer exists. */
    val loaded = MutableStateFlow(false)
    private var original = TagForm()

    /** Whether leaving now would throw away edits. */
    val dirty: Boolean get() = form.value != original || coverEdit != CoverEdit.Keep

    init {
        viewModelScope.launch {
            repository.load(songId)?.let { s ->
                _song.value = s
                original = TagForm.from(s.tags)
                form.value = original
                cover.value = s.cover
            }
            loaded.value = true
        }
    }

    /** Reads a picked image off the main thread; false if it couldn't be read or is unreasonably large. */
    fun pickCover(context: Context, uri: Uri, onFailed: () -> Unit) = viewModelScope.launch {
        val bytes = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(1 shl 16)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        if (out.size() > MAX_PICKED_IMAGE) return@runCatching null
                    }
                    out.toByteArray()
                }
            }.getOrNull()
        }
        if (bytes == null) onFailed() else setCover(bytes)
    }

    private suspend fun setCover(bytes: ByteArray) {
        val (mime, data) = withContext(Dispatchers.Default) { repository.prepareCover(bytes) }
        coverEdit = CoverEdit.Replace(mime, data)
        cover.value = data
    }

    private companion object {
        const val MAX_PICKED_IMAGE = 30 * 1024 * 1024
    }

    fun removeCover() {
        coverEdit = CoverEdit.Remove
        cover.value = null
    }

    fun save(onResult: (SaveResult) -> Unit) {
        val s = _song.value ?: return
        if (form.value.hasInvalidNumbers) return
        saving.value = true
        viewModelScope.launch {
            val r = repository.save(s.song, form.value.toEdit(coverEdit))
            if (r == SaveResult.Success) player.songsChanged(listOf(s.song.id))
            saving.value = false
            onResult(r)
        }
    }
}

@Composable
fun TagEditorScreen(viewModel: TagEditorViewModel, onBack: () -> Unit, contentPadding: PaddingValues) {
    val song by viewModel.song.collectAsStateWithLifecycle()
    val form by viewModel.form.collectAsStateWithLifecycle()
    val cover by viewModel.cover.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var retry by remember { mutableStateOf(false) }
    lateinit var handle: (SaveResult) -> Unit
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) viewModel.save { handle(it) }
    }
    handle = { r ->
        when (r) {
            SaveResult.Success -> {
                Toast.makeText(context, context.getString(R.string.tags_saved), Toast.LENGTH_SHORT).show()
                onBack()
            }
            is SaveResult.NeedsPermission -> permission.launch(IntentSenderRequest.Builder(r.intentSender).build())
            is SaveResult.Failed -> Toast.makeText(context, context.getString(R.string.tags_failed, r.message), Toast.LENGTH_LONG).show()
            SaveResult.Interrupted -> Toast.makeText(context, R.string.tags_interrupted, Toast.LENGTH_LONG).show()
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { u -> viewModel.pickCover(context, u) { Toast.makeText(context, R.string.tags_cover_failed, Toast.LENGTH_LONG).show() } }
    }
    val loaded by viewModel.loaded.collectAsStateWithLifecycle()
    val s = song
    // A song deleted meanwhile (or after process death): say so instead of an empty form.
    LaunchedEffect(loaded, s) {
        if (loaded && s == null) {
            Toast.makeText(context, R.string.tags_not_found, Toast.LENGTH_SHORT).show()
            onBack()
        }
    }
    var confirmDiscard by remember { mutableStateOf(false) }
    val back = { if (viewModel.dirty && !saving) confirmDiscard = true else onBack() }
    BackHandler(onBack = back)
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.tags_discard_title)) },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; onBack() }) { Text(stringResource(R.string.tags_discard)) } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.tags_keep_editing)) } },
        )
    }
    fun update(t: (TagForm) -> TagForm) { viewModel.form.value = t(viewModel.form.value) }

    Column(Modifier.fillMaxSize().windowInsetsPadding(stableStatusBars()).imePadding()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
        Text(stringResource(R.string.tags_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
        if (saving) CircularProgressIndicator(Modifier.size(24.dp).padding(end = 8.dp))
        Button(enabled = s?.supported == true && !saving && !form.hasInvalidNumbers, onClick = { viewModel.save { handle(it) } }) { Text(stringResource(R.string.tags_save)) }
    }
    LazyColumn(
        Modifier.weight(1f),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = contentPadding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (s == null) return@LazyColumn
        if (!s.supported) {
            item {
                Text(
                    when {
                        s.song.isCueTrack -> stringResource(R.string.tags_cue)
                        s.unreadable -> stringResource(R.string.tags_unreadable)
                        else -> stringResource(R.string.tags_unsupported, s.song.format)
                    },
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.errorContainer).padding(12.dp),
                )
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val bitmap = remember(cover) { cover?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }.getOrNull() } }
                Box(Modifier.size(120.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                    if (bitmap != null) Image(bitmap, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(48.dp))
                }
                Spacer(Modifier.width(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = s.supported, onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Text(stringResource(R.string.tags_cover_change))
                    }
                    OutlinedButton(enabled = s.supported && cover != null, onClick = viewModel::removeCover) { Text(stringResource(R.string.tags_cover_remove)) }
                }
            }
        }
        item { Field(R.string.tags_field_title, form.title) { v -> update { it.copy(title = v) } } }
        item { Field(R.string.tags_field_artists, form.artists, hint = R.string.tags_multi_hint) { v -> update { it.copy(artists = v) } } }
        item { Field(R.string.tags_field_album, form.album) { v -> update { it.copy(album = v) } } }
        item { Field(R.string.tags_field_album_artists, form.albumArtists, hint = R.string.tags_multi_hint) { v -> update { it.copy(albumArtists = v) } } }
        item { Field(R.string.tags_field_date, form.date, number = true) { v -> update { it.copy(date = v) } } }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(R.string.tags_field_track, form.track, number = true, modifier = Modifier.weight(1f), error = form.track.isInvalidNumber()) { v -> update { it.copy(track = v) } }
                Field(R.string.tags_field_track_total, form.trackTotal, number = true, modifier = Modifier.weight(1f), error = form.trackTotal.isInvalidNumber()) { v -> update { it.copy(trackTotal = v) } }
                Field(R.string.tags_field_disc, form.disc, number = true, modifier = Modifier.weight(1f), error = form.disc.isInvalidNumber()) { v -> update { it.copy(disc = v) } }
                Field(R.string.tags_field_disc_total, form.discTotal, number = true, modifier = Modifier.weight(1f), error = form.discTotal.isInvalidNumber()) { v -> update { it.copy(discTotal = v) } }
            }
        }
        item { Field(R.string.tags_field_genres, form.genres, hint = R.string.tags_multi_hint) { v -> update { it.copy(genres = v) } } }
        item { Field(R.string.tags_field_composers, form.composers, hint = R.string.tags_multi_hint) { v -> update { it.copy(composers = v) } } }
        item { Field(R.string.tags_field_lyricists, form.lyricists, hint = R.string.tags_multi_hint) { v -> update { it.copy(lyricists = v) } } }
        item { Field(R.string.tags_field_comment, form.comment) { v -> update { it.copy(comment = v) } } }
        item {
            OutlinedTextField(
                value = form.lyrics, onValueChange = { v -> update { it.copy(lyrics = v) } },
                label = { Text(stringResource(R.string.tags_field_lyrics)) },
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 360.dp),
            )
        }
        item {
            Text("${stringResource(R.string.tags_file)}: ${s.song.path}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    }
}

private fun String.isInvalidNumber() = isNotBlank() && trim().substringBefore('/').trim().toIntOrNull() == null

@Composable
private fun Field(label: Int, value: String, hint: Int? = null, number: Boolean = false, modifier: Modifier = Modifier.fillMaxWidth(), error: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true, isError = error,
        label = { Text(stringResource(label)) },
        supportingText = hint?.let { { Text(stringResource(it)) } },
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        modifier = modifier,
    )
}
