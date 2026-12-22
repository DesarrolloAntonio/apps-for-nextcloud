package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Note
import androidx.compose.runtime.Composable
import com.desarrollodroide.nextcloudapps.feature.ui.components.EmptyDetailPane

@Composable
internal fun EmptyNotesDetailPane() {
    EmptyDetailPane(
        icon = Icons.AutoMirrored.Outlined.Note,
        title = "Select a note",
        message = "Choose a category and note to start editing"
    )
}
