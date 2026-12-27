package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkAction
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuDivider
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * The ⋮ of a card with its menu, the same one for [BookmarkCard] and [BookmarkGridCard].
 *
 * @param modifier it goes on the button.
 */
@Composable
internal fun BookmarkMenuButton(
    bookmark: Bookmark,
    inTrash: Boolean,
    onActionClick: (BookmarkAction) -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp
) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { isOpen = true },
            modifier = modifier.testTag("bm_row_menu_${bookmark.id}")
        ) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = stringResource(UiR.string.common_more_options),
                modifier = Modifier.size(iconSize),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        AppDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            BookmarkActions(
                bookmark = bookmark,
                inTrash = inTrash,
                onActionClick = {
                    isOpen = false
                    onActionClick(it)
                }
            )
        }
    }
}

/** What can be done with a bookmark. In the trash, only bringing it back or deleting it for good. */
@Composable
private fun BookmarkActions(bookmark: Bookmark, inTrash: Boolean, onActionClick: (BookmarkAction) -> Unit) {
    if (inTrash) {
        AppDropdownMenuItem(
            text = stringResource(R.string.bookmarks_restore),
            modifier = Modifier.testTag("bm_action_restore"),
            icon = Icons.Default.Restore,
            accent = AppMenuAccent.Green,
            onClick = { onActionClick(BookmarkAction.Restore(bookmark)) }
        )
        AppDropdownMenuDivider()
        AppDropdownMenuItem(
            text = stringResource(R.string.bookmarks_delete_permanently),
            modifier = Modifier.testTag("bm_action_delete_forever"),
            icon = Icons.Default.DeleteForever,
            isDestructive = true,
            badge = stringResource(R.string.bookmarks_permanent),
            onClick = { onActionClick(BookmarkAction.DeletePermanently(bookmark)) }
        )
        return
    }

    AppDropdownMenuItem(
        text = stringResource(UiR.string.common_details),
        modifier = Modifier.testTag("bm_action_details"),
        icon = Icons.Default.Info,
        accent = AppMenuAccent.Blue,
        onClick = { onActionClick(BookmarkAction.Details(bookmark)) }
    )
    AppDropdownMenuItem(
        text = stringResource(UiR.string.common_open_in_browser),
        modifier = Modifier.testTag("bm_action_open"),
        icon = Icons.AutoMirrored.Filled.OpenInNew,
        accent = AppMenuAccent.Teal,
        onClick = { onActionClick(BookmarkAction.OpenInBrowser(bookmark)) }
    )
    AppDropdownMenuItem(
        text = stringResource(UiR.string.common_edit),
        modifier = Modifier.testTag("bm_action_edit"),
        icon = Icons.Default.Edit,
        accent = AppMenuAccent.Green,
        onClick = { onActionClick(BookmarkAction.Edit(bookmark)) }
    )
    AppDropdownMenuItem(
        text = stringResource(R.string.bookmarks_copy_url),
        modifier = Modifier.testTag("bm_action_copy"),
        icon = Icons.Default.ContentCopy,
        accent = AppMenuAccent.Grey,
        onClick = { onActionClick(BookmarkAction.CopyUrl(bookmark)) }
    )
    AppDropdownMenuItem(
        text = stringResource(UiR.string.common_share),
        modifier = Modifier.testTag("bm_action_share"),
        icon = Icons.Default.Share,
        accent = AppMenuAccent.Purple,
        onClick = { onActionClick(BookmarkAction.Share(bookmark)) }
    )
    AppDropdownMenuItem(
        text = stringResource(UiR.string.common_move_to_folder),
        modifier = Modifier.testTag("bm_action_move"),
        icon = Icons.AutoMirrored.Filled.DriveFileMove,
        accent = AppMenuAccent.Orange,
        onClick = { onActionClick(BookmarkAction.MoveToFolder(bookmark)) }
    )
    AppDropdownMenuDivider()
    AppDropdownMenuItem(
        text = stringResource(UiR.string.common_delete),
        modifier = Modifier.testTag("bm_action_delete"),
        icon = Icons.Default.Delete,
        isDestructive = true,
        onClick = { onActionClick(BookmarkAction.Delete(bookmark)) }
    )
}
