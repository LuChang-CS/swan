package com.luchangcs.swan.feature.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Settings pages. The first three have their own screens; the rest are pages of [SettingsScreen]. */
enum class SettingsCategory { APPEARANCE, PLAYBACK, LYRICS, LIBRARY, GENERAL, DATA, ABOUT }

private data class CategoryInfo(val category: SettingsCategory, val icon: ImageVector, val title: Int, val items: Int, val color: Color)

private val Categories = listOf(
    CategoryInfo(SettingsCategory.APPEARANCE, Icons.Rounded.Palette, R.string.settings_cat_appearance, R.string.settings_cat_appearance_items, Color(0xFF8B5CF6)),
    CategoryInfo(SettingsCategory.PLAYBACK, Icons.Rounded.GraphicEq, R.string.settings_cat_playback, R.string.settings_cat_playback_items, Color(0xFF3B82F6)),
    CategoryInfo(SettingsCategory.LYRICS, com.luchangcs.swan.core.designsystem.component.SwanIcons.Lyrics, R.string.settings_cat_lyrics, R.string.settings_cat_lyrics_items, Color(0xFFE5487D)),
    CategoryInfo(SettingsCategory.LIBRARY, Icons.Rounded.LibraryMusic, R.string.settings_cat_library, R.string.settings_cat_library_items, Color(0xFF10B981)),
    CategoryInfo(SettingsCategory.GENERAL, Icons.Rounded.TouchApp, R.string.settings_cat_general, R.string.settings_cat_general_items, Color(0xFFF97316)),
    CategoryInfo(SettingsCategory.DATA, Icons.Rounded.Backup, R.string.settings_cat_data, R.string.settings_cat_data_items, Color(0xFF0EA5E9)),
    CategoryInfo(SettingsCategory.ABOUT, Icons.AutoMirrored.Rounded.HelpOutline, R.string.settings_cat_about, R.string.settings_cat_about_items, Color(0xFF64748B)),
)

internal fun SettingsCategory.titleRes() = Categories.first { it.category == this }.title

/** One searchable setting: where it lives and the key its page highlights (null: found by its title). */
private data class SearchEntry(val category: SettingsCategory, val key: String?, val title: Int, val desc: Int? = null)

