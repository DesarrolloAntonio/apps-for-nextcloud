package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
    height: Dp = 400.dp,
    alphaTop: Float = 0.25f,
    alphaMiddle: Float = 0.12f
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = alphaTop),
                        MaterialTheme.colorScheme.primary.copy(alpha = alphaMiddle),
                        Color.Transparent
                    )
                )
            )
    )
}

@Composable
fun BottomGradientBackground(
    modifier: Modifier = Modifier,
    height: Dp = 200.dp,
    alphaBottom: Float = 0.25f,
    alphaMiddle: Float = 0.12f
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        MaterialTheme.colorScheme.primary.copy(alpha = alphaMiddle),
                        MaterialTheme.colorScheme.primary.copy(alpha = alphaBottom)
                    )
                )
            )
    )
}
