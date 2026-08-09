package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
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

// `TopFadeOverlay` vivía aquí: 24 dp de degradado bajo la topbar que hacían de separación donde no
// se podía desenfocar. Borrado el 2026-08-09 al subir el `minSdk` a 31 — ya no hay ninguna
// plataforma en la que hiciera falta, y sus cuatro llamadas (Notes, Bookmarks y las dos de News)
// eran justo la «sombra bajo la topbar» de AND-761.
