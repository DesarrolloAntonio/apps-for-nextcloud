package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun GradientBackground(
    modifier: Modifier = Modifier,
    alphaEdges: Float = 0.26f,
    alphaCenter: Float = 0.05f
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = alphaEdges),
                        MaterialTheme.colorScheme.primary.copy(alpha = alphaCenter),
                        MaterialTheme.colorScheme.primary.copy(alpha = alphaCenter),
                        MaterialTheme.colorScheme.primary.copy(alpha = alphaEdges)
                    ),
                    startY = 0f,
                    endY = Float.POSITIVE_INFINITY
                )
            )
    )
}

@Composable
fun BottomGradientBackground(
    modifier: Modifier = Modifier,
    height: Dp = 200.dp,
    alphaBottom: Float = 0.08f,
    alphaMiddle: Float = 0.18f
) {
    // Keep for backwards compatibility but no longer needed
    Box(modifier = modifier)
}

/**
 * A subtle fade overlay that creates visual separation below TopAppBar.
 * Uses a gradient that matches the GradientBackground to blend seamlessly.
 * Does not block touch events.
 */
@Composable
fun TopFadeOverlay(
    modifier: Modifier = Modifier,
    height: Dp = 24.dp,
    startAlpha: Float = 0.20f
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = startAlpha),
                        Color.Transparent
                    )
                )
            )
    )
}
