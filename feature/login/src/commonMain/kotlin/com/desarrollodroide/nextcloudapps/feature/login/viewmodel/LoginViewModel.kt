package com.desarrollodroide.nextcloudapps.feature.login.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.AuthenticateUseCase
import com.desarrollodroide.nextcloudapps.feature.login.model.LoginFormState
import com.desarrollodroide.nextcloudapps.feature.login.model.LoginUiState
import com.desarrollodroide.nextcloudapps.feature.login.model.ManualLoginState
import com.desarrollodroide.nextcloudapps.model.AuthResult
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.User
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class LoginViewModel(
    private val authenticateUseCase: AuthenticateUseCase
) : ViewModel() {

    private val logger = Logger.withTag("LoginViewModel")
    
    private val _uiState = MutableStateFlow<LoginUiState>(LoginUiState.Empty)
    val uiState: StateFlow<LoginUiState> = _uiState

    private val _loginFormState = MutableStateFlow(LoginFormState())
    val loginFormState: StateFlow<LoginFormState> = _loginFormState
    
    private val _manualLoginState = MutableStateFlow(ManualLoginState())
    val manualLoginState: StateFlow<ManualLoginState> = _manualLoginState
    
    private var pollingJob: Job? = null

    init {
        checkExistingSession()
    }

    private fun checkExistingSession() {
        viewModelScope.launch {
            try {
                val currentSession = authenticateUseCase.getCurrentSession()
                if (currentSession != null) {
                    logger.d { "Found existing session for: ${currentSession.username}" }
                    
                    // Validate that the session is still active
                    val isValid = authenticateUseCase.validateSession()
                    
                    if (isValid) {
                        val user = User(
                            id = currentSession.id,
                            username = currentSession.username,
                            email = currentSession.email ?: "",
                            displayName = currentSession.displayName ?: currentSession.username
                        )
                        _uiState.update { LoginUiState.Success(user) }
                    } else {
                        logger.d { "Session is no longer valid" }
                        _uiState.update { LoginUiState.Empty }
                    }
                } else {
                    _uiState.update { LoginUiState.Empty }
                }
            } catch (e: Exception) {
                logger.e(e) { "Error checking existing session" }
                _uiState.update { LoginUiState.Empty }
            }
        }
    }

    fun updateServerUrl(newUrl: String) {
        _loginFormState.value = _loginFormState.value.copy(
            serverUrl = newUrl,
            urlError = !isValidUrl(newUrl)
        )
    }

    fun toggleManualLogin() {
        _manualLoginState.update { 
            it.copy(isVisible = !it.isVisible)
        }
    }
    
    fun updateManualUsername(username: String) {
        _manualLoginState.update { 
            it.copy(
                username = username,
                usernameError = null
            )
        }
    }
    
    fun updateManualPassword(password: String) {
        _manualLoginState.update { 
            it.copy(
                password = password,
                passwordError = null
            )
        }
    }

    fun startLoginFlow() {
        if (!validateServerUrl()) return

        val serverUrl = loginFormState.value.serverUrl
        logger.d { "Starting Login Flow v2 with URL: $serverUrl" }
        
        _uiState.update { LoginUiState.CheckingServer }

        viewModelScope.launch {
            try {
                val isValidServer = authenticateUseCase.verifyServer(serverUrl)
                if (!isValidServer) {
                    _uiState.update { LoginUiState.Error("Cannot connect to server. Please check the URL.") }
                    return@launch
                }
                
                val result = authenticateUseCase.startLoginFlow(serverUrl)
                
                when (result) {
                    is AuthResult.Requires2FA -> {
                        logger.d { "Login flow started, showing WebView" }
                        
                        _uiState.update { 
                            LoginUiState.WebViewLogin(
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
                    is AuthResult.Error -> {
                        logger.e { "Failed to start login flow: ${result.message}" }
                        _uiState.update { LoginUiState.Error(result.message) }
                    }
                    is AuthResult.Success -> {
                        handleLoginSuccess(result.account)
                    }
                }
            } catch (e: Exception) {
                logger.e(e) { "Unexpected error starting login flow" }
                _uiState.update { LoginUiState.Error("Failed to connect to server: ${e.message}") }
            }
        }
    }
    
    fun performManualLogin() {
        val serverUrl = loginFormState.value.serverUrl
        val username = manualLoginState.value.username
        val password = manualLoginState.value.password
        
        // Validate all fields
        var hasError = false
        
        if (!isValidUrl(serverUrl)) {
            _loginFormState.update { it.copy(urlError = true) }
            hasError = true
        }
        
        if (username.isBlank()) {
            _manualLoginState.update { 
                it.copy(usernameError = "Username is required")
            }
            hasError = true
        }
        
        if (password.isBlank()) {
            _manualLoginState.update { 
                it.copy(passwordError = "Password is required")
            }
            hasError = true
        }
        
        if (hasError) return
        
        logger.d { "Attempting manual login for user: $username" }
        _uiState.update { LoginUiState.CheckingServer }
        
        viewModelScope.launch {
            try {
                val result = authenticateUseCase.loginDirect(
                    serverUrl = serverUrl,
                    username = username,
                    password = password
                )
                
                when (result) {
                    is AuthResult.Success -> {
                        handleLoginSuccess(result.account)
                    }
                    is AuthResult.Error -> {
                        logger.e { "Manual login failed: ${result.message}" }
                        _uiState.update { LoginUiState.Error(result.message) }
                    }
                    is AuthResult.Requires2FA -> {
                        // This shouldn't happen with loginDirect, but handle it just in case
                        _uiState.update { 
                            LoginUiState.Error("This account requires 2FA. Please use the standard login flow.")
                        }
                    }
                }
            } catch (e: Exception) {
                logger.e(e) { "Unexpected error during manual login" }
                _uiState.update { LoginUiState.Error("Login failed: ${e.message}") }
            }
        }
    }
    
    private fun startPolling(pollEndpoint: String, token: String, serverUrl: String) {
        // Cancel any existing polling
        pollingJob?.cancel()
        
        _loginFormState.update { it.copy(isPolling = true) }
        
        // Launch polling in viewModelScope - same as Cookbook
        pollingJob = viewModelScope.launch {
            pollLoginServer(pollEndpoint, token, serverUrl)
        }
    }
    
    // Separate suspend function for polling - EXACTLY like Cookbook pattern
    private suspend fun pollLoginServer(
        pollEndpoint: String,
        token: String,
        serverUrl: String
    ) {
        try {
            val response = authenticateUseCase.pollLoginFlow(pollEndpoint, token)
            
            if (response != null) {
                logger.d { "Poll successful! Got credentials for: ${response.loginName}" }
                
                // Create account from poll response
                val account = authenticateUseCase.createAccountFromPollResponse(response, serverUrl)
                authenticateUseCase.saveSession(account)
                
                // Update UI state to success
                handleLoginSuccess(account)
                
                // Clean up polling state
                _loginFormState.update { it.copy(isPolling = false) }
            } else {
                // Poll returned null (404) - user hasn't completed login yet
                logger.d { "Poll returned null, user hasn't completed login yet" }
                
                // Wait and retry - EXACTLY like Cookbook
                delay(POLL_DELAY)
                if (_loginFormState.value.isPolling) {
                    pollLoginServer(pollEndpoint, token, serverUrl)  // Recursive call like Cookbook
                }
            }
        } catch (e: Exception) {
            logger.e(e) { "Error during polling: ${e.message}" }
            
            // On error, wait and retry - EXACTLY like Cookbook
            delay(POLL_DELAY)
            if (_loginFormState.value.isPolling) {
                pollLoginServer(pollEndpoint, token, serverUrl)  // Recursive call like Cookbook
            }
        }
    }
    
    companion object {
        private const val POLL_DELAY = 5_000L  // 5 seconds like Cookbook
    }
    
    private fun handleLoginSuccess(account: NextcloudAccount) {
        logger.d { "Login successful for user: ${account.username}" }
        
        val user = User(
            id = account.id,
            username = account.username,
            email = account.email ?: "",
            displayName = account.displayName ?: account.username
        )
        
        // Clean up state
        _loginFormState.update { LoginFormState() }
        _manualLoginState.update { ManualLoginState() }
        pollingJob?.cancel()
        
        _uiState.update { LoginUiState.Success(user) }
    }
    
    fun dismissWebView() {
        logger.d { "Dismissing WebView and stopping polling" }
        // Stop polling by setting flag to false - like Cookbook
        _loginFormState.update { it.copy(isPolling = false) }
        pollingJob = null
        _uiState.update { LoginUiState.Empty }
    }
    
    fun logout() {
        viewModelScope.launch {
            try {
                // Stop any ongoing polling
                _loginFormState.update { it.copy(isPolling = false) }
                pollingJob?.cancel()
                pollingJob = null
                
                // Clear the session
                authenticateUseCase.logout()
                logger.d { "User logged out successfully" }
                
                // Reset all states
                _uiState.update { LoginUiState.Empty }
                _loginFormState.update { LoginFormState() }
                _manualLoginState.update { ManualLoginState() }
                
                logger.d { "All states cleared after logout" }
            } catch (e: Exception) {
                logger.e(e) { "Error during logout: ${e.message}" }
                // Even if logout fails, clear local state
                _uiState.update { LoginUiState.Empty }
            }
        }
    }

    private fun validateServerUrl(): Boolean {
        val currentState = _loginFormState.value
        val isValid = isValidUrl(currentState.serverUrl)

        _loginFormState.value = currentState.copy(
            urlError = !isValid
        )

        return isValid
    }

    fun clearErrors() {
        if (_uiState.value is LoginUiState.Error) {
            _uiState.update { LoginUiState.Empty }
        }
        _loginFormState.value = _loginFormState.value.copy(urlError = false)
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
