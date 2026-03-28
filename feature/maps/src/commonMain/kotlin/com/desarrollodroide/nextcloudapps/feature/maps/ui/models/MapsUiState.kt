package com.desarrollodroide.nextcloudapps.feature.maps.ui.models

import com.desarrollodroide.nextcloudapps.model.maps.MapFavorite

data class MapsUiState(
    val favorites: List<MapFavorite> = emptyList(),
    val categories: List<String> = emptyList(),
    val selectedFavorite: MapFavorite? = null,
    val selectedCategory: String? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val showAddFavoriteDialog: Boolean = false,
    val editingFavorite: MapFavorite? = null,
    val favoriteToDelete: MapFavorite? = null,
    val snackbarMessage: String? = null
)
