package com.desarrollodroide.nextcloudapps.feature.notes.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.notes.Note
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

/**
 * A wrapper around NoteCard that adds swipe-to-action functionality.
 * Swipe right = toggle favorite, swipe left = delete.
 * Same pattern as SwipeableNewsItemCard.
 */
@Composable
fun SwipeableNoteCard(
    note: Note,
    hasConflict: Boolean = false,
    hasPendingSync: Boolean = false,
    onClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onCategoryClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val swipeThreshold = with(density) { 80.dp.toPx() }

    var offsetX by remember { mutableFloatStateOf(0f) }
    var actionTriggered by remember { mutableStateOf(false) }

    val animatedOffsetX by animateFloatAsState(
        targetValue = offsetX,
        label = "swipe_offset"
    )

    // The gesture outlives the recompositions: it has to act on the note as it is now.
    val currentNote by rememberUpdatedState(note)
    val currentOnFavorite by rememberUpdatedState(onFavoriteClick)
    val currentOnDelete by rememberUpdatedState(onDeleteClick)

    val currentDirection = when {
        animatedOffsetX > 0 -> SwipeDirection.RIGHT
        animatedOffsetX < 0 -> SwipeDirection.LEFT
        else -> null
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        // Background with action indicator
        if (currentDirection != null) {
            SwipeBackground(
                direction = currentDirection,
                note = note,
                progress = (animatedOffsetX.absoluteValue / swipeThreshold).coerceIn(0f, 1f)
            )
        }

        // Foreground card with swipe gesture
        Box(
            modifier = Modifier
                .offset { IntOffset(animatedOffsetX.roundToInt(), 0) }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            actionTriggered = false
                        },
                        onDragEnd = {
                            if (!actionTriggered && offsetX.absoluteValue >= swipeThreshold) {
                                actionTriggered = true
                                when {
                                    offsetX > 0 -> currentOnFavorite()
                                    offsetX < 0 -> currentOnDelete()
                                }
                            }
                            offsetX = 0f
                        },
                        onDragCancel = {
                            offsetX = 0f
                            actionTriggered = false
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            // On a read-only note it does not drag to the
                            // left: showing the trash to then delete nothing is worse than
                            // not offering it.
                            val minOffset = if (currentNote.readonly) 0f else -swipeThreshold * 1.5f
                            offsetX = (offsetX + dragAmount)
                                .coerceIn(minOffset, swipeThreshold * 1.5f)
                        }
                    )
                }
        ) {
            NoteCard(
                note = note,
                hasConflict = hasConflict,
                hasPendingSync = hasPendingSync,
                onClick = onClick,
                onFavoriteClick = onFavoriteClick,
                onEditClick = onEditClick,
                onDeleteClick = onDeleteClick,
                onCategoryClick = onCategoryClick
            )
        }
    }
}

private enum class SwipeDirection {
    LEFT, RIGHT
}

@Composable
private fun SwipeBackground(
    direction: SwipeDirection,
    note: Note,
    progress: Float
) {
    val color by animateColorAsState(
        targetValue = when (direction) {
            SwipeDirection.RIGHT -> Color(0xFFFFB300) // Amber for favorite
            SwipeDirection.LEFT -> Color(0xFFE53935)   // Red for delete
        }.copy(alpha = progress.coerceIn(0.3f, 1f)),
        label = "swipe_bg_color"
    )

    val alignment = when (direction) {
        SwipeDirection.RIGHT -> Alignment.CenterStart
        SwipeDirection.LEFT -> Alignment.CenterEnd
    }

    val icon: ImageVector = when (direction) {
        SwipeDirection.RIGHT -> if (note.favorite) Icons.Outlined.StarBorder else Icons.Outlined.Star
        SwipeDirection.LEFT -> Icons.Filled.Delete
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(color)
            .padding(horizontal = 20.dp),
        contentAlignment = alignment
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.graphicsLayer {
                scaleX = progress.coerceIn(0.5f, 1f)
                scaleY = progress.coerceIn(0.5f, 1f)
            }
        )
    }
}

@ThemePreviews
@Composable
private fun SwipeableNoteCardPreview() = AppTheme {
    Box(modifier = Modifier.padding(16.dp)) {
        SwipeableNoteCard(
            note = Note(
                id = 1,
                title = "Swipe Me",
                content = "Try the swipe gesture to the right or left.",
                category = "Tutorial",
                favorite = false,
                modified = 1_756_000_000L
            ),
            onClick = {},
            onFavoriteClick = {},
            onEditClick = {},
            onDeleteClick = {},
            onCategoryClick = {}
        )
    }
}
