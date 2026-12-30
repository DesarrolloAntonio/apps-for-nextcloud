package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.board

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews

/** The entries of the menu of a board, in the order they are drawn. */
enum class BoardMenuAction(@param:StringRes internal val label: Int, internal val icon: ImageVector) {
    Details(R.string.deck_open_board, Icons.AutoMirrored.Outlined.OpenInNew),
    ShowDetails(R.string.deck_show_details, Icons.Outlined.Info),
    Edit(R.string.deck_edit_board, Icons.Outlined.Edit),
    Clone(R.string.deck_clone_board, Icons.Outlined.ContentCopy),
    Archive(R.string.deck_archive_board, Icons.Outlined.Archive),
    Unarchive(R.string.deck_unarchive_board, Icons.Outlined.Unarchive),

    /** It is not said to be permanent: the server keeps the board for a while. */
    Delete(R.string.deck_delete_board, Icons.Outlined.Delete)
}

private val forActiveBoards = BoardMenuAction.entries - BoardMenuAction.Unarchive

/** An archived one has to be brought back before changing it. */
private val forArchivedBoards =
    BoardMenuAction.entries - setOf(BoardMenuAction.Edit, BoardMenuAction.Clone, BoardMenuAction.Archive)

@Composable
fun BoardDropdownMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onMenuAction: (BoardMenuAction) -> Unit,
    isArchived: Boolean = false
) {
    AppDropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        MenuItems(
            isArchived = isArchived,
            onMenuAction = { action ->
                onDismiss()
                onMenuAction(action)
            }
        )
    }
}

@Composable
private fun MenuItems(isArchived: Boolean, onMenuAction: (BoardMenuAction) -> Unit) {
    (if (isArchived) forArchivedBoards else forActiveBoards).forEach { action ->
        AppDropdownMenuItem(
            text = stringResource(action.label),
            icon = action.icon,
            accent = action.accent,
            isDestructive = action == BoardMenuAction.Delete,
            onClick = { onMenuAction(action) }
        )
    }
}

private val BoardMenuAction.accent: Color
    @Composable get() = when (this) {
        BoardMenuAction.Details -> MaterialTheme.colorScheme.primary
        BoardMenuAction.ShowDetails -> AppMenuAccent.Grey
        BoardMenuAction.Edit, BoardMenuAction.Unarchive -> AppMenuAccent.Green
        BoardMenuAction.Clone -> AppMenuAccent.Blue
        BoardMenuAction.Archive -> AppMenuAccent.Orange
        BoardMenuAction.Delete -> MaterialTheme.colorScheme.error
    }

@ThemePreviews
@Composable
private fun BoardMenuPreview() {
    AppTheme { Surface { Column { MenuItems(isArchived = false, onMenuAction = {}) } } }
}

@ThemePreviews
@Composable
private fun BoardMenuArchivedPreview() {
    AppTheme { Surface { Column { MenuItems(isArchived = true, onMenuAction = {}) } } }
}
