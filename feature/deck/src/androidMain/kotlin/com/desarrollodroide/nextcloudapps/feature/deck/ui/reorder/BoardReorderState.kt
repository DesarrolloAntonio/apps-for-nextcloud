package com.desarrollodroide.nextcloudapps.feature.deck.ui.reorder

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
 * Information about a registered column in the board.
 */
internal data class ColumnInfo(
    val key: Any,
    val index: Int,
    val boundsInRoot: Rect,
    val listBoundsInRoot: Rect,
    val headerBoundsInRoot: Rect,
    val listState: LazyListState
) {
    val centerX: Float get() = boundsInRoot.center.x
    val centerY: Float get() = boundsInRoot.center.y
}

/**
 * Information about a registered card in the board.
 */
internal data class CardInfo<T>(
    val key: Any,
    val columnKey: Any,
    val index: Int,
    val data: T,
    val offsetInRoot: Offset,
    val size: IntSize
) {
    val bounds: Rect
        get() = Rect(offsetInRoot, Size(size.width.toFloat(), size.height.toFloat()))
    val centerY: Float
        get() = offsetInRoot.y + size.height / 2f
}

/**
 * What kind of drag is active.
 */
enum class BoardDragMode {
    NONE,
    CARD,
    COLUMN
}

/**
 * Central state for board reorder operations.
 *
 * Architecture:
 * - ONE gesture on the board container (not per-column)
 * - Columns and cards register their coordinates via modifiers
 * - Supports within-column reorder, cross-column card transfer,
 *   AND column reorder (drag by header)
 * - Auto-scroll: vertical (within column) and horizontal (board LazyRow)
 *
 * Detecting the gesture once, on the container, and letting each item only report its
 * coordinates avoids pointer-input fights with the lazy lists. The approach (one gesture
 * detector for the whole board, a registry of coordinates, and swaps decided by comparing the
 * centre of the dragged item with the centre of its neighbour) follows the one in KanOne by
 * EduCost (https://github.com/EduCost/KanOne), also GPL-3.0. The code was written for this
 * project.
 */
