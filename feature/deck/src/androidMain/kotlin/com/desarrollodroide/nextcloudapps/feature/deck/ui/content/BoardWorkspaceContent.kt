package com.desarrollodroide.nextcloudapps.feature.deck.ui.content

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board.BoardTabsContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardMenuActions
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack

/**
 * Displays a board's workspace with stacks and cards.
 * This composable contains the BoardTabsContent, loading state, and error states.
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
    columnWidth: Int = 300, // in dp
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
     * Room at the end of the columns for the floating bar at the bottom.
     *
     * It goes as the list `contentPadding` and NOT as a container margin: the bar floats, so the cards have to **pass
     * under** it. With a margin there would be a dead rectangle of background between the last card and the bar,
     * which would look docked at the bottom.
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
        // What takes time is not the board, which comes from the local cache right away, but its cards: that is what
        // `isLoading` says (= `!stacksReady`). Going back to an already loaded board is instant: `stacksReady` is
        // already true and this branch is skipped.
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
                        text = stringResource(R.string.deck_board_not_found),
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
