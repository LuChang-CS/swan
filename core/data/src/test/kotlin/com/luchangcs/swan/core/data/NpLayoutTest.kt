package com.luchangcs.swan.core.data

import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.data.settings.NpButton
import com.luchangcs.swan.core.data.settings.NpLayout
import com.luchangcs.swan.core.data.settings.NpLayout.Slot
import org.junit.Test

class NpLayoutTest {
    private val layout = NpLayout(
        title = NpButton.FAVORITE,
        left = NpButton.SHUFFLE,
        right = null,
        bottom = listOf(NpButton.LYRICS, NpButton.DEVICE, NpButton.QUEUE),
    )

    @Test
    fun unusedButtonReplacesSlotContent() {
        val next = layout.assign(Slot.Title, NpButton.SLEEP)
        assertThat(next.title).isEqualTo(NpButton.SLEEP)
        assertThat(next.bottom).containsExactly(NpButton.LYRICS, NpButton.DEVICE, NpButton.QUEUE).inOrder()
    }

    @Test
    fun buttonShownElsewhereTradesPlaces() {
        val next = layout.assign(Slot.Title, NpButton.DEVICE)
        assertThat(next.title).isEqualTo(NpButton.DEVICE)
        assertThat(next.bottom).containsExactly(NpButton.LYRICS, NpButton.FAVORITE, NpButton.QUEUE).inOrder()

        val swapped = layout.assign(Slot.Bottom(0), NpButton.QUEUE)
        assertThat(swapped.bottom).containsExactly(NpButton.QUEUE, NpButton.DEVICE, NpButton.LYRICS).inOrder()
    }

    @Test
    fun movingIntoEmptySlotLeavesTheOldOneEmpty() {
        val next = layout.assign(Slot.Right, NpButton.SHUFFLE)
        assertThat(next.left).isNull()
        assertThat(next.right).isEqualTo(NpButton.SHUFFLE)

        val fromBottom = layout.assign(Slot.Right, NpButton.LYRICS)
        assertThat(fromBottom.right).isEqualTo(NpButton.LYRICS)
        assertThat(fromBottom.bottom).containsExactly(NpButton.DEVICE, NpButton.QUEUE).inOrder()
    }

    @Test
    fun freeBottomSpotAppendsUntilTheRowIsFull() {
        val added = layout.assign(Slot.Bottom(3), NpButton.FAVORITE)
        assertThat(added.title).isNull()
        assertThat(added.bottom).containsExactly(NpButton.LYRICS, NpButton.DEVICE, NpButton.QUEUE, NpButton.FAVORITE).inOrder()

        val moved = layout.assign(Slot.Bottom(3), NpButton.LYRICS)
        assertThat(moved.bottom).containsExactly(NpButton.DEVICE, NpButton.QUEUE, NpButton.LYRICS).inOrder()

        val full = layout.copy(bottom = listOf(NpButton.LYRICS, NpButton.DEVICE, NpButton.QUEUE, NpButton.SLEEP, NpButton.INFO))
        assertThat(full.assign(Slot.Bottom(5), NpButton.SPEED)).isEqualTo(full)
    }

    @Test
    fun emptyingAndReordering() {
        assertThat(layout.assign(Slot.Bottom(1), null).bottom).containsExactly(NpButton.LYRICS, NpButton.QUEUE).inOrder()
        assertThat(layout.assign(Slot.Title, null).title).isNull()
        assertThat(layout.moveBottom(2, 0).bottom).containsExactly(NpButton.QUEUE, NpButton.LYRICS, NpButton.DEVICE).inOrder()
    }

    @Test
    fun spacesCanRepeatAndNeverTradePlaces() {
        val spaced = layout.assign(Slot.Bottom(1), NpButton.SPACE).assign(Slot.Bottom(3), NpButton.SPACE)
        assertThat(spaced.bottom).containsExactly(NpButton.LYRICS, NpButton.SPACE, NpButton.QUEUE, NpButton.SPACE).inOrder()
        assertThat(spaced.slotOf(NpButton.SPACE)).isNull()
        // Picking a real button for a space just fills it.
        assertThat(spaced.assign(Slot.Bottom(1), NpButton.DEVICE).bottom).containsExactly(NpButton.LYRICS, NpButton.DEVICE, NpButton.QUEUE, NpButton.SPACE).inOrder()
    }
}
