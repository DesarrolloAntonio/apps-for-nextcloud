package com.desarrollodroide.nextcloudapps.feature.auth.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.AuthenticateUseCase
import com.desarrollodroide.nextcloudapps.feature.auth.model.LoginFormState
import com.desarrollodroide.nextcloudapps.feature.auth.model.LoginUiState
import com.desarrollodroide.nextcloudapps.model.AuthResult
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class AuthViewModel(
    private val authenticateUseCase: AuthenticateUseCase
) : ViewModel() {
    
    private val logger = Logger.withTag("AuthViewModel")
    
    private val _uiState = MutableStateFlow<LoginUiState>(LoginUiState.Loading)
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()
    
    private val _formState = MutableStateFlow(LoginFormState())
    val formState: StateFlow<LoginFormState> = _formState.asStateFlow()
    
    private val _accounts = MutableStateFlow<List<NextcloudAccount>>(emptyList())
    val accounts: StateFlow<List<NextcloudAccount>> = _accounts.asStateFlow()
    
    init {
        loadAccounts()
    }
    
    private fun loadAccounts() {
        viewModelScope.launch {
            authenticateUseCase.getAccounts().collect { accountList ->
                _accounts.value = accountList
                
                if (accountList.isNotEmpty()) {
                    val activeAccount = authenticateUseCase.getActiveAccount()
                    if (activeAccount != null) {
                        // Auto-login with active account
                        _uiState.value = LoginUiState.Success(activeAccount)
                    } else {
                        // Show account selector
                        _uiState.value = LoginUiState.MultipleAccounts(
                            accounts = accountList,
                            activeAccountId = null
                        )
                    }
                } else {
                    // No accounts, show login form
                    _uiState.value = LoginUiState.Empty
                }
            }
        }
    }
    
    fun updateServerUrl(url: String) {
        _formState.update { it.copy(
            serverUrl = url,
            serverUrlError = false
        )}
        
        // Debounced server verification
        viewModelScope.launch {
            delay(500)
            if (_formState.value.serverUrl == url && url.isNotBlank()) {
                verifyServer(url)
            }
        }
    }
    
    fun updateUsername(username: String) {
        _formState.update { it.copy(
            userName = username,
            userNameError = false
        )}
    }
    
    fun updatePassword(password: String) {
        _formState.update { it.copy(
            password = password,
            passwordError = false
        )}
    }
    
    fun updateRememberSession(remember: Boolean) {
        _formState.update { it.copy(rememberSession = remember) }
    }
    
    fun login() {
        if (!validateForm()) return
        
        viewModelScope.launch {
            _uiState.value = LoginUiState.Loading
            
            val result = authenticateUseCase.loginDirect(
                serverUrl = _formState.value.serverUrl,
                username = _formState.value.userName,
                password = _formState.value.password
            )
            
            handleAuthResult(result)
        }
    }
    
    fun loginWithFlow() {
        val serverUrl = _formState.value.serverUrl
        if (serverUrl.isBlank()) {
            _formState.update { it.copy(serverUrlError = true) }
            return
        }
        
        viewModelScope.launch {
            _uiState.value = LoginUiState.Loading
            
            val result = authenticateUseCase.startLoginFlow(serverUrl)
            handleAuthResult(result)
        }
    }
    
    fun pollForLoginCompletion(pollEndpoint: String, token: String) {
//        viewModelScope.launch {
//            val result = authenticateUseCase.pollForLoginCompletion(
//                pollEndpoint = pollEndpoint,
//                token = token,
//                serverUrl = _formState.value.serverUrl
//            )
//
//            handleAuthResult(result)
//        }
    }
    
    fun selectAccount(account: NextcloudAccount) {
        viewModelScope.launch {
            authenticateUseCase.setActiveAccount(account.id)
            _uiState.value = LoginUiState.Success(account)
        }
    }
    
    fun addNewAccount() {
        _uiState.value = LoginUiState.Empty
        _formState.value = LoginFormState()
    }
    
    fun removeAccount(accountId: String) {
        viewModelScope.launch {
            authenticateUseCase.removeAccount(accountId)
            loadAccounts()
        }
    }
    
    fun logout() {
        viewModelScope.launch {
            val activeAccount = authenticateUseCase.getActiveAccount()
            activeAccount?.let {
                authenticateUseCase.removeAccount(it.id)
            }
            _uiState.value = LoginUiState.Empty
            _formState.value = LoginFormState()
            loadAccounts()
        }
    }
    
    fun clearError() {
        if (_uiState.value is LoginUiState.Error) {
            _uiState.value = LoginUiState.Empty
        }
    }
    
    private fun validateForm(): Boolean {
        val currentState = _formState.value
        
        val serverUrlError = currentState.serverUrl.isBlank()
        val userNameError = currentState.userName.isBlank()
        val passwordError = currentState.password.isBlank()
        
        _formState.update { it.copy(
            serverUrlError = serverUrlError,
            userNameError = userNameError,
            passwordError = passwordError
        )}
        
        return !serverUrlError && !userNameError && !passwordError
    }
    
    private suspend fun verifyServer(url: String) {
        _formState.update { it.copy(isCheckingServer = true) }
        
        val isValid = authenticateUseCase.verifyServer(url)
        
        _formState.update { it.copy(
            isCheckingServer = false,
            serverUrlError = !isValid && url.isNotBlank()
        )}
    }
    
    private suspend fun handleAuthResult(result: AuthResult) {
        when (result) {
            is AuthResult.Success -> {
                logger.d { "Login successful: ${result.account.username}" }
                
                if (_formState.value.rememberSession) {
                    authenticateUseCase.saveAccount(result.account)
                }
                
                _uiState.value = LoginUiState.Success(result.account)
            }
            
            is AuthResult.Requires2FA -> {
                logger.d { "2FA required, opening web flow" }
                _uiState.value = LoginUiState.Requires2FA(
                    loginFlowUrl = result.loginFlowUrl,
                    pollData = result.pollData
                )
            }
            
            is AuthResult.Error -> {
                logger.e { "Login error: ${result.message}" }
                _uiState.value = LoginUiState.Error(result.message)
            }
        }
    }
}
