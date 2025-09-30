package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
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
    onCardClick: (Card) -> Unit,
    onAddCard: (Stack) -> Unit,
    onAddStack: () -> Unit,
    onCardMoved: ((card: Card, fromStackId: Int, toStackId: Int, newIndex: Int) -> Unit)? = null,
    cardMenuActions: CardMenuActions? = null
) {
    if (stacks.isEmpty()) {
        EmptyListsContent(onAddStack = onAddStack)
        return
    }

    var selectedTabIndex by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { stacks.size })

    // Sync tab selection with pager
    LaunchedEffect(pagerState.currentPage) {
        selectedTabIndex = pagerState.currentPage
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // Spectacular Tabs
        RoundedTabs(
            stacks = stacks,
            selectedTabIndex = selectedTabIndex,
            onTabSelected = { index ->
                selectedTabIndex = index
                scope.launch {
                    pagerState.animateScrollToPage(index)
                }
            }
        )

        // Content with HorizontalPager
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
                onCardClick = onCardClick,
                onAddCard = { onAddCard(stack) },
                onCardMoved = onCardMoved,
                cardMenuActions = cardMenuActions
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoundedTabs(
    stacks: List<Stack>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(28.dp),
        //shadowElevation = 1.dp
    ) {
        Box(
            modifier = Modifier.height(IntrinsicSize.Min) // Fix: Use intrinsic height
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(2.dp),
                horizontalArrangement = Arrangement.Start
            ) {
                stacks.forEachIndexed { index, stack ->
                    SimpleTab(
                        text = stack.title,
                        count = stack.cards.size,
                        isSelected = selectedTabIndex == index,
                        onClick = { onTabSelected(index) }
                    )
                }

                // Extra padding at the end
                Spacer(modifier = Modifier.width(8.dp))
            }

            // Fade gradient on the right edge
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(30.dp)
                    .fillMaxHeight() // Now this fills only the intrinsic height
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
private fun SimpleTab(
    text: String,
    count: Int,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val backgroundColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primary
        } else {
            Color.Transparent
        },
        animationSpec = tween(200),
        label = "tab_background"
    )

    val textColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(200),
        label = "tab_text_color"
    )

    Surface(
        modifier = Modifier
            .padding(3.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
                onClick = onClick
            ),
        shape = RoundedCornerShape(24.dp),
        color = backgroundColor
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                fontSize = 14.sp,
                fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                color = textColor
            )

            if (count > 0) {
                Text(
                    text = " ($count)",
                    fontSize = 14.sp,
                    fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                    color = textColor.copy(alpha = 0.9f)
                )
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
    onCardClick: (Card) -> Unit,
    onAddCard: () -> Unit,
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
                onTabSelected = { }
            )
        }
    }
}
