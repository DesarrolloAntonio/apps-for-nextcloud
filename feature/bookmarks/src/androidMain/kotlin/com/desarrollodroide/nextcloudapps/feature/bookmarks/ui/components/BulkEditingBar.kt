package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

@Composable
fun BulkEditingBar(
    selectedCount: Int,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onDelete: () -> Unit,
    onMoveToFolder: () -> Unit,
    onAddTags: () -> Unit,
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
            IconButton(onClick = onClearSelection, modifier = Modifier.testTag("bm_bulk_cancel")) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.bookmarks_cancel_selection)
                )
            }

            Text(
                text = pluralStringResource(R.plurals.bookmarks_selected_count, selectedCount, selectedCount),
                fontWeight = FontWeight.Medium,
                fontSize = 16.sp,
                modifier = Modifier.weight(1f)
            )

            IconButton(onClick = onSelectAll, modifier = Modifier.testTag("bm_bulk_select_all")) {
                Icon(
                    imageVector = Icons.Default.SelectAll,
                    contentDescription = stringResource(R.string.bookmarks_select_all)
                )
            }

            if (allowsEditing) {
                IconButton(onClick = onAddTags, modifier = Modifier.testTag("bm_bulk_add_tags")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Label,
                        contentDescription = stringResource(R.string.bookmarks_add_tags)
                    )
                }

                IconButton(onClick = onMoveToFolder, modifier = Modifier.testTag("bm_bulk_move")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.DriveFileMove,
                        contentDescription = stringResource(UiR.string.common_move_to_folder)
                    )
                }

                IconButton(onClick = onDelete, modifier = Modifier.testTag("bm_bulk_delete")) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.bookmarks_delete_selected),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}
