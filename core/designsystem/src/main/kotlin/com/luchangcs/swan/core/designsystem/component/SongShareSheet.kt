package com.luchangcs.swan.core.designsystem.component

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.luchangcs.swan.core.designsystem.R
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.artwork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ShareCardStyle { COVER, LYRICS, POLAROID }

data class ShareLine(val text: String, val translation: String? = null)

const val MAX_SHARE_LINES = 6

private val CardWidth = 320.dp
private val CardHeight = 480.dp
private const val PreviewScale = 0.72f
private const val ExportWidthPx = 1080f

/**
 * Share options for one song: an image card (cover / lyrics / polaroid) rendered live and exported as PNG,
 * or the audio file itself. [lyrics] is null when the song has no lyrics.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongShareSheet(
    song: Song,
    lyrics: List<ShareLine>?,
    initialSelection: Set<Int> = emptySet(),
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val usableLines = remember(lyrics) { lyrics?.withIndex()?.filter { it.value.text.isNotBlank() }.orEmpty() }
    var selection by remember(lyrics) { mutableStateOf(initialSelection.filter { i -> usableLines.any { it.index == i } }.toSet()) }
    var style by remember { mutableStateOf(if (selection.isNotEmpty()) ShareCardStyle.LYRICS else ShareCardStyle.COVER) }
    val layer = rememberCaptureLayer()
    val colors = rememberCoverColors(song.artwork)
    val chosen = selection.sorted().mapNotNull { lyrics?.getOrNull(it) }
    val fileName = remember(song.id, style) { "swan-${song.id}-${style.name.lowercase()}.png" }
    val chooser = stringResource(R.string.ds_share)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.sheetMaxHeight().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            // The card is laid out at a fixed export density (1080 px wide on every phone) and scaled down for preview.
            val screen = LocalDensity.current
            val export = remember { Density(ExportWidthPx / CardWidth.value, 1f) }
            val scale = PreviewScale * screen.density / export.density
            Box(Modifier.fillMaxWidth().height(CardHeight * PreviewScale), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.requiredSize(with(screen) { (CardWidth.value * export.density).toDp() }, with(screen) { (CardHeight.value * export.density).toDp() })
                        .graphicsLayer { scaleX = scale; scaleY = scale }
                        .shadow(12.dp, RoundedCornerShape(20.dp / scale * PreviewScale))
                        .clip(RoundedCornerShape(20.dp / scale * PreviewScale))
                        .captureInto(layer),
                ) {
                    CompositionLocalProvider(LocalDensity provides export) {
                        SongShareCard(song, style, chosen, colors)
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                listOf(
                    ShareCardStyle.COVER to R.string.ds_share_style_cover,
                    ShareCardStyle.LYRICS to R.string.ds_share_style_lyrics,
                    ShareCardStyle.POLAROID to R.string.ds_share_style_polaroid,
                ).forEach { (s, label) ->
                    FilterChip(selected = style == s, onClick = { style = s }, label = { Text(stringResource(label)) })
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { scope.launch { shareImage(context, layer.toImageBitmap(), fileName, chooser) } },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Share, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.ds_share_image), maxLines = 1)
                }
                FilledTonalButton(
                    onClick = {
                        scope.launch {
                            val ok = saveImageToGallery(context, layer.toImageBitmap(), fileName)
                            Toast.makeText(context, if (ok) R.string.ds_saved_to_gallery else R.string.ds_share_failed, Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.ds_save_image), maxLines = 1)
                }
            }
            if (song.path.isNotEmpty() || song.uri.startsWith("content://")) {
                FilledTonalButton(
                    onClick = { if (!shareSongFile(context, song, chooser)) Toast.makeText(context, R.string.ds_share_failed, Toast.LENGTH_SHORT).show() },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Rounded.AudioFile, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    // A CUE track is a slice of one big file: say that the whole album file is sent.
                    Text(stringResource(if (song.isCueTrack) R.string.ds_share_file_cue else R.string.ds_share_file))
                }
            }
            if (style != ShareCardStyle.COVER) {
                Text(
                    if (usableLines.isEmpty()) stringResource(R.string.ds_share_no_lyrics)
                    else stringResource(R.string.ds_share_pick_lines, if (style == ShareCardStyle.POLAROID) 1 else MAX_SHARE_LINES),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp),
                )
                usableLines.forEach { (i, line) ->
                    val checked = i in selection
                    Row(
                        // Toggleable (not just clickable) so screen readers announce each line as checked or not.
                        Modifier.fillMaxWidth().toggleable(value = checked, role = androidx.compose.ui.semantics.Role.Checkbox) {
                            selection = when {
                                checked -> selection - i
                                style == ShareCardStyle.POLAROID -> setOf(i)
                                selection.size >= MAX_SHARE_LINES -> selection
                                else -> selection + i
                            }
                        }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(8.dp))
                        Text(line.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 8.dp))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** The exported card; laid out at a fixed 320×480 dp so every export looks the same. */
