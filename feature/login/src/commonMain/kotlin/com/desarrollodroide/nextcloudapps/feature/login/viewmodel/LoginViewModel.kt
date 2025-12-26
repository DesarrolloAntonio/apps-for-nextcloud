package com.desarrollodroide.nextcloudapps.feature.login.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.common.utils.isValidServerUrl
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.LoginUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.login.model.LoginFormState
import com.desarrollodroide.nextcloudapps.feature.login.model.LoginUiState
import com.desarrollodroide.nextcloudapps.feature.login.model.ManualLoginState
import com.desarrollodroide.nextcloudapps.model.AuthResult
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.SavedCredentials
import com.desarrollodroide.nextcloudapps.model.User
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LoginViewModel(
    private val loginUseCase: LoginUseCase,
    private val sessionUseCase: SessionUseCase
) : ViewModel() {

    private val logger = Logger.withTag("LoginViewModel")

    companion object {
        private const val POLL_DELAY = 3000L
    }

    // Start with Loading while checking for saved session
    private val _uiState = MutableStateFlow<LoginUiState>(LoginUiState.Loading)
    val uiState: StateFlow<LoginUiState> = _uiState

    private val _loginFormState = MutableStateFlow(LoginFormState())
    val loginFormState: StateFlow<LoginFormState> = _loginFormState

    private val _manualLoginState = MutableStateFlow(ManualLoginState())
    val manualLoginState: StateFlow<ManualLoginState> = _manualLoginState

    private var pollingJob: Job? = null

    init {
        checkForSavedCredentialsAndSession()
    }

    private fun checkForSavedCredentialsAndSession() {
        viewModelScope.launch {
            try {
                val currentSession = sessionUseCase.getCurrentSession()
                if (currentSession != null) {
                    logger.d { "Found existing session for: ${currentSession.username}" }
                    
                    val isValid = sessionUseCase.validateSession()
                    
                    if (isValid) {
                        val user = User(
                            id = currentSession.id,
                            username = currentSession.username,
                            displayName = currentSession.displayName ?: currentSession.username,
                            email = currentSession.email,
                            avatarUrl = currentSession.avatarUrl
                        )
                        _uiState.update { LoginUiState.Success(user) }
                        return@launch
                    } else {
                        logger.d { "Session invalid, clearing..." }
                        sessionUseCase.clearPersistedSession()
                    }
                }
                
                loadSavedCredentialsToState()
                
                _uiState.update { LoginUiState.Empty }
                
            } catch (e: Exception) {
                logger.e(e) { "Error checking existing session" }
                _uiState.update { LoginUiState.Empty }
            }
        }
    }


    fun updateServerUrl(newUrl: String) {
        _loginFormState.value = _loginFormState.value.copy(
            serverUrl = newUrl,
            urlError = newUrl.isNotBlank() && !newUrl.isValidServerUrl()
        )
    }

    fun updateUsername(newUsername: String) {
        _manualLoginState.update { 
            it.copy(
                username = newUsername,
                usernameError = null
            )
        }
    }

    fun updatePassword(newPassword: String) {
        _manualLoginState.update { 
            it.copy(
                password = newPassword,
                passwordError = null
            )
        }
    }
    
    fun updateManualUsername(newUsername: String) {
        updateUsername(newUsername)
    }
    
    fun updateManualPassword(newPassword: String) {
        updatePassword(newPassword)
    }
    
    fun updateRememberSession(remember: Boolean) {
        _manualLoginState.update { 
            it.copy(rememberSession = remember)
        }
    }
    
    fun toggleManualLogin() {
        _manualLoginState.update { 
            it.copy(isVisible = !it.isVisible)
        }
    }
    
    fun dismissWebView() {
        cancelPolling()
    }

    fun startLoginFlow() {
        val serverUrl = loginFormState.value.serverUrl
        
        if (serverUrl.isBlank()) {
            _loginFormState.update { it.copy(urlError = true) }
            return
        }
        
        if (!serverUrl.isValidServerUrl()) {
            _loginFormState.update { it.copy(urlError = true) }
            return
        }
        
        logger.d { "Starting Login Flow v2 with URL: $serverUrl" }
        logger.d { "Remember session is set to: ${_manualLoginState.value.rememberSession}" }
        
        _uiState.update { LoginUiState.CheckingServer }

        viewModelScope.launch {
            try {
                val isValidServer = loginUseCase.verifyServer(serverUrl)
                if (!isValidServer) {
                    _uiState.update { LoginUiState.Error("Cannot connect to server. Please check the URL.") }
                    return@launch
                }
                
                val result = loginUseCase.startLoginFlow(serverUrl)
                
                when (result) {
                    is AuthResult.Requires2FA -> {
                        logger.d { "Login Flow started successfully" }
                        logger.d { "Poll endpoint: ${result.pollData.endpoint}" }
                        
                        _uiState.update { 
                            LoginUiState.WaitingForBrowserLogin(
                                loginUrl = result.loginFlowUrl,
                                pollEndpoint = result.pollData.endpoint,
                                token = result.pollData.token
                            )
                        }
                        
                        startPolling(
                            pollEndpoint = result.pollData.endpoint,
                            token = result.pollData.token,
                            serverUrl = serverUrl
                        )
                    }
                    is AuthResult.Success -> {
                        handleLoginSuccess(result.account)
                    }
                    is AuthResult.Error -> {
                        _uiState.update { LoginUiState.Error(result.message) }
                    }
                }
            } catch (e: Exception) {
                logger.e(e) { "Error starting login flow: ${e.message}" }
                _uiState.update { LoginUiState.Error(e.message ?: "Unknown error occurred") }
            }
        }
    }

    fun performManualLogin() {
        val serverUrl = loginFormState.value.serverUrl
        val username = manualLoginState.value.username
        val password = manualLoginState.value.password
        val rememberSession = manualLoginState.value.rememberSession
        
        var hasError = false
        
        if (serverUrl.isBlank() || !serverUrl.isValidServerUrl()) {
            _loginFormState.update { it.copy(urlError = true) }
            hasError = true
        }
        
        if (username.isBlank()) {
            _manualLoginState.update { it.copy(usernameError = "Username is required") }
            hasError = true
        }
        
        if (password.isBlank()) {
            _manualLoginState.update { it.copy(passwordError = "Password is required") }
            hasError = true
        }
        
        if (hasError) {
            return
        }
        
        logger.d { "Performing manual login for user: $username (remember: $rememberSession)" }
        _uiState.update { LoginUiState.Loading }
        
        viewModelScope.launch {
            try {
                val result = loginUseCase.loginDirect(
                    serverUrl = serverUrl,
                    username = username,
                    password = password
                )
                
                when (result) {
                    is AuthResult.Success -> {
                        loginUseCase.saveSession(result.account)

                        if (rememberSession) {
                            val credentials = SavedCredentials(
                                serverUrl = serverUrl,
                                username = username,
                                password = password,
                                rememberCredentials = true
                            )
                            loginUseCase.saveCredentials(credentials)
                        } else {
                            loginUseCase.clearSavedCredentials()
                        }

                        handleLoginSuccess(result.account)
                    }
                    is AuthResult.Error -> {
                        _uiState.update { LoginUiState.Error(result.message) }
                    }
                    is AuthResult.Requires2FA -> {
                        _uiState.update { 
                            LoginUiState.Error("This account requires 2FA. Please use the standard login flow.")
                        }
                    }
                }
            } catch (e: Exception) {
                logger.e(e) { "Manual login failed: ${e.message}" }
                _uiState.update { 
                    LoginUiState.Error(e.message ?: "Login failed. Please check your credentials.")
                }
            }
        }
    }

    private fun startPolling(
        pollEndpoint: String,
        token: String,
        serverUrl: String
    ) {
        _loginFormState.update { it.copy(isPolling = true) }

        pollingJob = viewModelScope.launch {
            pollLoginServer(pollEndpoint, token, serverUrl)
        }
    }

    private suspend fun pollLoginServer(
        pollEndpoint: String,
        token: String,
        serverUrl: String
    ) {
        while (_loginFormState.value.isPolling) {
            val response = loginUseCase.pollLoginFlow(pollEndpoint, token)

            if (response != null) {
                logger.d { "Poll successful! Got credentials for: ${response.loginName}" }

                val result = loginUseCase.completeLoginFlow(response, serverUrl)

                when (result) {
                    is AuthResult.Success -> {
                        loginUseCase.saveSession(result.account)

                        if (!_manualLoginState.value.rememberSession) {
                            loginUseCase.clearSavedCredentials()
                        }

                        handleLoginSuccess(result.account)
                        _loginFormState.update { it.copy(isPolling = false) }
                        return
                    }
                    is AuthResult.Error -> {
                        logger.e { "Failed to complete login flow: ${result.message}" }
                        _uiState.update { LoginUiState.Error(result.message) }
                        _loginFormState.update { it.copy(isPolling = false) }
                        return
                    }
                    is AuthResult.Requires2FA -> {
                        _loginFormState.update { it.copy(isPolling = false) }
                        return
                    }
                }
            } else {
                logger.d { "Poll returned null, user hasn't completed login yet" }
            }

            delay(POLL_DELAY)
        }
    }

    fun cancelPolling() {
        logger.d { "Cancelling polling..." }
        _loginFormState.update { it.copy(isPolling = false) }
        pollingJob?.cancel()
        pollingJob = null
        _uiState.update { LoginUiState.Empty }
    }

    private fun handleLoginSuccess(account: NextcloudAccount) {
        logger.d { "Login successful for user: ${account.username}" }

        val user = User(
            id = account.id,
            username = account.username,
            displayName = account.displayName ?: account.username,
            email = account.email,
            avatarUrl = account.avatarUrl
        )

        _uiState.update { LoginUiState.Success(user) }

        // Clear only password error, keep password for "remember me" scenarios
        _manualLoginState.update {
            it.copy(passwordError = null, usernameError = null)
        }
    }

    /**
     * Loads saved credentials from storage into the form state.
     */
    private suspend fun loadSavedCredentialsToState() {
        val savedCredentials = sessionUseCase.getSavedCredentials()
        if (savedCredentials != null && savedCredentials.rememberCredentials) {
            logger.d { "Found saved credentials for: ${savedCredentials.username}" }
            _loginFormState.update {
                it.copy(serverUrl = savedCredentials.serverUrl)
            }
            _manualLoginState.update {
                it.copy(
                    username = savedCredentials.username,
                    password = savedCredentials.password,
                    rememberSession = true
                )
            }
        }
    }

    /**
     * Reloads saved credentials from storage.
     * Call this when returning to the login screen after logout.
     */
    fun reloadSavedCredentials() {
        viewModelScope.launch {
            try {
                loadSavedCredentialsToState()
                _uiState.update { LoginUiState.Empty }
            } catch (e: Exception) {
                logger.e(e) { "Error reloading saved credentials" }
            }
        }
    }

    fun clearErrors() {
        if (_uiState.value is LoginUiState.Error) {
            _uiState.update { LoginUiState.Empty }
        }
        _loginFormState.update {
            it.copy(urlError = false)
        }
        _manualLoginState.update {
            it.copy(
                usernameError = null,
                passwordError = null
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        pollingJob?.cancel()
    }
}
