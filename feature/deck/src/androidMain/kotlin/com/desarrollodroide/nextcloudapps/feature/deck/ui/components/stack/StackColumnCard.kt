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
import com.desarrollodroide.reorderable.KanbanReorderState
import com.desarrollodroide.reorderable.kanbanCardItem
import com.desarrollodroide.reorderable.kanbanColumn
import com.desarrollodroide.reorderable.kanbanColumnHeader
import com.desarrollodroide.reorderable.kanbanColumnList

/**
 * A stack column card component that displays a stack with its header, cards list, and add button.
 * This is the iOS-style column layout used in horizontal scroll and pager layouts.
 *
 * Uses compose-reorderable (KanOne pattern):
 * - kanbanColumn modifier registers this column's full bounds
 * - kanbanColumnHeader modifier registers the header for column drag detection
 * - kanbanColumnList modifier registers the card list area for auto-scroll
 * - kanbanCardItem modifier registers each card for drag detection
 */
@Composable
fun StackColumnCard(
    stack: Stack,
    cards: List<Card>,
    kanbanState: KanbanReorderState<Card>?,
    stackIndex: Int = 0,
    boardId: Int,
    /** Color del tablero (`board.color` ya parseado): tiñe la cabecera de la columna. */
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
    onAddCard: () -> Unit,
    /**
     * `manage` del tablero. Sin él, renombrar y borrar columnas los rechaza el servidor con un
     * 403, así que ni se ofrecen — es lo que ya hacía `LabelsTabContent` con las etiquetas.
     * Las tarjetas NO dependen de esto: para ellas basta con `edit`.
     */
    canManage: Boolean = true,
    /** Se puede arrastrar por la cabecera para reordenar. Ver `canDragColumns` en `BoardTabsContent`. */
    canDragColumn: Boolean = canManage,
    onRenameStack: () -> Unit,
    onArchiveAllCards: () -> Unit,
    onDeleteStack: () -> Unit,
    cardMenuActions: CardMenuActions? = null,
    /**
     * Hueco al final de la columna para que la última tarjeta pueda subir por encima de la barra
     * flotante. La barra **no** empuja la lista: la lista pasa por debajo, que es lo que hace que
     * flote. Sin este hueco, la última tarjeta se quedaría siempre tapada.
     */
    bottomPadding: Dp = 0.dp,
    isOverlay: Boolean = false
) {
    val showEmptyState = cards.isEmpty() && stacksReady
    val lazyListState = rememberLazyListState()

    // Build column modifier — register with kanban state if enabled
    val columnModifier = if (kanbanState != null && isDragDropEnabled && !isOverlay) {
        Modifier
            .width(columnWidth)
            .fillMaxHeight()
            .padding(vertical = 8.dp)
            .kanbanColumn(
                state = kanbanState,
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

    // La columna ya no es una caja: en el lienzo son la cabecera en pastilla, las tarjetas y el
    // «Add card» sueltos sobre el fondo. Metidas en un `Surface`, cada tarjeta quedaba dentro de
    // una caja dentro de otra caja, y con el color de tarjeta encima eran tres capas.
    //
    // La excepción es el fantasma que se arrastra (`isOverlay`): ahí SÍ hace falta cuerpo, o al
    // levantar una columna se despega un montón de piezas flotando sin nada que las agrupe.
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
                kanbanState = kanbanState,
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
            } else if (isDragDropEnabled && kanbanState != null && !isOverlay) {
                DraggableCardsList(
                    onAddCard = onAddCard,
                    cards = cards,
                    stack = stack,
                    kanbanState = kanbanState,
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

            // El «Add card» ya NO va aquí: iba detrás de una lista con `weight(1f)`, así que
            // en una columna de alto completo se quedaba clavado abajo, a media pantalla de la
            // última tarjeta. Ahora es el último ítem de la propia lista, justo detrás de ella
            // y desplazándose con ella. En el estado vacío no se pone: ése trae el suyo.
        }
    }
}

@Composable
private fun StackHeader(
    stack: Stack,
    cardCount: Int,
    boardColor: Color,
    kanbanState: KanbanReorderState<Card>?,
    isDragDropEnabled: Boolean,
    canManage: Boolean,
    canDragColumn: Boolean,
    onRenameStack: () -> Unit,
    onArchiveAllCards: () -> Unit,
    onDeleteStack: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    // Header modifier — register with kanban state for column drag detection, sólo cuando se
    // puede arrastrar (ver `canDragColumns` en `BoardTabsContent`: `manage` y dos columnas a la vista).
    val headerModifier = if (kanbanState != null && isDragDropEnabled && canDragColumn) {
        Modifier
            .fillMaxWidth()
            .kanbanColumnHeader(
                state = kanbanState,
                columnKey = stack.id
            )
    } else {
        Modifier.fillMaxWidth()
    }

    // Cabecera con un VELO del color del tablero (2026-11-23, igual que iOS): con la píldora
    // `surfaceContainerHigh` se confundía con las tarjetas, que son del mismo tono. El título sigue
    // en `onSurface`; el punto, el filo y el contador van en `canvasInk`, que oscurece (o aclara en
    // oscuro) los colores que el usuario elige y no se leerían sobre el fondo.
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
                    // Con el nombre de la lista: TalkBack decía «Stack options» en todas igual, y
                    // los tests no podían distinguir el ⋯ de una columna del de la vecina.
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
    onAddCard: () -> Unit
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

/**
 * Cards list with compose-reorderable kanbanCardItem modifier for each card.
 * Supports both reordering within the stack and moving to other stacks.
 * The gesture is handled by the KanbanReorderContainer in BoardTabsContent.
 */
@Composable
private fun DraggableCardsList(
    onAddCard: () -> Unit,
    cards: List<Card>,
    stack: Stack,
    kanbanState: KanbanReorderState<Card>,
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
            .kanbanColumnList(
                state = kanbanState,
                columnKey = stack.id
            ),
        contentPadding = PaddingValues(top = 4.dp, bottom = 4.dp + bottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(
            items = cards,
            key = { _, card -> card.id }
        ) { index, card ->
            val isDragged = kanbanState.isDraggingCard &&
                kanbanState.draggedCardKey == card.id

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .kanbanCardItem(
                        state = kanbanState,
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
                        if (!kanbanState.isDragging) {
                            onCardClick(card)
                        }
                    }
                )
            }
        }

        item(key = "add_card") {
            AddCardButton(onAddCard = onAddCard)
        }
    }
}

@Composable
private fun StaticCardsList(
    onAddCard: () -> Unit,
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
            AddCardButton(onAddCard = onAddCard)
        }
    }
}

/**
 * «Add card» en trazo discontinuo, del lienzo: es un hueco por rellenar, no una acción
 * principal. En `primaryContainer` competía en peso con las propias tarjetas —y ahora que la
 * tarjeta puede llevar su color, competía además en color.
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
 * El color del tablero como **tinta** sobre el fondo (gemelo de `mistCanvasInk` en iOS).
 *
 * En claro lo oscurece por pasos hasta luminancia ≤ 0,21 (≈3,5:1 contra el fondo): un verde
 * medio como `#4ECB7F` (0,46) daba 1,8:1. En oscuro lo aclara un 40 %, como `mistInk`. Los
 * colores que ya cumplen quedan intactos.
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
