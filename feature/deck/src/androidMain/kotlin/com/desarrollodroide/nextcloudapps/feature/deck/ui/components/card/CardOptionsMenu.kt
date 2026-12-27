package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.card

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.isDone
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuDivider
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.deck.Card

/** The ⋮ of a card and its menu. */
@Composable
fun CardOptionsMenu(card: Card, isAssignedToMe: Boolean, actions: CardMenuActions, modifier: Modifier = Modifier) {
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

        AppDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            CardMenuContent(
                card = card,
                isAssignedToMe = isAssignedToMe,
                actions = actions,
                onChosen = { action ->
                    action(card)
                    expanded = false
                }
            )
        }
    }
}

/** @param onChosen the entry that has been tapped, to run it and close the menu. */
@Composable
private fun CardMenuContent(
    card: Card,
    isAssignedToMe: Boolean,
    actions: CardMenuActions,
    onChosen: ((Card) -> Unit) -> Unit
) {
    CardMenuItem(
        name = "card_details",
        text = stringResource(R.string.deck_card_details),
        icon = Icons.AutoMirrored.Outlined.Assignment,
        accent = AppMenuAccent.Blue,
        onClick = { onChosen(actions.onDetails) }
    )
    CardMenuItem(
        name = "edit_title",
        text = stringResource(R.string.deck_edit_title),
        icon = Icons.Outlined.Edit,
        accent = AppMenuAccent.Green,
        onClick = { onChosen(actions.onEditTitle) }
    )
    CardMenuItem(
        name = if (isAssignedToMe) "unassign_myself" else "assign_to_me",
        text = stringResource(if (isAssignedToMe) R.string.deck_unassign_myself else R.string.deck_assign_to_me),
        icon = Icons.Outlined.Person,
        accent = if (isAssignedToMe) AppMenuAccent.Orange else AppMenuAccent.Purple,
        onClick = { onChosen(if (isAssignedToMe) actions.onUnassignMyself else actions.onAssignToMe) }
    )
    CardMenuItem(
        name = if (card.isDone) "mark_as_undone" else "mark_as_done",
        text = stringResource(if (card.isDone) R.string.deck_mark_as_undone else R.string.deck_mark_as_done),
        icon = Icons.Outlined.CheckCircle,
        accent = if (card.isDone) AppMenuAccent.Orange else AppMenuAccent.Green,
        onClick = { onChosen(actions.onToggleDone) }
    )

    AppDropdownMenuDivider()

    CardMenuItem(
        name = "move_copy_card",
        text = stringResource(R.string.deck_move_copy_card),
        icon = Icons.Outlined.ContentCopy,
        accent = AppMenuAccent.Grey,
        onClick = { onChosen(actions.onMoveOrCopy) }
    )
    CardMenuItem(
        name = if (card.archived) "unarchive_card" else "archive_card",
        text = stringResource(if (card.archived) R.string.deck_unarchive_card else R.string.deck_archive_card),
        icon = if (card.archived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
        accent = if (card.archived) AppMenuAccent.Green else AppMenuAccent.Orange,
        onClick = { onChosen(if (card.archived) actions.onUnarchive else actions.onArchive) }
    )
    CardMenuItem(
        name = "delete_card",
        text = stringResource(R.string.deck_delete_card),
        icon = Icons.Outlined.Delete,
        accent = AppMenuAccent.Red,
        isDestructive = true,
        onClick = { onChosen(actions.onDelete) }
    )
}

/** @param name for its test tag. Not taken from [text], which depends on the language. */
@Composable
private fun CardMenuItem(
    name: String,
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
        modifier = Modifier.testTag("deck_card_menu_$name")
    )
}

/** For the previews of whatever has cards with a menu. */
internal val NoCardMenuActions = CardMenuActions(
    onDetails = {},
    onEditTitle = {},
    onAssignToMe = {},
    onUnassignMyself = {},
    onToggleDone = {},
    onMoveOrCopy = {},
    onArchive = {},
    onUnarchive = {},
    onDelete = {}
)

@Composable
private fun MenuPreview(card: Card, isAssignedToMe: Boolean = false) {
    AppTheme {
        Surface(modifier = Modifier.width(300.dp), shape = RoundedCornerShape(16.dp)) {
            Column { CardMenuContent(card, isAssignedToMe, NoCardMenuActions, onChosen = {}) }
        }
    }
}

@ThemePreviews
@Composable
private fun CardMenuPreview() = MenuPreview(DeckPreviewData.sampleCard)

@ThemePreviews
@Composable
private fun CardMenuDonePreview() = MenuPreview(DeckPreviewData.sampleCardDone, isAssignedToMe = true)

@ThemePreviews
@Composable
private fun CardMenuArchivedPreview() = MenuPreview(DeckPreviewData.sampleCardArchived)
