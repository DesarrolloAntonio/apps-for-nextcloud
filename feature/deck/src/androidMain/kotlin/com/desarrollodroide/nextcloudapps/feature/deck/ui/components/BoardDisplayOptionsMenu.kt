package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuDivider
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import androidx.compose.ui.tooling.preview.Preview

@Composable
fun BoardDisplayOptionsMenu(
    showArchivedCards: Boolean,
    isCompactMode: Boolean,
    showCardCoverImages: Boolean,
    onToggleArchivedCards: () -> Unit,
    onToggleCompactMode: () -> Unit,
    onToggleCardCoverImages: () -> Unit,
    /** Null = no such option: moving columns needs `manage`, and without it the server returns 403. */
    onReorderStacks: (() -> Unit)? = null,
    /** Reload the board from the server. Null = no refresh action. */
    onRefresh: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    /** Without the filled background circle, like the other icons of the board action bar. */
    plain: Boolean = false
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        if (plain) {
            IconButton(onClick = { expanded = true }) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = stringResource(R.string.deck_view_options),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            FilledIconButton(
                onClick = { expanded = true },
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            ) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = stringResource(R.string.deck_view_options)
                )
            }
        }

        AppDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            ViewMenuContent(
                showArchivedCards = showArchivedCards,
                isCompactMode = isCompactMode,
                showCardCoverImages = showCardCoverImages,
                onToggleArchivedCards = onToggleArchivedCards,
                onToggleCompactMode = onToggleCompactMode,
                onToggleCardCoverImages = onToggleCardCoverImages,
                onReorderStacks = onReorderStacks?.let {
                    {
                        expanded = false
                        it()
                    }
                },
                onRefresh = onRefresh?.let {
                    {
                        expanded = false
                        it()
                    }
                }
            )
        }
    }
}

@Composable
private fun ColumnScope.ViewMenuContent(
    showArchivedCards: Boolean,
    isCompactMode: Boolean,
    showCardCoverImages: Boolean,
    onToggleArchivedCards: () -> Unit,
    onToggleCompactMode: () -> Unit,
    onToggleCardCoverImages: () -> Unit,
    /** Null = no such option: moving columns needs `manage`, and without it the server returns 403. */
    onReorderStacks: (() -> Unit)? = null,
    onRefresh: (() -> Unit)? = null
) {
    // Show archived cards
    ViewMenuItem(
        text = stringResource(R.string.deck_show_archived_cards),
        icon = Icons.Outlined.Archive,
        accent = AppMenuAccent.Orange,
        onClick = onToggleArchivedCards,
        trailing = {
            Switch(
                checked = showArchivedCards,
                onCheckedChange = null,
                modifier = Modifier.height(20.dp),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = AppMenuAccent.Orange,
                    checkedTrackColor = AppMenuAccent.Orange.copy(alpha = 0.5f)
                )
            )
        }
    )
    
    // Compact mode
    ViewMenuItem(
        text = stringResource(R.string.deck_compact_mode),
        icon = Icons.Outlined.ViewCompact,
        accent = AppMenuAccent.Blue,
        onClick = onToggleCompactMode,
        trailing = {
            Switch(
                checked = isCompactMode,
                onCheckedChange = null,
                modifier = Modifier.height(20.dp),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = AppMenuAccent.Blue,
                    checkedTrackColor = AppMenuAccent.Blue.copy(alpha = 0.5f)
                )
            )
        }
    )
    
    // Show card cover images
    ViewMenuItem(
        text = stringResource(R.string.deck_show_cover_images),
        icon = Icons.Outlined.Image,
        accent = AppMenuAccent.Green,
        onClick = onToggleCardCoverImages,
        trailing = {
            Switch(
                checked = showCardCoverImages,
                onCheckedChange = null,
                modifier = Modifier.height(20.dp),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = AppMenuAccent.Green,
                    checkedTrackColor = AppMenuAccent.Green.copy(alpha = 0.5f)
                )
            )
        }
    )

    AppDropdownMenuDivider()

    // Reorder lists
    if (onReorderStacks != null) {
        ViewMenuItem(
            text = stringResource(R.string.deck_reorder_lists),
            icon = Icons.Outlined.SwapVert,
            accent = AppMenuAccent.Purple,
            onClick = onReorderStacks
        )
    }

    // Reload from the server. This is a menu item and not pull-to-refresh because the vertical
    // gesture already belongs to the board columns and the card drag & drop.
    onRefresh?.let { refresh ->
        ViewMenuItem(
            text = stringResource(R.string.deck_refresh_board),
            icon = Icons.Outlined.Refresh,
            accent = AppMenuAccent.Teal,
            onClick = refresh
        )
    }
}

@Composable
private fun ViewMenuItem(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    onClick: () -> Unit,
    trailing: @Composable (() -> Unit)? = null
) {
    AppDropdownMenuItem(
        text = text,
        icon = icon,
        accent = accent,
        onClick = onClick,
        trailing = trailing
    )
}

@Preview
@Composable
fun ViewMenuContentPreview() {
    MaterialTheme {
        Surface(
            modifier = Modifier.width(300.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column {
                ViewMenuContent(
                    showArchivedCards = false,
                    isCompactMode = true,
                    showCardCoverImages = true,
                    onToggleArchivedCards = {},
                    onToggleCompactMode = {},
                    onToggleCardCoverImages = {}
                )
            }
        }
    }
}
