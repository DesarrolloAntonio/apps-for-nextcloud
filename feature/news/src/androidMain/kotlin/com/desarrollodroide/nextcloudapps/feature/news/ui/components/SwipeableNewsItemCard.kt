package com.desarrollodroide.nextcloudapps.feature.news.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImagePosition
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImageSize
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSwipeAction
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

/**
 * A wrapper around NewsItemCard that adds swipe-to-action functionality.
 * Uses custom gesture handling to avoid the infinite loop issue with SwipeToDismissBox.
 */
@Composable
fun SwipeableNewsItemCard(
    item: NewsItem,
    feedTitle: String?,
    onClick: () -> Unit,
    onStarClick: () -> Unit,
    onToggleRead: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    showThumbnails: Boolean = true,
    dimReadArticles: Boolean = false,
    imagePosition: ImagePosition = ImagePosition.RIGHT,
    imageSize: ImageSize = ImageSize.COMPACT,
    swipeLeftAction: NewsSwipeAction = NewsSwipeAction.STAR,
    swipeRightAction: NewsSwipeAction = NewsSwipeAction.MARK_READ
) {
    val density = LocalDensity.current
    val swipeThreshold = with(density) { 80.dp.toPx() }

    var offsetX by remember { mutableFloatStateOf(0f) }
    var actionTriggered by remember { mutableStateOf(false) }

    // QA-A4-03: el bloque de gestos sólo se reinicia cuando cambian las dos acciones configuradas,
    // así que se quedaba con el `item` y los callbacks de la PRIMERA composición: tras deslizar una
    // vez, el segundo deslizamiento sobre la misma tarjeta repetía la acción con el estado viejo —no
    // se podía quitar la estrella ni volver a no-leído deslizando—. Con `rememberUpdatedState` el
    // gesto lee siempre lo último sin recrear el `pointerInput` a cada recomposición.
    val itemActual by rememberUpdatedState(item)
    val alMarcarLeido by rememberUpdatedState(onToggleRead)
    val alDarEstrella by rememberUpdatedState(onStarClick)
    val alCompartir by rememberUpdatedState(onShare)

    val animatedOffsetX by animateFloatAsState(
        targetValue = offsetX,
        label = "swipe_offset"
    )

    // Determine current swipe direction and action
    val currentDirection = when {
        animatedOffsetX > 0 -> SwipeDirection.RIGHT
        animatedOffsetX < 0 -> SwipeDirection.LEFT
        else -> null
    }

    val currentAction = when (currentDirection) {
        SwipeDirection.RIGHT -> swipeRightAction
        SwipeDirection.LEFT -> swipeLeftAction
        null -> NewsSwipeAction.NONE
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        // Background with action indicator
        if (currentDirection != null && currentAction != NewsSwipeAction.NONE) {
            SwipeBackgroundCustom(
                direction = currentDirection,
                action = currentAction,
                item = item,
                progress = (animatedOffsetX.absoluteValue / swipeThreshold).coerceIn(0f, 1f)
            )
        }

        // Foreground card with swipe gesture
        Box(
            modifier = Modifier
                .offset { IntOffset(animatedOffsetX.roundToInt(), 0) }
                .pointerInput(swipeLeftAction, swipeRightAction) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            actionTriggered = false
                        },
                        onDragEnd = {
                            // Trigger action if threshold was reached
                            if (!actionTriggered && offsetX.absoluteValue >= swipeThreshold) {
                                actionTriggered = true
                                when {
                                    offsetX > 0 && swipeRightAction != NewsSwipeAction.NONE -> {
                                        executeSwipeAction(
                                            swipeRightAction, itemActual,
                                            alMarcarLeido, alDarEstrella, alCompartir
                                        )
                                    }
                                    offsetX < 0 && swipeLeftAction != NewsSwipeAction.NONE -> {
                                        executeSwipeAction(
                                            swipeLeftAction, itemActual,
                                            alMarcarLeido, alDarEstrella, alCompartir
                                        )
                                    }
                                }
                            }
                            // Reset position
                            offsetX = 0f
                        },
                        onDragCancel = {
                            offsetX = 0f
                            actionTriggered = false
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            val newOffset = offsetX + dragAmount
                            // Limit swipe based on enabled directions
                            offsetX = when {
                                newOffset > 0 && swipeRightAction == NewsSwipeAction.NONE -> 0f
                                newOffset < 0 && swipeLeftAction == NewsSwipeAction.NONE -> 0f
                                else -> newOffset.coerceIn(-swipeThreshold * 1.5f, swipeThreshold * 1.5f)
                            }
                        }
                    )
                }
        ) {
            NewsItemCard(
                item = item,
                feedTitle = feedTitle,
                onClick = onClick,
                onStarClick = onStarClick,
                isSelected = isSelected,
                showThumbnails = showThumbnails,
                dimReadArticles = dimReadArticles,
                imagePosition = imagePosition,
                imageSize = imageSize,
                onToggleRead = onToggleRead
            )
        }
    }
}

private enum class SwipeDirection {
    LEFT, RIGHT
}

private fun executeSwipeAction(
    action: NewsSwipeAction,
    item: NewsItem,
    onToggleRead: () -> Unit,
    onStarClick: () -> Unit,
    onShare: () -> Unit
) {
    when (action) {
        NewsSwipeAction.MARK_READ -> onToggleRead()
        NewsSwipeAction.STAR -> onStarClick()
        NewsSwipeAction.SHARE -> onShare()
        NewsSwipeAction.NONE -> { /* Do nothing */ }
    }
}

@Composable
private fun SwipeBackgroundCustom(
    direction: SwipeDirection,
    action: NewsSwipeAction,
    item: NewsItem,
    progress: Float
) {
    val color by animateColorAsState(
        targetValue = getActionColor(action).copy(alpha = progress.coerceIn(0.3f, 1f)),
        label = "swipe_background_color"
    )

    val alignment = when (direction) {
        SwipeDirection.RIGHT -> Alignment.CenterStart
        SwipeDirection.LEFT -> Alignment.CenterEnd
    }

    val icon = getActionIcon(action, item)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(color)
            .padding(horizontal = 20.dp),
        contentAlignment = alignment
    ) {
        icon?.let {
            Icon(
                imageVector = it,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.graphicsLayer {
                    scaleX = progress.coerceIn(0.5f, 1f)
                    scaleY = progress.coerceIn(0.5f, 1f)
                }
            )
        }
    }
}

private fun getActionColor(action: NewsSwipeAction): Color {
    return when (action) {
        NewsSwipeAction.MARK_READ -> Color(0xFF4CAF50) // Green
        NewsSwipeAction.STAR -> Color(0xFFFFB300) // Amber
        NewsSwipeAction.SHARE -> Color(0xFF2196F3) // Blue
        NewsSwipeAction.NONE -> Color.Transparent
    }
}

@Composable
private fun getActionIcon(action: NewsSwipeAction, item: NewsItem) = when (action) {
    NewsSwipeAction.MARK_READ -> if (item.unread) Icons.Outlined.MarkEmailRead else Icons.Outlined.MarkEmailUnread
    NewsSwipeAction.STAR -> if (item.starred) Icons.Outlined.StarBorder else Icons.Outlined.Star
    NewsSwipeAction.SHARE -> Icons.Filled.Share
    NewsSwipeAction.NONE -> null
}
