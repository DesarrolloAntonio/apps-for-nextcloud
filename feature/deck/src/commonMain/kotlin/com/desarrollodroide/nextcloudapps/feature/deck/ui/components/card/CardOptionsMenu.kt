package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
fun CardOptionsMenu(
    isCardDone: Boolean = false,
    isCardArchived: Boolean = false,
    isCurrentUserAssigned: Boolean = false,
    onCardDetails: () -> Unit,
    onEditTitle: () -> Unit,
    onAssignToMe: () -> Unit,
    onUnassignMyself: () -> Unit,
    onToggleMarkDone: () -> Unit,
    onMoveCopyCard: () -> Unit,
    onArchiveCard: () -> Unit,
    onUnarchiveCard: () -> Unit,
    onDeleteCard: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.size(28.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.MoreVert,
                contentDescription = "Card options",
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        MaterialTheme(
            shapes = MaterialTheme.shapes.copy(
                extraSmall = RoundedCornerShape(16.dp)
            )
        ) {
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier
                    .widthIn(min = 280.dp)
                    .background(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp)
                    )
            ) {
                CardMenuContent(
                    isCardDone = isCardDone,
                    isCardArchived = isCardArchived,
                    isCurrentUserAssigned = isCurrentUserAssigned,
                    onCardDetails = {
                        onCardDetails()
                        expanded = false
                    },
                    onEditTitle = {
                        onEditTitle()
                        expanded = false
                    },
                    onAssignToMe = {
                        onAssignToMe()
                        expanded = false
                    },
                    onUnassignMyself = {
                        onUnassignMyself()
                        expanded = false
                    },
                    onToggleMarkDone = {
                        onToggleMarkDone()
                        expanded = false
                    },
                    onMoveCopyCard = {
                        onMoveCopyCard()
                        expanded = false
                    },
                    onArchiveCard = {
                        onArchiveCard()
                        expanded = false
                    },
                    onUnarchiveCard = {
                        onUnarchiveCard()
                        expanded = false
                    },
                    onDeleteCard = {
                        onDeleteCard()
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun CardMenuContent(
    isCardDone: Boolean,
    isCardArchived: Boolean,
    isCurrentUserAssigned: Boolean,
    onCardDetails: () -> Unit,
    onEditTitle: () -> Unit,
    onAssignToMe: () -> Unit,
    onUnassignMyself: () -> Unit,
    onToggleMarkDone: () -> Unit,
    onMoveCopyCard: () -> Unit,
    onArchiveCard: () -> Unit,
    onUnarchiveCard: () -> Unit,
    onDeleteCard: () -> Unit
) {
    // Card details
    CardMenuItem(
        text = "Card details",
        icon = Icons.AutoMirrored.Outlined.Assignment,
        iconBackgroundColor = Color(0xFF2196F3),
        onClick = onCardDetails
    )

    // Edit title
    CardMenuItem(
        text = "Edit title",
        icon = Icons.Outlined.Edit,
        iconBackgroundColor = Color(0xFF4CAF50),
        onClick = onEditTitle
    )

    // Assign to me / Unassign myself
    if (isCurrentUserAssigned) {
        CardMenuItem(
            text = "Unassign myself",
            icon = Icons.Outlined.Person,
            iconBackgroundColor = Color(0xFFFF9800),
            onClick = onUnassignMyself
        )
    } else {
        CardMenuItem(
            text = "Assign to me",
            icon = Icons.Outlined.Person,
            iconBackgroundColor = Color(0xFF9C27B0),
            onClick = onAssignToMe
        )
    }

    // Mark as done/undone
    CardMenuItem(
        text = if (isCardDone) "Mark as undone" else "Mark as done",
        icon = Icons.Outlined.CheckCircle,
        iconBackgroundColor = if (isCardDone) Color(0xFFFF9800) else Color(0xFF4CAF50),
        onClick = onToggleMarkDone
    )

    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    )

    // Move/copy card
    CardMenuItem(
        text = "Move/copy card",
        icon = Icons.Outlined.ContentCopy,
        iconBackgroundColor = Color(0xFF607D8B),
        onClick = onMoveCopyCard
    )

    // Archive / Unarchive card
    if (isCardArchived) {
        CardMenuItem(
            text = "Unarchive card",
            icon = Icons.Outlined.Unarchive,
            iconBackgroundColor = Color(0xFF4CAF50),
            onClick = onUnarchiveCard
        )
    } else {
        CardMenuItem(
            text = "Archive card",
            icon = Icons.Outlined.Archive,
            iconBackgroundColor = Color(0xFFFF9800),
            onClick = onArchiveCard
        )
    }

    // Delete card
    CardMenuItem(
        text = "Delete card",
        icon = Icons.Outlined.Delete,
        iconBackgroundColor = Color(0xFFF44336),
        onClick = onDeleteCard
    )

    Spacer(modifier = Modifier.height(4.dp))
}

@Composable
private fun CardMenuItem(
    text: String,
    icon: ImageVector,
    iconBackgroundColor: Color,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = {
            Text(
                text = text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal
            )
        },
        onClick = onClick,
        leadingIcon = {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(iconBackgroundColor.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = iconBackgroundColor
                )
            }
        },
        modifier = Modifier.padding(horizontal = 8.dp)
    )
}

@Preview
@Composable
fun CardMenuContentPreview() {
    MaterialTheme {
        Surface(
            modifier = Modifier.width(300.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            androidx.compose.foundation.layout.Column {
                CardMenuContent(
                    isCardDone = false,
                    isCardArchived = false,
                    isCurrentUserAssigned = false,
                    onCardDetails = {},
                    onEditTitle = {},
                    onAssignToMe = {},
                    onUnassignMyself = {},
                    onToggleMarkDone = {},
                    onMoveCopyCard = {},
                    onArchiveCard = {},
                    onUnarchiveCard = {},
                    onDeleteCard = {}
                )
            }
        }
    }
}

@Preview
@Composable
fun CardMenuContentDonePreview() {
    MaterialTheme {
        Surface(
            modifier = Modifier.width(300.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            androidx.compose.foundation.layout.Column {
                CardMenuContent(
                    isCardDone = true,
                    isCardArchived = false,
                    isCurrentUserAssigned = true,
                    onCardDetails = {},
                    onEditTitle = {},
                    onAssignToMe = {},
                    onUnassignMyself = {},
                    onToggleMarkDone = {},
                    onMoveCopyCard = {},
                    onArchiveCard = {},
                    onUnarchiveCard = {},
                    onDeleteCard = {}
                )
            }
        }
    }
}

@Preview
@Composable
fun CardMenuContentArchivedPreview() {
    MaterialTheme {
        Surface(
            modifier = Modifier.width(300.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            androidx.compose.foundation.layout.Column {
                CardMenuContent(
                    isCardDone = false,
                    isCardArchived = true,
                    isCurrentUserAssigned = false,
                    onCardDetails = {},
                    onEditTitle = {},
                    onAssignToMe = {},
                    onUnassignMyself = {},
                    onToggleMarkDone = {},
                    onMoveCopyCard = {},
                    onArchiveCard = {},
                    onUnarchiveCard = {},
                    onDeleteCard = {}
                )
            }
        }
    }
}
