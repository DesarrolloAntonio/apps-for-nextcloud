package com.desarrollodroide.nextcloudapps.feature.deck.ui.content

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board.BoardTabsContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardMenuActions
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack

/**
 * Reusable content for displaying a board's workspace with stacks and cards.
 * This composable contains the BoardTabsContent, loading state, and error states.
 * It can be used in both the full BoardWorkspaceScreen and the adaptive layout's detail pane.
 *
 * @param board The board to display (null while loading)
 * @param stacks List of stacks in the board
 * @param authHeader Authentication header for image loading
 * @param serverUrl Server URL for image loading
 * @param currentUserId Current user's ID
 * @param isLoading Whether the board is being loaded
 * @param initialLoadComplete Whether the initial load has completed
 * @param isCompactMode Whether to show cards in compact mode
 * @param showCardCoverImages Whether to show card cover images
 * @param stacksReady Whether stacks are ready to be displayed
 * @param onCardClick Callback when a card is clicked
 * @param onAddCard Callback when add card is triggered for a stack
 * @param onAddStack Callback when add stack is triggered
 * @param onCardMoved Callback when a card is moved
 * @param onRenameStack Callback when rename stack is triggered
 * @param onArchiveAllCards Callback when archive all cards is triggered
 * @param onDeleteStack Callback when delete stack is triggered
 * @param cardMenuActions Card menu actions handler
 * @param onLoadStackImages Callback to load images for a stack
 */
@Composable
fun BoardWorkspaceContent(
    board: Board?,
    stacks: List<Stack>,
    authHeader: String,
    serverUrl: String,
    currentUserId: String,
    isLoading: Boolean,
    initialLoadComplete: Boolean,
    isCompactMode: Boolean,
    showCardCoverImages: Boolean,
    stacksReady: Boolean,
    useHorizontalScroll: Boolean = true, // true = horizontal scroll (tablet), false = pager (phone)
    columnWidth: Int = 300, // Column width in dp for horizontal scroll mode
    onCardClick: (Card) -> Unit,
    onAddCard: (Stack) -> Unit,
    onAddStack: () -> Unit,
    onCardMoved: (Card, Int, Int, Int) -> Unit,
    onStacksReordered: ((List<Stack>) -> Unit)? = null,
    onRenameStack: (Stack) -> Unit,
    onArchiveAllCards: (Stack) -> Unit,
    onDeleteStack: (Stack) -> Unit,
    cardMenuActions: CardMenuActions,
    onLoadStackImages: (Int) -> Unit,
    topPadding: androidx.compose.ui.unit.Dp = 0.dp,
    /**
     * Hueco al final de las columnas para la barra flotante de abajo.
     *
     * Va como `contentPadding` de la lista y NO como margen del contenedor: la barra flota, así
     * que las tarjetas tienen que **pasar por debajo** de ella. Con margen se quedaba un rectángulo
     * muerto del color del fondo entre la última tarjeta y la barra, y la barra dejaba de leerse
     * como flotante para parecer una barra de sistema acoplada abajo.
     */
    bottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
    searchQuery: String = ""
) {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topPadding)
    ) {
    when {
        // AND-745: el indicador de carga se mostraba SOLO con `board == null`, y esa condición
        // dura un suspiro: `loadBoard` pone el tablero a null y lo repone de la caché local en el
        // mismo respiro, así que al cambiar de tablero no se veía actividad ninguna. Lo que tarda
        // no es el tablero, son sus tarjetas — que es justo lo que dice `isLoading`
        // (= `!stacksReady`). Volver a un tablero ya cargado sigue siendo instantáneo: ahí
        // `stacksReady` ya es true y esta rama ni se pisa.
        isLoading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Only show "Board not found" after initial load is complete and board is still null
        board == null && initialLoadComplete -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Board not found",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }

        // Show loading while initial load is not complete and we have no board
        board == null -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        else -> {
            BoardTabsContent(
                bottomPadding = bottomPadding,
                board = board,
                stacks = stacks,
                authHeader = authHeader,
                serverUrl = serverUrl,
                currentUserId = currentUserId,
                isCompactMode = isCompactMode,
                showCardCoverImages = showCardCoverImages,
                isDragDropEnabled = true,
                stacksReady = stacksReady,
                useHorizontalScroll = useHorizontalScroll,
                columnWidth = columnWidth,
                onCardClick = onCardClick,
                onAddCard = onAddCard,
                onAddStack = onAddStack,
                onCardMoved = onCardMoved,
                onStacksReordered = onStacksReordered,
                onRenameStack = onRenameStack,
                onArchiveAllCards = onArchiveAllCards,
                onDeleteStack = onDeleteStack,
                cardMenuActions = cardMenuActions,
                onLoadStackImages = onLoadStackImages,
                searchQuery = searchQuery
            )
        }
    }
    }
}
