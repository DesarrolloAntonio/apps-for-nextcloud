package com.desarrollodroide.nextcloudapps.feature.home.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.ui.components.AccentColors
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.MorphingShape

/**
 * Tile of the Home grid, in the style of Material 3 Expressive.
 *
 * There is no container: the colour lives in the icon shape and the text sits loose on the
 * background. What defines it is that **the shape changes on press** ([restShape] → [pressShape])
 * besides shrinking; that is the whole touch response, so the tile deliberately has no ripple.
 */
@Composable
fun AppTile(
    label: String,
    description: String,
    icon: ImageVector,
    accent: AccentColors,
    restShape: ExpressiveShape,
    pressShape: ExpressiveShape,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    badgeCount: Int? = null,
    /** What [badgeCount] means when read aloud ("3 pending cards"); the bare number says nothing. */
    badgeContentDescription: String? = null,
    badgeLabel: String? = null,
    dimmed: Boolean = false,
    iconContainerSize: Dp = 80.dp,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    // Springy bounce: the equivalent of the design's cubic-bezier(.34,1.56,.36,1), which
    // overshoots and comes back. A linear `tween` kills the whole gesture.
    val morph by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow),
        label = "tileMorph",
    )
    val shrink by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow),
        label = "tileScale",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                }
            )
            .alpha(if (dimmed) 0.72f else 1f)
            .semantics(mergeDescendants = true) {
                badgeContentDescription?.let { stateDescription = it }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top,
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                modifier = Modifier
                    .size(iconContainerSize)
                    .scale(shrink)
                    .clip(MorphingShape(restShape, pressShape, morph))
                    .background(accent.container),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(iconContainerSize * 0.46f),
                    tint = accent.onContainer,
                )
            }

            // The counter and "SOON" share the spot and the border: a border in the background colour
            // is what makes them read as cut out of the shape instead of stuck on top.
            when {
                badgeCount != null -> TileBadge(
                    text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                    container = MaterialTheme.colorScheme.error,
                    content = MaterialTheme.colorScheme.onError,
                    scale = shrink,
                    modifier = Modifier.offset(x = 2.dp, y = (-2).dp),
                )

                badgeLabel != null -> TileBadge(
                    text = badgeLabel,
                    container = MaterialTheme.colorScheme.tertiaryContainer,
                    content = MaterialTheme.colorScheme.onTertiaryContainer,
                    scale = shrink,
                    modifier = Modifier.offset(x = 10.dp, y = (-4).dp),
                )
            }
        }

        Text(
            text = label,
            modifier = Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = description,
            modifier = Modifier.padding(top = 3.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TileBadge(
    text: String,
    container: androidx.compose.ui.graphics.Color,
    content: androidx.compose.ui.graphics.Color,
    scale: Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .scale(scale)
            .defaultMinSize(minWidth = 22.dp)
            .height(22.dp)
            .clip(CircleShape)
            .background(container)
            .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
            .padding(horizontal = 7.dp)
            // The badge count is already announced by the tile's contentDescription; reading it again
            // on its own ("3") says nothing.
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = content,
            maxLines = 1,
        )
    }
}
