package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.stack

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuDivider
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuHeader
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardItem
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardMenuActions
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.feature.deck.ui.reorder.BoardReorderState
import com.desarrollodroide.nextcloudapps.feature.deck.ui.reorder.reorderableCard
import com.desarrollodroide.nextcloudapps.feature.deck.ui.reorder.reorderableColumn
import com.desarrollodroide.nextcloudapps.feature.deck.ui.reorder.reorderableColumnHeader
import com.desarrollodroide.nextcloudapps.feature.deck.ui.reorder.reorderableColumnList

/**
 * A stack column card component that displays a stack with its header, cards list, and add button.
 * This is the iOS-style column layout used in horizontal scroll and pager layouts.
 *
 * Drag & drop comes from `ui/reorder`:
 * - reorderableColumn modifier registers this column's full bounds
 * - reorderableColumnHeader modifier registers the header for column drag detection
 * - reorderableColumnList modifier registers the card list area for auto-scroll
 * - reorderableCard modifier registers each card for drag detection
 */
@Composable
fun StackColumnCard(
    stack: Stack,
    cards: List<Card>,
    boardReorderState: BoardReorderState<Card>?,
    stackIndex: Int = 0,
    boardId: Int,
    /** Board color (`board.color` already parsed): tints the column header. */
    boardColor: Color = MaterialTheme.colorScheme.primary,
    authHeader: String,
    serverUrl: String,
    currentUserId: String? = null,
    isCompactMode: Boolean,
    showCardCoverImages: Boolean = true,
    isDragDropEnabled: Boolean = true,
    stacksReady: Boolean = true,
    columnWidth: Dp = 300.dp,
    ghostAlpha: Float = 1f,
    onCardClick: (Card) -> Unit,
    onAddCard: (() -> Unit)?,
    /**
     * `manage` on the board. Without it the server rejects renaming and deleting columns with a
     * 403, so they are not offered, like `LabelsTabContent` already does for labels.
     * Cards do NOT depend on this: `edit` is enough for them.
     */
    canManage: Boolean = true,
    /** The column can be dragged by its header to reorder. See `canDragColumns` in `BoardTabsContent`. */
    canDragColumn: Boolean = canManage,
    onRenameStack: () -> Unit,
    onArchiveAllCards: () -> Unit,
    onDeleteStack: () -> Unit,
    cardMenuActions: CardMenuActions? = null,
    /**
     * Gap at the end of the column so the last card can scroll above the floating bar. The bar
     * does **not** push the list: the list passes underneath, which is what makes it float.
     * Without this gap the last card would always stay covered.
     */
    bottomPadding: Dp = 0.dp,
    isOverlay: Boolean = false
) {
    val showEmptyState = cards.isEmpty() && stacksReady
    val lazyListState = rememberLazyListState()

    // Build column modifier — register with the board reorder state if enabled
    val columnModifier = if (boardReorderState != null && isDragDropEnabled && !isOverlay) {
        Modifier
            .width(columnWidth)
            .fillMaxHeight()
            .padding(vertical = 8.dp)
            .reorderableColumn(
                state = boardReorderState,
                key = stack.id,
                index = stackIndex,
                listState = lazyListState
            )
            .graphicsLayer {
                alpha = ghostAlpha
            }
    } else {
        Modifier
            .width(columnWidth)
            .fillMaxHeight()
            .padding(vertical = 8.dp)
    }

    // The column is no longer a box: on the canvas the pill header, the cards and "Add card" sit
    // loose on the background. Wrapped in a `Surface`, each card ended up in a box inside another
    // box, and with the card color on top that made three layers.
    //
    // The exception is the ghost that is dragged (`isOverlay`): it DOES need a body, otherwise
    // lifting a column leaves a pile of loose pieces floating with nothing grouping them.
    Surface(
        modifier = columnModifier,
        shape = RoundedCornerShape(28.dp),
        color = if (isOverlay) {
            MaterialTheme.colorScheme.surfaceContainer
        } else {
            Color.Transparent
        },
        tonalElevation = if (isOverlay) 4.dp else 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            // Stack header — long press here drags the whole column
            StackHeader(
                stack = stack,
                cardCount = cards.size,
                boardColor = boardColor,
                boardReorderState = boardReorderState,
                isDragDropEnabled = isDragDropEnabled && !isOverlay,
                canManage = canManage,
                canDragColumn = canDragColumn,
                onRenameStack = onRenameStack,
                onArchiveAllCards = onArchiveAllCards,
                onDeleteStack = onDeleteStack
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Cards list
            if (showEmptyState) {
                EmptyStackContent(
                    modifier = Modifier.weight(1f),
                    onAddCard = onAddCard
                )
            } else if (isDragDropEnabled && boardReorderState != null && !isOverlay) {
                DraggableCardsList(
                    onAddCard = onAddCard,
                    cards = cards,
                    stack = stack,
                    boardReorderState = boardReorderState,
                    lazyListState = lazyListState,
                    boardId = boardId,
                    authHeader = authHeader,
                    serverUrl = serverUrl,
                    currentUserId = currentUserId,
                    isCompactMode = isCompactMode,
                    showCardCoverImages = showCardCoverImages,
                    onCardClick = onCardClick,
                    cardMenuActions = cardMenuActions,
                    bottomPadding = bottomPadding,
                    modifier = Modifier.weight(1f)
                )
            } else {
                StaticCardsList(
                    onAddCard = onAddCard,
                    cards = cards,
                    boardId = boardId,
                    authHeader = authHeader,
                    serverUrl = serverUrl,
                    currentUserId = currentUserId,
                    isCompactMode = isCompactMode,
                    showCardCoverImages = showCardCoverImages,
                    onCardClick = onCardClick,
                    cardMenuActions = cardMenuActions,
                    bottomPadding = bottomPadding,
                    modifier = Modifier.weight(1f)
                )
            }

            // "Add card" does NOT go here: it used to sit behind a list with `weight(1f)`, so in a
            // full-height column it stayed pinned to the bottom, half a screen below the last card. Now it
            // is the last item of the list itself, right behind it and scrolling with it. It is not shown
            // in the empty state, which brings its own.
        }
    }
}

