package com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.TripbookOnlineUseCase
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.AddressSearchUiState
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Looks for an address on the server. What the chosen one is for is known by the screen. */
class AddressSearchViewModel(private val online: TripbookOnlineUseCase) : ViewModel() {

    private val _uiState = MutableStateFlow(AddressSearchUiState())
    val uiState: StateFlow<AddressSearchUiState> = _uiState.asStateFlow()

    fun setQuery(query: String) = _uiState.update { it.copy(query = query, error = null) }

    fun search() {
        val query = _uiState.value.query
        if (query.isBlank() || _uiState.value.isSearching) return
        _uiState.update { it.copy(isSearching = true, error = null) }
        viewModelScope.launch {
            val result = online.findLocations(query)
            _uiState.update {
                it.copy(
                    isSearching = false,
                    found = result.getOrNull(),
                    error = result.exceptionOrNull()?.failureText(UiMessage.TRIPBOOK_ONLINE_FAILED)
                )
            }
        }
    }

    /** None of what was found: the address stays written, to change it. */
    fun closeFound() = _uiState.update { it.copy(found = null) }

    /** One has been chosen, and there is nothing left to look for. */
    fun clear() = _uiState.update { AddressSearchUiState() }
}
