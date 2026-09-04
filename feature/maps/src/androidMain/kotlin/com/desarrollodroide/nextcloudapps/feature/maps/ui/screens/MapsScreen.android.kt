package com.desarrollodroide.nextcloudapps.feature.maps.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.maps.ui.components.FavoriteCard
import com.desarrollodroide.nextcloudapps.feature.maps.ui.components.getCategoryColor
import com.desarrollodroide.nextcloudapps.feature.maps.viewmodel.MapsViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.GradientBackground
import com.desarrollodroide.nextcloudapps.feature.ui.components.ErrorContent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapsScreen(
    viewModel: MapsViewModel,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    var isRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.isLoading) {
        if (!uiState.isLoading) isRefreshing = false
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        // Sin degradado de fondo, como el resto de la app.

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text("Maps", fontWeight = FontWeight.Bold)
                    },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent
                    )
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { viewModel.showAddFavoriteDialog() },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Default.Add, "Add favorite")
                }
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                when {
                    uiState.isLoading && uiState.favorites.isEmpty() -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    uiState.error != null && uiState.favorites.isEmpty() -> {
                        ErrorContent(error = uiState.error!!, onRetry = viewModel::refreshFavorites)
                    }

                    else -> {
                        val pullToRefreshState = rememberPullToRefreshState()

                        PullToRefreshBox(
                            isRefreshing = isRefreshing,
                            onRefresh = {
                                isRefreshing = true
                                viewModel.refreshFavorites()
                            },
                            state = pullToRefreshState,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Category chips
                                if (uiState.categories.isNotEmpty()) {
                                    item {
                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            item {
                                                FilterChip(
                                                    selected = uiState.selectedCategory == null,
                                                    onClick = { viewModel.selectCategory(null) },
                                                    label = { Text("All (${uiState.favorites.size})") }
                                                )
                                            }
                                            items(uiState.categories) { category ->
                                                val count = uiState.favorites.count { it.category == category }
                                                FilterChip(
                                                    selected = uiState.selectedCategory == category,
                                                    onClick = { viewModel.selectCategory(category) },
                                                    label = { Text("$category ($count)") },
                                                    colors = FilterChipDefaults.filterChipColors(
                                                        selectedContainerColor = getCategoryColor(category).copy(alpha = 0.2f)
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }

                                // Favorites list
                                val displayFavorites = viewModel.filteredFavorites
                                items(displayFavorites, key = { it.id }) { favorite ->
                                    FavoriteCard(
                                        favorite = favorite,
                                        isSelected = uiState.selectedFavorite?.id == favorite.id,
                                        onClick = { viewModel.selectFavorite(favorite) },
                                        onEdit = { viewModel.showEditFavorite(favorite) },
                                        onDelete = { viewModel.showDeleteFavorite(favorite) }
                                    )
                                }

                                if (displayFavorites.isEmpty() && !uiState.isLoading) {
                                    item {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 48.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Icon(
                                                    Icons.Default.Place,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(48.dp),
                                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                                                )
                                                Spacer(Modifier.height(16.dp))
                                                Text(
                                                    "No favorites yet",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                                )
                                                Text(
                                                    "Add your first favorite location",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Add favorite dialog
        if (uiState.showAddFavoriteDialog) {
            AddFavoriteDialog(
                onDismiss = viewModel::dismissAddFavoriteDialog,
                onSave = { name, lat, lng, category, comment ->
                    viewModel.addFavorite(lat, lng, name, category, comment)
                }
            )
        }

        // Edit favorite dialog
        uiState.editingFavorite?.let { fav ->
            EditFavoriteDialog(
                favorite = fav,
                onDismiss = viewModel::dismissEditFavorite,
                onSave = { name, category, comment ->
                    viewModel.editFavorite(fav.id, name = name, category = category, comment = comment)
                }
            )
        }

        // Delete confirmation
        uiState.favoriteToDelete?.let { fav ->
            AlertDialog(
                onDismissRequest = viewModel::dismissDeleteFavorite,
                title = { Text("Delete favorite?") },
                text = { Text("Are you sure you want to delete \"${fav.name}\"?") },
                confirmButton = {
                    TextButton(
                        onClick = { viewModel.deleteFavorite(fav.id) },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) { Text("Delete") }
                },
                dismissButton = {
                    TextButton(onClick = viewModel::dismissDeleteFavorite) { Text("Cancel") }
                }
            )
        }
    }
}

// region Dialogs

@Composable
private fun AddFavoriteDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, lat: Double, lng: Double, category: String, comment: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var lat by remember { mutableStateOf("") }
    var lng by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var comment by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Favorite") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = lat,
                        onValueChange = { lat = it },
                        label = { Text("Latitude") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lng,
                        onValueChange = { lng = it },
                        label = { Text("Longitude") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Comment") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val latVal = lat.toDoubleOrNull() ?: 0.0
                    val lngVal = lng.toDoubleOrNull() ?: 0.0
                    onSave(name, latVal, lngVal, category, comment)
                },
                enabled = name.isNotBlank() && lat.toDoubleOrNull() != null && lng.toDoubleOrNull() != null
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun EditFavoriteDialog(
    favorite: com.desarrollodroide.nextcloudapps.model.maps.MapFavorite,
    onDismiss: () -> Unit,
    onSave: (name: String, category: String, comment: String) -> Unit
) {
    var name by remember { mutableStateOf(favorite.name) }
    var category by remember { mutableStateOf(favorite.category) }
    var comment by remember { mutableStateOf(favorite.comment) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Favorite") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Comment") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name, category, comment) },
                enabled = name.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

// endregion
