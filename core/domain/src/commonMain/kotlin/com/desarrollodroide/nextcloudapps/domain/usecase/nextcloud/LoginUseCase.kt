package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.common.utils.normalizeServerUrl
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.model.AuthResult
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.PollResponse
import com.desarrollodroide.nextcloudapps.model.SavedCredentials
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.ServerValidationResult

class LoginUseCase(
    private val authRepository: AuthRepository
) {
    private val logger = Logger.withTag("LoginUseCase")
    
    /**
     * Canjea el código de un solo uso de un QR `nc://onetime-login/` por una contraseña de
     * aplicación permanente. Ver `AuthRepository.exchangeOneTimePassword`.
     */
    suspend fun exchangeOneTimePassword(
        serverUrl: String,
        loginName: String,
        oneTimePassword: String
    ): Result<String> {
        if (serverUrl.isBlank()) return Result.failure(IllegalArgumentException("Server URL is required"))
        return authRepository.exchangeOneTimePassword(
            serverUrl = serverUrl.normalizeServerUrl(),
            loginName = loginName,
            oneTimePassword = oneTimePassword
        )
    }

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
        
        return authRepository.loginDirect(
            serverUrl = normalizedUrl,
            username = username,
            password = password
        )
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
        
        return AuthResult.Success(account)
    }
    
    suspend fun verifyServer(serverUrl: String): Boolean {
        if (serverUrl.isBlank()) return false

        val normalizedUrl = serverUrl.normalizeServerUrl()
        return authRepository.verifyServer(normalizedUrl)
    }

    /**
     * Structured server validation used by the login UI.
     *
     * Normalises the URL (adds `https://` if missing, strips trailing slash)
     * and hits `/status.php`. See [ServerValidationResult] for the possible
     * return cases.
     */
    suspend fun validateServer(serverUrl: String): ServerValidationResult {
        if (serverUrl.isBlank()) return ServerValidationResult.InvalidUrl

        val normalizedUrl = serverUrl.normalizeServerUrl()
        return authRepository.validateServer(normalizedUrl)
    }

    /**
     * Reachability probe for the OAuth poll endpoint returned by the server
     * in `POST /login/v2`. Runs *before* the polling loop so the app fails
     * fast with a specific error message when the server has configured an
     * `overwrite.cli.url` pointing at a host this device cannot resolve.
     */
    suspend fun probeLoginEndpoint(pollEndpointUrl: String): ServerValidationResult {
        if (pollEndpointUrl.isBlank()) return ServerValidationResult.InvalidUrl
        return authRepository.probeLoginEndpoint(pollEndpointUrl)
    }
    
    suspend fun saveSession(account: NextcloudAccount): Result<Unit> {
        logger.d { "Saving session for: ${account.username}" }
        return authRepository.saveSession(account)
    }
    
    suspend fun saveCredentials(credentials: SavedCredentials) {
        logger.d { "Saving credentials for: ${credentials.username}" }
        authRepository.saveCredentials(credentials)
    }
    
    suspend fun clearSavedCredentials() {
        logger.d { "Clearing saved credentials" }
        authRepository.clearSavedCredentials()
    }
}
