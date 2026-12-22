package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkAction
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuDivider
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * The actions of a bookmark's menu, shared by [BookmarkCard] and [BookmarkGridCard] so that both offer the
 * same ones with the same names.
 */
@Composable
fun ColumnScope.BookmarkActionsMenuItems(
    bookmark: Bookmark,
    inTrash: Boolean,
    onActionClick: (BookmarkAction) -> Unit,
    onDismiss: () -> Unit
) {
    fun act(action: BookmarkAction): () -> Unit = {
        onDismiss()
        onActionClick(action)
    }

    if (inTrash) {
        AppDropdownMenuItem(
            text = stringResource(R.string.bookmarks_restore),
            modifier = Modifier.testTag("bm_action_restore"),
            icon = Icons.Default.Restore,
            accent = AppMenuAccent.Green,
            onClick = act(BookmarkAction.Restore(bookmark))
        )
        AppDropdownMenuDivider()
        AppDropdownMenuItem(
            text = stringResource(R.string.bookmarks_delete_permanently),
            modifier = Modifier.testTag("bm_action_delete_forever"),
            icon = Icons.Default.DeleteForever,
            isDestructive = true,
            badge = stringResource(R.string.bookmarks_permanent),
            onClick = act(BookmarkAction.DeletePermanently(bookmark))
        )
        return
    }

    AppDropdownMenuItem(
        text = stringResource(UiR.string.common_details),
        modifier = Modifier.testTag("bm_action_details"),
        icon = Icons.Default.Info,
        accent = AppMenuAccent.Blue,
        onClick = act(BookmarkAction.Details(bookmark))
    )
    AppDropdownMenuItem(
        text = stringResource(UiR.string.common_open_in_browser),
        modifier = Modifier.testTag("bm_action_open"),
        icon = Icons.AutoMirrored.Filled.OpenInNew,
        accent = AppMenuAccent.Teal,
        onClick = act(BookmarkAction.OpenInBrowser(bookmark))
    )
    AppDropdownMenuItem(
        text = stringResource(UiR.string.common_edit),
        modifier = Modifier.testTag("bm_action_edit"),
        icon = Icons.Default.Edit,
        accent = AppMenuAccent.Green,
        onClick = act(BookmarkAction.Edit(bookmark))
    )
    AppDropdownMenuItem(
        text = stringResource(R.string.bookmarks_copy_url),
        modifier = Modifier.testTag("bm_action_copy"),
        icon = Icons.Default.ContentCopy,
        accent = AppMenuAccent.Grey,
        onClick = act(BookmarkAction.CopyUrl(bookmark))
    )
    AppDropdownMenuItem(
        text = stringResource(UiR.string.common_share),
        modifier = Modifier.testTag("bm_action_share"),
        icon = Icons.Default.Share,
        accent = AppMenuAccent.Purple,
        onClick = act(BookmarkAction.Share(bookmark))
    )
    AppDropdownMenuItem(
        text = stringResource(UiR.string.common_move_to_folder),
        modifier = Modifier.testTag("bm_action_move"),
        icon = Icons.AutoMirrored.Filled.DriveFileMove,
        accent = AppMenuAccent.Orange,
        onClick = act(BookmarkAction.MoveToFolder(bookmark))
    )
    AppDropdownMenuDivider()
    AppDropdownMenuItem(
        text = stringResource(UiR.string.common_delete),
        modifier = Modifier.testTag("bm_action_delete"),
        icon = Icons.Default.Delete,
        isDestructive = true,
        onClick = act(BookmarkAction.Delete(bookmark))
    )
}
