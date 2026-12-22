package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.common.utils.normalizeServerUrl
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.model.AuthResult
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.PollResponse
import com.desarrollodroide.nextcloudapps.model.SavedCredentials
import com.desarrollodroide.nextcloudapps.model.ServerValidationResult
import com.desarrollodroide.nextcloudapps.model.text.InvalidInputException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text

class LoginUseCase(
    private val authRepository: AuthRepository
) {
    private val logger = Logger.withTag("LoginUseCase")
    
    /**
     * Exchanges the one-time code of an `nc://onetime-login/` QR for a permanent app password.
     * See `AuthRepository.exchangeOneTimePassword`.
     */
    suspend fun exchangeOneTimePassword(
        serverUrl: String,
        loginName: String,
        oneTimePassword: String
    ): Result<String> {
        if (serverUrl.isBlank()) return Result.failure(InvalidInputException(UiMessage.SERVER_REQUIRED))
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
            return AuthResult.Error(UiMessage.SERVER_REQUIRED.text())
        }
        if (username.isBlank()) {
            return AuthResult.Error(UiMessage.USERNAME_REQUIRED.text())
        }
        if (password.isBlank()) {
            return AuthResult.Error(UiMessage.PASSWORD_REQUIRED.text())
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
            return AuthResult.Error(UiMessage.SERVER_REQUIRED.text())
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
    
    /** @param ownsAppPassword see [NextcloudAccount.ownsAppPassword]. */
    suspend fun completeLoginFlow(
        pollResponse: PollResponse,
        originalServerUrl: String,
        ownsAppPassword: Boolean = true
    ): AuthResult {
        logger.d { "Completing login flow for user: ${pollResponse.loginName}" }
        
        val normalizedUrl = originalServerUrl.normalizeServerUrl()
        
        val account = authRepository.createAccountFromPollResponse(
            pollResponse = pollResponse,
            originalServerUrl = normalizedUrl,
            ownsAppPassword = ownsAppPassword
        )
        
        return AuthResult.Success(account)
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
    
    /**
     * Whether the server accepts the credentials of an account that has not been checked yet: [completeLoginFlow]
     * returns it even if the server rejects them.
     */
    suspend fun isAccepted(account: NextcloudAccount): Boolean = authRepository.isAccepted(account)
    
    suspend fun saveCredentials(credentials: SavedCredentials) {
        logger.d { "Saving credentials for: ${credentials.username}" }
        authRepository.saveCredentials(credentials)
    }
    
    suspend fun clearSavedCredentials() {
        logger.d { "Clearing saved credentials" }
        authRepository.clearSavedCredentials()
    }
}
