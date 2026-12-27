package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive.BoardActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardItem
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.stack.ColumnDrag
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.stack.ColumnWidth
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.stack.StackColumnCard
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.BoardUiState
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.canEditCards
import com.desarrollodroide.nextcloudapps.feature.deck.ui.reorder.BoardReorderContainer
import com.desarrollodroide.nextcloudapps.feature.deck.ui.reorder.rememberBoardReorderState
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card

/**
 * Displays board content with horizontal scrolling stack columns, in a LazyRow.
 *
 * Drag & drop comes from `ui/reorder`:
 * - ONE gesture handler on the entire board container
 * - Card drag: within-column reorder + cross-column transfer
 * - Column drag: long press on header to reorder stacks
 * - Auto-scroll: vertical (within column) + horizontal (board)
 *
 * @param bottomPadding gap at the end of each column, so the floating bar does not cover the last card.
 */
@Composable
fun BoardTabsContent(board: Board, state: BoardUiState, actions: BoardActions, bottomPadding: Dp = 0.dp) {
    // Without the permission the server answers 403, so nothing of a card is offered. The structure of the board is
    // another one, `manage`.
    val canEdit = board.permissions.canEditCards

    // Dragging columns by the header only with `manage` (without it the server returns 403) and only if at least two
    // fit at once. On a phone each column fills the screen: dragging it to the right triggers autoscroll and ends at
    // the end of the board. There columns are reordered with ⋮ → "Reorder lists", like on the iPhone.
    var width by remember { mutableStateOf(0.dp) }
    val canDragColumns = board.permissions.manage && width >= ColumnWidth * 2

    val order = remember(state.stacks) { BoardOrder(state.stacks) }
    val rowState = rememberLazyListState()
    // ONE reorder state for the entire board. Its keys are the ids of the lists.
    val reorderState = rememberBoardReorderState<Card>(
        boardListState = rowState,
        onCardReorder = { from, fromIndex, to, toIndex -> order.moveCard(from as Int, fromIndex, to as Int, toIndex) },
        onColumnReorder = order::moveStack,
        onCardDrop = { card, from, to, toIndex -> actions.lists.onMoveCard(card, from as Int, to as Int, toIndex) },
        onColumnDrop = { actions.lists.onReorder(order.stacks) }
    )

    val density = LocalDensity.current
    // ONE container wrapping the entire board: it owns the drag gesture
    BoardReorderContainer(
        state = reorderState,
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { size -> width = with(density) { size.width.toDp() } },
        cardDragOverlay = { card -> DraggedCard(card, state) },
        columnDragOverlay = { stackId ->
            order.stacks.find { it.id == stackId }?.let { stack ->
                StackColumnCard(stack, order.cardsOf(stack.id), state, actions, bottomPadding, isOverlay = true)
            }
        }
    ) {
        LazyRow(
            state = rowState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Stable identity per stack so reordering/animation state and the per-item LaunchedEffect follow the
            // stack, not the list index.
            itemsIndexed(order.stacks, key = { _, stack -> stack.id }) { index, stack ->
                LaunchedEffect(stack.id) { actions.lists.onShown(stack.id) }
                StackColumnCard(
                    stack = stack,
                    cards = order.cardsOf(stack.id),
                    state = state,
                    actions = actions,
                    bottomPadding = bottomPadding,
                    drag = if (canEdit) ColumnDrag(reorderState, index, canDragColumns) else null
                )
            }
        }
    }
}

/** The card that goes with the finger. */
@Composable
private fun DraggedCard(card: Card, state: BoardUiState) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 8.dp,
        tonalElevation = 4.dp
    ) {
        CardItem(card, onClick = {}, isCompact = state.isCompactMode, showImages = state.showCardCoverImages)
    }
}
