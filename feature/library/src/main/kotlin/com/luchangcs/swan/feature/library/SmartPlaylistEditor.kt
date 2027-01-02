package com.luchangcs.swan.feature.library

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.data.playlist.SmartCondition
import com.luchangcs.swan.core.data.playlist.SmartField
import com.luchangcs.swan.core.data.playlist.SmartOp
import com.luchangcs.swan.core.data.playlist.SmartRules
import com.luchangcs.swan.core.data.playlist.SmartSort
import com.luchangcs.swan.core.data.playlist.SmartValueKind
import com.luchangcs.swan.core.designsystem.component.SwanDropdownMenu
import com.luchangcs.swan.core.designsystem.component.SwanMenuItem
import com.luchangcs.swan.core.designsystem.component.sheetMaxHeight
import kotlinx.coroutines.delay
import com.luchangcs.swan.core.designsystem.R as DsR

private data class Template(val label: Int, val name: Int, val rules: SmartRules)

private val templates = listOf(
    Template(
        R.string.smart_tpl_heavy, R.string.smart_tpl_heavy,
        SmartRules(conditions = listOf(SmartCondition(SmartField.LAST_PLAYED, SmartOp.IN_LAST_DAYS, "30")), sort = SmartSort.PLAY_COUNT, descending = true, limit = 50),
    ),
    Template(R.string.smart_tpl_hires, R.string.smart_tpl_hires, SmartRules(conditions = listOf(SmartCondition(SmartField.HI_RES, SmartOp.IS_TRUE)), sort = SmartSort.ARTIST)),
    Template(
        R.string.smart_tpl_forgotten, R.string.smart_tpl_forgotten,
        SmartRules(conditions = listOf(SmartCondition(SmartField.FAVORITE, SmartOp.IS_TRUE), SmartCondition(SmartField.LAST_PLAYED, SmartOp.NOT_IN_LAST_DAYS, "60")), sort = SmartSort.RANDOM),
    ),
    Template(
        R.string.smart_tpl_new, R.string.smart_tpl_new,
        SmartRules(conditions = listOf(SmartCondition(SmartField.ADDED, SmartOp.IN_LAST_DAYS, "30"), SmartCondition(SmartField.PLAY_COUNT, SmartOp.EQUALS, "0")), sort = SmartSort.DATE_ADDED, descending = true),
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartPlaylistEditor(
    initialName: String,
    initial: SmartRules?,
    preview: suspend (SmartRules) -> Int,
    onSave: (String, SmartRules) -> Unit,
    onDismiss: () -> Unit,
) {
    // Saveable: a set of rules must survive rotation and theme / language changes.
    var name by rememberSaveable { mutableStateOf(initialName) }
    var rules by rememberSaveable(
        stateSaver = Saver<SmartRules, String>(save = { it.encode() }, restore = { SmartRules.decode(it) }),
    ) { mutableStateOf(initial ?: SmartRules(conditions = listOf(SmartCondition(SmartField.ARTIST, SmartOp.IS, "")))) }
    var matches by remember { mutableIntStateOf(-1) }
    LaunchedEffect(rules) {
        delay(250)
        matches = preview(rules)
    }
    val tplNames = templates.associate { it.label to stringResource(it.name) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(Modifier.sheetMaxHeight().fillMaxWidth().navigationBarsPadding().imePadding(), contentPadding = PaddingValues(horizontal = 20.dp)) {
            item {
                Text(stringResource(R.string.smart_title), style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    label = { Text(stringResource(R.string.smart_name)) }, modifier = Modifier.fillMaxWidth(),
                )
                if (initial == null) {
                    Text(stringResource(R.string.smart_templates), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        templates.forEach { t ->
                            SuggestionChip(onClick = { rules = t.rules; if (name.isBlank() || tplNames.values.contains(name)) name = tplNames.getValue(t.label) }, label = { Text(stringResource(t.label)) })
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(true to R.string.smart_match_all, false to R.string.smart_match_any).forEachIndexed { i, (all, label) ->
                        SegmentedButton(
                            selected = rules.matchAll == all,
                            onClick = { rules = rules.copy(matchAll = all) },
                            shape = SegmentedButtonDefaults.itemShape(i, 2),
                        ) { Text(stringResource(label)) }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            itemsIndexed(rules.conditions) { index, c ->
                ConditionCard(
                    c,
                    onChange = { updated -> rules = rules.copy(conditions = rules.conditions.toMutableList().also { it[index] = updated }) },
                    onRemove = { rules = rules.copy(conditions = rules.conditions.toMutableList().also { it.removeAt(index) }) },
                )
            }
            item {
                TextButton(onClick = { rules = rules.copy(conditions = rules.conditions + SmartCondition(SmartField.TITLE, SmartOp.CONTAINS, "")) }) {
                    Icon(Icons.Rounded.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.smart_add_rule))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.smart_sort), modifier = Modifier.padding(end = 8.dp))
                    Picker(sortLabel(rules.sort), SmartSort.entries.map { it to sortLabel(it) }) { rules = rules.copy(sort = it) }
                    Spacer(Modifier.weight(1f))
                    if (rules.sort != SmartSort.RANDOM) {
                        Checkbox(checked = rules.descending, onCheckedChange = { rules = rules.copy(descending = it) })
                        Text(stringResource(R.string.smart_descending))
                    }
                }
                OutlinedTextField(
                    value = rules.limit?.toString().orEmpty(),
                    onValueChange = { v -> rules = rules.copy(limit = v.filter(Char::isDigit).take(5).toIntOrNull()) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.smart_limit)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (matches >= 0) pluralStringResource(R.plurals.smart_preview, matches, matches) else "",
                        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onDismiss) { Text(stringResource(DsR.string.ds_cancel)) }
                    Button(enabled = name.isNotBlank(), onClick = { onSave(name.trim(), rules) }) { Text(stringResource(DsR.string.ds_save)) }
                }
            }
        }
    }
}

@Composable
private fun ConditionCard(c: SmartCondition, onChange: (SmartCondition) -> Unit, onRemove: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Picker(fieldLabel(c.field), SmartField.entries.map { it to fieldLabel(it) }) { f ->
                    onChange(if (f.kind == c.field.kind) c.copy(field = f) else SmartCondition(f, SmartOp.forField(f).first(), defaultValue(f.kind)))
                }
                Picker(opLabel(c.op), SmartOp.forField(c.field).map { it to opLabel(it) }) { onChange(c.copy(op = it)) }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onRemove) { Icon(Icons.Rounded.Close, stringResource(R.string.smart_remove_rule)) }
            }
            if (c.field.kind != SmartValueKind.BOOLEAN) {
                val numeric = c.field.kind != SmartValueKind.TEXT
                OutlinedTextField(
                    value = c.value,
                    onValueChange = { onChange(c.copy(value = if (numeric) it.filter { ch -> ch.isDigit() || ch == '.' } else it)) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.smart_value)) },
                    suffix = if (c.field.kind == SmartValueKind.DAYS) ({ Text(stringResource(R.string.smart_days)) }) else null,
                    keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text),
                    modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                )
            }
        }
    }
}

