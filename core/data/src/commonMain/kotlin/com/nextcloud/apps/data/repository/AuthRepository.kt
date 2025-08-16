package com.nextcloud.apps.data.repository

import com.nextcloud.apps.model.AuthResult
import com.nextcloud.apps.model.NextcloudAccount
import com.nextcloud.apps.model.PollResponse
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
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
    
    suspend fun verifyServer(serverUrl: String): Boolean
    
    suspend fun saveAccount(account: NextcloudAccount)
    
    suspend fun removeAccount(accountId: String)
    
    fun getAccounts(): Flow<List<NextcloudAccount>>
    
    suspend fun getActiveAccount(): NextcloudAccount?
    
    suspend fun setActiveAccount(accountId: String)
    
    suspend fun clearAllAccounts()
}
