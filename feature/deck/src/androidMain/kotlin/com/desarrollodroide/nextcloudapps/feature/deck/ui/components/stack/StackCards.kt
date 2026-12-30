package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.stack

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive.BoardActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardItem
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.BoardUiState
import com.desarrollodroide.nextcloudapps.feature.deck.ui.reorder.reorderableCard
import com.desarrollodroide.nextcloudapps.feature.deck.ui.reorder.reorderableColumnList
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack

/** A list without cards. @param onAddCard null if none can be added, and then there is no button. */
@Composable
internal fun EmptyStackContent(onAddCard: (() -> Unit)?, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Inbox,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.deck_no_cards_yet),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (onAddCard != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.deck_add_your_first_card_to_get_started),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onAddCard,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.deck_add_card))
                }
            }
        }
    }
}

/**
 * The cards of a column. With [drag], each one registers itself to be moved within the column or to another one; the
 * gesture is handled by the `BoardReorderContainer` of the board.
 */
@Composable
internal fun CardsList(
    stack: Stack,
    cards: List<Card>,
    state: BoardUiState,
    actions: BoardActions,
    onAddCard: (() -> Unit)?,
    listState: LazyListState,
    bottomPadding: Dp,
    drag: ColumnDrag?,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (drag != null) {
                    Modifier.reorderableColumnList(state = drag.state, columnKey = stack.id)
                } else {
                    Modifier
                }
            ),
        contentPadding = PaddingValues(top = 4.dp, bottom = 4.dp + bottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(items = cards, key = { _, card -> card.id }) { index, card ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (drag != null) {
                            Modifier
                                .reorderableCard(
                                    state = drag.state,
                                    key = card.id,
                                    columnKey = stack.id,
                                    index = index,
                                    data = card
                                )
                                .animateItem()
                                .graphicsLayer {
                                    val isDragged = drag.state.isDraggingCard && drag.state.draggedCardKey == card.id
                                    alpha = if (isDragged) 0f else 1f
                                }
                        } else {
                            Modifier
                        }
                    ),
                shape = RoundedCornerShape(16.dp)
            ) {
                CardItem(
                    card = card,
                    // The tap that ends a drag does not open the card.
                    onClick = { if (drag?.state?.isDragging != true) actions.cards.onDetails(card) },
                    isCompact = state.isCompactMode,
                    showImages = state.showCardCoverImages,
                    menuActions = actions.cards.takeIf { drag != null }
                )
            }
        }

        // At the end of the list and not below it: under a list with `weight(1f)` it would be pinned to the bottom of
        // the column, far from the last card.
        item(key = "add_card") {
            onAddCard?.let { AddCardButton(onAddCard = it) }
        }
    }
}

/**
 * Dashed "Add card": a gap to fill, not a main action. In `primaryContainer` it would compete with the cards, in
 * weight and in color.
 */
@Composable
private fun AddCardButton(onAddCard: () -> Unit) {
    val outline = MaterialTheme.colorScheme.outline
    val dashes = remember(outline) {
        Stroke(width = 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f), 0f))
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(20.dp))
            .drawBehind {
                drawRoundRect(
                    color = outline,
                    style = dashes,
                    cornerRadius = CornerRadius(20.dp.toPx()),
                )
            }
            .clickable(role = Role.Button, onClick = onAddCard),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.deck_add_card),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
