package com.desarrollodroide.nextcloudapps.data.repository.nextcloud

import com.desarrollodroide.nextcloudapps.model.AuthResult
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.PollResponse
import com.desarrollodroide.nextcloudapps.model.SavedCredentials
import kotlinx.coroutines.flow.StateFlow

interface AuthRepository {

    /**
     * Observable session state. Emits the current account when logged in, null when logged out.
     * ViewModels should observe this to react to login/logout events.
     */
    val sessionState: StateFlow<NextcloudAccount?>
    suspend fun loginDirect(
        serverUrl: String,
        username: String,
        password: String
    ): AuthResult
    
    suspend fun startLoginFlow(serverUrl: String): AuthResult
    
    suspend fun pollLoginFlow(
        pollEndpoint: String,
        token: String
    ): PollResponse?
    
    suspend fun createAccountFromPollResponse(
        pollResponse: PollResponse,
        originalServerUrl: String
    ): NextcloudAccount
    
    suspend fun verifyServer(serverUrl: String): Boolean
    
    suspend fun getCurrentSession(): NextcloudAccount?
    
    suspend fun saveSession(account: NextcloudAccount)
    
    suspend fun clearSession()
    
    suspend fun clearPersistedSession()
    
    suspend fun validateSession(): Boolean
    
    suspend fun saveCredentials(credentials: SavedCredentials)
    
    suspend fun getSavedCredentials(): SavedCredentials?
    
    suspend fun clearSavedCredentials()
    
    suspend fun updateRememberCredentialsState(remember: Boolean)
}
