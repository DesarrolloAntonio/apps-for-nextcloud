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
     * Room at the end of the columns for the floating bar at the bottom.
     *
     * It goes as the list `contentPadding` and NOT as a container margin: the bar floats, so the
     * cards have to **pass under** it. With a margin a dead rectangle of background color was left
     * between the last card and the bar, and the bar stopped reading as floating and looked like a
     * system bar docked at the bottom.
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
        // The loading indicator used to show ONLY with `board == null`, and that condition lasts a
        // blink: `loadBoard` sets the board to null and restores it from the local cache right away,
        // so when switching boards no activity was visible. What takes time is not the board but its
        // cards, which is exactly what `isLoading` says (= `!stacksReady`). Going back to an already
        // loaded board is still instant: `stacksReady` is already true there and this branch is
        // skipped.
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
