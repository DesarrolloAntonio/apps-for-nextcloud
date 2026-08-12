package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Material 3 Expressive: la forma que muta entre polígonos, en vez de la rueda clásica. */
@Composable
actual fun AppLoadingIndicator(modifier: Modifier) {
    LoadingIndicator(modifier = modifier)
}
