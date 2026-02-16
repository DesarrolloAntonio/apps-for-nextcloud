package com.desarrollodroide.reorderable

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Information about a registered item in the reorderable container.
 */
internal data class ItemInfo<T>(
    val key: Any,
    val index: Int,
    val data: T,
    val offsetInRoot: Offset,
    val size: IntSize
) {
    val bounds: Rect
        get() = Rect(offsetInRoot, Size(size.width.toFloat(), size.height.toFloat()))
    val centerY: Float
        get() = offsetInRoot.y + size.height / 2f
    val centerX: Float
        get() = offsetInRoot.x + size.width / 2f
}

/**
 * Configuration for auto-scroll behavior at list edges.
 */
data class AutoScrollConfig(
    val edgeZonePx: Float = 120f,
    val maxSpeedPx: Float = 20f,
    val tickMs: Long = 16L,
    val speedDivisor: Float = 3f
)

/**
 * Central state for reorder operations within a single LazyList.
 *
 * Architecture (following KanOne pattern):
 * - Gesture detection happens at the CONTAINER level ([ReorderContainer]),
 *   NOT on individual items.
 * - Items only register their coordinates via [reorderableItem] modifier.
 * - Auto-scroll is built-in when dragging near container edges.
 * - Swap logic uses directional checking to prevent oscillation.
 *
 * Key difference from previous implementation:
 * - [itemBeingDraggedOffset] is the TOP-LEFT position of the floating overlay,
 *   adjusted so the item center aligns with the finger position.
 *   This follows KanOne's `adjustOffsetToCenter` pattern exactly.
 * - [onDrag] receives pointer position (relative to container), NOT delta.
 * - Passing null to [onDrag] re-evaluates swaps without moving the overlay
 *   (used after auto-scroll).
 */
