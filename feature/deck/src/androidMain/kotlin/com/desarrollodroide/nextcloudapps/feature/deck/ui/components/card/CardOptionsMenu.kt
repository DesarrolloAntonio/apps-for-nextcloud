package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuDivider
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import androidx.compose.ui.tooling.preview.Preview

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
            // Test tags, so UI tests do not have to select by English text.
            modifier = Modifier.size(28.dp).testTag("deck_card_menu")
        ) {
            Icon(
                imageVector = Icons.Outlined.MoreVert,
                contentDescription = stringResource(R.string.deck_card_options),
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        AppDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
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
        text = stringResource(R.string.deck_card_details),
        icon = Icons.AutoMirrored.Outlined.Assignment,
        accent = AppMenuAccent.Blue,
        onClick = onCardDetails
    )

    // Edit title
    CardMenuItem(
        text = stringResource(R.string.deck_edit_title),
        icon = Icons.Outlined.Edit,
        accent = AppMenuAccent.Green,
        onClick = onEditTitle
    )

    // Assign to me / Unassign myself
    if (isCurrentUserAssigned) {
        CardMenuItem(
            text = stringResource(R.string.deck_unassign_myself),
            icon = Icons.Outlined.Person,
            accent = AppMenuAccent.Orange,
            onClick = onUnassignMyself
        )
    } else {
        CardMenuItem(
            text = stringResource(R.string.deck_assign_to_me),
            icon = Icons.Outlined.Person,
            accent = AppMenuAccent.Purple,
            onClick = onAssignToMe
        )
    }

    // Mark as done/undone
    CardMenuItem(
        text = stringResource(if (isCardDone) R.string.deck_mark_as_undone else R.string.deck_mark_as_done),
        icon = Icons.Outlined.CheckCircle,
        accent = if (isCardDone) AppMenuAccent.Orange else AppMenuAccent.Green,
        onClick = onToggleMarkDone
    )

    AppDropdownMenuDivider()

    // Move/copy card
    CardMenuItem(
        text = stringResource(R.string.deck_move_copy_card),
        icon = Icons.Outlined.ContentCopy,
        accent = AppMenuAccent.Grey,
        onClick = onMoveCopyCard
    )

    // Archive / Unarchive card
    if (isCardArchived) {
        CardMenuItem(
            text = stringResource(R.string.deck_unarchive_card),
            icon = Icons.Outlined.Unarchive,
            accent = AppMenuAccent.Green,
            onClick = onUnarchiveCard
        )
    } else {
        CardMenuItem(
            text = stringResource(R.string.deck_archive_card),
            icon = Icons.Outlined.Archive,
            accent = AppMenuAccent.Orange,
            onClick = onArchiveCard
        )
    }

    // Delete card
    CardMenuItem(
        text = stringResource(R.string.deck_delete_card),
        icon = Icons.Outlined.Delete,
        accent = AppMenuAccent.Red,
        isDestructive = true,
        onClick = onDeleteCard
    )
}

@Composable
private fun CardMenuItem(
    text: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    isDestructive: Boolean = false
) {
    AppDropdownMenuItem(
        text = text,
        icon = icon,
        accent = accent,
        isDestructive = isDestructive,
        onClick = onClick,
        // One identifier per entry, derived from the text: `deck_card_menu_card_details`,
        // `deck_card_menu_mark_as_done`... It is generated here and not by hand at each call so it
        // cannot be missing in one, which is how uncovered entries slip in.
        modifier = Modifier.testTag("deck_card_menu_" + text.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_'))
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
