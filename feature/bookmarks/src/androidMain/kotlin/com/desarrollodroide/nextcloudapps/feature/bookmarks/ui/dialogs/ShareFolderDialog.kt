package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.model.bookmarks.Share
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.ui.R as UiR

@Composable
fun ShareFolderDialog(
    folderTitle: String,
    shares: List<Share>,
    publicLink: String?,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onShareWithUser: (username: String, canWrite: Boolean, canShare: Boolean) -> Unit,
    onUpdatePermissions: (shareId: Int, canWrite: Boolean, canShare: Boolean) -> Unit,
    onDeleteShare: (shareId: Int) -> Unit,
    onTogglePublicLink: () -> Unit,
    onCopyPublicLink: (String) -> Unit
) {
    var username by rememberSaveable { mutableStateOf("") }
    var newShareCanWrite by rememberSaveable { mutableStateOf(false) }
    var newShareCanShare by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        // A `Dialog` opens its own composition root, so MainActivity's `testTagsAsResourceId` does not reach it:
        // without `exposeTestTags`, UiAutomator does not see the test tags inside.
        //
        // `imePadding` and a scrollable content, both needed: with the keyboard open, without the first the dialog is
        // covered, and without the second the content is squashed and the list of shares cannot be reached.
        modifier = Modifier
            .exposeTestTags()
            .imePadding(),
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Share,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(stringResource(R.string.bookmarks_share, folderTitle)) },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Add share section
                item {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(stringResource(R.string.bookmarks_username_or_group)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    trailingIcon = {
                        if (username.isNotBlank()) {
                            IconButton(onClick = {
                                onShareWithUser(username, newShareCanWrite, newShareCanShare)
                                username = ""
                                newShareCanWrite = false
                                newShareCanShare = false
                            }) {
                                Icon(
                                    Icons.Default.PersonAdd,
                                    contentDescription = stringResource(R.string.bookmarks_add_share)
                                )
                            }
                        }
                    }
                )
                }

                item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = newShareCanWrite,
                            onCheckedChange = { newShareCanWrite = it }
                        )
                        Text(stringResource(UiR.string.common_can_edit), style = MaterialTheme.typography.bodySmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = newShareCanShare,
                            onCheckedChange = { newShareCanShare = it }
                        )
                        Text(stringResource(UiR.string.common_can_share), style = MaterialTheme.typography.bodySmall)
                    }
                }
                }

                item { HorizontalDivider() }

                // Public link section
                item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Link,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = if (publicLink != null)
                            MaterialTheme.colorScheme.primary
                        else
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.bookmarks_public_link),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    if (publicLink != null) {
                        IconButton(
                            onClick = { onCopyPublicLink(publicLink) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = stringResource(R.string.bookmarks_copy_link),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Switch(
                        checked = publicLink != null,
                        onCheckedChange = { onTogglePublicLink() }
                    )
                }
                }

                // Loading indicator
                if (isLoading) {
                    item {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                    }
                }

                // Items of this list and not a nested LazyColumn.
                if (shares.isNotEmpty()) {
                    item { HorizontalDivider() }
                    item {
                        Text(
                            text = stringResource(R.string.bookmarks_shared_with),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    items(shares, key = { it.id }) { share ->
                        ShareItem(
                            share = share,
                            onUpdatePermissions = { canWrite, canShare ->
                                onUpdatePermissions(share.id, canWrite, canShare)
                            },
                            onDelete = { onDeleteShare(share.id) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(UiR.string.common_close))
            }
        }
    )
}

@Composable
private fun ShareItem(
    share: Share,
    onUpdatePermissions: (canWrite: Boolean, canShare: Boolean) -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (share.type == 0) Icons.Default.Person else Icons.Default.Group,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = share.participant,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = { onUpdatePermissions(!share.canWrite, share.canShare) },
            modifier = Modifier.size(28.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = stringResource(
                    if (share.canWrite) UiR.string.common_can_edit else R.string.bookmarks_read_only
                ),
                modifier = Modifier.size(16.dp),
                tint = if (share.canWrite)
                    MaterialTheme.colorScheme.primary
                else
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
            )
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(28.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.bookmarks_remove_share),
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.error
            )
        }
    }
}
