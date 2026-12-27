package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.adaptive.BookmarkSelectionActions
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** The bar of the list while several bookmarks are being selected. */
@Composable
internal fun BulkEditingBar(
    selectedCount: Int,
    actions: BookmarkSelectionActions,
    modifier: Modifier = Modifier,
    /**
     * False inside the **trash**: delete, move and tag need the row in the local cache, and deleted items are not
     * there. Only *Select all* and *Cancel* are left.
     */
    allowsEditing: Boolean = true
) {
    Surface(
        modifier = modifier.fillMaxWidth().testTag("bm_bulk_bar"),
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // It takes the place of the top bar: the color goes under the status bar, the buttons do not.
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BarIcon(
                icon = Icons.Default.Close,
                contentDescription = stringResource(R.string.bookmarks_cancel_selection),
                testTag = "bm_bulk_cancel",
                onClick = actions.onClear
            )
            Text(
                text = pluralStringResource(R.plurals.bookmarks_selected_count, selectedCount, selectedCount),
                fontWeight = FontWeight.Medium,
                fontSize = 16.sp,
                modifier = Modifier.weight(1f)
            )
            BarIcon(
                icon = Icons.Default.SelectAll,
                contentDescription = stringResource(R.string.bookmarks_select_all),
                testTag = "bm_bulk_select_all",
                onClick = actions.onSelectAll
            )
            if (allowsEditing) {
                BarIcon(
                    icon = Icons.AutoMirrored.Filled.Label,
                    contentDescription = stringResource(R.string.bookmarks_add_tags),
                    testTag = "bm_bulk_add_tags",
                    onClick = actions.onAddTags
                )
                BarIcon(
                    icon = Icons.AutoMirrored.Filled.DriveFileMove,
                    contentDescription = stringResource(UiR.string.common_move_to_folder),
                    testTag = "bm_bulk_move",
                    onClick = actions.onMove
                )
                BarIcon(
                    icon = Icons.Default.Delete,
                    contentDescription = stringResource(R.string.bookmarks_delete_selected),
                    testTag = "bm_bulk_delete",
                    onClick = actions.onDelete,
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun BarIcon(
    icon: ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
    tint: Color = Color.Unspecified
) {
    IconButton(onClick = onClick, modifier = Modifier.testTag(testTag)) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (tint == Color.Unspecified) LocalContentColor.current else tint
        )
    }
}