@Composable
fun SongShareCard(song: Song, style: ShareCardStyle, lines: List<ShareLine>, colors: CoverColors?, modifier: Modifier = Modifier) {
    val dominant = colors?.dominant ?: Color(0xFF6C4BFF)
    val dark = colors?.darkMuted ?: Color(0xFF1B1530)
    val vibrant = colors?.vibrant ?: Color(0xFFB44CE0)
    Box(modifier.requiredSize(CardWidth, CardHeight)) {
        when (style) {
            ShareCardStyle.COVER -> CoverCard(song, lerp(dominant, Color.Black, 0.15f), lerp(dark, Color.Black, 0.35f))
            ShareCardStyle.LYRICS -> LyricsCard(song, lines, dark, vibrant)
            ShareCardStyle.POLAROID -> PolaroidCard(song, lines.firstOrNull())
        }
    }
}

@Composable
private fun CoverCard(song: Song, top: Color, bottom: Color) {
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, bottom))).padding(24.dp),
    ) {
        CoverImage(
            song.artwork, song.album ?: song.title, RoundedCornerShape(16.dp),
            Modifier.fillMaxWidth().aspectRatio(1f).shadow(18.dp, RoundedCornerShape(16.dp)),
            sizePx = 900,
        )
        Spacer(Modifier.height(20.dp))
        Text(song.title, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 26.sp)
        Spacer(Modifier.height(4.dp))
        Text(
            listOfNotNull(song.artist.takeIf { it.isNotBlank() }, song.album).joinToString(" — "),
            color = Color.White.copy(alpha = 0.72f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.weight(1f))
        CardFooter(Color.White, qualityLabel(song))
    }
}

@Composable
private fun LyricsCard(song: Song, lines: List<ShareLine>, dark: Color, vibrant: Color) {
    Box(Modifier.fillMaxSize().background(lerp(dark, Color.Black, 0.3f))) {
        // Modifier.blur needs RenderEffect (Android 12+); an unblurred cover would be too busy behind text.
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            CoverImage(song.artwork, song.album ?: song.title, RoundedCornerShape(0.dp), Modifier.fillMaxSize().blur(60.dp).graphicsLayer { alpha = 0.75f }, sizePx = 200)
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.1f), Color.Black.copy(alpha = 0.5f)))))
        Column(Modifier.fillMaxSize().padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoverImage(song.artwork, song.album ?: song.title, RoundedCornerShape(10.dp), Modifier.size(52.dp), sizePx = 200)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(song.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.weight(1f))
            Text("“", color = lerp(vibrant, Color.White, 0.25f), fontSize = 64.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, lineHeight = 64.sp, modifier = Modifier.height(44.dp))
            val size = when (lines.size) { 0, 1, 2 -> 23; 3, 4 -> 19; else -> 16 }
            if (lines.isEmpty()) {
                Text(song.title, color = Color.White, fontSize = size.sp, fontWeight = FontWeight.ExtraBold, lineHeight = (size * 1.35f).sp)
            }
            lines.forEach { line ->
                Text(line.text, color = Color.White, fontSize = size.sp, fontWeight = FontWeight.ExtraBold, lineHeight = (size * 1.35f).sp, modifier = Modifier.padding(top = 6.dp))
                line.translation?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = Color.White.copy(alpha = 0.7f), fontSize = (size * 0.62f).sp, lineHeight = (size * 0.9f).sp)
                }
            }
            Spacer(Modifier.weight(1.3f))
            CardFooter(Color.White, null)
        }
    }
}

