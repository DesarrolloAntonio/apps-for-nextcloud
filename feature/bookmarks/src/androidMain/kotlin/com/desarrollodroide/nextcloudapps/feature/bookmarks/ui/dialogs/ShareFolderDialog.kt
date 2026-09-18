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
    var username by rememberSaveable { mutableStateOf("") }
    var newShareCanWrite by rememberSaveable { mutableStateOf(false) }
    var newShareCanShare by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        // Un `Dialog` abre su propia raíz de composición, así que el
        // `testTagsAsResourceId` de MainActivity no llega: sin esto los testTag de
        // dentro son invisibles para UiAutomator aunque se vean en pantalla.
        // `imePadding` + contenido que hace scroll. Con el teclado abierto el diálogo se quedaba
        // cortado por debajo de «Can edit / Can share»: la lista de «Shared with», sus botones de
        // quitar y el propio «Close» caían DETRÁS del teclado y no se llegaba a ellos ni
        // arrastrando —el `Column` de dentro no hacía scroll—. Con la caja de texto enfocada era
        // imposible revocar un permiso (medido en el emulador el 2026-09-03).
        //
        // Las dos cosas hacen falta: sólo con `imePadding` el contenido se aplasta y los controles
        // se solapan; sólo con scroll el diálogo sigue tapado.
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
        title = { Text("Share: $folderTitle") },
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

                // Existing shares list — ya no es un LazyColumn anidado: son items de éste.
                if (shares.isNotEmpty()) {
                    item { HorizontalDivider() }
                    item {
                        Text(
                            text = "Shared with",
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
