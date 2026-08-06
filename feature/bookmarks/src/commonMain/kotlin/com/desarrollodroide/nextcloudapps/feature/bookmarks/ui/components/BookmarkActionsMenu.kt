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
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkAction
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuDivider
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark

/**
 * Las acciones del menú de un marcador, en un solo sitio.
 *
 * Antes vivían duplicadas en [BookmarkCard] y [BookmarkGridCard], y ya habían
 * divergido: la rejilla se había quedado sin "Share" y llamaba "Open"/"Move" a lo
 * que la lista llamaba "Open in browser"/"Move to folder".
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
            text = "Restore",
            icon = Icons.Default.Restore,
            accent = AppMenuAccent.Green,
            onClick = act(BookmarkAction.Restore(bookmark))
        )
        AppDropdownMenuDivider()
        AppDropdownMenuItem(
            text = "Delete permanently",
            icon = Icons.Default.DeleteForever,
            isDestructive = true,
            badge = "Permanent",
            onClick = act(BookmarkAction.DeletePermanently(bookmark))
        )
        return
    }

    AppDropdownMenuItem(
        text = "Details",
        icon = Icons.Default.Info,
        accent = AppMenuAccent.Blue,
        onClick = act(BookmarkAction.Details(bookmark))
    )
    AppDropdownMenuItem(
        text = "Open in browser",
        icon = Icons.AutoMirrored.Filled.OpenInNew,
        accent = AppMenuAccent.Teal,
        onClick = act(BookmarkAction.OpenInBrowser(bookmark))
    )
    AppDropdownMenuItem(
        text = "Edit",
        icon = Icons.Default.Edit,
        accent = AppMenuAccent.Green,
        onClick = act(BookmarkAction.Edit(bookmark))
    )
    AppDropdownMenuItem(
        text = "Copy URL",
        icon = Icons.Default.ContentCopy,
        accent = AppMenuAccent.Grey,
        onClick = act(BookmarkAction.CopyUrl(bookmark))
    )
    AppDropdownMenuItem(
        text = "Share",
        icon = Icons.Default.Share,
        accent = AppMenuAccent.Purple,
        onClick = act(BookmarkAction.Share(bookmark))
    )
    AppDropdownMenuItem(
        text = "Move to folder",
        icon = Icons.AutoMirrored.Filled.DriveFileMove,
        accent = AppMenuAccent.Orange,
        onClick = act(BookmarkAction.MoveToFolder(bookmark))
    )
    AppDropdownMenuDivider()
    AppDropdownMenuItem(
        text = "Delete",
        icon = Icons.Default.Delete,
        isDestructive = true,
        onClick = act(BookmarkAction.Delete(bookmark))
    )
}
