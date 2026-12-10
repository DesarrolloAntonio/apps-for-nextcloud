package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import androidx.compose.ui.tooling.preview.Preview

enum class BoardMenuAction {
    Details,
    ShowDetails,
    Edit,
    Clone,
    Archive,
    Unarchive,
    Delete
}

@Composable
fun BoardDropdownMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onMenuAction: (BoardMenuAction) -> Unit,
    isArchived: Boolean = false
) {
    AppDropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss
    ) {
        val menuItems = getMenuItems(isArchived = isArchived)
        menuItems.forEach { item ->
            MenuItemContent(
                item = item,
                onClick = {
                    onDismiss()
                    onMenuAction(item.action)
                }
            )
        }
    }
}

@Composable
private fun MenuItemContent(
    item: MenuItem,
    onClick: () -> Unit
) {
    AppDropdownMenuItem(
        text = item.text,
        icon = item.icon,
        accent = item.iconBackgroundColor,
        isDestructive = item.isDestructive,
        badge = item.badge,
        onClick = onClick
    )
}

// Menu configuration
private data class MenuItem(
    val text: String,
    val icon: ImageVector,
    val iconBackgroundColor: Color,
    val action: BoardMenuAction,
    val isDestructive: Boolean = false,
    val badge: String? = null
)

@Composable
private fun getMenuItems(
    isArchived: Boolean
): List<MenuItem> = if (isArchived) {
    // Simplified menu for archived boards
    listOf(
        MenuItem(
            text = "Open board",
            icon = Icons.AutoMirrored.Outlined.OpenInNew,
            iconBackgroundColor = MaterialTheme.colorScheme.primary,
            action = BoardMenuAction.Details
        ),
        MenuItem(
            text = "Show details",
            icon = Icons.Outlined.Info,
            iconBackgroundColor = AppMenuAccent.Grey,
            action = BoardMenuAction.ShowDetails
        ),
        MenuItem(
            text = "Unarchive board",
            icon = Icons.Outlined.Unarchive,
            iconBackgroundColor = AppMenuAccent.Green,
            action = BoardMenuAction.Unarchive
        ),
        MenuItem(
            text = "Delete board",
            icon = Icons.Outlined.Delete,
            iconBackgroundColor = MaterialTheme.colorScheme.error,
            action = BoardMenuAction.Delete,
            isDestructive = true,
            badge = null // F18: no es permanente (la web lo restaura)
        )
    )
} else {
    // Full menu for active boards
    listOf(
        MenuItem(
            text = "Open board",
            icon = Icons.AutoMirrored.Outlined.OpenInNew,
            iconBackgroundColor = MaterialTheme.colorScheme.primary,
            action = BoardMenuAction.Details
        ),
        MenuItem(
            text = "Show details",
            icon = Icons.Outlined.Info,
            iconBackgroundColor = AppMenuAccent.Grey,
            action = BoardMenuAction.ShowDetails
        ),
        MenuItem(
            text = "Edit board",
            icon = Icons.Outlined.Edit,
            iconBackgroundColor = AppMenuAccent.Green,
            action = BoardMenuAction.Edit
        ),
        MenuItem(
            text = "Clone board",
            icon = Icons.Outlined.ContentCopy,
            iconBackgroundColor = AppMenuAccent.Blue,
            action = BoardMenuAction.Clone
        ),
        MenuItem(
            text = "Archive board",
            icon = Icons.Outlined.Archive,
            iconBackgroundColor = AppMenuAccent.Orange,
            action = BoardMenuAction.Archive
        ),
        MenuItem(
            text = "Delete board",
            icon = Icons.Outlined.Delete,
            iconBackgroundColor = MaterialTheme.colorScheme.error,
            action = BoardMenuAction.Delete,
            isDestructive = true,
            badge = null // F18: no es permanente (la web lo restaura)
        )
    )
}


@Preview
@Composable
fun BoardDropdownMenuPreview() {
    MaterialTheme {
            BoardDropdownMenu(
                expanded = true,
                onDismiss = {},
                onMenuAction = {},
                isArchived = false
            )
        }
}

@Preview
@Composable
fun BoardDropdownMenuArchivedPreview() {
    MaterialTheme {
        BoardDropdownMenu(
            expanded = true,
            onDismiss = {},
            onMenuAction = {},
            isArchived = true
        )
    }
}
