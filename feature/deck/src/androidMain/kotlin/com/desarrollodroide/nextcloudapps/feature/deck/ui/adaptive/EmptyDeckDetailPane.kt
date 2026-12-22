package com.desarrollodroide.nextcloudapps.feature.deck.ui.adaptive

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.ui.components.EmptyDetailPane

@Composable
internal fun EmptyDeckDetailPane() {
    EmptyDetailPane(
        icon = Icons.Outlined.Dashboard,
        title = stringResource(R.string.deck_select_a_board),
        message = stringResource(R.string.deck_choose_a_board_from_the_list_to_view_its)
    )
}
