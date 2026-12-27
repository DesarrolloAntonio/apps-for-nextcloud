package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.ViewKanban
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.MorphingShape
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * Expressive shapes shared among the boards, and the one each morphs into on press.
 *
 * It is chosen from the `id`, which is stable, so a board keeps ITS shape across sessions and devices. Boards created
 * offline have a negative id (`Board.createLocal`), so the remainder is taken as a positive number; `absoluteValue`
 * would fail with `Int.MIN_VALUE`.
 */
private val BOARD_SHAPES = listOf(
    ExpressiveShape.Clover to ExpressiveShape.Squircle,
    ExpressiveShape.Cookie to ExpressiveShape.Circle,
    ExpressiveShape.Flower to ExpressiveShape.Clover,
    ExpressiveShape.Burst to ExpressiveShape.Flower,
    ExpressiveShape.Sunny to ExpressiveShape.Burst,
    ExpressiveShape.Pentagon to ExpressiveShape.Circle,
    ExpressiveShape.Diamond to ExpressiveShape.Squircle,
    ExpressiveShape.Squircle to ExpressiveShape.Cookie,
)

private fun shapesFor(boardId: Int): Pair<ExpressiveShape, ExpressiveShape> =
    BOARD_SHAPES[((boardId % BOARD_SHAPES.size) + BOARD_SHAPES.size) % BOARD_SHAPES.size]

/**
 * Board row.
 *
 * The board color **fills** an expressive shape, which makes the list recognizable at a glance. On press the shape
 * morphs into its pair and the row radius grows from 28 to 48dp.
 */
@Composable
fun BoardCard(
    board: Board,
    onClick: () -> Unit,
    onMenuClick: ((BoardMenuAction) -> Unit)? = null,
    isArchived: Boolean = false,
    hasPendingSync: Boolean = false,
    isSelected: Boolean = false,
) {
    var showMenu by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val (restShape, pressShape) = remember(board.id) { shapesFor(board.id) }
    val boardColor = ColorUtils.parseColorString(board.color)

    val bounce = spring<Float>(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow)
    val morph by animateFloatAsState(if (pressed) 1f else 0f, bounce, label = "boardMorph")
    val radius by animateDpAsState(
        targetValue = if (pressed) 48.dp else 28.dp,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow),
        label = "boardRadius",
    )
    val rowBackground by animateColorAsState(
        targetValue = when {
            isSelected -> MaterialTheme.colorScheme.primaryContainer
            pressed -> MaterialTheme.colorScheme.surfaceContainerHighest
            // One step above `surfaceContainerLow`, which in the light palette is almost the background color: the
            // rows would disappear.
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        label = "boardRowBackground",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(radius))
            .background(rowBackground)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(MorphingShape(restShape, pressShape, morph))
                // Archived does not change shape or color, it just fades: it is still the same board and
                // must be recognizable when restored.
                .background(if (isArchived) boardColor.copy(alpha = 0.45f) else boardColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.ViewKanban,
                contentDescription = null,
                modifier = Modifier.size(26.dp),
                tint = ColorUtils.contentColorOn(boardColor).copy(alpha = if (isArchived) 0.7f else 1f),
            )
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = board.title,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isArchived) 0.7f else 1f),
                // A board title is the content: it wraps to two lines and is not cut.
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                modifier = Modifier.padding(top = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Group,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = pluralStringResource(R.plurals.deck_members, board.users.size, board.users.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (hasPendingSync) {
                    Spacer(modifier = Modifier.width(8.dp))
                    PendingMark()
                }
            }
        }

        if (onMenuClick != null) {
            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = stringResource(R.string.deck_board_menu),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                BoardDropdownMenu(
                    expanded = showMenu,
                    onDismiss = { showMenu = false },
                    onMenuAction = onMenuClick,
                    isArchived = isArchived,
                )
            }
        }
    }
}

/** No count: the app only knows WHETHER there are pending changes, not how many. */
@Composable
private fun PendingMark() {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.CloudOff,
            contentDescription = stringResource(UiR.string.common_not_synchronized),
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.onTertiaryContainer,
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = stringResource(UiR.string.common_pending),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
    }
}

@ThemePreviews
@Composable
private fun BoardCardPreview() {
    AppTheme {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BoardCard(DeckPreviewData.sampleBoard, onClick = {}, onMenuClick = {})
            BoardCard(DeckPreviewData.sampleBoard, onClick = {}, onMenuClick = {}, isSelected = true)
            BoardCard(DeckPreviewData.sampleBoard, onClick = {}, onMenuClick = {}, hasPendingSync = true)
            BoardCard(DeckPreviewData.sampleBoardArchived, onClick = {}, onMenuClick = {}, isArchived = true)
        }
    }
}
