package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What can be done with a place without opening it. */
@Composable
fun PlaceCardMenu(item: PlaceItem, actions: PlacesActions) {
    val place = item.place
    var isOpen by remember { mutableStateOf(false) }
    fun choose(action: () -> Unit): () -> Unit = {
        isOpen = false
        action()
    }
    Box {
        // The whole 48dp is the button's: around it is the card, which opens the place.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clickable(interactionSource = null, indication = null, role = Role.Button) { isOpen = true }
                .testTag("tb_place_menu_${item.id}")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(32.dp).background(MaterialTheme.colorScheme.surface, CircleShape)
            ) {
                Icon(
                    Icons.Filled.MoreVert,
                    stringResource(R.string.tripbook_options_for, place.name),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        AppDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            AppDropdownMenuItem(
                stringResource(if (place.isVisited) R.string.tripbook_mark_as_planned else R.string.tripbook_mark_as_visited),
                if (place.isVisited) Icons.Filled.Bookmark else Icons.Filled.CheckCircle,
                choose { actions.onVisitedChange(item.id, !place.isVisited) },
                accent = AppMenuAccent.Green, modifier = Modifier.testTag("tb_card_visited")
            )
            AppDropdownMenuItem(
                stringResource(UiR.string.common_edit), Icons.Filled.Edit, choose { actions.onEditPlace(item.id) },
                accent = AppMenuAccent.Blue, modifier = Modifier.testTag("tb_card_edit")
            )
            AppDropdownMenuItem(
                stringResource(R.string.tripbook_collections), Icons.Filled.Folder,
                choose { actions.onChooseCollections(item.id) },
                accent = AppMenuAccent.Purple, modifier = Modifier.testTag("tb_card_collections")
            )
            if (place.hasPosition) {
                AppDropdownMenuItem(
                    stringResource(R.string.tripbook_show_on_map), Icons.Filled.Map, choose { actions.onShowOnMap(item.id) },
                    accent = AppMenuAccent.Green, modifier = Modifier.testTag("tb_card_map")
                )
            }
            AppDropdownMenuItem(
                stringResource(R.string.tripbook_delete_place), Icons.Filled.Delete, choose { actions.onDeletePlace(item.id) },
                isDestructive = true, modifier = Modifier.testTag("tb_card_delete")
            )
        }
    }
}
