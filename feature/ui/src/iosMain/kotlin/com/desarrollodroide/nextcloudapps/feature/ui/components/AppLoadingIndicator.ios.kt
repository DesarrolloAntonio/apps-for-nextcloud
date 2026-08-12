package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * iOS se queda con la rueda clásica: el material3 con las APIs expresivas sólo entra en
 * `androidMain`. Ver el KDoc del `expect`.
 */
@Composable
actual fun AppLoadingIndicator(modifier: Modifier) {
    CircularProgressIndicator(modifier = modifier)
}
