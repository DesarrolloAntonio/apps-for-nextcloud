package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.model.bookmarks.Share
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags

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
    var username by remember { mutableStateOf("") }
    var newShareCanWrite by remember { mutableStateOf(false) }
    var newShareCanShare by remember { mutableStateOf(false) }

    AlertDialog(
        // Un `Dialog` abre su propia raíz de composición, así que el
        // `testTagsAsResourceId` de MainActivity no llega: sin esto los testTag de
        // dentro son invisibles para UiAutomator aunque se vean en pantalla.
        modifier = Modifier.exposeTestTags(),
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Share,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Share: $folderTitle") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Add share section
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username or group") },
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
                                Icon(Icons.Default.PersonAdd, contentDescription = "Add share")
                            }
                        }
                    }
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = newShareCanWrite,
                            onCheckedChange = { newShareCanWrite = it }
                        )
                        Text("Can edit", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = newShareCanShare,
                            onCheckedChange = { newShareCanShare = it }
                        )
                        Text("Can share", style = MaterialTheme.typography.bodySmall)
                    }
                }

                HorizontalDivider()

                // Public link section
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
                        text = "Public link",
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
                                contentDescription = "Copy link",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Switch(
                        checked = publicLink != null,
                        onCheckedChange = { onTogglePublicLink() }
                    )
                }

                // Loading indicator
                if (isLoading) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                }

                // Existing shares list
                if (shares.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "Shared with",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.heightIn(max = 200.dp)
                    ) {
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
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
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
                contentDescription = if (share.canWrite) "Can edit" else "Read only",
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
                contentDescription = "Remove share",
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.error
            )
        }
    }
}
