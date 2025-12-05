package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    MaterialTheme(
        shapes = MaterialTheme.shapes.copy(
            extraSmall = RoundedCornerShape(16.dp)
        )
    ) {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismiss,
            modifier = Modifier
                .widthIn(min = 280.dp)
                .background(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp)
                )
        ) {
            // Menu items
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
            
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun MenuItemContent(
    item: MenuItem,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = { 
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.text,
                    fontSize = 15.sp,
                    color = if (item.isDestructive) MaterialTheme.colorScheme.error else Color.Unspecified,
                    fontWeight = if (item.isDestructive) FontWeight.Medium else FontWeight.Normal,
                    modifier = Modifier.weight(1f)
                )
                if (item.badge != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = item.badge,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        },
        onClick = onClick,
        leadingIcon = {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(item.iconBackgroundColor.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = item.iconBackgroundColor
                )
            }
        },
        modifier = Modifier.padding(horizontal = 8.dp)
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
            icon = Icons.Outlined.OpenInNew,
            iconBackgroundColor = MaterialTheme.colorScheme.primary,
            action = BoardMenuAction.Details
        ),
        MenuItem(
            text = "Show details",
            icon = Icons.Outlined.Info,
            iconBackgroundColor = Color(0xFF607D8B),
            action = BoardMenuAction.ShowDetails
        ),
        MenuItem(
            text = "Unarchive board",
            icon = Icons.Outlined.Unarchive,
            iconBackgroundColor = Color(0xFF4CAF50),
            action = BoardMenuAction.Unarchive
        ),
        MenuItem(
            text = "Delete board",
            icon = Icons.Outlined.Delete,
            iconBackgroundColor = MaterialTheme.colorScheme.error,
            action = BoardMenuAction.Delete,
            isDestructive = true,
            badge = "Permanent"
        )
    )
} else {
    // Full menu for active boards
    listOf(
        MenuItem(
            text = "Open board",
            icon = Icons.Outlined.OpenInNew,
            iconBackgroundColor = MaterialTheme.colorScheme.primary,
            action = BoardMenuAction.Details
        ),
        MenuItem(
            text = "Show details",
            icon = Icons.Outlined.Info,
            iconBackgroundColor = Color(0xFF607D8B),
            action = BoardMenuAction.ShowDetails
        ),
        MenuItem(
            text = "Edit board",
            icon = Icons.Outlined.Edit,
            iconBackgroundColor = Color(0xFF4CAF50),
            action = BoardMenuAction.Edit
        ),
        MenuItem(
            text = "Clone board",
            icon = Icons.Outlined.ContentCopy,
            iconBackgroundColor = Color(0xFF2196F3),
            action = BoardMenuAction.Clone
        ),
        MenuItem(
            text = "Archive board",
            icon = Icons.Outlined.Archive,
            iconBackgroundColor = Color(0xFFFF9800),
            action = BoardMenuAction.Archive
        ),
        MenuItem(
            text = "Delete board",
            icon = Icons.Outlined.Delete,
            iconBackgroundColor = MaterialTheme.colorScheme.error,
            action = BoardMenuAction.Delete,
            isDestructive = true,
            badge = "Permanent"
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
