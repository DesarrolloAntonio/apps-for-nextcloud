package com.desarrollodroide.nextcloudapps.feature.settings.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.common.constants.ThemeMode
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.SettingsRepository
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.settings.ui.screens.SettingsState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val sessionUseCase: SessionUseCase
) : ViewModel() {
    
    private val logger = Logger.withTag("SettingsViewModel")
    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state.asStateFlow()
    
    init {
        loadSettings()
    }
    
    private fun loadSettings() {
        viewModelScope.launch {
            settingsRepository.getThemeMode().collect { themeMode ->
                _state.update { 
                    it.copy(isDarkMode = themeMode == ThemeMode.DARK) 
                }
            }
        }
    }
    
    fun toggleTheme() {
        viewModelScope.launch {
            val newTheme = if (state.value.isDarkMode) ThemeMode.LIGHT else ThemeMode.DARK
            settingsRepository.setThemeMode(newTheme)
            logger.d { "Theme changed to: $newTheme" }
        }
    }
    
    fun logout() {
        viewModelScope.launch {
            try {
                _state.update { it.copy(isLoading = true) }
                sessionUseCase.logout()
                logger.d { "User logged out successfully" }
                _state.update { 
                    it.copy(
                        isLoading = false,
                        shouldNavigateToLogin = true
                    )
                }
            } catch (e: Exception) {
                logger.e(e) { "Error during logout: ${e.message}" }
                _state.update { it.copy(isLoading = false) }
            }
        }
    }
}
