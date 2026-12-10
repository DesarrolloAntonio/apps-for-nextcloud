package com.desarrollodroide.nextcloudapps.feature.deck.ui.content

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import com.desarrollodroide.nextcloudapps.feature.ui.components.FocusSink
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board.BoardCard
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board.BoardMenuAction
import androidx.compose.ui.text.style.TextAlign
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board.EmptyBoardsContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.ErrorContent
import com.desarrollodroide.nextcloudapps.model.deck.Board

/**
 * Reusable content for displaying a list of boards.
 * This composable contains the LazyColumn, pull-to-refresh, empty state, and loading state.
 * It can be used in both the full BoardListScreen and the adaptive layout's list pane.
 *
 * @param boards List of boards to display
 * @param searchQuery Current search query for filtering
 * @param isLoading Whether boards are being loaded
 * @param isRefreshing Whether a pull-to-refresh is in progress
 * @param error Error message, if any
 * @param showArchived Whether archived boards section is expanded
 * @param boardsWithPendingSync Set of board IDs that have pending sync operations
 * @param selectedBoardId Currently selected board ID (for highlighting in adaptive layout)
 * @param isUpcomingSelected Whether the Upcoming Cards card is selected (for highlighting in adaptive layout)
 * @param listState LazyListState for scroll position preservation
 * @param onBoardClick Callback when a board is clicked
 * @param onBoardMenuAction Callback when a menu action is performed on a board
 * @param onUpcomingCardsClick Callback when upcoming cards card is clicked
 * @param onToggleShowArchived Callback to toggle archived boards visibility
 * @param onRefresh Callback for pull-to-refresh
 * @param onAddBoardClick Callback when add board action is triggered
 * @param onRetry Callback to retry loading boards
 * @param onErrorShown Callback when error has been shown
 * @param onScrollDirectionChanged Callback when scroll direction changes (for FAB visibility)
 * @param bottomPadding Bottom padding for the content (useful for tablets where no extra padding is needed)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardListContent(
    boards: List<Board>,
    searchQuery: String,
    onSearchQueryChange: ((String) -> Unit)? = null,
    isLoading: Boolean,
    isRefreshing: Boolean,
    error: String?,
    showArchived: Boolean,
    boardsWithPendingSync: Set<Int>,
    selectedBoardId: Int? = null,
    isUpcomingSelected: Boolean = false,
    listState: LazyListState = rememberLazyListState(),
    topPadding: androidx.compose.ui.unit.Dp = 0.dp,
    bottomPadding: androidx.compose.ui.unit.Dp = 16.dp,
    onBoardClick: (Int) -> Unit,
    onBoardMenuAction: (Board, BoardMenuAction) -> Unit,
    onUpcomingCardsClick: () -> Unit,
    onToggleShowArchived: () -> Unit,
    onRefresh: () -> Unit,
    onAddBoardClick: () -> Unit,
    onRetry: () -> Unit,
    onErrorShown: () -> Unit,
    onScrollDirectionChanged: ((Boolean) -> Unit)? = null,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
) {
    // Track scroll direction for FAB visibility
    var previousScrollOffset by remember { mutableIntStateOf(0) }

    // Filter boards based on search query
    val filteredBoards = if (searchQuery.isBlank()) {
        boards
    } else {
        boards.filter { board ->
            board.title.contains(searchQuery, ignoreCase = true)
        }
    }

    val activeBoards = filteredBoards.filter { !it.archived }
    val archivedBoards = filteredBoards.filter { it.archived }
    val archChevron by animateFloatAsState(
        targetValue = if (showArchived) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
        label = "archChevron"
    )

    // Show error as snackbar if we have boards
    LaunchedEffect(error, filteredBoards) {
        if (error != null && filteredBoards.isNotEmpty()) {
            snackbarHostState.showSnackbar(error)
            onErrorShown()
        }
    }

    // Track scroll direction
    LaunchedEffect(listState.firstVisibleItemScrollOffset) {
        val currentOffset = listState.firstVisibleItemScrollOffset

        if (kotlin.math.abs(currentOffset - previousScrollOffset) > 10) {
            val isScrollingUp = currentOffset < previousScrollOffset ||
                     listState.firstVisibleItemIndex == 0
            onScrollDirectionChanged?.invoke(isScrollingUp)
            previousScrollOffset = currentOffset
        }
    }

    when {
        error != null && filteredBoards.isEmpty() -> {
            ErrorContent(
                error = error,
                onRetry = onRetry
            )
        }
        filteredBoards.isEmpty() && isLoading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Buscar algo que no está NO es «no tienes tableros».
        //
        // La barra de búsqueda vivía dentro del `LazyColumn` de la rama de abajo, así que en cuanto
        // el filtro se quedaba a cero desaparecía **con la lista**: te quedabas con «No boards yet
        // — Create your first board» en una cuenta con 20 tableros y **sin forma de borrar el
        // término** (medido en el emulador el 2026-09-03). Aquí la barra se pinta aparte, para que
        // siempre se pueda deshacer la búsqueda.
        filteredBoards.isEmpty() && searchQuery.isNotBlank() -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(modifier = Modifier.height(topPadding + 16.dp))
                if (onSearchQueryChange != null) {
                    BoardListSearchBar(
                        searchQuery = searchQuery,
                        onSearchQueryChange = onSearchQueryChange,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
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
                        text = "No boards match \"$searchQuery\"",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Try a different search term.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    TextButton(onClick = { onSearchQueryChange?.invoke("") }) {
                        Text("Clear search")
                    }
                }
            }
        }

        filteredBoards.isEmpty() -> {
            EmptyBoardsContent(
                onCreateBoard = onAddBoardClick
            )
        }

        else -> {
            val pullToRefreshState = rememberPullToRefreshState()

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                state = pullToRefreshState,
                modifier = Modifier.fillMaxSize(),
                // Push the spinner below the (blurred) top bar so it isn't
                // hidden/blurred behind it while pulling.
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = pullToRefreshState,
                        isRefreshing = isRefreshing,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = topPadding)
                    )
                }
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = topPadding + 16.dp,
                        bottom = bottomPadding
                    )
                ) {
                    // Search bar — lives inside the LazyColumn so it scrolls
                    // with the rest of the content (matches the News pane).
                    if (onSearchQueryChange != null) {
                        item {
                            BoardListSearchBar(
                                searchQuery = searchQuery,
                                onSearchQueryChange = onSearchQueryChange,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                            )
                        }
                    }

                    // Banner de Upcoming: la entrada más destacada de la pantalla, en `primary`.
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 14.dp)
                                .clip(RoundedCornerShape(28.dp))
                                .background(MaterialTheme.colorScheme.primary)
                                .then(
                                    if (isUpcomingSelected) {
                                        Modifier.border(
                                            width = 3.dp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            shape = RoundedCornerShape(28.dp)
                                        )
                                    } else Modifier
                                )
                                .testTag("deck_upcoming_entry")
                                .clickable { onUpcomingCardsClick() }
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Upcoming cards",
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.2).sp
                                )
                                Text(
                                    text = "View all upcoming cards",
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.86f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    // Active boards — connected list group: outer corners
                    // round at the top of the first card and the bottom of
                    // the last; inner edges stay tight so the boards read
                    // as one cohesive block instead of separate cards.
                    itemsIndexed(
                        items = activeBoards,
                        key = { _, b -> b.id }
                    ) { index, board ->
                        // El lienzo separa las filas en vez de encadenarlas: cada tablero es su
                        // propia pastilla, porque ahora cada una lleva SU color y encadenarlas
                        // hacía una tira de colores sin junta.
                        Column(
                            modifier = Modifier.padding(bottom = 6.dp)
                        ) {
                            BoardCard(
                                board = board,
                                onClick = { onBoardClick(board.id) },
                                onMenuClick = { action ->
                                    onBoardMenuAction(board, action)
                                },
                                hasPendingSync = boardsWithPendingSync.contains(board.id),
                                isSelected = selectedBoardId == board.id
                            )
                        }
                    }

                    // Sección de archivados: sólo existe si hay alguno, y va plegada.
                    if (archivedBoards.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 16.dp, bottom = 4.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        if (showArchived) {
                                            MaterialTheme.colorScheme.surfaceContainer
                                        } else {
                                            Color.Transparent
                                        }
                                    )
                                    .clickable { onToggleShowArchived() }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Inventory2,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "Archived (${archivedBoards.size})",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontSize = 16.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Outlined.ExpandMore,
                                    contentDescription = if (showArchived) "Collapse" else "Expand",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .rotate(archChevron)
                                )
                            }
                        }

                        // Show archived boards if expanded
                        items(
                            items = archivedBoards,
                            key = { it.id }
                        ) { board ->
                            AnimatedVisibility(
                                visible = showArchived,
                                enter = fadeIn() + slideInVertically(
                                    initialOffsetY = { -it / 4 }
                                ),
                                exit = fadeOut() + slideOutVertically(
                                    targetOffsetY = { -it / 4 }
                                ),
                                modifier = Modifier.padding(bottom = 6.dp)
                            ) {
                                BoardCard(
                                    board = board,
                                    onClick = { onBoardClick(board.id) },
                                    onMenuClick = { action ->
                                        onBoardMenuAction(board, action)
                                    },
                                    isArchived = true,
                                    hasPendingSync = boardsWithPendingSync.contains(board.id),
                                    isSelected = selectedBoardId == board.id
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Inline search bar for the boards list. Mirrors the one in News Feeds:
 * pill shape, `surfaceContainer` background, no underline indicator.
 * Lives inside the LazyColumn so it scrolls with the rest of the content.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BoardListSearchBar(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    // AND-749: sin esto, este campo se lleva el foco al entrar en el pane y abre el teclado solo.
    FocusSink()
    TextField(
        value = searchQuery,
        onValueChange = onSearchQueryChange,
        modifier = modifier,
        placeholder = {
            Text(
                text = "Search boards...",
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            )
        },
        leadingIcon = {
            Icon(
                Icons.Outlined.Search,
                contentDescription = "Search",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            )
        },
        trailingIcon = {
            if (searchQuery.isNotEmpty()) {
                IconButton(onClick = {
                    onSearchQueryChange("")
                    focusManager.clearFocus()
                }) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = "Clear search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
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
