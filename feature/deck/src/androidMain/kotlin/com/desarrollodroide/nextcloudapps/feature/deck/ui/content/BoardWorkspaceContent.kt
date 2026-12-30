package com.desarrollodroide.nextcloudapps.feature.deck.ui.content

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive.BoardActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.EmptyListsContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.NoSearchResultsContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board.BoardTabsContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.BoardUiState

/**
 * The columns of the board, or what there is instead of them.
 *
 * @param bottomPadding room at the end of the columns for the floating bar at the bottom. It goes as the list
 *   `contentPadding` and NOT as a container margin: the bar floats, so the cards have to **pass under** it. With a
 *   margin there would be a dead rectangle of background between the last card and the bar, which would look docked at
 *   the bottom.
 */
@Composable
fun BoardWorkspaceContent(state: BoardUiState, actions: BoardActions, topPadding: Dp, bottomPadding: Dp) {
    val board = state.board
    Box(modifier = Modifier.fillMaxSize().padding(top = topPadding)) {
        when {
            // What takes time is not the board, which comes from the local cache right away, but its cards: that is
            // what `isLoading` says (= `!stacksReady`). Going back to an already loaded board is instant:
            // `stacksReady` is already true and this branch is skipped.
            state.isLoading -> LoadingBoard()
            // Until the load ends, not having the board does not mean that it does not exist.
            board == null -> if (state.initialLoadComplete) BoardNotFound() else LoadingBoard()
            state.stacks.isNotEmpty() -> BoardTabsContent(board, state, actions, bottomPadding)
            state.boardSearchQuery.isNotBlank() -> NoSearchResultsContent(query = state.boardSearchQuery.trim())
            else -> EmptyListsContent(onAddStack = actions.lists.onAdd.takeIf { board.permissions.manage })
        }
    }
}

@Composable
private fun LoadingBoard() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun BoardNotFound() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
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
