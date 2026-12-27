package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.stack

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive.BoardActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive.StackActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.BoardUiState
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.canEditCards
import com.desarrollodroide.nextcloudapps.feature.deck.ui.reorder.BoardReorderState
import com.desarrollodroide.nextcloudapps.feature.deck.ui.reorder.reorderableColumn
import com.desarrollodroide.nextcloudapps.feature.deck.ui.reorder.reorderableColumnHeader
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuDivider
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuHeader
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.ui.R as UiR

internal val ColumnWidth = 320.dp

/** How a column, and the cards in it, take part in the dragging of the board. */
data class ColumnDrag(
    val state: BoardReorderState<Card>,
    /** The place of the column among the others. */
    val index: Int,
    /** Its header drags the whole column. If not, only the cards move. */
    val movesColumn: Boolean
)

/**
 * A list of the board: its header, its cards and the button to add one.
 *
 * @param cards the ones of the [stack], in the order they have on screen.
 * @param bottomPadding gap at the end of the column so the last card can scroll above the floating bar. The bar does
 *   **not** push the list: the list passes underneath, which is what makes it float. Without this gap the last card
 *   would always stay covered.
 * @param drag null if nothing can be dragged: on a board that can only be read, and in the ghost of a column.
 * @param isOverlay it is the ghost that goes with the finger while the column is dragged.
 */
@Composable
fun StackColumnCard(
    stack: Stack,
    cards: List<Card>,
    state: BoardUiState,
    actions: BoardActions,
    bottomPadding: Dp,
    drag: ColumnDrag? = null,
    isOverlay: Boolean = false
) {
    val listState = rememberLazyListState()
    val permissions = state.board?.permissions
    val onAddCard = { actions.lists.onAddCard(stack) }.takeIf { permissions?.canEditCards == true }
    // It almost vanishes from its place while it goes with the finger.
    val isDragged = drag != null && drag.state.isDraggingColumn && drag.state.draggedColumnKey == stack.id
    val ghostAlpha by animateFloatAsState(
        targetValue = if (isDragged) 0.05f else 1f,
        animationSpec = tween(durationMillis = 150),
        label = "columnGhostAlpha"
    )

    // The column is not a box: the header, the cards and "Add card" sit loose on the background. Wrapped in a
    // `Surface`, each card would be in a box inside another box.
    //
    // The exception is the ghost that is dragged (`isOverlay`): it DOES need a body, otherwise lifting a column
    // leaves a pile of loose pieces floating with nothing grouping them.
    Surface(
        modifier = Modifier
            .width(ColumnWidth)
            .fillMaxHeight()
            .padding(vertical = 8.dp)
            .then(
                if (drag != null) {
                    Modifier
                        .reorderableColumn(drag.state, key = stack.id, index = drag.index, listState = listState)
                        .graphicsLayer { alpha = ghostAlpha }
                } else {
                    Modifier
                }
            ),
        shape = RoundedCornerShape(28.dp),
        color = if (isOverlay) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent,
        tonalElevation = if (isOverlay) 4.dp else 0.dp
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(4.dp)) {
            StackHeader(
                stack = stack,
                cardCount = cards.size,
                boardColor = state.board?.color.orEmpty(),
                // `manage` on the board. Without it the server rejects renaming and deleting columns with a 403, so
                // they are not offered. Cards do NOT depend on this: `edit` is enough for them.
                canManage = permissions?.manage == true,
                actions = actions.lists,
                drag = drag
            )
            Spacer(modifier = Modifier.height(8.dp))
            // Until the cards arrive, a list without them is not an empty list.
            if (cards.isEmpty() && state.stacksReady) {
                EmptyStackContent(onAddCard, modifier = Modifier.weight(1f))
            } else {
                CardsList(
                    stack = stack,
                    cards = cards,
                    state = state,
                    actions = actions,
                    onAddCard = onAddCard,
                    listState = listState,
                    bottomPadding = bottomPadding,
                    drag = drag,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun StackHeader(
    stack: Stack,
    cardCount: Int,
    boardColor: String,
    canManage: Boolean,
    actions: StackActions,
    drag: ColumnDrag?
) {
    // Header with a VEIL of the board color (same as iOS): in plain `surfaceContainerHigh` it would get confused with
    // the cards, which have the same tone. The title stays in `onSurface`; the dot, the edge and the counter use
    // `canvasInk`, which darkens (or lightens in dark mode) the colors the user picks, since they would not be
    // readable on the background.
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val color = remember(boardColor) { ColorUtils.parseColorString(boardColor) }
    val ink = remember(color, dark) { canvasInk(color, dark) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (drag?.movesColumn == true) {
                    Modifier.reorderableColumnHeader(state = drag.state, columnKey = stack.id)
                } else {
                    Modifier
                }
            )
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = if (dark) 0.22f else 0.16f))
            .border(1.dp, ink.copy(alpha = if (dark) 0.45f else 0.30f), RoundedCornerShape(50))
            .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(ink))
        Spacer(modifier = Modifier.width(8.dp))
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stack.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).semantics { heading() }
            )
            if (cardCount > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                CardCount(cardCount, ink, background = color.copy(alpha = if (dark) 0.22f else 0.11f))
            }
        }
        StackMenu(stack, canManage, actions)
    }
}

@Composable
private fun CardCount(count: Int, ink: Color, background: Color) {
    Surface(shape = RoundedCornerShape(50), color = background) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = ink,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun StackMenu(stack: Stack, canManage: Boolean, actions: StackActions) {
    var isOpen by remember { mutableStateOf(false) }
    val choose = { action: (Stack) -> Unit ->
        isOpen = false
        action(stack)
    }
    Box {
        IconButton(onClick = { isOpen = true }, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.Outlined.MoreVert,
                // With the list name: otherwise TalkBack reads "Stack options" for every column, and tests cannot
                // tell the ⋯ of one column from its neighbor's.
                contentDescription = stringResource(R.string.deck_stack_options, stack.title),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
        AppDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            AppDropdownMenuHeader(text = stack.title)
            if (canManage) {
                AppDropdownMenuItem(
                    text = stringResource(UiR.string.common_rename),
                    icon = Icons.Outlined.Edit,
                    accent = AppMenuAccent.Green,
                    onClick = { choose(actions.onRename) }
                )
            }
            AppDropdownMenuItem(
                text = stringResource(R.string.deck_archive_all_cards),
                icon = Icons.Outlined.Archive,
                accent = AppMenuAccent.Orange,
                onClick = { choose(actions.onArchiveCards) }
            )
            if (canManage) {
                AppDropdownMenuDivider()
                AppDropdownMenuItem(
                    text = stringResource(R.string.deck_delete_list),
                    icon = Icons.Outlined.Delete,
                    isDestructive = true,
                    onClick = { choose(actions.onDelete) }
                )
            }
        }
    }
}

/**
 * The board color as **ink** over the background (twin of `mistCanvasInk` on iOS).
 *
 * In light mode it darkens the color step by step until luminance <= 0.21 (about 3.5:1 against the background): a mid
 * green such as `#4ECB7F` (0.46) only gives 1.8:1. In dark mode it lightens it by 40 %, like `mistInk`. Colors that
 * already pass are left untouched.
 */
private fun canvasInk(color: Color, dark: Boolean): Color {
    if (dark) return lerp(color, Color.White, 0.40f)
    var ink = color
    var step = 0
    while (ink.luminance() > 0.21f && step < 12) {
        ink = lerp(ink, Color.Black, 0.08f)
        step++
    }
    return ink
}