@Composable
private fun PolaroidCard(song: Song, line: ShareLine?) {
    val ink = Color(0xFF2B2622)
    val date = remember { SimpleDateFormat("yyyy.MM.dd", Locale.ROOT).format(Date()) }
    Column(Modifier.fillMaxSize().background(Color(0xFFF3EFE7)).padding(22.dp)) {
        Column(
            Modifier.fillMaxWidth().shadow(4.dp, RoundedCornerShape(3.dp)).background(Color.White).padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 14.dp),
        ) {
            CoverImage(song.artwork, song.album ?: song.title, RoundedCornerShape(1.dp), Modifier.fillMaxWidth().aspectRatio(1f), sizePx = 900)
            Spacer(Modifier.height(12.dp))
            Text(
                line?.text ?: song.title,
                color = ink, fontSize = if (line != null) 15.sp else 18.sp, fontFamily = FontFamily.Serif,
                fontStyle = if (line != null) FontStyle.Italic else FontStyle.Normal,
                maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 20.sp,
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(song.title, color = ink, fontSize = 17.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(song.artist, color = ink.copy(alpha = 0.6f), fontSize = 13.sp, fontFamily = FontFamily.Serif, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.weight(1f))
        CardFooter(ink, date)
    }
}

@Composable
private fun CardFooter(color: Color, trailing: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ds_swan_mark), null, tint = color, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.ds_share_listening), color = color.copy(alpha = 0.85f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.weight(1f))
        trailing?.takeIf { it.isNotBlank() }?.let {
            Text(
                it, color = color.copy(alpha = 0.8f), fontSize = 10.sp, maxLines = 1,
                modifier = Modifier.border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

/** Saves a PNG to Pictures/Swan through MediaStore (no storage permission needed on Android 10+). */
suspend fun saveImageToGallery(context: Context, image: ImageBitmap, fileName: String): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Swan")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
        resolver.openOutputStream(uri)?.use { image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
        resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        true
    }.getOrDefault(false)
}

/** Opens the share sheet for the song's audio file; returns false when no shareable URI exists. */
fun shareSongFile(context: Context, song: Song, chooserTitle: String): Boolean {
    val uri = when {
        song.uri.startsWith("content://") -> Uri.parse(song.uri)
        song.path.isNotEmpty() -> runCatching { FileProvider.getUriForFile(context, "${context.packageName}.files", File(song.path)) }.getOrNull()
        else -> null
    } ?: return false
    val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()?.takeIf { it.startsWith("audio/") } ?: audioMime(song.format)
    val send = Intent(Intent.ACTION_SEND)
        .setType(mime)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, if (song.isCueTrack) File(song.path).name else listOf(song.title, song.artist).filter { it.isNotBlank() }.joinToString(" - "))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(if (song.isCueTrack) File(song.path).name else song.title, uri)
    return runCatching {
        context.startActivity(Intent.createChooser(send, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}

private fun audioMime(format: String): String = when (format.uppercase()) {
    "FLAC" -> "audio/flac"
    "MP3" -> "audio/mpeg"
    "M4A", "AAC", "ALAC", "MP4" -> "audio/mp4"
    "OGG", "VORBIS", "OPUS" -> "audio/ogg"
    "WAV" -> "audio/wav"
    "AIFF" -> "audio/aiff"
    "APE" -> "audio/x-ape"
    else -> "audio/*"
}
