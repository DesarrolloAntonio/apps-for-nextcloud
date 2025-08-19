package com.desarrollodroide.nextcloudapps.data.repository

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.*
import com.desarrollodroide.nextcloudapps.network.api.NextcloudAuthApi
import com.russhwolf.settings.Settings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.builtins.ListSerializer

class AuthRepositoryImpl(
    private val authApi: NextcloudAuthApi,
    private val settings: Settings,
    private val ioDispatcher: CoroutineDispatcher,
    private val json: Json = Json { 
        ignoreUnknownKeys = true
        prettyPrint = true
    }
) : AuthRepository {
    
    private val logger = Logger.withTag("AuthRepositoryImpl")
    
    companion object {
        private const val KEY_ACCOUNTS = "nextcloud_accounts"
        private const val KEY_ACTIVE_ACCOUNT = "active_account_id"
    }
    
    override suspend fun loginDirect(
        serverUrl: String,
        username: String,
        password: String
    ): AuthResult = withContext(ioDispatcher) {
        try {
            // First verify it's a valid Nextcloud server
            if (!authApi.verifyServer(serverUrl)) {
                return@withContext AuthResult.Error("Not a valid Nextcloud server")
            }
            
            // Try to get app password directly
            val appPasswordResponse = authApi.getAppPassword(serverUrl, username, password)
            
            if (appPasswordResponse != null) {
                // Success! Get user info and create account
                val userInfo = authApi.getUserInfo(
                    serverUrl, 
                    username, 
                    appPasswordResponse.apppassword
                )
                
                val account = NextcloudAccount(
                    id = "${serverUrl}_${username}".hashCode().toString(),
                    serverUrl = serverUrl,
                    username = username,
                    displayName = userInfo?.displayName ?: username,
                    email = userInfo?.email,
                    appPassword = appPasswordResponse.apppassword,
                    avatarUrl = "$serverUrl/index.php/avatar/${username}/128"
                )
                
                logger.d { "Direct login successful for: $username" }
                AuthResult.Success(account)
            } else {
                // 2FA is enabled, need to use Login Flow v2
                logger.d { "Direct login failed, starting Login Flow v2" }
                startLoginFlow(serverUrl)
            }
        } catch (e: Exception) {
            logger.e(e) { "Login error" }
            AuthResult.Error(e.message ?: "Login failed")
        }
    }
    
    override suspend fun startLoginFlow(serverUrl: String): AuthResult = 
        withContext(ioDispatcher) {
            try {
                val flowResponse = authApi.startLoginFlow(serverUrl)
                logger.d { "Login Flow started, user should open: ${flowResponse.login}" }
                
                AuthResult.Requires2FA(
                    loginFlowUrl = flowResponse.login,
                    pollData = flowResponse.poll
                )
            } catch (e: Exception) {
                logger.e(e) { "Failed to start login flow" }
                AuthResult.Error("Failed to start login flow: ${e.message}")
            }
        }
    
    override suspend fun pollLoginFlow(
        pollEndpoint: String,
        token: String
    ): PollResponse? = withContext(ioDispatcher) {
        try {
            authApi.pollLoginFlow(pollEndpoint, token)
        } catch (e: Exception) {
            logger.e(e) { "Polling error" }
            null
        }
    }
    
    override suspend fun verifyServer(serverUrl: String): Boolean = 
        withContext(ioDispatcher) {
            authApi.verifyServer(serverUrl)
        }
    
    override suspend fun saveAccount(account: NextcloudAccount) {
        val accounts = getAccountsList().toMutableList()
        
        // Remove existing account with same server/username if exists
        accounts.removeAll { 
            it.serverUrl == account.serverUrl && it.username == account.username 
        }
        
        // Add new account
        accounts.add(account)
        
        // Save to settings
        val accountsJson = json.encodeToString(
            ListSerializer(NextcloudAccount.serializer()), 
            accounts
        )
        settings.putString(KEY_ACCOUNTS, accountsJson)
        
        // If this is the first account, make it active
        if (accounts.size == 1) {
            setActiveAccount(account.id)
        }
        
        logger.d { "Account saved: ${account.username}@${account.serverUrl}" }
    }
    
    override suspend fun removeAccount(accountId: String) {
        val accounts = getAccountsList().toMutableList()
        accounts.removeAll { it.id == accountId }
        
        val accountsJson = json.encodeToString(
            ListSerializer(NextcloudAccount.serializer()), 
            accounts
        )
        settings.putString(KEY_ACCOUNTS, accountsJson)
        
        // If removed account was active, clear active account
        if (settings.getStringOrNull(KEY_ACTIVE_ACCOUNT) == accountId) {
            settings.remove(KEY_ACTIVE_ACCOUNT)
            
            // Set first remaining account as active if any
            if (accounts.isNotEmpty()) {
                setActiveAccount(accounts.first().id)
            }
        }
        
        logger.d { "Account removed: $accountId" }
    }
    
    override fun getAccounts(): Flow<List<NextcloudAccount>> = flow {
        emit(getAccountsList())
    }
    
    override suspend fun getActiveAccount(): NextcloudAccount? {
        val activeId = settings.getStringOrNull(KEY_ACTIVE_ACCOUNT)
        return if (activeId != null) {
            getAccountsList().find { it.id == activeId }
        } else {
            getAccountsList().firstOrNull()
        }
    }
    
    override suspend fun setActiveAccount(accountId: String) {
        settings.putString(KEY_ACTIVE_ACCOUNT, accountId)
        logger.d { "Active account set to: $accountId" }
    }
    
    override suspend fun clearAllAccounts() {
        settings.remove(KEY_ACCOUNTS)
        settings.remove(KEY_ACTIVE_ACCOUNT)
        logger.d { "All accounts cleared" }
    }
    
    private fun getAccountsList(): List<NextcloudAccount> {
        val accountsJson = settings.getStringOrNull(KEY_ACCOUNTS)
        return if (accountsJson != null) {
            try {
                json.decodeFromString(
                    ListSerializer(NextcloudAccount.serializer()),
                    accountsJson
                )
            } catch (e: Exception) {
                logger.e(e) { "Error parsing accounts" }
                emptyList()
            }
        } else {
            emptyList()
        }
    }
}
