package com.nextcloud.apps.domain.usecase

import com.nextcloud.apps.data.repository.AuthRepository
import com.nextcloud.apps.model.AuthResult
import com.nextcloud.apps.model.NextcloudAccount
import com.nextcloud.apps.model.PollResponse
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import co.touchlab.kermit.Logger

class AuthenticateUseCase(
    private val authRepository: AuthRepository
) {
    private val logger = Logger.withTag("AuthenticateUseCase")
    
    suspend fun loginDirect(
        serverUrl: String,
        username: String,
        password: String
    ): AuthResult {
        // Normalize server URL
        val normalizedUrl = normalizeServerUrl(serverUrl)
        
        // Validate inputs
        if (normalizedUrl.isBlank()) {
            return AuthResult.Error("Server URL is required")
        }
        if (username.isBlank()) {
            return AuthResult.Error("Username is required")
        }
        if (password.isBlank()) {
            return AuthResult.Error("Password is required")
        }
        
        return authRepository.loginDirect(normalizedUrl, username, password)
    }
    
    suspend fun startLoginFlow(serverUrl: String): AuthResult {
        val normalizedUrl = normalizeServerUrl(serverUrl)
        
        if (normalizedUrl.isBlank()) {
            return AuthResult.Error("Server URL is required")
        }
        
        return authRepository.startLoginFlow(normalizedUrl)
    }
    
//    suspend fun pollForLoginCompletion(
//        pollEndpoint: String,
//        token: String,
//        serverUrl: String,
//        maxAttempts: Int = 60, // 2 minutes with 2 second intervals
//        intervalMs: Long = 2000
//    ): AuthResult {
//        repeat(maxAttempts) { attempt ->
//            logger.d { "Polling attempt ${attempt + 1}/$maxAttempts" }
//
//            val response = authRepository.pollLoginFlow(pollEndpoint, token)
//
//            if (response != null) {
//                // Login completed! Create account
//                val account = createAccountFromPollResponse(response, serverUrl)
//                authRepository.saveAccount(account)
//                return AuthResult.Success(account)
//            }
//
//            delay(intervalMs)
//        }
//
//        return AuthResult.Error("Login timeout - please try again")
//    }
    
    suspend fun verifyServer(serverUrl: String): Boolean {
        val normalizedUrl = normalizeServerUrl(serverUrl)
        return if (normalizedUrl.isNotBlank()) {
            authRepository.verifyServer(normalizedUrl)
        } else {
            false
        }
    }
    
    fun getAccounts(): Flow<List<NextcloudAccount>> = authRepository.getAccounts()
    
    suspend fun getActiveAccount(): NextcloudAccount? = authRepository.getActiveAccount()
    
    suspend fun setActiveAccount(accountId: String) = authRepository.setActiveAccount(accountId)
    
    suspend fun removeAccount(accountId: String) = authRepository.removeAccount(accountId)
    
    suspend fun saveAccount(account: NextcloudAccount) = authRepository.saveAccount(account)
    
    private fun normalizeServerUrl(url: String): String {
        var normalized = url.trim()
        
        // Add https:// if no protocol specified
        if (!normalized.startsWith("http://") && !normalized.startsWith("https://")) {
            normalized = "https://$normalized"
        }
        
        // Remove trailing slash
        if (normalized.endsWith("/")) {
            normalized = normalized.dropLast(1)
        }
        
        return normalized
    }
    
//    private suspend fun createAccountFromPollResponse(
//        response: PollResponse,
//        originalServerUrl: String
//    ): NextcloudAccount {
//        // Try to get additional user info
//        val userInfo = try {
//            // Note: authApi is not directly accessible here, would need to be injected
//            // For now, we'll use basic info from poll response
//            null
//        } catch (e: Exception) {
//            logger.e(e) { "Failed to get user info" }
//            null
//        }
//
//        return NextcloudAccount(
//            id = "${response.server}_${response.loginName}".hashCode().toString(),
//            serverUrl = response.server.ifBlank { originalServerUrl },
//            username = response.loginName,
//            displayName =  response.loginName,
//            email = " ",
//            appPassword = response.appPassword,
//            avatarUrl = "${response.server}/index.php/avatar/${response.loginName}/128",
//            isActive = true
//        )
//    }
}

private data class UserInfo(
    val displayName: String? = null,
    val email: String? = null
)
