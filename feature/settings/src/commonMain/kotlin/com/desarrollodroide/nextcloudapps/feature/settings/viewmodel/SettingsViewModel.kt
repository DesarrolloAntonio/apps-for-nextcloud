package com.desarrollodroide.nextcloudapps.feature.settings.viewmodel

import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.ThemeMode
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.SettingsRepository
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.ObservePendingOfflineChangesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.settings.ui.models.SettingsState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val sessionUseCase: SessionUseCase,
    private val observePendingOfflineChangesUseCase: ObservePendingOfflineChangesUseCase
) : ViewModel() {

    private val logger = Logger.withTag("SettingsViewModel")
    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    init {
        loadSettings()
        observeAccount()
    }

    /**
     * Server and username, and what would be lost on logout: it deletes the local databases, and with them the changes
     * made offline that have not been uploaded.
     *
     * It follows the session, because on iOS this ViewModel lives for the whole process and sees several.
     */
    private fun observeAccount() {
        viewModelScope.launch {
            // By its id: learning something else of the same account would start the count again.
            sessionUseCase.sessionState.distinctUntilChangedBy { it?.id }.collectLatest { account ->
                if (account == null) return@collectLatest
                _state.update {
                    it.copy(
                        serverUrl = account.serverUrl,
                        username = account.username,
                        displayName = account.displayName ?: account.username,
                        pendingOfflineChanges = 0
                    )
                }
                observePendingOfflineChangesUseCase.onlyHere(account).collect { total ->
                    _state.update { it.copy(pendingOfflineChanges = total) }
                }
            }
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
                        useDynamicColors = appearance.useDynamicColors,
                        seedColor = appearance.seedColor,
                        useBlurEffects = appearance.useBlurEffects
                    )
                }
            }
        }
    }

    fun setThemeMode(themeMode: ThemeMode) {
        viewModelScope.launch {
            settingsRepository.setThemeMode(themeMode)
            logger.d { "Theme mode changed to: $themeMode" }
        }
    }

    /**
     * A [color] of `null` means "the app's own palette" (the static scheme of the design), not
     * "none chosen": it is what the picker's Terracotta preset stores.
     */
    fun setSeedColor(color: Int?) {
        viewModelScope.launch {
            // When selecting a custom color, disable dynamic colors so the seed color takes effect
            settingsRepository.setUseDynamicColors(false)
            settingsRepository.setSeedColor(color)
            logger.d { "Seed color changed to: ${color ?: "app default"}, dynamic colors disabled" }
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

    /**
     * Lowers [SettingsState.shouldNavigateToLogin] once it has been handled.
     *
     * It is an event, not a state: if it stays `true`, any later emission triggers it again. On
     * iOS this ViewModel lives for the whole process, so after logging out and back in, creating a
     * card (which changes `pendingOfflineChanges`) would send the user to the login again.
     */
    fun onNavigatedToLogin() {
        _state.update { it.copy(shouldNavigateToLogin = false) }
    }
}

/** Only to combine the four appearance flows without resorting to anonymous tuples. */
private data class AppearanceSettings(
    val themeMode: ThemeMode,
    val useDynamicColors: Boolean,
    val seedColor: Int?,
    val useBlurEffects: Boolean
)
