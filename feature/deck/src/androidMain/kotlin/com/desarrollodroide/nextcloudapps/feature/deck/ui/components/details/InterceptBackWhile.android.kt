package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

@Composable
actual fun InterceptBackWhile(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled) { onBack() }
}
