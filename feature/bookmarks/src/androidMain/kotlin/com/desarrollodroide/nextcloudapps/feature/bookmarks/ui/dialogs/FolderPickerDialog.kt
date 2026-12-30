package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.PreviewBookmarks
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.find
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * Asks for the folder to move something to, going into them one by one.
 *
 * @param canChoose false leaves a folder out, and with it the ones it has inside.
 * @param onFolderSelected -1 is the root.
 */
@Composable
internal fun FolderPickerDialog(
    title: String,
    folders: List<Folder>,
    canChoose: (Folder) -> Boolean,
    onDismiss: () -> Unit,
    onFolderSelected: (Int) -> Unit
) {
    // The ids of the folders gone into. Saveable, like the dialog itself: turning the device recreates the Activity.
    var path by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    val open = path.lastOrNull()?.let { folders.find(it) }
    val inside = (if (open == null) folders else open.children.orEmpty()).filter(canChoose)

    AlertDialog(
        // A `Dialog` opens its own composition root, so MainActivity's `testTagsAsResourceId`
        // does not reach it: without this, the test tags inside are invisible to UiAutomator even
        // though they are on screen.
        modifier = Modifier.exposeTestTags(),
        onDismissRequest = onDismiss,
        title = { PickerTitle(open?.title ?: title, onUp = { path = path.dropLast(1) }.takeIf { open != null }) },
        text = {
            Column {
                HereRow(open, onClick = { onFolderSelected(open?.id ?: -1) })
                if (open != null || inside.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(inside) { folder ->
                        val hasChildren = !folder.children.isNullOrEmpty()
                        FolderRow(
                            name = folder.title,
                            hasChildren = hasChildren,
                            onClick = { if (hasChildren) path = path + folder.id else onFolderSelected(folder.id) }
                        )
                    }
                    if (open != null && inside.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.bookmarks_no_subfolders),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                modifier = Modifier.padding(12.dp),
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) }
        }
    )
}

/** @param onUp null at the root: there is no arrow. */
@Composable
private fun PickerTitle(text: String, onUp: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (onUp != null) {
            IconButton(onClick = onUp, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(UiR.string.common_back),
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(text = text, fontSize = 18.sp)
    }
}

/** Chooses where one is: the [open] folder, or the root. */
@Composable
private fun HereRow(open: Folder?, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    PickerRow(
        icon = if (open == null) Icons.Default.Home else Icons.Default.Check,
        iconTint = primary,
        onClick = onClick
    ) {
        Text(
            text = stringResource(
                if (open == null) R.string.bookmarks_root_folder else R.string.bookmarks_select_this_folder
            ),
            color = if (open == null) Color.Unspecified else primary,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun FolderRow(name: String, hasChildren: Boolean, onClick: () -> Unit) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    PickerRow(icon = Icons.Default.Folder, iconTint = onSurface.copy(alpha = 0.6f), onClick = onClick) {
        Text(text = name, modifier = Modifier.weight(1f))
        if (hasChildren) {
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = stringResource(R.string.bookmarks_has_subfolders),
                modifier = Modifier.size(20.dp),
                tint = onSurface.copy(alpha = 0.4f)
            )
        }
    }
}

@Composable
private fun PickerRow(
    icon: ImageVector,
    iconTint: Color,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = iconTint)
            Spacer(modifier = Modifier.width(12.dp))
            content()
        }
    }
}

@ThemePreviews
@Composable
private fun FolderPickerDialogPreview() {
    AppTheme {
        FolderPickerDialog(
            title = stringResource(R.string.bookmarks_move_bookmark),
            folders = PreviewBookmarks.folders,
            canChoose = { true },
            onDismiss = {},
            onFolderSelected = {}
        )
    }
}
