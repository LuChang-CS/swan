package com.luchangcs.swan.feature.library

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.luchangcs.swan.core.designsystem.component.SwanMenuItem
import com.luchangcs.swan.core.model.SortDirection
import java.text.Collator
import java.util.Locale

/** Sort fields of the genre and folder lists (sorted in memory: they are short). */
enum class CollectionSortField { NAME, SONG_COUNT }

data class CollectionSort(val field: CollectionSortField = CollectionSortField.NAME, val direction: SortDirection = SortDirection.ASCENDING)

/** The direction a field starts in when picked: names A → Z, numbers and dates biggest / newest first. */
internal fun naturalDirection(field: Enum<*>): SortDirection = when (field.name) {
    "TITLE", "ARTIST", "ALBUM", "NAME", "TRACK" -> SortDirection.ASCENDING
    else -> SortDirection.DESCENDING
}

internal val SortDirection.icon get() = if (this == SortDirection.DESCENDING) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward

/**
 * Sort menu: the fields (tapping the selected one again reverses it; another field starts in its natural direction)
 * and an explicit ascending / descending choice.
 */
@Composable
internal fun <F : Enum<F>> SortItems(
    fields: List<Pair<F, Int>>,
    field: F,
    direction: SortDirection,
    dismiss: () -> Unit,
    onChange: (F, SortDirection) -> Unit,
) {
    fields.forEach { (f, label) ->
        val selected = f == field
        SwanMenuItem(
            text = { Text(stringResource(label), fontWeight = if (selected) FontWeight.SemiBold else null) },
            leadingIcon = { RadioButton(selected = selected, onClick = null) },
            trailingIcon = if (selected) ({ Icon(direction.icon, null) }) else null,
            onClick = {
                val reversed = if (direction == SortDirection.ASCENDING) SortDirection.DESCENDING else SortDirection.ASCENDING
                onChange(f, if (selected) reversed else naturalDirection(f))
                dismiss()
            },
        )
    }
    HorizontalDivider()
    listOf(SortDirection.ASCENDING to R.string.library_sort_ascending, SortDirection.DESCENDING to R.string.library_sort_descending).forEach { (d, label) ->
        SwanMenuItem(
            text = { Text(stringResource(label)) },
            leadingIcon = { Icon(d.icon, null) },
            trailingIcon = if (d == direction) ({ Icon(Icons.Rounded.Check, null) }) else null,
            onClick = {
                onChange(field, d)
                dismiss()
            },
        )
    }
}

private val collator: Collator by lazy { Collator.getInstance(Locale.CHINA) }

/** Sorts a short list by name (pinyin order for Chinese) or song count. */
internal fun <T> List<T>.sortedFor(sort: CollectionSort, name: (T) -> String, songs: (T) -> Int): List<T> {
    val byName = Comparator<T> { a, b -> collator.compare(name(a), name(b)) }
    val descending = sort.direction == SortDirection.DESCENDING
    val comparator = when (sort.field) {
        CollectionSortField.NAME -> if (descending) byName.reversed() else byName
        // Equal counts stay in name order either way.
        CollectionSortField.SONG_COUNT -> (if (descending) compareByDescending(songs) else compareBy(songs)).then(byName)
    }
    return sortedWith(comparator)
}
