package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.adaptive

import kotlin.math.abs

/** Where a list is: its first item in view, and how many pixels of it have already gone by. */
internal data class ListPosition(val index: Int, val offset: Int) {
    companion object {
        val Top = ListPosition(index = 0, offset = 0)
    }
}

/**
 * The "+" hides while the list goes down, so as not to cover what is being read, and comes back on going up and at the
 * top.
 *
 * @property from the position the next movement is measured from. It stays while the finger only trembles.
 */
internal data class AddButtonVisibility(val isVisible: Boolean = true, val from: ListPosition = ListPosition.Top) {

    /** What it becomes when the list gets to [position]. */
    fun at(position: ListPosition): AddButtonVisibility = when {
        position.index == 0 -> AddButtonVisibility(isVisible = true, from = position)
        // Not the offset between two items: it starts again from 0 in each one.
        position.index != from.index ->
            AddButtonVisibility(isVisible = position.index < from.index, from = position)
        abs(position.offset - from.offset) > TREMBLE ->
            AddButtonVisibility(isVisible = position.offset < from.offset, from = position)
        else -> this
    }

    private companion object {
        /** In pixels. */
        const val TREMBLE = 10
    }
}
