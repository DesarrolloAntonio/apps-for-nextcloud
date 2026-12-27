package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.ViewCompact
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.BoardUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuDivider
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews

/** How the open board is seen. */
data class BoardViewActions(
    val onToggleArchived: () -> Unit,
    val onToggleCompact: () -> Unit,
    val onToggleCovers: () -> Unit,
    val onReorderLists: () -> Unit,
    val onRefresh: () -> Unit
)

/** @param isPlain without the filled circle behind it, like the other icons of the bar at the bottom. */
@Composable
fun BoardDisplayOptionsMenu(state: BoardUiState, actions: BoardViewActions, isPlain: Boolean = false) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        if (isPlain) {
            IconButton(onClick = { expanded = true }) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = stringResource(R.string.deck_view_options),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            TopBarButton(
                icon = Icons.Outlined.MoreVert,
                contentDescription = stringResource(R.string.deck_view_options),
                onClick = { expanded = true }
            )
        }
        AppDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ViewMenuContent(state, actions, onDismiss = { expanded = false })
        }
    }
}

/** The switches leave the menu open, to see what they do. */
@Composable
private fun ViewMenuContent(state: BoardUiState, actions: BoardViewActions, onDismiss: () -> Unit) {
    ViewSwitch(
        text = stringResource(R.string.deck_show_archived_cards),
        icon = Icons.Outlined.Archive,
        accent = AppMenuAccent.Orange,
        isOn = state.showArchivedCards,
        onToggle = actions.onToggleArchived
    )
    ViewSwitch(
        text = stringResource(R.string.deck_compact_mode),
        icon = Icons.Outlined.ViewCompact,
        accent = AppMenuAccent.Blue,
        isOn = state.isCompactMode,
        onToggle = actions.onToggleCompact
    )
    ViewSwitch(
        text = stringResource(R.string.deck_show_cover_images),
        icon = Icons.Outlined.Image,
        accent = AppMenuAccent.Green,
        isOn = state.showCardCoverImages,
        onToggle = actions.onToggleCovers
    )

    AppDropdownMenuDivider()

    // Moving lists needs `manage`, and without it the server returns 403.
    if (state.board?.permissions?.manage == true) {
        AppDropdownMenuItem(
            text = stringResource(R.string.deck_reorder_lists),
            icon = Icons.Outlined.SwapVert,
            accent = AppMenuAccent.Purple,
            onClick = {
                onDismiss()
                actions.onReorderLists()
            }
        )
    }
    // Reload from the server. This is a menu item and not pull-to-refresh because the vertical
    // gesture already belongs to the board columns and the card drag & drop.
    AppDropdownMenuItem(
        text = stringResource(R.string.deck_refresh_board),
        icon = Icons.Outlined.Refresh,
        accent = AppMenuAccent.Teal,
        onClick = {
            onDismiss()
            actions.onRefresh()
        }
    )
}

@Composable
private fun ViewSwitch(text: String, icon: ImageVector, accent: Color, isOn: Boolean, onToggle: () -> Unit) {
    AppDropdownMenuItem(
        text = text,
        icon = icon,
        accent = accent,
        onClick = onToggle,
        trailing = {
            Switch(
                checked = isOn,
                onCheckedChange = null,
                modifier = Modifier.height(20.dp),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = accent,
                    checkedTrackColor = accent.copy(alpha = 0.5f)
                )
            )
        }
    )
}

/** For the previews of whatever has this menu. */
internal val NoBoardViewActions = BoardViewActions(
    onToggleArchived = {},
    onToggleCompact = {},
    onToggleCovers = {},
    onReorderLists = {},
    onRefresh = {}
)

@ThemePreviews
@Composable
private fun ViewMenuPreview() {
    AppTheme {
        Surface(modifier = Modifier.width(300.dp), shape = RoundedCornerShape(16.dp)) {
            Column { ViewMenuContent(BoardUiState(isCompactMode = true), NoBoardViewActions, onDismiss = {}) }
        }
    }
}
