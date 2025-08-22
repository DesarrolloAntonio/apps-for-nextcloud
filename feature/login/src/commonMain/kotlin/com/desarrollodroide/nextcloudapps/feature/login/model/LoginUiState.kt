package com.desarrollodroide.nextcloudapps.feature.login.model

import com.desarrollodroide.nextcloudapps.model.User

sealed class LoginUiState {
    data object Empty : LoginUiState()
    data object Loading : LoginUiState()
    data object CheckingServer : LoginUiState()
    data class WaitingForBrowserLogin(
        val loginUrl: String,
        val pollEndpoint: String,
        val token: String
    ) : LoginUiState()
    data class WebViewLogin(
        val loginUrl: String
    ) : LoginUiState()
    data object Polling : LoginUiState()
    data class Success(val userDetails: User) : LoginUiState()
    data class Error(val message: String) : LoginUiState()
}

data class ManualLoginState(
    val isVisible: Boolean = false,
    val username: String = "",
    val password: String = "",
    val rememberSession: Boolean = false,
    val usernameError: String? = null,
    val passwordError: String? = null
)
