package com.desarrollodroide.nextcloudapps.feature.deck.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.CustomFloatingActionButton
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.EmptyBoardsContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.components.ErrorContent
import com.desarrollodroide.nextcloudapps.feature.deck.ui.dialogs.CreateBoardDialog
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.DeckViewModel
import com.desarrollodroide.nextcloudapps.feature.deck.utils.ColorUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeckBoardsScreen(
    viewModel: DeckViewModel,
    onBoardClick: (Long) -> Unit,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showCreateBoardDialog by remember { mutableStateOf(false) }
    
    Scaffold(
        containerColor = Color(0xFFF3F6FF), // Color exacto RGB(243, 246, 255) del medidor
        topBar = {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)),
                color = Color.White,
                shadowElevation = 2.dp
            ) {
                Column {
                    TopAppBar(
                        title = {
                            Text(
                                text = "Boards",
                                fontSize = 28.sp, // Aumentado aún más el tamaño
                                fontWeight = FontWeight(900), // Peso máximo numérico (900 = Black)
                                color = Color(0xFF000000), // Negro puro para más contraste
                                letterSpacing = (-0.5).sp
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = onBackClick) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = Color(0xFF1C1B1F)
                                )
                            }
                        },
                        actions = {
                            CustomFloatingActionButton(
                                icon = Icons.Default.Add,
                                onClick = { showCreateBoardDialog = true },
                                contentDescription = "Add Board",
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .size(40.dp) // Tamaño más pequeño para el TopBar
                            )
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.White
                        )
                    )
                    
                    // Search bar
                    TextField(
                        value = uiState.searchQuery,
                        onValueChange = { viewModel.updateSearchQuery(it) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 12.dp),
                        placeholder = { 
                            Text(
                                text = "Search boards...",
                                color = Color(0xFF9E9E9E)
                            ) 
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = "Search",
                                tint = Color(0xFF9E9E9E)
                            )
                        },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color(0xFFF5F5F5),
                            unfocusedContainerColor = Color(0xFFF5F5F5),
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true
                    )
                }
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                
                uiState.error != null -> {
                    ErrorContent(
                        error = uiState.error!!,
                        onRetry = { viewModel.loadBoards() }
                    )
                }
                
                uiState.boards.isEmpty() -> {
                    EmptyBoardsContent(
                        onCreateBoard = { showCreateBoardDialog = true }
                    )
                }
                
                else -> {
                    val filteredBoards = if (uiState.searchQuery.isEmpty()) {
                        uiState.boards.filter { !it.archived }
                    } else {
                        uiState.boards.filter { board ->
                            !board.archived && board.title.contains(uiState.searchQuery, ignoreCase = true)
                        }
                    }
                    
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal = 16.dp,
                            vertical = 16.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Próximas tarjetas card
                        item {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { /* TODO: Navigate to upcoming tasks */ },
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = Color(0xFF0082C9) // Azul Nextcloud
                                ),
                                elevation = CardDefaults.cardElevation(
                                    defaultElevation = 0.dp
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Schedule,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "Próximas tarjetas",
                                            color = Color.White,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "Ver todas las tarjetas próximas",
                                            color = Color.White.copy(alpha = 0.8f),
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                        }
                        
                        // Lista de boards con el diseño original mejorado
                        items(
                            items = filteredBoards,
                            key = { it.id }
                        ) { board ->
                            BoardCardImproved(
                                board = board,
                                onClick = { onBoardClick(board.id) }
                            )
                        }
                    }
                }
            }
        }
    }
    
    if (showCreateBoardDialog) {
        CreateBoardDialog(
            onDismiss = { showCreateBoardDialog = false },
            onCreate = { title, color ->
                viewModel.createNewBoard(title, color)
                showCreateBoardDialog = false
            }
        )
    }
}

@Composable
private fun BoardCardImproved(
    board: com.desarrollodroide.nextcloudapps.model.deck.Board,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 0.dp // Sin elevación como solicitado
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Board icon with color background (diseño original)
            Surface(
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(12.dp),
                color = ColorUtils.parseColorString(board.color).copy(alpha = 0.15f)
            ) {
                Box(
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Dashboard,
                        contentDescription = null,
                        tint = ColorUtils.parseColorString(board.color),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            // Board info
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = board.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold, // Más bold/prominente
                    color = Color(0xFF000000) // Negro puro para más contraste
                )

                Spacer(modifier = Modifier.height(4.dp))

                // Members info
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Group,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = Color(0xFF757575)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = when {
                            board.users.isNotEmpty() -> "${board.users.size} members"
                            board.shared > 0 -> "${board.shared} shared"
                            else -> "Personal"
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal, // Peso normal
                        color = Color(0xFF757575) // Gris para menos prominencia
                    )
                }
            }

            // Menú de tres puntos añadido
            IconButton(
                onClick = { /* TODO: Show board menu */ },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Board menu",
                    tint = Color(0xFF757575)
                )
            }
        }
    }
}