package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.ui.components.EmptyDetailPane

@Composable
internal fun EmptyDeckDetailPane() {
    EmptyDetailPane(
        icon = Icons.Outlined.Dashboard,
        title = "Select a board",
        message = "Choose a board from the list to view its stacks and cards"
    )
}
