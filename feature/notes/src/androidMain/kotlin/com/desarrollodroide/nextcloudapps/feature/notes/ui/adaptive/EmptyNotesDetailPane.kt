package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Note
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.feature.ui.components.EmptyDetailPane
import com.desarrollodroide.nextcloudapps.notes.R

@Composable
internal fun EmptyNotesDetailPane() {
    EmptyDetailPane(
        icon = Icons.AutoMirrored.Outlined.Note,
        title = stringResource(R.string.notes_select_a_note),
        message = stringResource(R.string.notes_choose_a_category_and_note_to_start_editing)
    )
}
