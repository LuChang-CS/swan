package com.luchangcs.swan.feature.settings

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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.designsystem.component.SwanIcons
import com.luchangcs.swan.core.designsystem.component.settingsLineAbove
import com.luchangcs.swan.feature.player.R as PlayerR

/** Settings pages. The first three have their own screens; the rest are pages of [SettingsScreen]. */
enum class SettingsCategory { APPEARANCE, PLAYBACK, LYRICS, LIBRARY, GENERAL, DATA, ABOUT }

private data class CategoryInfo(val category: SettingsCategory, val icon: ImageVector, val title: Int, val items: Int, val color: Color)

private val Categories = listOf(
    CategoryInfo(SettingsCategory.APPEARANCE, Icons.Rounded.Palette, R.string.settings_cat_appearance, R.string.settings_cat_appearance_items, Color(0xFF8B5CF6)),
    CategoryInfo(SettingsCategory.PLAYBACK, Icons.Rounded.GraphicEq, R.string.settings_cat_playback, R.string.settings_cat_playback_items, Color(0xFF3B82F6)),
    CategoryInfo(SettingsCategory.LYRICS, SwanIcons.Lyrics, R.string.settings_cat_lyrics, R.string.settings_cat_lyrics_items, Color(0xFFE5487D)),
    CategoryInfo(SettingsCategory.LIBRARY, Icons.Rounded.LibraryMusic, R.string.settings_cat_library, R.string.settings_cat_library_items, Color(0xFF10B981)),
    CategoryInfo(SettingsCategory.GENERAL, Icons.Rounded.TouchApp, R.string.settings_cat_general, R.string.settings_cat_general_items, Color(0xFFF97316)),
    CategoryInfo(SettingsCategory.DATA, Icons.Rounded.Backup, R.string.settings_cat_data, R.string.settings_cat_data_items, Color(0xFF0EA5E9)),
    CategoryInfo(SettingsCategory.ABOUT, Icons.AutoMirrored.Rounded.HelpOutline, R.string.settings_cat_about, R.string.settings_cat_about_items, Color(0xFF64748B)),
)

internal fun SettingsCategory.titleRes() = Categories.first { it.category == this }.title

/**
 * A page a search result or a help link opens: a category's page, or a page inside one ([parent]). Pages without a
 * parent are named like their [SettingsCategory].
 */
enum class SettingsPage(val parent: SettingsPage?, internal val title: Int) {
    APPEARANCE(null, R.string.settings_cat_appearance),
    NOW_PLAYING(APPEARANCE, R.string.appearance_np),
    FONT(APPEARANCE, R.string.appearance_font),
    CORNER(APPEARANCE, R.string.appearance_corner),
    PLAYBACK(null, R.string.settings_cat_playback),
    EQUALIZER(PLAYBACK, R.string.audio_eq),
    REPLAY_GAIN(PLAYBACK, R.string.audio_replaygain),
    PLAYBACK_MORE(PLAYBACK, R.string.audio_more),
    LYRICS(null, R.string.settings_cat_lyrics),
    DESKTOP_LYRICS(LYRICS, R.string.page_desktop_lyrics),
    LIBRARY(null, R.string.settings_cat_library),
    GENERAL(null, R.string.settings_cat_general),
    DATA(null, R.string.settings_cat_data),
    ABOUT(null, R.string.settings_cat_about),
    ;

    val category: SettingsCategory get() = SettingsCategory.valueOf((parent ?: this).name)
}

/**
 * One searchable setting: the page it's on and the key the page highlights (null: found by its title). [focus]: the
 * title to highlight instead, for a setting that only shows under one choice (under the style it belongs to).
 */
private data class SearchEntry(val page: SettingsPage, val key: String?, val title: Int, val desc: Int? = null, val focus: Int? = null)

