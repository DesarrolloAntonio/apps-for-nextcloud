package com.desarrollodroide.nextcloudapps.data.repository

import com.desarrollodroide.nextcloudapps.model.AuthResult
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.PollResponse

interface AuthRepository {
    // Autenticación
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
    
    // Crear cuenta desde respuesta de polling
    suspend fun createAccountFromPollResponse(
        pollResponse: PollResponse,
        originalServerUrl: String
    ): NextcloudAccount
    
    // Verificación
    suspend fun verifyServer(serverUrl: String): Boolean
    
    // Sesión actual
    suspend fun getCurrentSession(): NextcloudAccount?
    
    suspend fun saveSession(account: NextcloudAccount)
    
    suspend fun clearSession()
    
    // Opcional: Validar si la sesión sigue activa
    suspend fun validateSession(): Boolean
}
