package com.desarrollodroide.nextcloudapps.domain.usecase

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.repository.AuthRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount

class SessionUseCase(
    private val authRepository: AuthRepository
) {
    private val logger = Logger.withTag("SessionUseCase")
    
    suspend fun getCurrentSession(): NextcloudAccount? {
        return authRepository.getCurrentSession()
    }
    
    suspend fun validateSession(): Boolean {
        val isValid = authRepository.validateSession()
        logger.d { "Session validation result: $isValid" }
        return isValid
    }
    
    suspend fun logout() {
        logger.d { "Logging out user" }
        authRepository.clearSession()
    }
}
