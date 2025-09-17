package com.desarrollodroide.nextcloudapps.network.ktor

import co.touchlab.kermit.Logger
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Manages the network session state for Nextcloud APIs
 */
class NextcloudNetworkSession {
    private val logger = Logger.withTag("NextcloudNetworkSession")
    
    private var baseUrl: String? = null
    private var username: String? = null
    private var appPassword: String? = null
    private var authHeader: String? = null
    
    @OptIn(ExperimentalEncodingApi::class)
    fun initializeSession(
        serverUrl: String,
        username: String,
        appPassword: String
    ) {
        this.baseUrl = serverUrl.trimEnd('/')
        this.username = username
        this.appPassword = appPassword
        this.authHeader = "Basic ${Base64.encode("$username:$appPassword".encodeToByteArray())}"
        logger.d { 
            "Session initialized - Server: $baseUrl, User: $username" 
        }
    }
    
    fun clearSession() {
        baseUrl = null
        username = null
        appPassword = null
        authHeader = null
        logger.d { "Session cleared" }
    }
    
    fun getSessionInfo(): SessionInfo {
        return SessionInfo(
            baseUrl = baseUrl ?: "",
            username = username ?: "",
            appPassword = appPassword ?: "",
            authHeader = authHeader ?: ""
        )
    }
    
    fun hasSession(): Boolean {
        return baseUrl != null && username != null && appPassword != null && authHeader != null
    }
    
    fun requireSession(): SessionInfo {
        check(hasSession()) { 
            "No active session. Please login first." 
        }
        return getSessionInfo()
    }
    
    fun getAuthHeader(): String {
        return authHeader ?: throw IllegalStateException("No active session. Please login first.")
    }
}
