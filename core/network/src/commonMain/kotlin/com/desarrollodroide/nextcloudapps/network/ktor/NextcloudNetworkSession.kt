package com.desarrollodroide.nextcloudapps.network.ktor

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

    private val _rejected = MutableStateFlow(false)

    /**
     * `true` when the server answered **401 to a request signed with this session**: the app
     * password was revoked or expired and no "Retry" will fix it. Without this flag every module
     * showed "401 Unauthorized" with a button that failed again, and nothing said the user had to
     * sign in again. It goes back to `false` when a session starts or is dropped.
     */
    val rejected: StateFlow<Boolean> = _rejected.asStateFlow()

    /**
     * Called by the HTTP client on every 401. It only counts if the request carried **this
     * session's header**: a 401 from the login (a username and password someone is typing) says
     * nothing about the stored session.
     */
    fun reportUnauthorized(authHeaderUsed: String?) {
        val current = authHeader
        if (current.isNullOrEmpty() || authHeaderUsed != current) return
        if (!_rejected.value) logger.w { "The server rejected the stored session (401)" }
        _rejected.value = true
    }
    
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
        _rejected.value = false
        logger.d { 
            "Session initialized - Server: $baseUrl, User: $username" 
        }
    }
    
    fun clearSession() {
        baseUrl = null
        username = null
        appPassword = null
        authHeader = null
        _rejected.value = false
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

    fun requireSession(): SessionInfo = getSessionInfo()

    fun getAuthHeader(): String = authHeader ?: ""
}
