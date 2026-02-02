package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.mohamedrejeb.compose.dnd.DragAndDropState
import com.mohamedrejeb.compose.dnd.annotation.ExperimentalDndApi
import com.mohamedrejeb.compose.dnd.drop.dropTarget

/**
 * Overlay panel that appears when dragging a card near the screen edge.
 * Shows a list of stacks (filtered by direction) to allow dropping the card
 * into a stack that's not currently visible on screen.
 *
 * @param isVisible Whether the overlay should be shown
 * @param side Which side of the screen (Left or Right)
 * @param stacks List of stacks to show (should be filtered by caller)
 * @param dndState The drag and drop state for registering drop targets
 * @param onStackSelected Callback when a stack is selected for drop
 */
@OptIn(ExperimentalDndApi::class)
@Composable
fun StackSelectorOverlay(
    isVisible: Boolean,
    side: OverlaySide,
    stacks: List<Stack>,
    dndState: DragAndDropState<Card>,
    onStackSelected: (Stack) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = isVisible && stacks.isNotEmpty(),
        enter = if (side == OverlaySide.Left) {
            slideInHorizontally { -it } + fadeIn()
        } else {
            slideInHorizontally { it } + fadeIn()
        },
        exit = if (side == OverlaySide.Left) {
            slideOutHorizontally { -it } + fadeOut()
        } else {
            slideOutHorizontally { it } + fadeOut()
        },
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier
                .width(200.dp)
                .fillMaxHeight()
                .padding(vertical = 16.dp),
            shape = RoundedCornerShape(
                topStart = if (side == OverlaySide.Right) 16.dp else 0.dp,
                bottomStart = if (side == OverlaySide.Right) 16.dp else 0.dp,
                topEnd = if (side == OverlaySide.Left) 16.dp else 0.dp,
                bottomEnd = if (side == OverlaySide.Left) 16.dp else 0.dp
            ),
            shadowElevation = 8.dp,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (side == OverlaySide.Left) {
                            Icons.AutoMirrored.Outlined.KeyboardArrowLeft
                        } else {
                            Icons.AutoMirrored.Outlined.KeyboardArrowRight
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Move to",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(bottom = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                // Stack list
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = stacks,
                        key = { it.id }
                    ) { stack ->
                        StackDropItem(
                            stack = stack,
                            dndState = dndState,
                            onDrop = { onStackSelected(stack) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalDndApi::class)
@Composable
private fun StackDropItem(
    stack: Stack,
    dndState: DragAndDropState<Card>,
    onDrop: () -> Unit
) {
    var isHovered by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .dropTarget(
                key = "overlay_stack_${stack.id}",
                state = dndState,
                dropAnimationEnabled = false,
                onDragEnter = { isHovered = true },
                onDragExit = { isHovered = false },
                onDrop = {
                    isHovered = false
                    onDrop()
                }
            ),
        shape = RoundedCornerShape(12.dp),
        color = if (isHovered) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        tonalElevation = if (isHovered) 4.dp else 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = stack.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (isHovered) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                Text(
                    text = "${stack.cards.size} cards",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isHovered) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            if (isHovered) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        text = "Drop",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

enum class OverlaySide {
    Left,
    Right
}
