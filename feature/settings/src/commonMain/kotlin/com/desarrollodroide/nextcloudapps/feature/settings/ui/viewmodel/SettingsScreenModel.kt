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
import kotlinx.coroutines.flow.combine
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
            combine(
                settingsRepository.getThemeMode(),
                settingsRepository.getUseDynamicColors(),
                settingsRepository.getSeedColor()
            ) { themeMode, useDynamicColors, seedColor ->
                Triple(themeMode, useDynamicColors, seedColor)
            }.collect { (themeMode, useDynamicColors, seedColor) ->
                _state.update {
                    it.copy(
                        themeMode = themeMode,
                        isDarkMode = themeMode == ThemeMode.DARK,
                        useDynamicColors = useDynamicColors,
                        seedColor = seedColor
                    )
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

    fun setThemeMode(themeMode: ThemeMode) {
        viewModelScope.launch {
            settingsRepository.setThemeMode(themeMode)
            logger.d { "Theme mode changed to: $themeMode" }
        }
    }

    fun setSeedColor(color: Int) {
        viewModelScope.launch {
            // When selecting a custom color, disable dynamic colors so the seed color takes effect
            settingsRepository.setUseDynamicColors(false)
            settingsRepository.setSeedColor(color)
            logger.d { "Seed color changed to: $color, dynamic colors disabled" }
        }
    }

    fun setUseDynamicColors(useDynamic: Boolean) {
        viewModelScope.launch {
            settingsRepository.setUseDynamicColors(useDynamic)
            logger.d { "Dynamic colors changed to: $useDynamic" }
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
