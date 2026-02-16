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
 * Container that owns gesture detection for reorder operations.
 *
 * Following KanOne's architecture exactly:
 * 1. Detects long-press drag gestures at the container level (not on items)
 * 2. Passes pointer POSITION (change.position) to state, not delta
 * 3. Renders overlay using translationX/Y with itemBeingDraggedOffset
 * 4. Drives auto-scroll loop during active drag
 *
 * The gesture is detected HERE, not on individual items.
 * This means the LazyColumn inside never receives the drag pointer events.
 *
 * @param state The shared reorder state. Must be the same instance used by
 *   [reorderableItem] modifiers on the list items.
 * @param modifier Modifier for the container.
 * @param dragOverlay Composable that renders the visual representation of the
 *   dragged item. Receives the dragged data item. This is shown floating
 *   above all content following the user's finger.
 * @param content The main content (typically contains a LazyColumn with
 *   [reorderableItem] modifiers).
 */
@Composable
fun <T> ReorderContainer(
    state: ReorderState<T>,
    modifier: Modifier = Modifier,
    dragOverlay: @Composable (T) -> Unit = {},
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
                        // KanOne pattern: just start the drag.
                        // Auto-scroll loops are NOT started here.
                        // They are started on-demand from onDrag() when
                        // the overlay actually reaches the edges.
                        state.onDragStart(offset)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        // KanOne pattern: pass change.position (absolute position
                        // relative to container), NOT dragAmount delta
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
        // Main content (LazyColumn with reorderableItem modifiers)
        content()

        // Drag overlay — KanOne pattern: use translationX/Y directly
        // with itemBeingDraggedOffset
        val item = state.draggedItem
        if (state.isDragging && item != null) {
            Box(
                modifier = Modifier
                    .width(with(density) { state.draggedItemSize.width.toDp() })
                    .height(with(density) { state.draggedItemSize.height.toDp() })
                    .graphicsLayer {
                        // KanOne's DraggingCard/DraggingColumn pattern:
                        // translationX/Y = itemBeingDraggedOffset directly
                        translationX = state.itemBeingDraggedOffset.x
                        translationY = state.itemBeingDraggedOffset.y
                        rotationZ = 2f
                    }
            ) {
                dragOverlay(item)
            }
        }
    }
}