@Stable
class BoardReorderState<T> internal constructor(
    val boardListState: LazyListState,
    internal val onCardReorder: (fromColumnKey: Any, fromIndex: Int, toColumnKey: Any, toIndex: Int) -> Unit,
    internal val onColumnReorder: (fromIndex: Int, toIndex: Int) -> Unit,
    internal val onCardDrop: ((cardData: T, fromColumnKey: Any, toColumnKey: Any, toIndex: Int) -> Unit)? = null,
    internal val onColumnDrop: (() -> Unit)? = null,
    internal val autoScrollConfig: AutoScrollConfig = AutoScrollConfig()
) {
    // ---- Registries ----

    internal val columnRegistry: SnapshotStateMap<Any, ColumnInfo> = mutableStateMapOf()
    internal val cardRegistry: SnapshotStateMap<Any, CardInfo<T>> = mutableStateMapOf()

    // ---- Container Tracking ----

    internal var containerPositionInRoot: Offset by mutableStateOf(Offset.Zero)
    internal var containerBounds: Rect by mutableStateOf(Rect.Zero)

    // ---- Drag Mode ----

    var dragMode: BoardDragMode by mutableStateOf(BoardDragMode.NONE)
        internal set

    val isDragging: Boolean get() = dragMode != BoardDragMode.NONE
    val isDraggingCard: Boolean get() = dragMode == BoardDragMode.CARD
    val isDraggingColumn: Boolean get() = dragMode == BoardDragMode.COLUMN

    // ---- Card Drag State ----

    var draggedCardKey: Any? by mutableStateOf(null)
        internal set

    var draggedCard: T? by mutableStateOf(null)
        internal set

    var draggedCardSize: IntSize by mutableStateOf(IntSize.Zero)
        internal set

    /** Current column key where the dragged card lives */
    var draggedCardColumnKey: Any? by mutableStateOf(null)
        internal set

    /** Column key where the card was when the drag started */
    private var originalCardColumnKey: Any? = null

    /** Current index of the dragged card within its column */
    var draggedCardIndex: Int by mutableStateOf(-1)
        internal set

    // ---- Column Drag State ----

    var draggedColumnKey: Any? by mutableStateOf(null)
        internal set

    var draggedColumnIndex: Int by mutableStateOf(-1)
        internal set

    var draggedColumnSize: IntSize by mutableStateOf(IntSize.Zero)
        internal set

    /** Height of the dragged column's header (for future vertical layout support). */
    private var draggedColumnHeaderHeight: Float = 0f

    // ---- Shared Overlay State ----

    /**
     * TOP-LEFT offset for the floating overlay (relative to container).
     */
    var itemBeingDraggedOffset: Offset by mutableStateOf(Offset.Zero)
        internal set

    /** Constant offset from pointer to item top-left, captured at drag start. */
    private var pointerToItemOffset: Offset = Offset.Zero

    /**
     * Debounce guard for CARD swaps: after a card swap/transfer, skip checks until
     * the finger actually moves (next onDrag with non-null position).
     * Prevents cascading swaps due to stale registry coordinates.
     */
    private var pendingCardSwapSettled: Boolean = false

    /**
     * Debounce guard for COLUMN swaps: identical to pendingCardSwapSettled.
     * After a column swap, skip checks until the finger actually moves
     * (next onDrag with non-null position).
     */
    private var pendingColumnSwapSettled: Boolean = false

    // ---- Auto-scroll State (on-demand) ----

    internal var coroutineScope: CoroutineScope? = null
    private var verticalScrollJob: Job? = null
    private var horizontalScrollJob: Job? = null
    private var verticalScrollSpeed: Float = 0f
    private var horizontalScrollSpeed: Float = 0f
    private var isVerticalScrolling: Boolean = false
    private var isHorizontalScrolling: Boolean = false
    private var scrollingColumnKey: Any? = null

    // ---- Registration Methods ----

    internal fun registerColumn(
        key: Any,
        index: Int,
        boundsInRoot: Rect,
        listBoundsInRoot: Rect,
        headerBoundsInRoot: Rect,
        listState: LazyListState
    ) {
        columnRegistry[key] = ColumnInfo(key, index, boundsInRoot, listBoundsInRoot, headerBoundsInRoot, listState)
    }

    internal fun unregisterColumn(key: Any) {
        columnRegistry.remove(key)
    }

    internal fun registerCard(
        key: Any,
        columnKey: Any,
        index: Int,
        data: T,
        offset: Offset,
        size: IntSize
    ) {
        cardRegistry[key] = CardInfo(key, columnKey, index, data, offset, size)
    }

    internal fun unregisterCard(key: Any) {
        cardRegistry.remove(key)
    }

    // ---- Drag Lifecycle ----

    internal fun onDragStart(pressPositionInContainer: Offset) {
        val pressInRoot = containerPositionInRoot + pressPositionInContainer

        // first check if header was pressed → column drag
        val hitColumn = findColumnWithHeaderAtPosition(pressInRoot)
        if (hitColumn != null) {
            startColumnDrag(hitColumn, pressPositionInContainer)
            return
        }

        // Otherwise check for card hit → card drag
        val hitCard = findCardAtPosition(pressInRoot) ?: return
        startCardDrag(hitCard, pressPositionInContainer)
    }

    private fun startCardDrag(hitCard: CardInfo<T>, pressPositionInContainer: Offset) {
        draggedCardKey = hitCard.key
        draggedCard = hitCard.data
        draggedCardSize = hitCard.size
        draggedCardColumnKey = hitCard.columnKey
        draggedCardIndex = hitCard.index
        originalCardColumnKey = hitCard.columnKey

        val itemTopLeftInContainer = hitCard.offsetInRoot - containerPositionInRoot
        pointerToItemOffset = itemTopLeftInContainer - pressPositionInContainer
        itemBeingDraggedOffset = itemTopLeftInContainer

        dragMode = BoardDragMode.CARD
    }

    private fun startColumnDrag(hitColumn: ColumnInfo, pressPositionInContainer: Offset) {
        draggedColumnKey = hitColumn.key
        draggedColumnIndex = hitColumn.index
        draggedColumnSize = IntSize(
            hitColumn.boundsInRoot.width.toInt(),
            hitColumn.boundsInRoot.height.toInt()
        )
        // store header height for getNewHeaderCenter/getCenter calculations
        draggedColumnHeaderHeight = hitColumn.headerBoundsInRoot.height

        val columnTopLeftInContainer = Offset(
            hitColumn.boundsInRoot.left - containerPositionInRoot.x,
            hitColumn.boundsInRoot.top - containerPositionInRoot.y
        )
        pointerToItemOffset = columnTopLeftInContainer - pressPositionInContainer
        itemBeingDraggedOffset = columnTopLeftInContainer

        dragMode = BoardDragMode.COLUMN
    }

    internal fun onDrag(pointerPosition: Offset?) {
        if (!isDragging) return

        if (pointerPosition != null) {
            itemBeingDraggedOffset = pointerPosition + pointerToItemOffset
            // Real finger movement → clear debounce guards
            pendingCardSwapSettled = false
            pendingColumnSwapSettled = false
        }

        when (dragMode) {
            BoardDragMode.CARD -> {
                if (!pendingCardSwapSettled) {
                    checkForCardSwapOrTransfer()
                }
                // Always evaluate auto-scroll, even during debounce
                handleColumnAutoScroll()
            }
            BoardDragMode.COLUMN -> {
                if (!pendingColumnSwapSettled) {
                    checkForColumnSwap()
                }
            }
            BoardDragMode.NONE -> {}
        }

        // Board auto-scroll applies to both card and column drag
        handleBoardAutoScroll()
    }

    internal fun onDragEnd() {
        // Notify about the final position before resetting state
        when (dragMode) {
            BoardDragMode.CARD -> {
                val card = draggedCard
                val fromColumn = originalCardColumnKey
                val toColumn = draggedCardColumnKey
                val toIndex = draggedCardIndex
                if (card != null && fromColumn != null && toColumn != null && toIndex >= 0) {
                    onCardDrop?.invoke(card, fromColumn, toColumn, toIndex)
                }
            }
            BoardDragMode.COLUMN -> {
                onColumnDrop?.invoke()
            }
            BoardDragMode.NONE -> {}
        }
        cancelAllAutoScroll()
        reset()
    }

    internal fun onDragCancel() {
        cancelAllAutoScroll()
        reset()
    }

    // ---- Hit Detection ----

    private fun findCardAtPosition(position: Offset): CardInfo<T>? {
        return cardRegistry.values.find { it.bounds.contains(position) }
    }

    /**
     * Check if press lands on any column header.
     */
    private fun findColumnWithHeaderAtPosition(position: Offset): ColumnInfo? {
        return columnRegistry.values.find { col ->
            col.headerBoundsInRoot.contains(position)
        }
    }

    /**
     * Find which column the given X position falls into (for card transfer).
     */
    private fun findColumnAtX(xInRoot: Float): ColumnInfo? {
        val visibleColumnIndices = boardListState.layoutInfo.visibleItemsInfo
            .map { it.index }.toSet()

        // First try exact hit (X inside column bounds)
        val exactHit = columnRegistry.values.find { col ->
            col.index in visibleColumnIndices &&
                xInRoot >= col.boundsInRoot.left &&
                xInRoot <= col.boundsInRoot.right
        }
        if (exactHit != null) return exactHit

        // If X falls in the gap between columns, find the nearest visible column
        return columnRegistry.values
            .filter { it.index in visibleColumnIndices }
            .minByOrNull { minOf(
                kotlin.math.abs(xInRoot - it.boundsInRoot.left),
                kotlin.math.abs(xInRoot - it.boundsInRoot.right)
            ) }
    }

    // ---- Card Swap / Transfer Logic ----

    private fun checkForCardSwapOrTransfer() {
        val currentCardKey = draggedCardKey ?: return
        val currentColumnKey = draggedCardColumnKey ?: return

        val overlayCenterX = containerPositionInRoot.x +
            itemBeingDraggedOffset.x + draggedCardSize.width / 2f
        val overlayCenterY = containerPositionInRoot.y +
            itemBeingDraggedOffset.y + draggedCardSize.height / 2f

        val targetColumn = findColumnAtX(overlayCenterX) ?: return

        if (targetColumn.key != currentColumnKey) {
            // Cross-column transfer
            val newIndex = determineDropIndexInColumn(overlayCenterY, targetColumn)
            val fromColumnKey = currentColumnKey
            val fromIndex = draggedCardIndex

            draggedCardColumnKey = targetColumn.key
            draggedCardIndex = newIndex
            pendingCardSwapSettled = true

            onCardReorder(fromColumnKey, fromIndex, targetColumn.key, newIndex)
        } else {
            // Same column swap
            checkForCardSwapInColumn(overlayCenterY, currentCardKey, targetColumn)
        }
    }

    private fun checkForCardSwapInColumn(
        overlayCenterY: Float,
        currentCardKey: Any,
        column: ColumnInfo
    ) {
        val visibleCardIndices = column.listState.layoutInfo.visibleItemsInfo
            .map { it.index }.toSet()

        val cardsInColumn = cardRegistry.values.filter {
            it.columnKey == column.key && it.key != currentCardKey
        }

        for (card in cardsInColumn) {
            if (card.index !in visibleCardIndices) continue

            val cardTop = card.offsetInRoot.y
            val cardBottom = cardTop + card.size.height

            if (overlayCenterY in cardTop..cardBottom) {
                val targetIndex = card.index
                val movingDown = targetIndex > draggedCardIndex
                val movingUp = targetIndex < draggedCardIndex

                val targetCenterY = card.centerY
                val pastCenter = when {
                    movingDown -> overlayCenterY > targetCenterY
                    movingUp -> overlayCenterY < targetCenterY
                    else -> false
                }

                if (pastCenter) {
                    val fromIndex = draggedCardIndex
                    val columnKey = draggedCardColumnKey ?: return
                    draggedCardIndex = targetIndex
                    pendingCardSwapSettled = true
                    onCardReorder(columnKey, fromIndex, columnKey, targetIndex)
                    break
                }
            }
        }
    }

    private fun determineDropIndexInColumn(cardCenterY: Float, column: ColumnInfo): Int {
        val cardsInColumn = cardRegistry.values
            .filter { it.columnKey == column.key }
            .sortedBy { it.index }

        if (cardsInColumn.isEmpty()) return 0

        for (card in cardsInColumn) {
            val cardTop = card.offsetInRoot.y
            val cardBottom = cardTop + card.size.height
            if (cardCenterY in cardTop..cardBottom) {
                return card.index
            }
        }

        val lastCard = cardsInColumn.last()
        val lastCardCenterY = lastCard.offsetInRoot.y + lastCard.size.height / 2f

        return if (cardCenterY > lastCardCenterY) {
            // Only the cards on screen are registered, so this is not the size of the column.
            lastCard.index + 1
        } else {
            0
        }
    }

    // ---- Column Swap Logic ----
    //
    // KEY DIFFERENCE from card swap: uses LazyRow's layoutInfo.visibleItemsInfo
    // for column positions instead of the async registry (onGloballyPositioned).
    //
    // A synchronous approach (coordinates kept in the UI state) is the alternative.
    // Our registry is async — after a swap, positions are stale for several frames.
    // BUT: LazyRow's layoutInfo IS consistent with the current composition.
    // visibleItemsInfo[i].offset gives the ACTUAL pixel offset of item at visual
    // index i, updated synchronously with recomposition.
    //
    // So: we use visibleItemsInfo for hit-detection and center comparison,
    // and only use the registry for column key ↔ index mapping and sub-bounds.

    /**
     * Directional check comparing header centers.
     *
     * For horizontal layout:
     * - shouldMoveRight = isCurrentColumnAfterTarget && isCurrentIndexLessThanTargetIndex
     * - shouldMoveLeft = isCurrentColumnBeforeTarget && isCurrentIndexGreaterThanTargetIndex
     */
    private fun shouldSwapColumns(
        currentColumnCenterX: Float,
        targetColumnCenterX: Float,
        currentColumnIndex: Int,
        targetColumnIndex: Int
    ): Boolean {
        val isCurrentIndexGreaterThanTarget = currentColumnIndex > targetColumnIndex
        val isCurrentIndexLessThanTarget = currentColumnIndex < targetColumnIndex

        val isCurrentColumnAfterTarget = currentColumnCenterX > targetColumnCenterX
        val isCurrentColumnBeforeTarget = currentColumnCenterX < targetColumnCenterX

        val shouldMoveRight = isCurrentColumnAfterTarget && isCurrentIndexLessThanTarget
        val shouldMoveLeft = isCurrentColumnBeforeTarget && isCurrentIndexGreaterThanTarget

        return shouldMoveRight || shouldMoveLeft
    }

    /**
     * Column drag:
     * 1. Compute overlay center
     * 2. Use visibleItemsInfo ONLY to get the set of visible indices
     * 3. Use columnRegistry (onGloballyPositioned) for actual column positions
     * 4. Find which column the overlay center falls into (by registry bounds)
     * 5. shouldSwapColumns directional check
     * 6. Swap if needed
     */
    private fun checkForColumnSwap() {
        val currentColumnIndex = draggedColumnIndex

        // Overlay center in root coordinates
        val overlayCenterXInRoot = containerPositionInRoot.x +
            itemBeingDraggedOffset.x + draggedColumnSize.width / 2f

        // visibleItemsInfo only used as a filter for which columns are on screen
        val visibleColumnIndices = boardListState.layoutInfo.visibleItemsInfo
            .map { it.index }.toSet()

        // Find which column the overlay center falls into
        // using registry bounds (onGloballyPositioned coordinates), filtered by visibility
        val targetColumn = columnRegistry.values
            .filter { it.index in visibleColumnIndices }
            .find { col ->
                overlayCenterXInRoot >= col.boundsInRoot.left &&
                    overlayCenterXInRoot <= col.boundsInRoot.right
            } ?: return

        if (targetColumn.index == currentColumnIndex) return

        // Target column center from registry
        val targetCenterXInRoot = targetColumn.centerX

        // Directional check
        if (shouldSwapColumns(
                currentColumnCenterX = overlayCenterXInRoot,
                targetColumnCenterX = targetCenterXInRoot,
                currentColumnIndex = currentColumnIndex,
                targetColumnIndex = targetColumn.index
            )
        ) {
            val fromIndex = draggedColumnIndex
            draggedColumnIndex = targetColumn.index
            pendingColumnSwapSettled = true
            onColumnReorder(fromIndex, targetColumn.index)
        }
    }

    // ---- Auto-Scroll (on-demand loops) ----

    private fun handleColumnAutoScroll() {
        // Only applies to card drag
        if (dragMode != BoardDragMode.CARD) return

        val currentColumnKey = draggedCardColumnKey ?: return
        val column = columnRegistry[currentColumnKey] ?: return
        val scope = coroutineScope ?: return

        if (scrollingColumnKey != currentColumnKey) {
            cancelVerticalAutoScroll()
            scrollingColumnKey = currentColumnKey
        }

        val overlayTopInRoot = containerPositionInRoot.y + itemBeingDraggedOffset.y
        val overlayBottomInRoot = overlayTopInRoot + draggedCardSize.height

        val listTop = column.listBoundsInRoot.top
        val listBottom = column.listBoundsInRoot.bottom

        val canScrollUp = column.listState.canScrollBackward
        val canScrollDown = column.listState.canScrollForward

        val isAboveTop = overlayTopInRoot < listTop
        val isBelowBottom = overlayBottomInRoot > listBottom

        val shouldScrollUp = canScrollUp && isAboveTop
        val shouldScrollDown = canScrollDown && isBelowBottom

        verticalScrollSpeed = when {
            shouldScrollUp -> (overlayTopInRoot - listTop) / autoScrollConfig.speedDivisor
            shouldScrollDown -> (overlayBottomInRoot - listBottom) / autoScrollConfig.speedDivisor
            else -> 0f
        }

        if (shouldScrollUp || shouldScrollDown) {
            if (!isVerticalScrolling) {
                isVerticalScrolling = true
                verticalScrollJob = scope.launch {
                    while (isVerticalScrolling) {
                        try {
                            delay(autoScrollConfig.tickMs)
                            val speed = verticalScrollSpeed
                            column.listState.scrollBy(speed)
                            onDrag(null)
                        } catch (_: Exception) {
                            isVerticalScrolling = false
                            break
                        }
                    }
                }
            }
        } else {
            cancelVerticalAutoScroll()
        }
    }

    private fun handleBoardAutoScroll() {
        val scope = coroutineScope ?: return

        // Use the appropriate size based on drag mode
        val overlayWidth = when (dragMode) {
            BoardDragMode.CARD -> draggedCardSize.width.toFloat()
            BoardDragMode.COLUMN -> draggedColumnSize.width.toFloat()
            BoardDragMode.NONE -> return
        }

        val overlayLeftInRoot = containerPositionInRoot.x + itemBeingDraggedOffset.x
        val overlayRightInRoot = overlayLeftInRoot + overlayWidth

        val boardLeft = containerBounds.left
        val boardRight = containerBounds.right

        val canScrollLeft = boardListState.canScrollBackward
        val canScrollRight = boardListState.canScrollForward

        val isBeyondLeft = overlayLeftInRoot < boardLeft
        val isBeyondRight = overlayRightInRoot > boardRight

        val shouldScrollLeft = canScrollLeft && isBeyondLeft
        val shouldScrollRight = canScrollRight && isBeyondRight

        horizontalScrollSpeed = when {
            shouldScrollLeft -> (overlayLeftInRoot - boardLeft) / 6f
            shouldScrollRight -> (overlayRightInRoot - boardRight) / 6f
            else -> 0f
        }

        if (shouldScrollLeft || shouldScrollRight) {
            if (!isHorizontalScrolling) {
                isHorizontalScrolling = true
                horizontalScrollJob = scope.launch {
                    while (isHorizontalScrolling) {
                        try {
                            delay(autoScrollConfig.tickMs)
                            val speed = horizontalScrollSpeed
                            boardListState.scrollBy(speed)
                            onDrag(null)
                        } catch (_: Exception) {
                            isHorizontalScrolling = false
                            break
                        }
                    }
                }
            }
        } else {
            cancelHorizontalAutoScroll()
        }
    }

    private fun cancelVerticalAutoScroll() {
        isVerticalScrolling = false
        verticalScrollSpeed = 0f
        scrollingColumnKey = null
        verticalScrollJob?.cancel()
        verticalScrollJob = null
    }

    private fun cancelHorizontalAutoScroll() {
        isHorizontalScrolling = false
        horizontalScrollSpeed = 0f
        horizontalScrollJob?.cancel()
        horizontalScrollJob = null
    }

    internal fun cancelAllAutoScroll() {
        cancelVerticalAutoScroll()
        cancelHorizontalAutoScroll()
    }

    private fun reset() {
        dragMode = BoardDragMode.NONE
        // Card state
        draggedCardKey = null
        draggedCard = null
        draggedCardSize = IntSize.Zero
        draggedCardColumnKey = null
        draggedCardIndex = -1
        originalCardColumnKey = null
        // Column state
        draggedColumnKey = null
        draggedColumnIndex = -1
        draggedColumnSize = IntSize.Zero
        draggedColumnHeaderHeight = 0f
        // Shared
        itemBeingDraggedOffset = Offset.Zero
        pointerToItemOffset = Offset.Zero
        pendingCardSwapSettled = false
        pendingColumnSwapSettled = false
    }
}