private val SearchIndex = listOf(
    SearchEntry(SettingsPage.APPEARANCE, null, R.string.skin_title),
    SearchEntry(SettingsPage.APPEARANCE, null, R.string.settings_theme),
    SearchEntry(SettingsPage.APPEARANCE, null, R.string.settings_style),
    SearchEntry(SettingsPage.APPEARANCE, null, R.string.appearance_accent),
    SearchEntry(SettingsPage.APPEARANCE, null, R.string.appearance_gradients, R.string.appearance_gradients_desc),
    SearchEntry(SettingsPage.CORNER, null, R.string.appearance_corner),
    SearchEntry(SettingsPage.FONT, null, R.string.appearance_font),
    SearchEntry(SettingsPage.FONT, null, R.string.font_serif_latin, focus = R.string.font_group_phone),
    SearchEntry(SettingsPage.FONT, null, R.string.font_group_phone),
    SearchEntry(SettingsPage.FONT, null, R.string.font_pick, focus = R.string.font_group_file),
    SearchEntry(SettingsPage.APPEARANCE, null, R.string.icon_title),
    SearchEntry(SettingsPage.APPEARANCE, null, R.string.appearance_np),
    SearchEntry(SettingsPage.CORNER, null, R.string.corner_round_artists, R.string.corner_round_artists_summary),
    SearchEntry(SettingsPage.APPEARANCE, null, R.string.notif_buttons_title, R.string.notif_buttons_desc),
    SearchEntry(SettingsPage.NOW_PLAYING, null, PlayerR.string.player_style),
    SearchEntry(SettingsPage.NOW_PLAYING, null, PlayerR.string.player_vinyl_hole, focus = PlayerR.string.player_style),
    SearchEntry(SettingsPage.NOW_PLAYING, null, PlayerR.string.player_full_cover_page, PlayerR.string.player_full_cover_page_hint, focus = PlayerR.string.player_style),
    SearchEntry(SettingsPage.NOW_PLAYING, null, PlayerR.string.player_visualizer_style, focus = PlayerR.string.player_style),
    SearchEntry(SettingsPage.NOW_PLAYING, null, PlayerR.string.player_background),
    SearchEntry(SettingsPage.NOW_PLAYING, null, PlayerR.string.player_blur, focus = PlayerR.string.player_background),
    SearchEntry(SettingsPage.NOW_PLAYING, null, PlayerR.string.np_show_quality, PlayerR.string.np_show_quality_desc),
    SearchEntry(SettingsPage.NOW_PLAYING, null, PlayerR.string.np_quality_fields),
    SearchEntry(SettingsPage.NOW_PLAYING, null, PlayerR.string.np_lyric_line, PlayerR.string.np_lyric_line_desc),
    SearchEntry(SettingsPage.NOW_PLAYING, null, PlayerR.string.np_lyrics_karaoke, PlayerR.string.np_lyrics_karaoke_desc),
    SearchEntry(SettingsPage.NOW_PLAYING, null, PlayerR.string.np_play_filled),
    SearchEntry(SettingsPage.NOW_PLAYING, null, PlayerR.string.player_title_align),
    SearchEntry(SettingsPage.NOW_PLAYING, null, PlayerR.string.player_title_size, PlayerR.string.player_title_size_desc),
    SearchEntry(SettingsPage.NOW_PLAYING, null, PlayerR.string.np_queue_position, PlayerR.string.np_queue_position_desc),
    SearchEntry(SettingsPage.NOW_PLAYING, null, PlayerR.string.player_seek_style),
    SearchEntry(SettingsPage.NOW_PLAYING, null, PlayerR.string.player_lyrics_size),
    SearchEntry(SettingsPage.NOW_PLAYING, null, PlayerR.string.player_lyrics_align),
    SearchEntry(SettingsPage.NOW_PLAYING, null, PlayerR.string.np_swipe_skip, PlayerR.string.np_swipe_skip_desc),
    SearchEntry(SettingsPage.NOW_PLAYING, null, PlayerR.string.np_hide_status_bar, PlayerR.string.np_hide_status_bar_desc),
    SearchEntry(SettingsPage.NOW_PLAYING, null, PlayerR.string.np_group_buttons, PlayerR.string.np_buttons_hint),
    SearchEntry(SettingsPage.PLAYBACK, null, R.string.audio_eq),
    SearchEntry(SettingsPage.EQUALIZER, null, R.string.audio_per_device),
    SearchEntry(SettingsPage.EQUALIZER, null, R.string.audio_eq_enable),
    SearchEntry(SettingsPage.EQUALIZER, null, R.string.audio_preamp),
    SearchEntry(SettingsPage.PLAYBACK, null, R.string.audio_replaygain, R.string.audio_replaygain_desc),
    SearchEntry(SettingsPage.REPLAY_GAIN, null, R.string.audio_rg_mode, R.string.audio_rg_mode_desc),
    SearchEntry(SettingsPage.REPLAY_GAIN, null, R.string.audio_rg_preamp),
    SearchEntry(SettingsPage.REPLAY_GAIN, null, R.string.audio_rg_untagged),
    SearchEntry(SettingsPage.REPLAY_GAIN, null, R.string.audio_rg_clipping, R.string.audio_rg_clipping_desc),
    SearchEntry(SettingsPage.PLAYBACK, null, R.string.audio_crossfade),
    SearchEntry(SettingsPage.PLAYBACK, null, R.string.audio_crossfade_albums),
    SearchEntry(SettingsPage.PLAYBACK, null, R.string.audio_fade, R.string.audio_fade_desc),
    SearchEntry(SettingsPage.PLAYBACK_MORE, null, R.string.audio_skip_silence, R.string.audio_skip_silence_desc),
    SearchEntry(SettingsPage.PLAYBACK_MORE, null, R.string.audio_mono, R.string.audio_mono_desc),
    SearchEntry(SettingsPage.PLAYBACK, null, R.string.audio_resume_other_apps, R.string.audio_resume_other_apps_desc),
    SearchEntry(SettingsPage.PLAYBACK, null, R.string.audio_previous_restarts, R.string.audio_previous_restarts_desc),
    SearchEntry(SettingsPage.PLAYBACK_MORE, null, R.string.audio_balance),
    SearchEntry(SettingsPage.PLAYBACK_MORE, null, R.string.audio_long_audio),
    SearchEntry(SettingsPage.PLAYBACK, null, R.string.audio_fade_length),
    SearchEntry(SettingsPage.PLAYBACK, null, R.string.audio_focus_title),
    SearchEntry(SettingsPage.PLAYBACK, null, R.string.audio_resume_connect, R.string.audio_resume_connect_desc),
    SearchEntry(SettingsPage.PLAYBACK, null, R.string.audio_resume_interrupt, R.string.audio_resume_interrupt_desc),
    SearchEntry(SettingsPage.PLAYBACK, null, R.string.audio_duck, R.string.audio_duck_desc),
    SearchEntry(SettingsPage.DESKTOP_LYRICS, "lyrics_desktop", R.string.search_lyrics_desktop),
    SearchEntry(SettingsPage.LYRICS, null, R.string.search_lyrics_status),
    SearchEntry(SettingsPage.LYRICS, null, R.string.search_lyrics_car),
    SearchEntry(SettingsPage.LYRICS, null, R.string.search_lyrics_word_by_word, R.string.search_lyrics_word_by_word_desc),
    SearchEntry(SettingsPage.DESKTOP_LYRICS, "lyrics_style", R.string.search_lyrics_style),
    SearchEntry(SettingsPage.LYRICS, null, R.string.search_lyrics_folders, R.string.search_lyrics_folders_desc),
    SearchEntry(SettingsPage.LIBRARY, "rescan", R.string.settings_rescan),
    SearchEntry(SettingsPage.LIBRARY, "full_rescan", R.string.settings_full_rescan, R.string.settings_full_rescan_desc),
    SearchEntry(SettingsPage.LIBRARY, "all_files", R.string.settings_all_files, R.string.settings_all_files_off),
    SearchEntry(SettingsPage.LIBRARY, "folders", R.string.settings_folders),
    SearchEntry(SettingsPage.LIBRARY, "excluded", R.string.settings_excluded),
    SearchEntry(SettingsPage.LIBRARY, "min_duration", R.string.settings_min_duration),
    SearchEntry(SettingsPage.LIBRARY, "hidden", R.string.settings_hidden),
    SearchEntry(SettingsPage.LIBRARY, "ignore_articles", R.string.settings_ignore_articles, R.string.settings_ignore_articles_desc),
    SearchEntry(SettingsPage.LIBRARY, "featured", R.string.settings_featured, R.string.settings_featured_desc),
    SearchEntry(SettingsPage.LIBRARY, "separators", R.string.settings_separators),
    SearchEntry(SettingsPage.LIBRARY, "exceptions", R.string.settings_exceptions, R.string.settings_exceptions_desc),
    SearchEntry(SettingsPage.LIBRARY, "pack", R.string.settings_pack),
    SearchEntry(SettingsPage.GENERAL, "language", R.string.settings_language),
    SearchEntry(SettingsPage.GENERAL, "start_page", R.string.settings_start_page),
    SearchEntry(SettingsPage.GENERAL, "tap", R.string.settings_tap),
    SearchEntry(SettingsPage.GENERAL, "index_bar", R.string.settings_index_bar, R.string.settings_index_bar_desc),
    SearchEntry(SettingsPage.GENERAL, "hide_nav", R.string.settings_hide_nav, R.string.settings_hide_nav_desc),
    SearchEntry(SettingsPage.GENERAL, "bubble", R.string.settings_bubble),
    SearchEntry(SettingsPage.DATA, "backup", R.string.settings_backup, R.string.settings_backup_desc),
    SearchEntry(SettingsPage.DATA, "restore", R.string.settings_restore, R.string.settings_restore_desc),
    SearchEntry(SettingsPage.DATA, "clear_history", R.string.settings_clear_history, R.string.settings_clear_history_desc),
    SearchEntry(SettingsPage.DATA, "crash_logs", R.string.settings_crash_logs),
    SearchEntry(SettingsPage.ABOUT, "help", R.string.help_title),
    SearchEntry(SettingsPage.ABOUT, "changelog", R.string.changelog_title, R.string.changelog_desc),
    SearchEntry(SettingsPage.ABOUT, "version", R.string.settings_about),
)