@Composable
private fun StackHeader(
    stack: Stack,
    cardCount: Int,
    boardColor: Color,
    boardReorderState: BoardReorderState<Card>?,
    isDragDropEnabled: Boolean,
    canManage: Boolean,
    canDragColumn: Boolean,
    onRenameStack: () -> Unit,
    onArchiveAllCards: () -> Unit,
    onDeleteStack: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    // Header modifier — register with the board reorder state for column drag detection, only when dragging is
    // possible (see `canDragColumns` in `BoardTabsContent`: `manage` and two columns in view).
    val headerModifier = if (boardReorderState != null && isDragDropEnabled && canDragColumn) {
        Modifier
            .fillMaxWidth()
            .reorderableColumnHeader(
                state = boardReorderState,
                columnKey = stack.id
            )
    } else {
        Modifier.fillMaxWidth()
    }

    // Header with a VEIL of the board color (same as iOS): the `surfaceContainerHigh` pill got
    // confused with the cards, which have the same tone. The title stays in `onSurface`; the dot,
    // the edge and the counter use `canvasInk`, which darkens (or lightens in dark mode) the colors
    // the user picks, since they would not be readable on the background.
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val ink = remember(boardColor, dark) { canvasInk(boardColor, dark) }
    Row(
        modifier = headerModifier
            .clip(RoundedCornerShape(50))
            .background(boardColor.copy(alpha = if (dark) 0.22f else 0.16f))
            .border(1.dp, ink.copy(alpha = if (dark) 0.45f else 0.30f), RoundedCornerShape(50))
            .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(ink)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stack.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )

            if (cardCount > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = boardColor.copy(alpha = if (dark) 0.22f else 0.11f)
                ) {
                    Text(
                        text = cardCount.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ink,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }

        Box {
            IconButton(
                onClick = { showMenu = true },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    // With the list name: TalkBack read "Stack options" for every column, and tests could not
                    // tell the ⋯ of one column from its neighbor's.
                    contentDescription = "Stack options: ${stack.title}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            AppDropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false }
            ) {
                AppDropdownMenuHeader(text = stack.title)
                if (canManage) {
                    AppDropdownMenuItem(
                        text = "Rename",
                        icon = Icons.Outlined.Edit,
                        accent = AppMenuAccent.Green,
                        onClick = {
                            showMenu = false
                            onRenameStack()
                        }
                    )
                }
                AppDropdownMenuItem(
                    text = "Archive all cards",
                    icon = Icons.Outlined.Archive,
                    accent = AppMenuAccent.Orange,
                    onClick = {
                        showMenu = false
                        onArchiveAllCards()
                    }
                )
                if (canManage) {
                    AppDropdownMenuDivider()
                    AppDropdownMenuItem(
                        text = "Delete list",
                        icon = Icons.Outlined.Delete,
                        isDestructive = true,
                        onClick = {
                            showMenu = false
                            onDeleteStack()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyStackContent(
    modifier: Modifier = Modifier,
    onAddCard: (() -> Unit)?
) {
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
                text = "No cards yet",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (onAddCard != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Add your first card to get started",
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
                    Text("Add card")
                }
            }
        }
    }
}

/**
 * Cards list; each card registers itself with the `reorderableCard` modifier.
 * Supports both reordering within the stack and moving to other stacks.
 * The gesture is handled by the BoardReorderContainer in BoardTabsContent.
 */
@Composable
private fun DraggableCardsList(
    onAddCard: (() -> Unit)?,
    cards: List<Card>,
    stack: Stack,
    boardReorderState: BoardReorderState<Card>,
    lazyListState: androidx.compose.foundation.lazy.LazyListState,
    boardId: Int,
    authHeader: String,
    serverUrl: String,
    currentUserId: String?,
    isCompactMode: Boolean,
    showCardCoverImages: Boolean,
    onCardClick: (Card) -> Unit,
    cardMenuActions: CardMenuActions?,
    bottomPadding: Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        state = lazyListState,
        modifier = modifier
            .fillMaxWidth()
            .reorderableColumnList(
                state = boardReorderState,
                columnKey = stack.id
            ),
        contentPadding = PaddingValues(top = 4.dp, bottom = 4.dp + bottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(
            items = cards,
            key = { _, card -> card.id }
        ) { index, card ->
            val isDragged = boardReorderState.isDraggingCard &&
                boardReorderState.draggedCardKey == card.id

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .reorderableCard(
                        state = boardReorderState,
                        key = card.id,
                        columnKey = stack.id,
                        index = index,
                        data = card
                    )
                    .animateItem()
                    .graphicsLayer {
                        alpha = if (isDragged) 0f else 1f
                    },
                shape = RoundedCornerShape(16.dp)
            ) {
                CardItem(
                    card = card,
                    authHeader = authHeader,
                    serverUrl = serverUrl,
                    currentUserId = currentUserId,
                    boardId = boardId,
                    isCompact = isCompactMode,
                    showImages = showCardCoverImages,
                    cardMenuActions = cardMenuActions,
                    onClick = {
                        if (!boardReorderState.isDragging) {
                            onCardClick(card)
                        }
                    }
                )
            }
        }

        item(key = "add_card") {
            onAddCard?.let { AddCardButton(onAddCard = it) }
        }
    }
}

@Composable
private fun StaticCardsList(
    onAddCard: (() -> Unit)?,
    cards: List<Card>,
    boardId: Int,
    authHeader: String,
    serverUrl: String,
    currentUserId: String?,
    isCompactMode: Boolean,
    showCardCoverImages: Boolean,
    onCardClick: (Card) -> Unit,
    cardMenuActions: CardMenuActions?,
    bottomPadding: Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 4.dp + bottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(
            items = cards,
            key = { it.id }
        ) { card ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                CardItem(
                    card = card,
                    authHeader = authHeader,
                    serverUrl = serverUrl,
                    currentUserId = currentUserId,
                    boardId = boardId,
                    isCompact = isCompactMode,
                    showImages = showCardCoverImages,
                    cardMenuActions = cardMenuActions,
                    onClick = { onCardClick(card) }
                )
            }
        }

        item(key = "add_card") {
            onAddCard?.let { AddCardButton(onAddCard = it) }
        }
    }
}

/**
 * Dashed "Add card": a gap to fill, not a main action. In `primaryContainer` it competed in weight
 * with the cards themselves, and now that a card can carry its own color it competed in color too.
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
            .clickable(onClick = onAddCard),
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
                text = "Add card",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The board color as **ink** over the background (twin of `mistCanvasInk` on iOS).
 *
 * In light mode it darkens the color step by step until luminance <= 0.21 (about 3.5:1 against
 * the background): a mid green such as `#4ECB7F` (0.46) only gave 1.8:1. In dark mode it lightens
 * it by 40 %, like `mistInk`. Colors that already pass are left untouched.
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
