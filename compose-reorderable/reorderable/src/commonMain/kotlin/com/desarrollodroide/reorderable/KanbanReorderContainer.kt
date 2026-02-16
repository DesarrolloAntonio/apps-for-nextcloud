package com.desarrollodroide.reorderable

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity

/**
 * Container that owns gesture detection for the entire kanban board.
 *
 * Following KanOne's architecture exactly:
 * - ONE gesture handler wrapping the entire board (LazyRow + all columns)
 * - Supports both card drag (long press on card) and column drag (long press on header)
 * - Renders the appropriate drag overlay on top of everything
 *
 * @param state The shared kanban reorder state.
 * @param modifier Modifier for the container.
 * @param cardDragOverlay Composable for the card drag overlay. Receives the dragged card data.
 * @param columnDragOverlay Composable for the column drag overlay. Receives the dragged column key.
 * @param content The main content (LazyRow with columns).
 */
@Composable
fun <T> KanbanReorderContainer(
    state: KanbanReorderState<T>,
    modifier: Modifier = Modifier,
    cardDragOverlay: @Composable (T) -> Unit = {},
    columnDragOverlay: @Composable (columnKey: Any) -> Unit = {},
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()

    // Provide coroutine scope to state for on-demand auto-scroll loops
    state.coroutineScope = coroutineScope

    Box(
        modifier = modifier
            .onGloballyPositioned { coordinates ->
                if (coordinates.isAttached) {
                    val position = coordinates.positionInRoot()
                    val size = coordinates.size
                    state.containerPositionInRoot = position
                    state.containerBounds = Rect(
                        position,
                        Size(size.width.toFloat(), size.height.toFloat())
                    )
                }
            }
            .pointerInput(state) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { offset ->
                        state.onDragStart(offset)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        state.onDrag(change.position)
                    },
                    onDragEnd = {
                        state.onDragEnd()
                    },
                    onDragCancel = {
                        state.onDragCancel()
                    }
                )
            }
    ) {
        content()

        // Card drag overlay
        if (state.isDraggingCard) {
            val card = state.draggedCard
            if (card != null) {
                Box(
                    modifier = Modifier
                        .width(with(density) { state.draggedCardSize.width.toDp() })
                        .height(with(density) { state.draggedCardSize.height.toDp() })
                        .graphicsLayer {
                            translationX = state.itemBeingDraggedOffset.x
                            translationY = state.itemBeingDraggedOffset.y
                            rotationZ = 2f
                        }
                ) {
                    cardDragOverlay(card)
                }
            }
        }

        // Column drag overlay
        if (state.isDraggingColumn) {
            val columnKey = state.draggedColumnKey
            if (columnKey != null) {
                Box(
                    modifier = Modifier
                        .width(with(density) { state.draggedColumnSize.width.toDp() })
                        .height(with(density) { state.draggedColumnSize.height.toDp() })
                        .graphicsLayer {
                            translationX = state.itemBeingDraggedOffset.x
                            translationY = state.itemBeingDraggedOffset.y
                            rotationZ = 2f
                        }
                ) {
                    columnDragOverlay(columnKey)
                }
            }
        }
    }
}
