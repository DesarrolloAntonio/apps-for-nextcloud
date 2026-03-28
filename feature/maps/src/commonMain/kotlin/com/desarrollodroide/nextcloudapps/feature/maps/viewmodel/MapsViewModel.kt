package com.desarrollodroide.nextcloudapps.feature.maps.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.maps.GetFavoritesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.maps.ManageFavoritesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.maps.ui.models.MapsUiState
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.maps.MapFavorite
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MapsViewModel(
    private val getFavoritesUseCase: GetFavoritesUseCase,
    private val manageFavoritesUseCase: ManageFavoritesUseCase,
    private val sessionUseCase: SessionUseCase
) : ViewModel() {

    private val logger = Logger.withTag("MapsViewModel")

    private val _uiState = MutableStateFlow(MapsUiState())
    val uiState: StateFlow<MapsUiState> = _uiState.asStateFlow()

    private var currentAccount: NextcloudAccount? = null

    init {
        loadCurrentAccount()
    }

    private fun loadCurrentAccount() {
        viewModelScope.launch {
            currentAccount = sessionUseCase.getCurrentSession()
            currentAccount?.let {
                loadFavorites()
            } ?: run {
                _uiState.update { it.copy(error = "No active session found") }
            }
        }
    }

    // region Favorites

    fun loadFavorites() {
        val account = currentAccount ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            getFavoritesUseCase(account).fold(
                onSuccess = { favorites ->
                    val categories = favorites.map { it.category }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .sorted()

                    _uiState.update {
                        it.copy(
                            favorites = favorites,
                            categories = categories,
                            isLoading = false
                        )
                    }
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(
                            error = exception.message,
                            isLoading = false
                        )
                    }
                }
            )
        }
    }

    fun refreshFavorites() {
        loadFavorites()
    }

    fun selectFavorite(favorite: MapFavorite?) {
        _uiState.update { it.copy(selectedFavorite = favorite) }
    }

    fun selectCategory(category: String?) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    val filteredFavorites: List<MapFavorite>
        get() {
            val state = _uiState.value
            return if (state.selectedCategory != null) {
                state.favorites.filter { it.category == state.selectedCategory }
            } else {
                state.favorites
            }
        }

    // endregion

    // region CRUD

    fun showAddFavoriteDialog() {
        _uiState.update { it.copy(showAddFavoriteDialog = true) }
    }

    fun dismissAddFavoriteDialog() {
        _uiState.update { it.copy(showAddFavoriteDialog = false) }
    }

    fun addFavorite(lat: Double, lng: Double, name: String, category: String = "", comment: String = "") {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageFavoritesUseCase.addFavorite(
                account = account,
                lat = lat,
                lng = lng,
                name = name,
                category = category,
                comment = comment
            ).fold(
                onSuccess = {
                    loadFavorites()
                    _uiState.update { it.copy(showAddFavoriteDialog = false) }
                    showSnackbar("Favorite added")
                },
                onFailure = { e ->
                    showSnackbar("Failed to add favorite: ${e.message}")
                }
            )
        }
    }

    fun showEditFavorite(favorite: MapFavorite) {
        _uiState.update { it.copy(editingFavorite = favorite) }
    }

    fun dismissEditFavorite() {
        _uiState.update { it.copy(editingFavorite = null) }
    }

    fun editFavorite(
        id: Int,
        name: String? = null,
        category: String? = null,
        comment: String? = null,
        lat: Double? = null,
        lng: Double? = null
    ) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageFavoritesUseCase.editFavorite(
                account = account,
                id = id,
                name = name,
                category = category,
                comment = comment,
                lat = lat,
                lng = lng
            ).fold(
                onSuccess = {
                    loadFavorites()
                    _uiState.update { it.copy(editingFavorite = null) }
                    showSnackbar("Favorite updated")
                },
                onFailure = { e ->
                    showSnackbar("Failed to update favorite: ${e.message}")
                }
            )
        }
    }

    fun showDeleteFavorite(favorite: MapFavorite) {
        _uiState.update { it.copy(favoriteToDelete = favorite) }
    }

    fun dismissDeleteFavorite() {
        _uiState.update { it.copy(favoriteToDelete = null) }
    }

    fun deleteFavorite(id: Int) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageFavoritesUseCase.deleteFavorite(account, id).fold(
                onSuccess = {
                    loadFavorites()
                    _uiState.update {
                        it.copy(
                            favoriteToDelete = null,
                            selectedFavorite = if (it.selectedFavorite?.id == id) null else it.selectedFavorite
                        )
                    }
                    showSnackbar("Favorite deleted")
                },
                onFailure = { e ->
                    showSnackbar("Failed to delete favorite: ${e.message}")
                }
            )
        }
    }

    // endregion

    // region Snackbar

    private fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    // endregion
}