/**
 * Creates and remembers a [BoardReorderState].
 *
 * @param boardListState The LazyListState for the horizontal board (LazyRow).
 * @param onCardReorder Called on every position change during drag (for local UI reorder).
 *   - If fromColumnKey == toColumnKey: reorder within column
 *   - If fromColumnKey != toColumnKey: transfer card between columns
 * @param onColumnReorder Called when a column is reordered by dragging its header.
 * @param onCardDrop Called once when the user drops a card (drag ends).
 *   Use this for API/sync operations instead of onCardReorder.
 * @param onColumnDrop Called once when the user drops a column (drag ends).
 *   Use this for API/sync operations instead of onColumnReorder.
 */
@Composable
fun <T> rememberBoardReorderState(
    boardListState: LazyListState,
    onCardReorder: (fromColumnKey: Any, fromIndex: Int, toColumnKey: Any, toIndex: Int) -> Unit,
    onColumnReorder: (fromIndex: Int, toIndex: Int) -> Unit = { _, _ -> },
    onCardDrop: ((cardData: T, fromColumnKey: Any, toColumnKey: Any, toIndex: Int) -> Unit)? = null,
    onColumnDrop: (() -> Unit)? = null,
    autoScrollConfig: AutoScrollConfig = AutoScrollConfig()
): BoardReorderState<T> {
    val currentOnCardReorder by rememberUpdatedState(onCardReorder)
    val currentOnColumnReorder by rememberUpdatedState(onColumnReorder)
    val currentOnCardDrop by rememberUpdatedState(onCardDrop)
    val currentOnColumnDrop by rememberUpdatedState(onColumnDrop)
    return remember(boardListState) {
        BoardReorderState(
            boardListState = boardListState,
            onCardReorder = { fck, fi, tck, ti -> currentOnCardReorder(fck, fi, tck, ti) },
            onColumnReorder = { fi, ti -> currentOnColumnReorder(fi, ti) },
            onCardDrop = { card, from, to, idx -> currentOnCardDrop?.invoke(card, from, to, idx) },
            onColumnDrop = { currentOnColumnDrop?.invoke() },
            autoScrollConfig = autoScrollConfig
        )
    }
}