@Stable
class ReorderState<T> internal constructor(
    val lazyListState: LazyListState,
    internal val onReorder: (fromIndex: Int, toIndex: Int) -> Unit,
    internal val autoScrollConfig: AutoScrollConfig = AutoScrollConfig()
) {

    // ---- Item Registry ----

    internal val itemRegistry: SnapshotStateMap<Any, ItemInfo<T>> = mutableStateMapOf()

    // ---- Container Tracking ----

    internal var containerBounds: Rect by mutableStateOf(Rect.Zero)
    internal var containerPositionInRoot: Offset by mutableStateOf(Offset.Zero)

    // ---- Drag Session State ----

    /** Whether a drag is currently in progress. */
    var isDragging: Boolean by mutableStateOf(false)
        internal set

    /** The key of the item currently being dragged. */
    var draggedKey: Any? by mutableStateOf(null)
        internal set

    /** The item currently being dragged. */
    var draggedItem: T? by mutableStateOf(null)
        internal set

    /** Size of the dragged item, captured at drag start. */
    var draggedItemSize: IntSize by mutableStateOf(IntSize.Zero)
        internal set

    /**
     * The TOP-LEFT offset for the floating overlay (relative to container).
     * The overlay composable uses translationX/Y with this offset directly.
     */
    var itemBeingDraggedOffset: Offset by mutableStateOf(Offset.Zero)
        internal set

    /**
     * Offset from pointer to item top-left, captured at drag start.
     * Kept constant during drag so the overlay doesn't jump —
     * it "sticks" to where you touched, unlike KanOne's adjustOffsetToCenter
     * which always centers the item on the finger.
     */
    private var pointerToItemOffset: Offset = Offset.Zero

    /** Index of the currently dragged item in the list. Updates on each swap. */
    var draggedIndex: Int by mutableStateOf(-1)
        internal set

    // ---- Auto-scroll State (KanOne pattern: on-demand) ----

    internal var coroutineScope: CoroutineScope? = null
    private var autoScrollJob: Job? = null
    private var autoScrollSpeed: Float = 0f
    private var isAutoScrolling: Boolean = false

    // ---- Lifecycle Methods (called by ReorderContainer) ----

    /**
     * Called by [ReorderContainer] when long press is detected.
     * Finds which registered item contains the press position.
     *
     * @param pressPositionInContainer The press position relative to the container.
     */
    internal fun onDragStart(pressPositionInContainer: Offset) {
        // Convert container-relative to root coordinates for hit detection
        val pressInRoot = containerPositionInRoot + pressPositionInContainer
        val hitItem = findItemAtPosition(pressInRoot) ?: return

        draggedKey = hitItem.key
        draggedItem = hitItem.data
        draggedItemSize = hitItem.size
        draggedIndex = hitItem.index

        // Calculate where the item's top-left is in container coordinates
        val itemTopLeftInContainer = hitItem.offsetInRoot - containerPositionInRoot

        // Capture the offset from pointer to item top-left.
        // This stays constant during drag so the overlay doesn't jump.
        pointerToItemOffset = itemTopLeftInContainer - pressPositionInContainer

        // Position overlay exactly where the item was
        itemBeingDraggedOffset = itemTopLeftInContainer

        isDragging = true
    }

    /**
     * Called by [ReorderContainer] on every drag movement.
     *
     * Following KanOne pattern exactly:
     * - [pointerPosition] is the ABSOLUTE pointer position relative to container
     *   (from change.position), NOT a delta.
     * - If null, re-evaluate swaps without moving the overlay (after auto-scroll).
     */
    internal fun onDrag(pointerPosition: Offset?) {
        if (!isDragging) return

        if (pointerPosition != null) {
            // Apply the constant pointer-to-item offset.
            // This means the overlay follows the finger but maintains the exact
            // grab point — no horizontal/vertical jump on drag start.
            itemBeingDraggedOffset = pointerPosition + pointerToItemOffset
        }
        // If null: keep current offset, just re-check swaps (after auto-scroll)

        checkForSwap()

        // KanOne pattern: evaluate auto-scroll on EVERY drag event
        handleAutoScroll()
    }

    /**
     * Called by [ReorderContainer] when drag ends.
     */
    internal fun onDragEnd() {
        stopAutoScroll()
        reset()
    }

    /**
     * Called by [ReorderContainer] when drag is cancelled.
     */
    internal fun onDragCancel() {
        stopAutoScroll()
        reset()
    }

    // ---- Item Registry Methods ----

    internal fun registerItem(key: Any, index: Int, data: T, offset: Offset, size: IntSize) {
        itemRegistry[key] = ItemInfo(key, index, data, offset, size)
    }

    internal fun unregisterItem(key: Any) {
        itemRegistry.remove(key)
    }

    // ---- Hit Detection ----

    private fun findItemAtPosition(position: Offset): ItemInfo<T>? {
        return itemRegistry.values.find { it.bounds.contains(position) }
    }

    /**
     * Check if the dragged item should swap with another item.
     *
     * KanOne pattern: uses the CENTER of the dragged item (overlay position + half size)
     * to determine which target item it overlaps, then applies directional swap logic.
     */
    internal fun checkForSwap() {
        val currentDragKey = draggedKey ?: return

        // Get center of the dragged item overlay in root coordinates
        val overlayCenterY = containerPositionInRoot.y +
            itemBeingDraggedOffset.y + draggedItemSize.height / 2f

        val visibleItemIndices = lazyListState.layoutInfo.visibleItemsInfo
            .map { it.index }.toSet()

        for ((key, info) in itemRegistry) {
            if (key == currentDragKey) continue
            if (info.index !in visibleItemIndices) continue

            val itemTop = info.offsetInRoot.y
            val itemBottom = itemTop + info.size.height

            // Check if dragged item center falls within target item's Y range
            if (overlayCenterY in itemTop..itemBottom) {
                val targetIndex = info.index
                val movingDown = targetIndex > draggedIndex
                val movingUp = targetIndex < draggedIndex

                // KanOne directional check: only swap if past target's center
                val targetCenterY = info.centerY
                val pastCenter = when {
                    movingDown -> overlayCenterY > targetCenterY
                    movingUp -> overlayCenterY < targetCenterY
                    else -> false
                }

                if (pastCenter) {
                    val fromIndex = draggedIndex
                    draggedIndex = targetIndex
                    onReorder(fromIndex, targetIndex)
                    break
                }
            }
        }
    }

    // ---- Auto-Scroll (KanOne pattern: on-demand loops) ----

    /**
     * KanOne's handleColumnAutoScroll pattern:
     * Called from onDrag() on every drag event. Evaluates whether the overlay
     * is outside the container bounds. If so, starts a scroll loop.
     * If not, cancels any running scroll loop.
     * The loop is NOT started at drag start — only when actually needed.
     */
    private fun handleAutoScroll() {
        val scope = coroutineScope ?: return

        val containerTop = containerBounds.top
        val containerBottom = containerBounds.bottom

        val overlayTopInRoot = containerPositionInRoot.y + itemBeingDraggedOffset.y
        val overlayBottomInRoot = overlayTopInRoot + draggedItemSize.height

        val canScrollUp = lazyListState.canScrollBackward
        val canScrollDown = lazyListState.canScrollForward

        val isAboveTop = overlayTopInRoot < containerTop
        val isBelowBottom = overlayBottomInRoot > containerBottom

        val shouldScrollUp = canScrollUp && isAboveTop
        val shouldScrollDown = canScrollDown && isBelowBottom

        // Update speed (the running loop reads this)
        autoScrollSpeed = when {
            shouldScrollUp -> (overlayTopInRoot - containerTop) / autoScrollConfig.speedDivisor
            shouldScrollDown -> (overlayBottomInRoot - containerBottom) / autoScrollConfig.speedDivisor
            else -> 0f
        }

        if (shouldScrollUp || shouldScrollDown) {
            // Only start the loop if not already running (KanOne's guard)
            if (!isAutoScrolling) {
                isAutoScrolling = true
                autoScrollJob = scope.launch {
                    while (isAutoScrolling) {
                        try {
                            delay(autoScrollConfig.tickMs)
                            val speed = autoScrollSpeed
                            lazyListState.scrollBy(speed)
                            // KanOne: re-evaluate swaps after scroll
                            onDrag(null)
                        } catch (_: Exception) {
                            isAutoScrolling = false
                            break
                        }
                    }
                }
            }
        } else {
            // Overlay no longer near edges → cancel
            stopAutoScroll()
        }
    }

    internal fun stopAutoScroll() {
        isAutoScrolling = false
        autoScrollSpeed = 0f
        autoScrollJob?.cancel()
        autoScrollJob = null
    }

    private fun reset() {
        isDragging = false
        draggedKey = null
        draggedItem = null
        draggedItemSize = IntSize.Zero
        itemBeingDraggedOffset = Offset.Zero
        pointerToItemOffset = Offset.Zero
        draggedIndex = -1
    }
}

/**
 * Creates and remembers a [ReorderState].
 */
@Composable
fun <T> rememberReorderState(
    lazyListState: LazyListState,
    onReorder: (fromIndex: Int, toIndex: Int) -> Unit,
    autoScrollConfig: AutoScrollConfig = AutoScrollConfig()
): ReorderState<T> {
    val currentOnReorder by rememberUpdatedState(onReorder)
    return remember(lazyListState) {
        ReorderState(
            lazyListState = lazyListState,
            onReorder = { from, to -> currentOnReorder(from, to) },
            autoScrollConfig = autoScrollConfig
        )
    }
}