private fun defaultValue(kind: SmartValueKind) = when (kind) {
    SmartValueKind.DAYS -> "30"
    else -> ""
}

@Composable
private fun <T> Picker(label: String, options: List<Pair<T, String>>, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) {
            Text(label)
            Icon(Icons.Rounded.ArrowDropDown, null)
        }
        SwanDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (value, text) -> SwanMenuItem(text = { Text(text) }, onClick = { open = false; onPick(value) }) }
        }
    }
}

@Composable
private fun fieldLabel(f: SmartField) = stringResource(
    when (f) {
        SmartField.TITLE -> R.string.smart_field_title
        SmartField.ARTIST -> R.string.smart_field_artist
        SmartField.ALBUM -> R.string.smart_field_album
        SmartField.ALBUM_ARTIST -> R.string.smart_field_album_artist
        SmartField.GENRE -> R.string.smart_field_genre
        SmartField.FOLDER -> R.string.smart_field_folder
        SmartField.FORMAT -> R.string.smart_field_format
        SmartField.YEAR -> R.string.smart_field_year
        SmartField.PLAY_COUNT -> R.string.smart_field_play_count
        SmartField.DURATION_MINUTES -> R.string.smart_field_duration
        SmartField.ADDED -> R.string.smart_field_added
        SmartField.LAST_PLAYED -> R.string.smart_field_last_played
        SmartField.FAVORITE -> R.string.smart_field_favorite
        SmartField.LOSSLESS -> R.string.smart_field_lossless
        SmartField.HI_RES -> R.string.smart_field_hi_res
    },
)

@Composable
private fun opLabel(o: SmartOp) = stringResource(
    when (o) {
        SmartOp.CONTAINS -> R.string.smart_op_contains
        SmartOp.NOT_CONTAINS -> R.string.smart_op_not_contains
        SmartOp.IS -> R.string.smart_op_is
        SmartOp.IS_NOT -> R.string.smart_op_is_not
        SmartOp.STARTS_WITH -> R.string.smart_op_starts_with
        SmartOp.EQUALS -> R.string.smart_op_equals
        SmartOp.GREATER -> R.string.smart_op_greater
        SmartOp.LESS -> R.string.smart_op_less
        SmartOp.IN_LAST_DAYS -> R.string.smart_op_in_last
        SmartOp.NOT_IN_LAST_DAYS -> R.string.smart_op_not_in_last
        SmartOp.IS_TRUE -> R.string.smart_op_is_true
        SmartOp.IS_FALSE -> R.string.smart_op_is_false
    },
)

@Composable
private fun sortLabel(s: SmartSort) = stringResource(
    when (s) {
        SmartSort.TITLE -> R.string.smart_sort_title
        SmartSort.ARTIST -> R.string.smart_sort_artist
        SmartSort.ALBUM -> R.string.smart_sort_album
        SmartSort.YEAR -> R.string.smart_sort_year
        SmartSort.DATE_ADDED -> R.string.smart_sort_added
        SmartSort.PLAY_COUNT -> R.string.smart_sort_play_count
        SmartSort.LAST_PLAYED -> R.string.smart_sort_last_played
        SmartSort.DURATION -> R.string.smart_sort_duration
        SmartSort.RANDOM -> R.string.smart_sort_random
    },
)