private val SearchIndex = listOf(
    SearchEntry(SettingsCategory.APPEARANCE, null, R.string.skin_title),
    SearchEntry(SettingsCategory.APPEARANCE, null, R.string.settings_theme),
    SearchEntry(SettingsCategory.APPEARANCE, null, R.string.settings_style),
    SearchEntry(SettingsCategory.APPEARANCE, null, R.string.appearance_accent),
    SearchEntry(SettingsCategory.APPEARANCE, null, R.string.appearance_gradients, R.string.appearance_gradients_desc),
    SearchEntry(SettingsCategory.APPEARANCE, null, R.string.appearance_corner),
    SearchEntry(SettingsCategory.APPEARANCE, null, R.string.appearance_font),
    SearchEntry(SettingsCategory.APPEARANCE, null, R.string.icon_title),
    SearchEntry(SettingsCategory.APPEARANCE, null, R.string.settings_player_style),
    SearchEntry(SettingsCategory.APPEARANCE, null, R.string.settings_vinyl_hole, R.string.settings_vinyl_hole_desc),
    SearchEntry(SettingsCategory.APPEARANCE, null, R.string.settings_np_background),
    SearchEntry(SettingsCategory.APPEARANCE, null, R.string.settings_visualizer),
    SearchEntry(SettingsCategory.APPEARANCE, null, R.string.settings_seek_style),
    SearchEntry(SettingsCategory.APPEARANCE, null, R.string.settings_lyrics_size),
    SearchEntry(SettingsCategory.APPEARANCE, null, R.string.settings_lyrics_align),
    SearchEntry(SettingsCategory.APPEARANCE, null, R.string.settings_title_align),
    SearchEntry(SettingsCategory.APPEARANCE, null, R.string.settings_np_swipe_skip, R.string.settings_np_swipe_skip_desc),
    SearchEntry(SettingsCategory.APPEARANCE, null, R.string.settings_np_hide_status_bar, R.string.settings_np_hide_status_bar_desc),
    SearchEntry(SettingsCategory.APPEARANCE, null, R.string.settings_full_cover_page),
    SearchEntry(SettingsCategory.APPEARANCE, null, R.string.appearance_np),
    SearchEntry(SettingsCategory.PLAYBACK, null, R.string.audio_eq),
    SearchEntry(SettingsCategory.PLAYBACK, null, R.string.audio_per_device),
    SearchEntry(SettingsCategory.PLAYBACK, null, R.string.audio_replaygain, R.string.audio_replaygain_desc),
    SearchEntry(SettingsCategory.PLAYBACK, null, R.string.audio_crossfade),
    SearchEntry(SettingsCategory.PLAYBACK, null, R.string.audio_crossfade_albums),
    SearchEntry(SettingsCategory.PLAYBACK, null, R.string.audio_fade, R.string.audio_fade_desc),
    SearchEntry(SettingsCategory.PLAYBACK, null, R.string.audio_skip_silence),
    SearchEntry(SettingsCategory.PLAYBACK, null, R.string.audio_mono),
    SearchEntry(SettingsCategory.PLAYBACK, null, R.string.audio_resume_other_apps, R.string.audio_resume_other_apps_desc),
    SearchEntry(SettingsCategory.PLAYBACK, null, R.string.audio_previous_restarts, R.string.audio_previous_restarts_desc),
    SearchEntry(SettingsCategory.PLAYBACK, null, R.string.audio_balance),
    SearchEntry(SettingsCategory.PLAYBACK, null, R.string.audio_long_audio),
    SearchEntry(SettingsCategory.PLAYBACK, null, R.string.audio_focus_title),
    SearchEntry(SettingsCategory.PLAYBACK, null, R.string.audio_resume_connect, R.string.audio_resume_connect_desc),
    SearchEntry(SettingsCategory.PLAYBACK, null, R.string.audio_resume_interrupt, R.string.audio_resume_interrupt_desc),
    SearchEntry(SettingsCategory.PLAYBACK, null, R.string.audio_duck, R.string.audio_duck_desc),
    SearchEntry(SettingsCategory.PLAYBACK, null, R.string.notif_buttons_title, R.string.notif_buttons_desc),
    SearchEntry(SettingsCategory.LYRICS, "lyrics_desktop", R.string.search_lyrics_desktop),
    SearchEntry(SettingsCategory.LYRICS, null, R.string.search_lyrics_status),
    SearchEntry(SettingsCategory.LYRICS, null, R.string.search_lyrics_car),
    SearchEntry(SettingsCategory.LYRICS, "lyrics_style", R.string.search_lyrics_style),
    SearchEntry(SettingsCategory.LYRICS, null, R.string.search_lyrics_folders, R.string.search_lyrics_folders_desc),
    SearchEntry(SettingsCategory.LIBRARY, "rescan", R.string.settings_rescan),
    SearchEntry(SettingsCategory.LIBRARY, "full_rescan", R.string.settings_full_rescan, R.string.settings_full_rescan_desc),
    SearchEntry(SettingsCategory.LIBRARY, "all_files", R.string.settings_all_files, R.string.settings_all_files_off),
    SearchEntry(SettingsCategory.LIBRARY, "folders", R.string.settings_folders),
    SearchEntry(SettingsCategory.LIBRARY, "excluded", R.string.settings_excluded),
    SearchEntry(SettingsCategory.LIBRARY, "min_duration", R.string.settings_min_duration),
    SearchEntry(SettingsCategory.LIBRARY, "hidden", R.string.settings_hidden),
    SearchEntry(SettingsCategory.LIBRARY, "ignore_articles", R.string.settings_ignore_articles, R.string.settings_ignore_articles_desc),
    SearchEntry(SettingsCategory.LIBRARY, "featured", R.string.settings_featured, R.string.settings_featured_desc),
    SearchEntry(SettingsCategory.LIBRARY, "separators", R.string.settings_separators),
    SearchEntry(SettingsCategory.LIBRARY, "exceptions", R.string.settings_exceptions, R.string.settings_exceptions_desc),
    SearchEntry(SettingsCategory.LIBRARY, "pack", R.string.settings_pack),
    SearchEntry(SettingsCategory.GENERAL, "language", R.string.settings_language),
    SearchEntry(SettingsCategory.GENERAL, "start_page", R.string.settings_start_page),
    SearchEntry(SettingsCategory.GENERAL, "tap", R.string.settings_tap),
    SearchEntry(SettingsCategory.GENERAL, "index_bar", R.string.settings_index_bar, R.string.settings_index_bar_desc),
    SearchEntry(SettingsCategory.GENERAL, "hide_nav", R.string.settings_hide_nav, R.string.settings_hide_nav_desc),
    SearchEntry(SettingsCategory.GENERAL, "bubble", R.string.settings_bubble),
    SearchEntry(SettingsCategory.DATA, "backup", R.string.settings_backup, R.string.settings_backup_desc),
    SearchEntry(SettingsCategory.DATA, "restore", R.string.settings_restore, R.string.settings_restore_desc),
    SearchEntry(SettingsCategory.DATA, "clear_history", R.string.settings_clear_history, R.string.settings_clear_history_desc),
    SearchEntry(SettingsCategory.DATA, "crash_logs", R.string.settings_crash_logs),
    SearchEntry(SettingsCategory.ABOUT, "help", R.string.help_title),
    SearchEntry(SettingsCategory.ABOUT, "version", R.string.settings_about),
)

