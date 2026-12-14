package com.desarrollodroide.nextcloudapps.feature.settings.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.common.constants.ThemeMode
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.SettingsRepository
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.ObservePendingOfflineChangesUseCase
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
    private val sessionUseCase: SessionUseCase,
    private val observePendingOfflineChangesUseCase: ObservePendingOfflineChangesUseCase
) : ViewModel() {

    private val logger = Logger.withTag("SettingsViewModel")
    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    init {
        loadSettings()
        loadAccount()
        observePendingOfflineChanges()
    }

    /**
     * Logout deletes the local databases, and with them the queue of changes made offline that have
     * not reached the server yet. They are counted here so the dialog can warn instead of silently
     * destroying them.
     *
     * The sum over the four modules is done by [ObservePendingOfflineChangesUseCase]; with no
     * session there is nothing pending to lose.
     */
    /**
     * Publishes server and username so the screen can show them.
     *
     * The session was already queried below to count pending changes, but it never reached the
     * state. This runs in its own coroutine and not inside [observePendingOfflineChanges] because
     * that one **hangs forever** in the `collect` of the `combine`; if the account data lived
     * there, a change in that logic would take it down with it.
     */
    private fun loadAccount() {
        viewModelScope.launch {
            val account = sessionUseCase.getCurrentSession() ?: return@launch
            _state.update {
                it.copy(
                    serverUrl = account.serverUrl,
                    username = account.username,
                    displayName = account.displayName ?: account.username
                )
            }
        }
    }

    private fun observePendingOfflineChanges() {
        viewModelScope.launch {
            val account = sessionUseCase.getCurrentSession() ?: return@launch
            // All four modules: News must be included.
            observePendingOfflineChangesUseCase(account)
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
