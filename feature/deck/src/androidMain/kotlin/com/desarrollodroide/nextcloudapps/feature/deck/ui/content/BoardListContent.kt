package com.desarrollodroide.nextcloudapps.feature.deck.ui.content

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive.BoardListActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive.DeckDetail
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.EmptyBoardsContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board.BoardCard
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board.BoardMenuAction
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.DeckUiState
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.activeBoards
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.archivedBoards
import com.desarrollodroide.nextcloudapps.feature.ui.components.ErrorContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.PullToRefresh
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * The boards, or what there is instead of them.
 *
 * @param boardsToUpload the ids of the ones with changes that the server does not have.
 * @param open what is beside the list, to mark it.
 */
@Composable
fun BoardListContent(
    state: DeckUiState,
    actions: BoardListActions,
    boardsToUpload: Set<Int>,
    open: DeckDetail?,
    onCreateBoard: () -> Unit,
    onMenuAction: (Board, BoardMenuAction) -> Unit,
    topPadding: Dp,
    bottomPadding: Dp
) {
    val listState = rememberLazyListState()
    val error = state.error
    val hasNothingToShow = state.activeBoards.isEmpty() && state.archivedBoards.isEmpty()
    when {
        error != null && state.boards.isEmpty() -> ErrorContent(error.asString(), onRetry = actions.onRefresh)
        hasNothingToShow && state.isLoading -> LoadingBoards()
        // Searching for something that is not there is NOT "you have no boards".
        hasNothingToShow && state.searchQuery.isNotBlank() ->
            NoBoardsFound(state.searchQuery, actions.onQueryChange, modifier = Modifier.padding(top = topPadding))
        hasNothingToShow -> EmptyBoardsContent(onCreateBoard = onCreateBoard)
        else -> PullToRefresh(
            isRefreshing = state.isRefreshing,
            onRefresh = actions.onRefresh,
            room = PaddingValues(top = topPadding)
        ) {
            BoardList(
                state = state,
                actions = actions,
                boardsToUpload = boardsToUpload,
                open = open,
                onMenuAction = onMenuAction,
                listState = listState,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = topPadding + 16.dp,
                    bottom = bottomPadding
                )
            )
        }
    }
}

@Composable
private fun LoadingBoards() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
    }
}

/**
 * The search bar is drawn here too, because the other one is an item of the list, which is not there: without it there
 * would be no way to clear the term.
 */
@Composable
private fun NoBoardsFound(query: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        BoardSearchField(query, onQueryChange, modifier = Modifier.padding(top = 16.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.SearchOff,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.deck_no_boards_match, query),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.deck_try_a_different_search_term),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            TextButton(onClick = { onQueryChange("") }) { Text(stringResource(UiR.string.common_clear_search)) }
        }
    }
}

@Composable
private fun BoardList(
    state: DeckUiState,
    actions: BoardListActions,
    boardsToUpload: Set<Int>,
    open: DeckDetail?,
    onMenuAction: (Board, BoardMenuAction) -> Unit,
    listState: LazyListState,
    contentPadding: PaddingValues
) {
    val archived = state.archivedBoards
    val row: @Composable (Board) -> Unit = { board ->
        BoardCard(
            board = board,
            onClick = { actions.onBoardClick(board.id) },
            onMenuClick = { action -> onMenuAction(board, action) },
            isArchived = board.archived,
            hasPendingSync = board.id in boardsToUpload,
            isSelected = open == DeckDetail.Board(board.id)
        )
    }

    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = contentPadding) {
        // Inside the list, so it scrolls with the rest of the content (matches the News pane).
        item {
            BoardSearchField(state.searchQuery, actions.onQueryChange, modifier = Modifier.padding(bottom = 8.dp))
        }
        item { UpcomingBanner(isSelected = open == DeckDetail.Upcoming, onClick = actions.onUpcomingClick) }

        // Each one is its own pill and not part of a connected group: every row carries
        // ITS color, and chained they would make a seamless strip of colors.
        items(items = state.activeBoards, key = { it.id }) { board ->
            Box(modifier = Modifier.padding(bottom = 6.dp)) { row(board) }
        }

        // The archived ones are only there if there is any, and they start collapsed.
        if (archived.isNotEmpty()) {
            item { ArchivedHeader(archived.size, isOpen = state.showArchived, onClick = actions.onToggleArchived) }
            items(items = archived, key = { it.id }) { board ->
                AnimatedVisibility(
                    visible = state.showArchived,
                    enter = fadeIn() + slideInVertically(initialOffsetY = { -it / 4 }),
                    exit = fadeOut() + slideOutVertically(targetOffsetY = { -it / 4 }),
                    modifier = Modifier.padding(bottom = 6.dp)
                ) { row(board) }
            }
        }
    }
}

/** The most prominent entry of the screen, in `primary`. */
@Composable
private fun UpcomingBanner(isSelected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.primary)
            .then(if (isSelected) Modifier.border(width = 3.dp, color = onPrimary, shape = shape) else Modifier)
            .testTag("deck_upcoming_entry")
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.Schedule,
            contentDescription = null,
            tint = onPrimary,
            modifier = Modifier.size(26.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.deck_upcoming_cards),
                color = onPrimary,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp
            )
            Text(
                text = stringResource(R.string.deck_view_all_upcoming_cards),
                color = onPrimary.copy(alpha = 0.86f),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = onPrimary,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun ArchivedHeader(count: Int, isOpen: Boolean, onClick: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val chevronRotation by animateFloatAsState(
        targetValue = if (isOpen) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
        label = "archChevron"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 4.dp)
            .clip(RoundedCornerShape(50))
            .background(if (isOpen) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.Inventory2,
            contentDescription = null,
            tint = muted,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.deck_archived, count),
            color = muted,
            style = MaterialTheme.typography.titleMedium,
            fontSize = 16.sp,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.Outlined.ExpandMore,
            contentDescription = stringResource(if (isOpen) UiR.string.common_collapse else UiR.string.common_expand),
            tint = muted,
            modifier = Modifier
                .size(22.dp)
                .rotate(chevronRotation)
        )
    }
}

/** An `AppSearchField` that puts the keyboard away when it is cleared. */
@Composable
private fun BoardSearchField(query: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val focusManager = LocalFocusManager.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(text = stringResource(R.string.deck_search_boards), color = muted.copy(alpha = 0.6f)) },
        leadingIcon = {
            Icon(
                Icons.Outlined.Search,
                contentDescription = stringResource(UiR.string.common_search),
                tint = muted.copy(alpha = 0.6f)
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = {
                        onQueryChange("")
                        focusManager.clearFocus()
                    }
                ) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = stringResource(UiR.string.common_clear_search),
                        tint = muted
                    )
                }
            }
        },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            cursorColor = MaterialTheme.colorScheme.primary
        ),
        shape = RoundedCornerShape(28.dp),
        singleLine = true
    )
}
