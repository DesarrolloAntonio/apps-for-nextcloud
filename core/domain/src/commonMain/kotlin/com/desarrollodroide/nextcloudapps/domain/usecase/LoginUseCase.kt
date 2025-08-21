package com.desarrollodroide.nextcloudapps.domain.usecase

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.common.utils.normalizeServerUrl
import com.desarrollodroide.nextcloudapps.data.repository.AuthRepository
import com.desarrollodroide.nextcloudapps.model.AuthResult
import com.desarrollodroide.nextcloudapps.model.PollResponse

class LoginUseCase(
    private val authRepository: AuthRepository
) {
    private val logger = Logger.withTag("LoginUseCase")
    
    suspend fun loginDirect(
        serverUrl: String,
        username: String,
        password: String
    ): AuthResult {
        logger.d { "Attempting direct login for user: $username" }
        
        if (serverUrl.isBlank()) {
            return AuthResult.Error("Server URL is required")
        }
        if (username.isBlank()) {
            return AuthResult.Error("Username is required")
        }
        if (password.isBlank()) {
            return AuthResult.Error("Password is required")
        }
        
        val normalizedUrl = serverUrl.normalizeServerUrl()
        
        val result = authRepository.loginDirect(
            serverUrl = normalizedUrl,
            username = username,
            password = password
        )
        
        if (result is AuthResult.Success) {
            authRepository.saveSession(result.account)
        }
        
        return result
    }
    
    suspend fun startLoginFlow(serverUrl: String): AuthResult {
        logger.d { "Starting login flow for server: $serverUrl" }
        
        if (serverUrl.isBlank()) {
            return AuthResult.Error("Server URL is required")
        }
        
        val normalizedUrl = serverUrl.normalizeServerUrl()
        
        return authRepository.startLoginFlow(normalizedUrl)
    }
    
    suspend fun pollLoginFlow(
        pollEndpoint: String,
        token: String
    ): PollResponse? {
        return authRepository.pollLoginFlow(pollEndpoint, token)
    }
    
    suspend fun completeLoginFlow(
        pollResponse: PollResponse,
        originalServerUrl: String
    ): AuthResult {
        logger.d { "Completing login flow for user: ${pollResponse.loginName}" }
        
        val normalizedUrl = originalServerUrl.normalizeServerUrl()
        
        val account = authRepository.createAccountFromPollResponse(
            pollResponse = pollResponse,
            originalServerUrl = normalizedUrl
        )
        
        authRepository.saveSession(account)
        
        return AuthResult.Success(account)
    }
    
    suspend fun verifyServer(serverUrl: String): Boolean {
        if (serverUrl.isBlank()) return false
        
        val normalizedUrl = serverUrl.normalizeServerUrl()
        return authRepository.verifyServer(normalizedUrl)
    }
}
