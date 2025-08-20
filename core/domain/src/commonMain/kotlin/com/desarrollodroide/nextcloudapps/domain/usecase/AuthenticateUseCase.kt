package com.desarrollodroide.nextcloudapps.domain.usecase

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.repository.AuthRepository
import com.desarrollodroide.nextcloudapps.model.AuthResult
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.PollResponse
import com.desarrollodroide.nextcloudapps.network.api.NextcloudAuthApi
import com.desarrollodroide.nextcloudapps.network.api.UserInfo

class AuthenticateUseCase(
    private val authRepository: AuthRepository,
    private val authApi: NextcloudAuthApi
) {
    private val logger = Logger.withTag("AuthenticateUseCase")
    
    suspend fun loginDirect(
        serverUrl: String,
        username: String,
        password: String
    ): AuthResult {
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
        
        val result = authRepository.loginDirect(normalizedUrl, username, password)
        
        // If login successful, save session
        if (result is AuthResult.Success) {
            authRepository.saveSession(result.account)
        }
        
        return result
    }
    
    suspend fun startLoginFlow(serverUrl: String): AuthResult {
        val normalizedUrl = normalizeServerUrl(serverUrl)
        
        if (normalizedUrl.isBlank()) {
            return AuthResult.Error("Server URL is required")
        }
        
        return authRepository.startLoginFlow(normalizedUrl)
    }
    
    suspend fun pollLoginFlow(
        pollEndpoint: String,
        token: String
    ): PollResponse? {
        return authRepository.pollLoginFlow(pollEndpoint, token)
    }
    
    suspend fun createAccountFromPollResponse(
        response: PollResponse,
        originalServerUrl: String
    ): NextcloudAccount {
        // Use the server URL from the response if available, otherwise use the original
        val serverUrl = response.server.ifBlank { originalServerUrl }
        
        // Normalize server URL (ensure it doesn't end with /)
        val normalizedServerUrl = serverUrl.removeSuffix("/")
        
        // Try to get user info with the new credentials
        val userInfo = try {
            authApi.getUserInfo(
                serverUrl = normalizedServerUrl,
                username = response.loginName,
                appPassword = response.appPassword
            )
        } catch (e: Exception) {
            logger.e(e) { "Failed to get user info after login" }
            null
        }
        
        return NextcloudAccount(
            id = "${normalizedServerUrl}_${response.loginName}".hashCode().toString(),
            serverUrl = normalizedServerUrl,
            username = response.loginName,
            displayName = userInfo?.displayName ?: response.loginName,
            email = userInfo?.email ?: "",
            appPassword = response.appPassword,
            avatarUrl = "$normalizedServerUrl/index.php/avatar/${response.loginName}/128",
            isActive = true
        )
    }
    
    suspend fun verifyServer(serverUrl: String): Boolean {
        val normalizedUrl = normalizeServerUrl(serverUrl)
        return if (normalizedUrl.isNotBlank()) {
            authRepository.verifyServer(normalizedUrl)
        } else {
            false
        }
    }
    
    suspend fun getCurrentSession(): NextcloudAccount? = authRepository.getCurrentSession()
    
    suspend fun saveSession(account: NextcloudAccount) = authRepository.saveSession(account)
    
    suspend fun logout() = authRepository.clearSession()
    
    suspend fun validateSession(): Boolean = authRepository.validateSession()
    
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
}
