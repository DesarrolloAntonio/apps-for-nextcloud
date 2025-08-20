package com.desarrollodroide.nextcloudapps.network.ktor

import co.touchlab.kermit.Logger

/**
 * Manages the network session state for Nextcloud APIs
 * Similar to how AdventureLog manages session state
 */
class NextcloudNetworkSession {
    private val logger = Logger.withTag("NextcloudNetworkSession")
    
    private var baseUrl: String? = null
    private var username: String? = null
    private var appPassword: String? = null
    
    fun initializeSession(
        serverUrl: String,
        username: String,
        appPassword: String
    ) {
        this.baseUrl = serverUrl.trimEnd('/')
        this.username = username
        this.appPassword = appPassword
        logger.d { 
            "Session initialized - Server: $baseUrl, User: $username" 
        }
    }
    
    fun clearSession() {
        baseUrl = null
        username = null
        appPassword = null
        logger.d { "Session cleared" }
    }
    
    fun getSessionInfo(): SessionInfo {
        return SessionInfo(
            baseUrl = baseUrl ?: "",
            username = username ?: "",
            appPassword = appPassword ?: ""
        )
    }
    
    fun hasSession(): Boolean {
        return baseUrl != null && username != null && appPassword != null
    }
    
    fun requireSession(): SessionInfo {
        check(hasSession()) { 
            "No active session. Please login first." 
        }
        return getSessionInfo()
    }
}
