package com.desarrollodroide.nextcloudapps.feature.settings.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.common.constants.ThemeMode
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.SettingsRepository
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.SyncPendingBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.SyncPendingOperationsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.SyncNotesUseCase
import com.desarrollodroide.nextcloudapps.feature.settings.ui.screens.SettingsState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val sessionUseCase: SessionUseCase,
    private val syncNotesUseCase: SyncNotesUseCase,
    private val syncPendingBookmarksUseCase: SyncPendingBookmarksUseCase,
    private val syncPendingOperationsUseCase: SyncPendingOperationsUseCase
) : ViewModel() {

    private val logger = Logger.withTag("SettingsViewModel")
    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    init {
        loadSettings()
        observePendingOfflineChanges()
    }

    /**
     * COMMON-7: el logout borra las bases de datos locales, y con ellas la cola de cambios hechos
     * sin red que todavía no han llegado al servidor. Se cuentan aquí para poder avisar en el
     * diálogo en vez de destruirlos en silencio.
     *
     * Deck no necesita cuenta (su cola es global); Notes y Bookmarks sí, y si no hay sesión no hay
     * nada pendiente que perder.
     */
    private fun observePendingOfflineChanges() {
        viewModelScope.launch {
            val account = sessionUseCase.getCurrentSession() ?: return@launch
            combine(
                syncPendingOperationsUseCase.observePendingSyncCount(),
                syncNotesUseCase.observePendingSyncCount(account),
                syncPendingBookmarksUseCase.observePendingSyncCount(account)
            ) { deck, notes, bookmarks -> deck + notes + bookmarks }
                .collect { total -> _state.update { it.copy(pendingOfflineChanges = total) } }
        }
    }

    private fun loadSettings() {
        viewModelScope.launch {
            combine(
                settingsRepository.getThemeMode(),
                settingsRepository.getUseDynamicColors(),
                settingsRepository.getSeedColor(),
                settingsRepository.getUseBlurEffects()
            ) { themeMode, useDynamicColors, seedColor, useBlurEffects ->
                AppearanceSettings(themeMode, useDynamicColors, seedColor, useBlurEffects)
            }.collect { appearance ->
                _state.update {
                    it.copy(
                        themeMode = appearance.themeMode,
                        isDarkMode = appearance.themeMode == ThemeMode.DARK,
                        useDynamicColors = appearance.useDynamicColors,
                        seedColor = appearance.seedColor,
                        useBlurEffects = appearance.useBlurEffects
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

    fun setUseBlurEffects(useBlur: Boolean) {
        viewModelScope.launch {
            settingsRepository.setUseBlurEffects(useBlur)
            logger.d { "Blur effects changed to: $useBlur" }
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

/** Sólo para juntar los cuatro flujos de apariencia sin recurrir a tuplas anónimas. */
private data class AppearanceSettings(
    val themeMode: ThemeMode,
    val useDynamicColors: Boolean,
    val seedColor: Int?,
    val useBlurEffects: Boolean
)
