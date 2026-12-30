package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.adaptive

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksUiState
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.canManage
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuDivider
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What can be done with a folder of the tree. */
data class FolderActions(
    val onClick: (Folder) -> Unit,
    val onDetails: (Folder) -> Unit,
    /** Ticks it, or takes the tick away. With the first one the selection starts. */
    val onSelect: (Folder) -> Unit,
    val onShare: (Folder) -> Unit,
    val onRename: (Folder) -> Unit,
    val onMove: (Folder) -> Unit,
    val onDelete: (Folder) -> Unit
)

/** A folder of the sidebar and, when it is expanded, the ones inside it. */
@Composable
internal fun FolderTreeItem(
    folder: Folder,
    state: BookmarksUiState,
    actions: FolderActions,
    level: Int = 0,
    shape: Shape = MaterialTheme.shapes.medium
) {
    // Saveable: plain `remember` is lost when the side pane is unmounted (e.g. when entering a folder on a phone) and
    // the folder would come back collapsed. It is keyed by position, which here is the folder id: the `key` of
    // `itemsIndexed` and `key(child.id)` in the children.
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    val children = folder.children.orEmpty()
    val canManage = state.canManage(folder)
    val isOpen = state.selectedFolder?.id == folder.id
    val isTicked = folder.id in state.selectedFolders

    FolderRow(
        folderId = folder.id,
        isOpen = isOpen,
        isTicked = isTicked,
        // In selection mode, tapping the row of a folder owned by someone else does not select it.
        onClick = {
            when {
                !state.isFolderSelectionMode -> actions.onClick(folder)
                canManage -> actions.onSelect(folder)
            }
        },
        level = level,
        shape = shape
    ) {
        if (state.isFolderSelectionMode) {
            // The server rejects deleting or moving a read-only folder shared with you, so it cannot go in a batch.
            // The checkbox stays visible but disabled: removing it would misalign the list.
            Checkbox(
                checked = isTicked,
                onCheckedChange = { actions.onSelect(folder) },
                enabled = canManage,
                // 40dp touch target: at 24dp it is hard to hit with a finger.
                modifier = Modifier.size(40.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        FolderName(folder.title, isOpen, showsInside = isExpanded && children.isNotEmpty())
        if (children.isNotEmpty()) {
            ExpandButton(folder.id, isOpen, isExpanded, onClick = { isExpanded = !isExpanded })
        }
        FolderCount(state.folderCounts[folder.id] ?: 0, isOpen)
        FolderMenu(folder, isOpen, canManage, actions)
    }

    AnimatedVisibility(visible = isExpanded && children.isNotEmpty()) {
        Column(
            modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            children.forEach { child ->
                key(child.id) { FolderTreeItem(child, state, actions, level = level + 1) }
            }
        }
    }
}

@Composable
private fun FolderRow(
    folderId: Int,
    isOpen: Boolean,
    isTicked: Boolean,
    onClick: () -> Unit,
    level: Int,
    shape: Shape,
    content: @Composable RowScope.() -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bm_folder_row_$folderId")
            .padding(start = (level * 16).dp),
        color = when {
            isTicked -> MaterialTheme.colorScheme.secondaryContainer
            isOpen -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        shape = shape
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

/**
 * The icon and the name.
 *
 * There is no chevron before them: it would shift the expandable rows to the right and make them LOOK nested. The
 * control to expand lives at the trailing edge.
 */
@Composable
private fun RowScope.FolderName(name: String, isOpen: Boolean, showsInside: Boolean) {
    val colors = MaterialTheme.colorScheme
    Icon(
        imageVector = if (showsInside) Icons.Default.FolderOpen else Icons.Default.Folder,
        contentDescription = null,
        tint = if (isOpen) colors.onPrimaryContainer else colors.primary
    )
    Spacer(modifier = Modifier.width(12.dp))
    Text(
        text = name,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.weight(1f),
        color = if (isOpen) colors.onPrimaryContainer else colors.onSurface
    )
}

@Composable
private fun ExpandButton(folderId: Int, isOpen: Boolean, isExpanded: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    IconButton(
        onClick = onClick,
        // 40dp touch target: at 24dp it is hard to hit with a finger. The icon stays at 18dp.
        modifier = Modifier
            .size(40.dp)
            .testTag("bm_folder_chevron_$folderId")
    ) {
        Icon(
            imageVector = if (isExpanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
            contentDescription = stringResource(
                if (isExpanded) UiR.string.common_collapse else UiR.string.common_expand
            ),
            modifier = Modifier.size(18.dp),
            tint = if (isOpen) colors.onPrimaryContainer else colors.onSurface.copy(alpha = 0.5f)
        )
    }
    Spacer(modifier = Modifier.width(4.dp))
}

@Composable
private fun FolderCount(count: Int, isOpen: Boolean) {
    if (count == 0) return
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isOpen) colors.onPrimaryContainer.copy(alpha = 0.15f) else colors.primary.copy(alpha = 0.1f)
    ) {
        Text(
            text = count.toString(),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            color = if (isOpen) colors.onPrimaryContainer else colors.primary
        )
    }
    Spacer(modifier = Modifier.width(4.dp))
}

@Composable
private fun FolderMenu(folder: Folder, isOpen: Boolean, canManage: Boolean, actions: FolderActions) {
    RowMenu(isSelected = isOpen, testTag = "bm_folder_menu_${folder.id}") { close ->
        // When actions are missing, say WHY: otherwise the app looks broken.
        if (!canManage) {
            AppDropdownMenuItem(
                text = folder.userDisplayName?.let { stringResource(R.string.bookmarks_shared_by_read_only, it) }
                    ?: stringResource(R.string.bookmarks_shared_with_you_read_only),
                icon = Icons.Default.Lock,
                accent = AppMenuAccent.Blue,
                enabled = false,
                onClick = {}
            )
            AppDropdownMenuDivider()
        }
        AppDropdownMenuItem(
            text = stringResource(UiR.string.common_details),
            icon = Icons.Default.Info,
            accent = AppMenuAccent.Blue,
            onClick = { close(); actions.onDetails(folder) }
        )
        if (canManage) {
            AppDropdownMenuItem(
                text = stringResource(R.string.bookmarks_select),
                icon = Icons.Default.CheckBox,
                accent = AppMenuAccent.Teal,
                onClick = { close(); actions.onSelect(folder) }
            )
            AppDropdownMenuItem(
                text = stringResource(UiR.string.common_share),
                icon = Icons.Default.Share,
                accent = AppMenuAccent.Purple,
                onClick = { close(); actions.onShare(folder) }
            )
            AppDropdownMenuDivider()
            AppDropdownMenuItem(
                text = stringResource(UiR.string.common_rename),
                icon = Icons.Default.Edit,
                accent = AppMenuAccent.Green,
                onClick = { close(); actions.onRename(folder) }
            )
            AppDropdownMenuItem(
                text = stringResource(UiR.string.common_move),
                icon = Icons.AutoMirrored.Filled.DriveFileMove,
                accent = AppMenuAccent.Orange,
                onClick = { close(); actions.onMove(folder) }
            )
            AppDropdownMenuDivider()
            AppDropdownMenuItem(
                text = stringResource(UiR.string.common_delete),
                icon = Icons.Default.Delete,
                isDestructive = true,
                onClick = { close(); actions.onDelete(folder) }
            )
        }
    }
}

/** The ⋮ of a row of the sidebar. [items] closes the menu before doing what was pressed. */
@Composable
internal fun RowMenu(isSelected: Boolean, testTag: String, items: @Composable (close: () -> Unit) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box {
        IconButton(
            onClick = { isOpen = true },
            // 40dp touch target: at 24dp it is hard to hit with a finger. The icon stays at 18dp.
            modifier = Modifier
                .size(40.dp)
                .testTag(testTag)
        ) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = stringResource(UiR.string.common_more_options),
                modifier = Modifier.size(18.dp),
                tint = if (isSelected) {
                    colors.onPrimaryContainer.copy(alpha = 0.7f)
                } else {
                    colors.onSurface.copy(alpha = 0.5f)
                }
            )
        }
        AppDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) { items { isOpen = false } }
    }
}