/** The first settings page: a search field and the categories, each listing its main items. */
@Composable
internal fun SettingsHome(versionName: String, bottomPadding: Dp, onOpen: (SettingsPage, String?) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    // Labels are resolved once per language so filtering doesn't touch resources on every keystroke.
    val labels = remember(context.resources.configuration) {
        SearchIndex.map { e ->
            val title = context.getString(e.title)
            // The page's name in front too, so "播放页样式" finds "样式" on the Now Playing page.
            e to (context.getString(e.page.title) + title + " " + title + " " + (e.desc?.let(context::getString) ?: "")).lowercase()
        }
    }
    val q = query.trim().lowercase()
    val results = if (q.isEmpty()) emptyList() else labels.filter { (e, text) -> q.split(' ').filter { it.isNotEmpty() }.all { text.contains(it) } || context.getString(e.page.category.titleRes()).lowercase().contains(q) }.map { it.first }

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
            itemsIndexed(Categories, key = { _, c -> c.category.name }) { i, c ->
                val items = if (c.category == SettingsCategory.ABOUT) stringResource(c.items, versionName) else stringResource(c.items)
                CategoryRow(c.icon, c.color, stringResource(c.title), items, line = i > 0) { onOpen(SettingsPage.valueOf(c.category.name), null) }
            }
        } else if (results.isEmpty()) {
            item(key = "empty") {
                Text(
                    stringResource(R.string.settings_search_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                )
            }
        } else {
            itemsIndexed(results, key = { _, e -> "${e.page}_${e.title}" }) { i, e ->
                val info = Categories.first { it.category == e.page.category }
                val title = stringResource(e.title)
                val focus = e.focus?.let { stringResource(it) }
                // Where it is: "Appearance › Now Playing" for a page inside a category.
                val where = e.page.parent?.let { stringResource(it.title) + " › " + stringResource(e.page.title) } ?: stringResource(info.title)
                CategoryRow(info.icon, info.color, title, where, line = i > 0) {
                    focusManager.clearFocus()
                    // Without a key the page finds the setting by its title.
                    onOpen(e.page, e.key ?: focus ?: title)
                }
            }
        }
    }
}

@Composable
private fun CategoryRow(icon: ImageVector, color: Color, title: String, subtitle: String, line: Boolean, onClick: () -> Unit) {
    Row(
        // [line]: the faint line of the settings cards, under the titles (past the icon).
        Modifier.fillMaxWidth().then(if (line) Modifier.settingsLineAbove(start = 76.dp, end = 20.dp) else Modifier).padding(horizontal = 8.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp),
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

