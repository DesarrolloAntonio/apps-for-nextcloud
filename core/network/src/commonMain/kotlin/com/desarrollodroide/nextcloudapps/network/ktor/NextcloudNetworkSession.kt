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
     * `true` cuando el servidor ha contestado **401 a una petición firmada con esta sesión**: la
     * app-password se revocó o caducó y ningún «Reintentar» lo va a arreglar (QA17-01-11). Antes,
     * cada módulo enseñaba «401 Unauthorized» con un botón que volvía a fallar y nada decía que
     * había que volver a entrar. Vuelve a `false` al empezar o tirar una sesión.
     */
    val rejected: StateFlow<Boolean> = _rejected.asStateFlow()

    /**
     * Lo llama el cliente HTTP con cada 401. Sólo cuenta si la petición llevaba **la cabecera de
     * esta sesión**: un 401 del login (usuario y contraseña que alguien está tecleando) no dice nada
     * de la sesión guardada.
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
