package com.desarrollodroide.nextcloudapps.network.api.nextcloud

import com.desarrollodroide.nextcloudapps.model.AppPasswordResponse
import com.desarrollodroide.nextcloudapps.model.LoginFlowResponse
import com.desarrollodroide.nextcloudapps.model.PollResponse
import kotlinx.serialization.Serializable

interface NextcloudAuthApi {
    /**
     * Start Login Flow v2 for 2FA support
     */
    suspend fun startLoginFlow(serverUrl: String): LoginFlowResponse
    
    /**
     * Poll for login completion
     */
    suspend fun pollLoginFlow(
        pollEndpoint: String,
        token: String
    ): PollResponse?
    
    /**
     * Try to get app password directly (works if no 2FA)
     */
    suspend fun getAppPassword(
        serverUrl: String,
        username: String,
        password: String
    ): AppPasswordResponse?
    
    /**
     * Test server connection and verify it's Nextcloud
     */
    suspend fun verifyServer(serverUrl: String): Boolean
    
    /**
     * Get user info after login
     */
    suspend fun getUserInfo(
        serverUrl: String,
        username: String,
        appPassword: String
    ): UserInfo?
}

@Serializable
data class ServerStatus(
    val installed: Boolean = false,
    val maintenance: Boolean = false,
    val needsDbUpgrade: Boolean = false,
    val version: String? = null,
    val versionstring: String? = null,
    val edition: String? = null,
    val productname: String? = null,
    val extendedSupport: Boolean = false
)

@Serializable
data class UserInfo(
    val id: String,
    val displayName: String? = null,
    val email: String? = null
)
