package com.desarrollodroide.nextcloudapps.feature.deck.ui.reorder

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot

/**
 * Modifier that registers an item for reordering within a [ReorderState] context.
 *
 * This modifier ONLY does coordinate tracking:
 * 1. Reports position via [onGloballyPositioned] (safe with LazyList recycling —
 *    only fires for attached/visible items)
 * 2. Cleans up via [DisposableEffect] when item leaves composition (recycled by LazyList)
 *
 * **It does NOT detect gestures.** Gesture detection is at the container level
 * (in [ReorderContainer]), which is the key architectural difference that makes
 * drag & drop work correctly inside LazyColumn without scroll conflicts.
 *
 * @param state The shared reorder state.
 * @param key Unique key identifying this item. Must match the key used in
 *   LazyColumn `items()` / `itemsIndexed()`.
 * @param index The current index of this item in the list. Used for swap
 *   direction checking to prevent oscillation.
 * @param data The data associated with this item. Used to identify the dragged
 *   item and render the drag overlay.
 */
fun <T> Modifier.reorderableItem(
    state: ReorderState<T>,
    key: Any,
    index: Int,
    data: T
): Modifier = composed {
    val currentData by rememberUpdatedState(data)
    val currentIndex by rememberUpdatedState(index)

    // Clean up when this composable leaves composition (LazyList recycling).
    // When LazyColumn recycles an item slot, the old composable is disposed,
    // which removes the stale coordinates from the registry.
    DisposableEffect(key) {
        onDispose {
            state.unregisterItem(key)
        }
    }

    this.onGloballyPositioned { coordinates ->
        // SAFE: onGloballyPositioned only fires for composed/attached items.
        // When LazyList recycles this item, the callback simply stops being called.
        if (coordinates.isAttached) {
            val position = coordinates.positionInRoot()
            val size = coordinates.size
            state.registerItem(
                key = key,
                index = currentIndex,
                data = currentData,
                offset = position,
                size = size
            )
        }
    }
}