/** The first settings page: a search field and the categories, each listing its main items. */
@Composable
internal fun SettingsHome(versionName: String, bottomPadding: androidx.compose.ui.unit.Dp, onOpen: (SettingsCategory, String?) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    // Labels are resolved once per language so filtering doesn't touch resources on every keystroke.
    val labels = remember(context.resources.configuration) {
        SearchIndex.map { e -> e to (context.getString(e.title) + " " + (e.desc?.let(context::getString) ?: "")).lowercase() }
    }
    val q = query.trim().lowercase()
    val results = if (q.isEmpty()) emptyList() else labels.filter { (e, text) -> q.split(' ').filter { it.isNotEmpty() }.all { text.contains(it) } || context.getString(e.category.titleRes()).lowercase().contains(q) }.map { it.first }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomPadding + 24.dp)) {
        item(key = "search") {
            TextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.settings_search_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, stringResource(R.string.settings_search_clear)) }
                },
                singleLine = true,
                shape = RoundedCornerShape(50),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        if (q.isEmpty()) {
            items(Categories, key = { it.category.name }) { c ->
                val items = if (c.category == SettingsCategory.ABOUT) stringResource(c.items, versionName) else stringResource(c.items)
                CategoryRow(c.icon, c.color, stringResource(c.title), items) { onOpen(c.category, null) }
            }
        } else if (results.isEmpty()) {
            item(key = "empty") {
                Text(
                    stringResource(R.string.settings_search_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                )
            }
        } else {
            items(results, key = { "${it.category}_${it.title}" }) { e ->
                val info = Categories.first { it.category == e.category }
                val title = stringResource(e.title)
                CategoryRow(info.icon, info.color, title, stringResource(info.title)) {
                    focusManager.clearFocus()
                    // Without a key the page finds the setting by its title.
                    onOpen(e.category, e.key ?: title)
                }
            }
        }
    }
}

@Composable
private fun CategoryRow(icon: ImageVector, color: Color, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

