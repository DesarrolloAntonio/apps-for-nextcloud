package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.ripple
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card.CardMenuActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.stack.EmptyListsContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.stack.StackColumn
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import kotlinx.coroutines.launch

/**
 * Displays board content with tabs for each stack.
 * This is a pure UI component - stacks should already be filtered by the ViewModel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardTabsContent(
    board: Board,
    stacks: List<Stack>,
    authHeader: String,
    serverUrl: String,
    currentUserId: String? = null,
    isCompactMode: Boolean,
    showCardCoverImages: Boolean = true,
    isDragDropEnabled: Boolean = true,
    stacksReady: Boolean = true,
    onCardClick: (Card) -> Unit,
    onAddCard: (Stack) -> Unit,
    onAddStack: () -> Unit,
    onCardMoved: ((card: Card, fromStackId: Int, toStackId: Int, newIndex: Int) -> Unit)? = null,
    onRenameStack: (Stack) -> Unit,
    onArchiveAllCards: (Stack) -> Unit,
    onDeleteStack: (Stack) -> Unit,
    cardMenuActions: CardMenuActions? = null,
    onLoadStackImages: ((stackId: Int) -> Unit)? = null
) {
    if (stacks.isEmpty()) {
        EmptyListsContent(onAddStack = onAddStack)
        return
    }

    var selectedTabIndex by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { stacks.size })

    LaunchedEffect(pagerState.currentPage) {
        selectedTabIndex = pagerState.currentPage
    }
    
    val currentStackId = remember(pagerState.currentPage, stacks) {
        stacks.getOrNull(pagerState.currentPage)?.id
    }

    // Track if current stack needs images loaded (has cards with attachmentCount > 0 but no attachments)
    val needsImageLoading = remember(pagerState.currentPage, stacks) {
        stacks.getOrNull(pagerState.currentPage)?.cards?.any { card ->
            (card.attachmentCount ?: 0) > 0 && card.attachments.isNullOrEmpty()
        } ?: false
    }

    // Trigger image loading when stack changes OR when cards are updated with attachmentCount
    LaunchedEffect(currentStackId, needsImageLoading) {
        if (needsImageLoading) {
            currentStackId?.let { stackId ->
                onLoadStackImages?.invoke(stackId)
            }
        }
    }

    val currentStack = remember(pagerState.currentPage, stacks) {
        stacks.getOrNull(pagerState.currentPage)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            RoundedTabs(
                stacks = stacks,
                selectedTabIndex = selectedTabIndex,
                onTabSelected = { index ->
                    selectedTabIndex = index
                    scope.launch {
                        pagerState.animateScrollToPage(index)
                    }
                },
                onRenameStack = onRenameStack,
                onArchiveAllCards = onArchiveAllCards,
                onDeleteStack = onDeleteStack
            )

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) { page ->
                val stack = stacks[page]

                StackTabContent(
                    stack = stack,
                    boardId = board.id,
                    authHeader = authHeader,
                    serverUrl = serverUrl,
                    currentUserId = currentUserId,
                    isCompactMode = isCompactMode,
                    showCardCoverImages = showCardCoverImages,
                    isDragDropEnabled = isDragDropEnabled,
                    stacksReady = stacksReady,
                    onCardClick = onCardClick,
                    onAddCard = { onAddCard(stack) },
                    onAddStack = onAddStack,
                    onCardMoved = onCardMoved,
                    cardMenuActions = cardMenuActions
                )
            }
        }

        // Expandable FAB Menu - Fixed position
        var fabExpanded by remember { mutableStateOf(false) }

        currentStack?.let { stack ->
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AnimatedVisibility(
                    visible = fabExpanded,
                    enter = fadeIn(animationSpec = tween(200)) + 
                            slideInVertically(
                                animationSpec = tween(200),
                                initialOffsetY = { it / 2 }
                            ),
                    exit = fadeOut(animationSpec = tween(150)) + 
                           slideOutVertically(
                               animationSpec = tween(150),
                               targetOffsetY = { it / 2 }
                           )
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SmallFloatingActionButton(
                            onClick = {
                                fabExpanded = false
                                onAddStack()
                            },
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = "Add list"
                                )
                                Text(
                                    text = "Add List",
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        SmallFloatingActionButton(
                            onClick = {
                                fabExpanded = false
                                onAddCard(stack)
                            },
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = "Add card"
                                )
                                Text(
                                    text = "Add Card",
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                FloatingActionButton(
                    onClick = { fabExpanded = !fabExpanded },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(
                        imageVector = if (fabExpanded) Icons.Outlined.Close else Icons.Outlined.Add,
                        contentDescription = if (fabExpanded) "Close menu" else "Add"
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoundedTabs(
    stacks: List<Stack>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    onRenameStack: (Stack) -> Unit,
    onArchiveAllCards: (Stack) -> Unit,
    onDeleteStack: (Stack) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(28.dp)
    ) {
        Box(
            modifier = Modifier.height(56.dp)
        ) {
            ScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(2.dp),
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
                edgePadding = 0.dp,
                indicator = {},
                divider = {}
            ) {
                stacks.forEachIndexed { index, stack ->
                    StackTab(
                        stack = stack,
                        count = stack.cards.size,
                        isSelected = selectedTabIndex == index,
                        onClick = { onTabSelected(index) },
                        onRenameStack = { onRenameStack(stack) },
                        onArchiveAllCards = { onArchiveAllCards(stack) },
                        onDeleteStack = { onDeleteStack(stack) }
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))
            }

            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(30.dp)
                    .fillMaxHeight()
                    .background(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.surface
                            )
                        )
                    )
            )
        }
    }
}


@Composable
private fun StackTab(
    stack: Stack,
    count: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    onRenameStack: () -> Unit,
    onArchiveAllCards: () -> Unit,
    onDeleteStack: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    val backgroundColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primary
        } else {
            Color.Transparent
        },
        animationSpec = tween(
            durationMillis = 400,
            easing = FastOutSlowInEasing
        ),
        label = "tab_background"
    )

    val textColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(
            durationMillis = 400,
            easing = FastOutSlowInEasing
        ),
        label = "tab_text_color"
    )

    Surface(
        modifier = Modifier
            .padding(3.dp)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(30.dp))
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow
                )
            ),
        shape = RoundedCornerShape(24.dp),
        color = backgroundColor
    ) {
        Row(
            modifier = Modifier
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true),
                    onClick = onClick
                )
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stack.title,
                fontSize = 14.sp,
                fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 150.dp)
            )

            if (count > 0) {
                Text(
                    text = " ($count)",
                    fontSize = 14.sp,
                    fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                    color = textColor.copy(alpha = 0.9f)
                )
            }

            AnimatedVisibility(
                visible = isSelected,
                enter = fadeIn() + expandHorizontally(),
                exit = fadeOut() + shrinkHorizontally()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(modifier = Modifier.width(8.dp))
                    
                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = "Stack options",
                                tint = textColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            Text(
                                text = stack.title,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Rename") },
                                onClick = {
                                    showMenu = false
                                    onRenameStack()
                                },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Edit, contentDescription = null)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Archive all cards") },
                                onClick = {
                                    showMenu = false
                                    onArchiveAllCards()
                                },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Archive, contentDescription = null)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete list") },
                                onClick = {
                                    showMenu = false
                                    onDeleteStack()
                                },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Delete, contentDescription = null)
                                },
                                colors = MenuDefaults.itemColors(
                                    textColor = MaterialTheme.colorScheme.error,
                                    leadingIconColor = MaterialTheme.colorScheme.error
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StackTabContent(
    stack: Stack,
    boardId: Int,
    authHeader: String,
    serverUrl: String,
    currentUserId: String? = null,
    isCompactMode: Boolean,
    showCardCoverImages: Boolean,
    isDragDropEnabled: Boolean,
    stacksReady: Boolean,
    onCardClick: (Card) -> Unit,
    onAddCard: () -> Unit,
    onAddStack: () -> Unit,
    onCardMoved: ((card: Card, fromStackId: Int, toStackId: Int, newIndex: Int) -> Unit)?,
    cardMenuActions: CardMenuActions?
) {
    StackColumn(
        stack = stack,
        authHeader = authHeader,
        serverUrl = serverUrl,
        currentUserId = currentUserId,
        boardId = boardId,
        isCompactMode = isCompactMode,
        showCardCoverImages = showCardCoverImages,
        isDragDropEnabled = isDragDropEnabled,
        stacksReady = stacksReady,
        onCardClick = onCardClick,
        onAddCard = onAddCard,
        onCardMoved = onCardMoved,
        cardMenuActions = cardMenuActions
    )
}

@Preview
@Composable
private fun RoundedTabsPreview() {
    MaterialTheme {
        val sampleStacks = listOf(
            DeckPreviewData.sampleStack,
            DeckPreviewData.sampleStackEmpty,
            DeckPreviewData.sampleStackDone,
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(vertical = 16.dp)
        ) {
            RoundedTabs(
                stacks = sampleStacks,
                selectedTabIndex = 0,
                onTabSelected = { },
                onRenameStack = { },
                onArchiveAllCards = { },
                onDeleteStack = { }
            )
        }
    }
}
