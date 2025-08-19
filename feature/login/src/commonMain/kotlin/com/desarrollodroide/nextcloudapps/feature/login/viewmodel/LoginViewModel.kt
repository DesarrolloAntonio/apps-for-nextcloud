package com.desarrollodroide.nextcloudapps.feature.login.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.AuthenticateUseCase
import com.desarrollodroide.nextcloudapps.feature.login.model.LoginFormState
import com.desarrollodroide.nextcloudapps.feature.login.model.LoginUiState
import com.desarrollodroide.nextcloudapps.feature.login.model.LoginUiState.*
import com.desarrollodroide.nextcloudapps.model.*
import com.desarrollodroide.nextcloudapps.model.AuthResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LoginViewModel(
    private val authenticateUseCase: AuthenticateUseCase
) : ViewModel() {

    private val logger = Logger.withTag("LoginViewModel")
    
    private val _uiState = MutableStateFlow<LoginUiState>(LoginUiState.Empty)
    val uiState: StateFlow<LoginUiState> = _uiState

    private val _loginFormState = MutableStateFlow(LoginFormState())
    val loginFormState: StateFlow<LoginFormState> = _loginFormState

    init {
        checkExistingSession()
    }

    private fun checkExistingSession() {
        viewModelScope.launch {
            try {
                val activeAccount = authenticateUseCase.getActiveAccount()
                if (activeAccount != null) {
                    logger.d { "Found existing active account: ${activeAccount.username}" }
                    // Convert NextcloudAccount to User for UI state
                    val user = com.desarrollodroide.nextcloudapps.model.User(
                        id = activeAccount.id,
                        username = activeAccount.username,
                        email = activeAccount.email ?: "",
                        displayName = activeAccount.displayName ?: activeAccount.username
                    )
                    _uiState.update { LoginUiState.Success(user) }
                } else {
                    _uiState.update { LoginUiState.Empty }
                }
            } catch (e: Exception) {
                logger.e(e) { "Error checking existing session" }
                _uiState.update { LoginUiState.Empty }
            }
        }
    }

    fun updateUserName(newUserName: String) {
        _loginFormState.value = _loginFormState.value.copy(
            userName = newUserName,
            userNameError = newUserName.isBlank()
        )
    }

    fun updatePassword(newPassword: String) {
        _loginFormState.value = _loginFormState.value.copy(
            password = newPassword,
            passwordError = newPassword.isBlank()
        )
    }

    fun updateServerUrl(newUrl: String) {
        _loginFormState.value = _loginFormState.value.copy(
            serverUrl = newUrl,
            urlError = !isValidUrl(newUrl)
        )
    }

    fun updateRememberSession(value: Boolean) {
        _loginFormState.value = _loginFormState.value.copy(rememberSession = value)
    }

    private fun validateForm(): Boolean {
        val currentState = _loginFormState.value
        val isValid = currentState.userName.isNotBlank() &&
                currentState.password.isNotBlank() &&
                isValidUrl(currentState.serverUrl)

        _loginFormState.value = currentState.copy(
            userNameError = currentState.userName.isBlank(),
            passwordError = currentState.password.isBlank(),
            urlError = !isValidUrl(currentState.serverUrl)
        )

        return isValid
    }

    fun login() {
        if (!validateForm()) return

        val url = loginFormState.value.serverUrl
        val username = loginFormState.value.userName
        val password = loginFormState.value.password

        logger.d { "Attempting login with URL: $url" }
        _uiState.update { LoginUiState.Loading }

        viewModelScope.launch {
            try {
                val result = authenticateUseCase.loginDirect(
                    serverUrl = url,
                    username = username,
                    password = password
                )

                when (result) {
                    is AuthResult.Error -> {
                        logger.e { "Login failed: ${result.message}" }
                        _uiState.update { Error(result.message) }
                    }
                    is AuthResult.Success -> {
                        logger.d { "Login successful for user: ${result.account.username}" }
                        
                        // Convert NextcloudAccount to User for UI state
                        val user = User(
                            id = result.account.id,
                            username = result.account.username,
                            email = result.account.email ?: "",
                            displayName = result.account.displayName ?: result.account.username
                        )
                        
                        if (loginFormState.value.rememberSession) {
                            authenticateUseCase.saveAccount(result.account)
                            logger.d { "Saved account for auto-login" }
                        }
                        
                        _uiState.update { Success(user) }
                    }
//                    is AuthResult.LoginFlowStarted -> {
//                        // Handle login flow if needed in the future
//                        logger.d { "Login flow started - not implemented in this UI yet" }
//                        _uiState.update { Error("2FA login not yet supported in this UI") }
//                    }

                    is AuthResult.Requires2FA -> TODO()
                }
            } catch (e: Exception) {
                logger.e(e) { "Unexpected error during login" }
                _uiState.update { LoginUiState.Error("Unexpected error occurred: ${e.message}") }
            }
        }
    }

    fun clearErrors() {
        if (_uiState.value is LoginUiState.Error) {
            _uiState.update { LoginUiState.Empty }
        }
        _loginFormState.value = _loginFormState.value.copy(
            userNameError = false,
            passwordError = false,
            urlError = false
        )
    }
}

private fun isValidUrl(url: String): Boolean {
    if (url.isBlank()) return false
    
    val urlPattern = Regex(
        "^(https?://)?" +
        "((([a-zA-Z0-9]([a-zA-Z0-9-]*[a-zA-Z0-9])?)\\.)*" +
        "[a-zA-Z0-9]([a-zA-Z0-9-]*[a-zA-Z0-9])?|" +
        "localhost|" +
        "((25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\\.){3}" +
        "(25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?))" +
        "(:[0-9]{1,5})?" +
        "(/.*)?$"
    )
    
    return urlPattern.matches(url)
}
