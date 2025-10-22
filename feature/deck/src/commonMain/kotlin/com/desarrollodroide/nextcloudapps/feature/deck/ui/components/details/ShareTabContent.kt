package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.model.deck.AclRule
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Owner

@Composable
fun ShareTabContent(
    board: Board,
    onShareWithUser: (String) -> Unit,
    onRemoveUser: (AclRule) -> Unit,
    onUpdatePermissions: (AclRule, Boolean, Boolean, Boolean) -> Unit,
    onTransferOwnership: (AclRule) -> Unit
) {
    var shareText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Share board with a user, group or team ...",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            OutlinedTextField(
                value = shareText,
                onValueChange = { shareText = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                placeholder = { Text("Name or email") },
                trailingIcon = {
                    IconButton(
                        onClick = {
                            if (shareText.isNotBlank()) {
                                onShareWithUser(shareText)
                                shareText = ""
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = "Share"
                        )
                    }
                },
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    focusedIndicatorColor = MaterialTheme.colorScheme.primary,
                    unfocusedIndicatorColor = Color.Transparent
                )
            )
        }

        item {
            OwnerItem(owner = board.owner)
        }

        if (board.acl.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No shared users yet",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(board.acl) { acl ->
                SharedUserItem(
                    acl = acl,
                    onRemove = { onRemoveUser(acl) },
                    onUpdatePermissions = { canEdit, canShare, canManage -> 
                        onUpdatePermissions(acl, canEdit, canShare, canManage)
                    },
                    onTransferOwnership = { onTransferOwnership(acl) }
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "Related resources",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                modifier = Modifier.padding(vertical = 8.dp)
            )

            Text(
                text = "Anything shared with the same group of people will show up here",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun OwnerItem(
    owner: Owner
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(getUserColor(owner.uid)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = owner.displayname?.firstOrNull()?.uppercase() ?: "O",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = owner.displayname ?: owner.uid,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 16.sp
            )
            Text(
                text = "Board owner",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SharedUserItem(
    acl: AclRule,
    onRemove: () -> Unit,
    onUpdatePermissions: (canEdit: Boolean, canShare: Boolean, canManage: Boolean) -> Unit,
    onTransferOwnership: () -> Unit
) {
    var canEdit by remember { mutableStateOf(acl.permissionEdit) }
    var showMenu by remember { mutableStateOf(false) }
    var showTransferDialog by remember { mutableStateOf(false) }
    val isGroup = acl.type == 1

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isGroup) {
            Icon(
                imageVector = Icons.Default.Group,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(getUserColor(acl.participant.uid)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = acl.participant.displayname?.firstOrNull()?.uppercase() ?: "U",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }
        }

        Spacer(modifier = Modifier.width(16.dp))

        Text(
            text = if (isGroup)
                "${acl.participant.displayname ?: acl.participant.uid} (Group)"
            else
                acl.participant.displayname ?: acl.participant.uid,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = 16.sp
        )

        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = canEdit,
                onCheckedChange = { 
                    canEdit = it
                    onUpdatePermissions(canEdit, acl.permissionShare, acl.permissionManage)
                }
            )

            Text(
                text = "Can edit",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "More options"
                    )
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    var canShare by remember { mutableStateOf(acl.permissionShare) }
                    var canManage by remember { mutableStateOf(acl.permissionManage) }
                    
                    DropdownMenuItem(
                        text = { Text("Can share") },
                        onClick = {
                            canShare = !canShare
                            onUpdatePermissions(canEdit, canShare, canManage)
                        },
                        leadingIcon = {
                            Checkbox(
                                checked = canShare,
                                onCheckedChange = null
                            )
                        }
                    )
                    
                    DropdownMenuItem(
                        text = { Text("Can manage") },
                        onClick = {
                            canManage = !canManage
                            onUpdatePermissions(canEdit, canShare, canManage)
                        },
                        leadingIcon = {
                            Checkbox(
                                checked = canManage,
                                onCheckedChange = null
                            )
                        }
                    )
                    
                    if (!isGroup) {
                        DropdownMenuItem(
                            text = { Text("Owner") },
                            onClick = {
                                showMenu = false
                                showTransferDialog = true
                            },
                            leadingIcon = {
                                Checkbox(
                                    checked = false,
                                    onCheckedChange = null
                                )
                            }
                        )
                    }
                    
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        onClick = {
                            showMenu = false
                            onRemove()
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    )
                }
            }
        }
    }

    if (showTransferDialog) {
        AlertDialog(
            onDismissRequest = { showTransferDialog = false },
            title = { Text("Transfer the board") },
            text = { 
                Text("Are you sure you want to transfer the board to ${acl.participant.displayname ?: acl.participant.uid}?")
            },
            dismissButton = {
                TextButton(onClick = { showTransferDialog = false }) {
                    Text("Cancel")
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showTransferDialog = false
                        onTransferOwnership()
                    }
                ) {
                    Text("Transfer")
                }
            }
        )
    }
}

private fun getUserColor(uid: String): Color {
    val colors = listOf(
        Color(0xFFE91E63),
        Color(0xFF2196F3),
        Color(0xFFFF9800),
        Color(0xFF4CAF50),
        Color(0xFF9C27B0),
        Color(0xFF00BCD4),
        Color(0xFFFFC107),
        Color(0xFF795548)
    )
    return colors[uid.hashCode().mod(colors.size)]
}
