package com.desarrollodroide.nextcloudapps.feature.home.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.home.model.NextcloudApp

/**
 * App tile in the launcher grid. Material 3 Expressive flavour:
 *  - Each available app gets its own colour token pair (container/onContainer)
 *    so the grid reads as a small palette rather than a flat list.
 *  - Asymmetric rounded shape — alternates per app to break the "everything
 *    is a square" rhythm without going chaotic.
 *  - Icon "hero": 24dp inside its own tinted disk on top of the card.
 *  - Bold title in `titleLarge`, dimmer description below.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppCard(
    app: NextcloudApp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = app.palette()
    Card(
        onClick = onClick,
        modifier = modifier
            .height(140.dp)
            .testTag(app.testTag),
        shape = app.expressiveShape(),
        colors = CardDefaults.cardColors(
            containerColor = palette.container,
            contentColor = palette.onContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Hero icon — sits in a small tinted disk on top of the card so the
            // colour doesn't compete with the text below it.
            Surface(
                modifier = Modifier.size(44.dp),
                color = palette.iconBackground,
                shape = RoundedCornerShape(14.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (app.isAvailable) app.selectedIcon else app.icon,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = palette.onContainer
                    )
                }
            }

            Column {
                Text(
                    text = app.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = app.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.onContainer.copy(alpha = 0.70f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Bag of theme-aware colours for one app tile. */
internal data class AppPalette(
    val container: Color,
    val onContainer: Color,
    val iconBackground: Color
)

@Composable
@ReadOnlyComposable
internal fun NextcloudApp.palette(): AppPalette {
    val cs = MaterialTheme.colorScheme
    return when (this) {
        NextcloudApp.DECK -> AppPalette(
            container = cs.primaryContainer,
            onContainer = cs.onPrimaryContainer,
            iconBackground = cs.primary.copy(alpha = 0.18f)
        )
        NextcloudApp.BOOKMARKS -> AppPalette(
            container = cs.secondaryContainer,
            onContainer = cs.onSecondaryContainer,
            iconBackground = cs.secondary.copy(alpha = 0.18f)
        )
        NextcloudApp.NEWS -> AppPalette(
            container = cs.tertiaryContainer,
            onContainer = cs.onTertiaryContainer,
            iconBackground = cs.tertiary.copy(alpha = 0.18f)
        )
        NextcloudApp.NOTES -> AppPalette(
            container = cs.surfaceContainerHighest,
            onContainer = cs.onSurface,
            iconBackground = cs.primary.copy(alpha = 0.14f)
        )
        // Coming-soon / non-available apps: muted neutral.
        else -> AppPalette(
            container = cs.surfaceContainer,
            onContainer = cs.onSurfaceVariant,
            iconBackground = cs.onSurfaceVariant.copy(alpha = 0.10f)
        )
    }
}

/**
 * Asymmetric rounded shape — each available app gets a slightly different
 * corner pattern so the grid has visual rhythm without chaos. Falls back to
 * a uniform 24dp square for anything else.
 */
@Composable
@ReadOnlyComposable
internal fun NextcloudApp.expressiveShape(): Shape = when (this) {
    NextcloudApp.DECK -> RoundedCornerShape(
        topStart = CornerSize(28.dp),
        topEnd = CornerSize(20.dp),
        bottomEnd = CornerSize(28.dp),
        bottomStart = CornerSize(20.dp)
    )
    NextcloudApp.BOOKMARKS -> RoundedCornerShape(
        topStart = CornerSize(20.dp),
        topEnd = CornerSize(28.dp),
        bottomEnd = CornerSize(20.dp),
        bottomStart = CornerSize(28.dp)
    )
    NextcloudApp.NEWS -> RoundedCornerShape(
        topStart = CornerSize(28.dp),
        topEnd = CornerSize(28.dp),
        bottomEnd = CornerSize(20.dp),
        bottomStart = CornerSize(20.dp)
    )
    NextcloudApp.NOTES -> RoundedCornerShape(
        topStart = CornerSize(20.dp),
        topEnd = CornerSize(20.dp),
        bottomEnd = CornerSize(28.dp),
        bottomStart = CornerSize(28.dp)
    )
    else -> RoundedCornerShape(24.dp)
}
