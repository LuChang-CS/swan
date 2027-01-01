package com.luchangcs.swan.feature.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.designsystem.component.stableStatusBars

/** Shortcuts under an answer: straight to the setting or system screen it talks about. */
private enum class HelpAction(val label: Int) {
    RESCAN(R.string.help_go_rescan),
    FULL_RESCAN(R.string.settings_full_rescan),
    FOLDERS(R.string.settings_folders),
    EXCLUDED(R.string.settings_excluded),
    MIN_DURATION(R.string.settings_min_duration),
    HIDDEN(R.string.settings_hidden),
    PACK(R.string.settings_pack),
    ALL_FILES(R.string.settings_all_files),
    LYRICS(R.string.help_go_lyrics),
    DESKTOP_LYRICS(R.string.page_desktop_lyrics),
    CAR_LYRICS(R.string.search_lyrics_car),
    TAP(R.string.settings_tap),
    PLAYBACK(R.string.audio_focus_title),
    APP_INFO(R.string.help_go_app_info),
    NOTIFICATIONS(R.string.help_go_notifications),
    BACKUP(R.string.help_go_backup),
}

private data class Question(val q: Int, val a: Int, val actions: List<HelpAction> = emptyList())

private val Questions = listOf(
    Question(R.string.help_q_missing, R.string.help_a_missing, listOf(HelpAction.RESCAN, HelpAction.FOLDERS, HelpAction.HIDDEN, HelpAction.EXCLUDED, HelpAction.MIN_DURATION)),
    Question(R.string.help_q_formats, R.string.help_a_formats, listOf(HelpAction.PACK)),
    Question(R.string.help_q_lyrics, R.string.help_a_lyrics, listOf(HelpAction.LYRICS, HelpAction.ALL_FILES)),
    Question(R.string.help_q_lyrics_search, R.string.help_a_lyrics_search),
    Question(R.string.help_q_tags, R.string.help_a_tags, listOf(HelpAction.RESCAN, HelpAction.FULL_RESCAN)),
    Question(R.string.help_q_car, R.string.help_a_car, listOf(HelpAction.CAR_LYRICS)),
    Question(R.string.help_q_auto, R.string.help_a_auto),
    Question(R.string.help_q_desktop, R.string.help_a_desktop, listOf(HelpAction.DESKTOP_LYRICS)),
    Question(R.string.help_q_headset, R.string.help_a_headset, listOf(HelpAction.PLAYBACK)),
    Question(R.string.help_q_tap, R.string.help_a_tap, listOf(HelpAction.TAP)),
    Question(R.string.help_q_buttons, R.string.help_a_buttons),
    Question(R.string.help_q_list, R.string.help_a_list),
    Question(R.string.help_q_sorting, R.string.help_a_sorting),
    Question(R.string.help_q_hidden, R.string.help_a_hidden, listOf(HelpAction.HIDDEN)),
    Question(R.string.help_q_background, R.string.help_a_background, listOf(HelpAction.APP_INFO, HelpAction.NOTIFICATIONS)),
    Question(R.string.help_q_backup, R.string.help_a_backup, listOf(HelpAction.BACKUP)),
    Question(R.string.help_q_offline, R.string.help_a_offline),
)

