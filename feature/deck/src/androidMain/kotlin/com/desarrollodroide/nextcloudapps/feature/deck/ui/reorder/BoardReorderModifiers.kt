package com.desarrollodroide.nextcloudapps.feature.deck.ui.reorder

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot

/**
 * Modifier that registers a column in the board.
 *
 * Apply this to the column's root composable (the Surface/Card that wraps
 * header + card list). It reports the column's full bounds.
 *
 * Each piece only reports its coordinates:
 * - setColumnCoordinates for the full column bounds
 * - The listBounds are registered separately via [reorderableColumnList]
 * - The headerBounds are registered separately via [reorderableColumnHeader]
 *
 * @param state The shared board reorder state.
 * @param key Unique key for this column.
 * @param index The index of this column in the board.
 * @param listState The LazyListState of the LazyColumn inside this column.
 */
fun <T> Modifier.reorderableColumn(
    state: BoardReorderState<T>,
    key: Any,
    index: Int,
    listState: LazyListState
): Modifier = composed {
    val currentIndex by rememberUpdatedState(index)
    val currentListState by rememberUpdatedState(listState)

    DisposableEffect(key) {
        onDispose { state.unregisterColumn(key) }
    }

    this.onGloballyPositioned { coordinates ->
        if (coordinates.isAttached) {
            val position = coordinates.positionInRoot()
            val size = coordinates.size
            val bounds = Rect(position, Size(size.width.toFloat(), size.height.toFloat()))

            // Preserve existing sub-bounds if already set
            val existing = state.columnRegistry[key]
            val listBounds = existing?.listBoundsInRoot ?: bounds
            val headerBounds = existing?.headerBoundsInRoot ?: Rect.Zero

            state.registerColumn(
                key = key,
                index = currentIndex,
                boundsInRoot = bounds,
                listBoundsInRoot = listBounds,
                headerBoundsInRoot = headerBounds,
                listState = currentListState
            )
        }
    }
}

/**
 * Modifier that registers the header area of a column.
 *
 * Apply this to the header composable inside each column.
 * Long press on the header will initiate column drag.
 *
 * @param state The shared board reorder state.
 * @param columnKey Key of the column this header belongs to.
 */
fun <T> Modifier.reorderableColumnHeader(
    state: BoardReorderState<T>,
    columnKey: Any
): Modifier = composed {
    this.onGloballyPositioned { coordinates ->
        if (coordinates.isAttached) {
            val position = coordinates.positionInRoot()
            val size = coordinates.size
            val headerBounds = Rect(position, Size(size.width.toFloat(), size.height.toFloat()))

            val existing = state.columnRegistry[columnKey]
            if (existing != null) {
                state.registerColumn(
                    key = existing.key,
                    index = existing.index,
                    boundsInRoot = existing.boundsInRoot,
                    listBoundsInRoot = existing.listBoundsInRoot,
                    headerBoundsInRoot = headerBounds,
                    listState = existing.listState
                )
            }
        }
    }
}

/**
 * Modifier that registers the list area of a column.
 *
 * Apply this to the LazyColumn inside each column. It reports the list's
 * bounds for accurate vertical auto-scroll edge detection.
 *
 */
fun <T> Modifier.reorderableColumnList(
    state: BoardReorderState<T>,
    columnKey: Any
): Modifier = composed {
    this.onGloballyPositioned { coordinates ->
        if (coordinates.isAttached) {
            val position = coordinates.positionInRoot()
            val size = coordinates.size
            val listBounds = Rect(position, Size(size.width.toFloat(), size.height.toFloat()))

            val existing = state.columnRegistry[columnKey]
            if (existing != null) {
                state.registerColumn(
                    key = existing.key,
                    index = existing.index,
                    boundsInRoot = existing.boundsInRoot,
                    listBoundsInRoot = listBounds,
                    headerBoundsInRoot = existing.headerBoundsInRoot,
                    listState = existing.listState
                )
            }
        }
    }
}

/**
 * Modifier that registers a card in the board.
 *
 * Apply this to each card composable. ONLY does coordinate tracking.
 * No gesture detection — the gesture is on [BoardReorderContainer].
 *
 * @param state The shared board reorder state.
 * @param key Unique key for this card (must match LazyColumn item key).
 * @param columnKey Key of the column this card belongs to.
 * @param index Index of this card within its column.
 * @param data The card data, used for the drag overlay.
 */
fun <T> Modifier.reorderableCard(
    state: BoardReorderState<T>,
    key: Any,
    columnKey: Any,
    index: Int,
    data: T
): Modifier = composed {
    val currentData by rememberUpdatedState(data)
    val currentIndex by rememberUpdatedState(index)
    val currentColumnKey by rememberUpdatedState(columnKey)

    DisposableEffect(key) {
        onDispose { state.unregisterCard(key) }
    }

    this.onGloballyPositioned { coordinates ->
        if (coordinates.isAttached) {
            val position = coordinates.positionInRoot()
            val size = coordinates.size
            state.registerCard(
                key = key,
                columnKey = currentColumnKey,
                index = currentIndex,
                data = currentData,
                offset = position,
                size = size
            )
        }
    }
}
