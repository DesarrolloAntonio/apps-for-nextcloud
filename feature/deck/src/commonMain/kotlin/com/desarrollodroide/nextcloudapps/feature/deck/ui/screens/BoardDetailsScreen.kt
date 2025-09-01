package com.desarrollodroide.nextcloudapps.feature.deck.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.DeckViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.GradientBackground
import com.desarrollodroide.nextcloudapps.feature.ui.components.BottomGradientBackground
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.Permissions
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
fun BoardDetailsScreen(
    boardId: Long,
    viewModel: DeckViewModel,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val board = uiState.boards.find { it.id == boardId }
    
    board?.let {
        BoardDetailsContent(
            board = it,
            onBackClick = onBackClick,
            onShareWithUser = { /* TODO */ },
            onDeleteLabel = { /* TODO */ },
            onRestoreItem = { /* TODO */ }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BoardDetailsContent(
    board: Board,
    onBackClick: () -> Unit,
    onShareWithUser: (String) -> Unit,
    onDeleteLabel: (String) -> Unit,
    onRestoreItem: (Long) -> Unit
) {
    var selectedTabIndex by remember { mutableStateOf(0) }
    val tabs = listOf("Share", "Labels", "Deleted items", "Activity")
    
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Background gradients
        GradientBackground()
        
        // Bottom gradient
        BottomGradientBackground(
            modifier = Modifier.align(Alignment.BottomCenter)
        )
        
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = board.title,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = onBackClick) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
                    )
                )
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                // Tab Row
                TabRow(
                    selectedTabIndex = selectedTabIndex,
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTabIndex == index,
                            onClick = { selectedTabIndex = index },
                            text = { 
                                Text(
                                    text = title,
                                    fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            icon = {
                                when (index) {
                                    0 -> Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(20.dp))
                                    1 -> Icon(Icons.AutoMirrored.Filled.Label, contentDescription = null, modifier = Modifier.size(20.dp))
                                    2 -> Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(20.dp))
                                    3 -> Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(20.dp))
                                }
                            }
                        )
                    }
                }
                
                // Tab Content
                when (selectedTabIndex) {
                    0 -> ShareTabContent(
                        board = board,
                        onShareWithUser = onShareWithUser
                    )
                    1 -> LabelsTabContent(
                        onDeleteLabel = onDeleteLabel
                    )
                    2 -> DeletedItemsTabContent(
                        onRestoreItem = onRestoreItem
                    )
                    3 -> ActivityTabContent()
                }
            }
        }
    }
}

@Composable
private fun ShareTabContent(
    board: Board,
    onShareWithUser: (String) -> Unit
) {
    var shareText by remember { mutableStateOf("") }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "Share board with a user, group or circle",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        
        // Share input field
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
        
        // Shared users list
        if (board.users.isNotEmpty()) {
            Text(
                text = "Shared with",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            
            LazyColumn {
                items(board.users) { user ->
                    SharedUserItem(user = user)
                }
            }
        }
    }
}

@Composable
private fun SharedUserItem(user: Owner) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // User avatar
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = user.displayname?.firstOrNull()?.uppercase() ?: "U",
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
            
            Spacer(modifier = Modifier.width(12.dp))
            
            // User name
            Text(
                text = user.displayname ?: user.uid,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            
            // Remove button
            IconButton(onClick = { /* TODO: Remove user */ }) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Remove user",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun LabelsTabContent(
    onDeleteLabel: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Empty state for now
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Label,
                    contentDescription = null,
                    modifier = Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "No labels yet",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DeletedItemsTabContent(
    onRestoreItem: (Long) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Empty state for now
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "No deleted items",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ActivityTabContent() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Empty state for now
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    modifier = Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "No activity yet",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Preview
@Composable
fun BoardDetailsContentPreview() {
    MaterialTheme {
        BoardDetailsContent(
            board = Board(
                id = 1,
                title = "Personal",
                owner = Owner(
                    uid = "user1",
                    displayname = "Marta",
                    primaryKey = "user1"
                ),
                color = "#0082c9",
                archived = false,
                labels = emptyList(),
                acl = emptyList(),
                permissions = Permissions(
                    read = true,
                    edit = true,
                    manage = true,
                    share = true
                ),
                users = listOf(
                    Owner(
                        uid = "user1", 
                        displayname = "Marta",
                        primaryKey = "user1"
                    )
                ),
                shared = 1,
                deletedAt = 0,
                lastModified = 0,
                etag = ""
            ),
            onBackClick = {},
            onShareWithUser = {},
            onDeleteLabel = {},
            onRestoreItem = {}
        )
    }
}