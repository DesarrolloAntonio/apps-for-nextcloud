package com.desarrollodroide.nextcloudapps.feature.login.ui.models

import com.desarrollodroide.nextcloudapps.model.text.UiText

sealed class LoginUiState {
    data object Empty : LoginUiState()
    data object Loading : LoginUiState()
    data object CheckingServer : LoginUiState()
    data class WaitingForBrowserLogin(val loginUrl: String) : LoginUiState()
    data object Success : LoginUiState()
    data class Error(val message: UiText) : LoginUiState()
}

data class ManualLoginState(
    val isVisible: Boolean = false,
    val username: String = "",
    val password: String = "",
    val rememberSession: Boolean = false,
    val usernameError: UiText? = null,
    val passwordError: UiText? = null
)