/** Answers to common questions, searchable, one open at a time; each links to the settings it mentions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HelpScreen(
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    onOpenSettings: (SettingsPage, String?) -> Unit = { _, _ -> },
    onRescan: () -> Unit = {},
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var open by rememberSaveable { mutableIntStateOf(-1) }
    var query by rememberSaveable { mutableStateOf("") }
    // Matches the user collapsed while searching; a new search opens every match again.
    var closed by rememberSaveable(query) { mutableStateOf(listOf<Int>()) }
    val texts = remember(context.resources.configuration) {
        Questions.map { (context.getString(it.q) + "\n" + context.getString(it.a)).lowercase() }
    }
    val terms = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
    val shown = Questions.indices.filter { i -> terms.all { texts[i].contains(it) } }

    fun run(action: HelpAction) {
        fun system(intent: Intent) = runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        when (action) {
            HelpAction.RESCAN -> {
                onRescan()
                Toast.makeText(context, R.string.help_rescanning, Toast.LENGTH_SHORT).show()
            }
            HelpAction.FULL_RESCAN -> onOpenSettings(SettingsPage.LIBRARY, "full_rescan")
            HelpAction.FOLDERS -> onOpenSettings(SettingsPage.LIBRARY, "folders")
            HelpAction.EXCLUDED -> onOpenSettings(SettingsPage.LIBRARY, "excluded")
            HelpAction.MIN_DURATION -> onOpenSettings(SettingsPage.LIBRARY, "min_duration")
            HelpAction.HIDDEN -> onOpenSettings(SettingsPage.LIBRARY, "hidden")
            HelpAction.PACK -> onOpenSettings(SettingsPage.LIBRARY, "pack")
            HelpAction.ALL_FILES -> onOpenSettings(SettingsPage.LIBRARY, "all_files")
            HelpAction.LYRICS -> onOpenSettings(SettingsPage.LYRICS, null)
            HelpAction.DESKTOP_LYRICS -> onOpenSettings(SettingsPage.DESKTOP_LYRICS, null)
            // Settings found by their title: the page scrolls to them and flashes them.
            HelpAction.CAR_LYRICS -> onOpenSettings(SettingsPage.LYRICS, context.getString(R.string.search_lyrics_car))
            HelpAction.TAP -> onOpenSettings(SettingsPage.GENERAL, "tap")
            HelpAction.PLAYBACK -> onOpenSettings(SettingsPage.PLAYBACK, context.getString(R.string.audio_focus_title))
            HelpAction.BACKUP -> onOpenSettings(SettingsPage.DATA, "backup")
            HelpAction.APP_INFO -> system(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
            HelpAction.NOTIFICATIONS -> system(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }
    }

    LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(stableStatusBars()), contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 24.dp)) {
        item(key = "title") {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.settings_back)) }
                Text(stringResource(R.string.help_title), style = MaterialTheme.typography.headlineSmall)
            }
        }
        item(key = "search") {
            TextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.help_search_hint)) },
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
        if (shown.isEmpty()) {
            item(key = "empty") {
                Text(
                    stringResource(R.string.help_search_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                )
            }
        }
        items(shown, key = { it }) { i ->
            val question = Questions[i]
            // While searching every match is open, so the matching words are visible.
            val searching = terms.isNotEmpty()
            val expanded = if (searching) i !in closed else open == i
            val toggle = {
                if (searching) closed = if (i in closed) closed - i else closed + i
                else open = if (open == i) -1 else i
            }
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .animateContentSize(),
            ) {
                // The question row is the button: its press highlight has a fixed size, where one over the whole card
                // (growing as it opens) left the corners of a tall answer uncovered.
                Row(Modifier.fillMaxWidth().clickable(onClick = toggle).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(question.q), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (expanded) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                    Text(
                        stringResource(question.a), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        // Tapping the answer closes it too, without a highlight.
                        modifier = Modifier.clickable(interactionSource = null, indication = null, onClick = toggle),
                    )
                    if (question.actions.isNotEmpty()) {
                        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            question.actions.forEach { action ->
                                AssistChip(
                                    onClick = { run(action) },
                                    label = { Text(stringResource(action.label)) },
                                    trailingIcon = {
                                        val icon = when (action) {
                                            HelpAction.RESCAN -> Icons.Rounded.Refresh
                                            // These leave Swan for the system settings.
                                            HelpAction.APP_INFO, HelpAction.NOTIFICATIONS -> Icons.AutoMirrored.Rounded.OpenInNew
                                            else -> Icons.AutoMirrored.Rounded.KeyboardArrowRight
                                        }
                                        Icon(icon, null, Modifier.size(AssistChipDefaults.IconSize))
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
