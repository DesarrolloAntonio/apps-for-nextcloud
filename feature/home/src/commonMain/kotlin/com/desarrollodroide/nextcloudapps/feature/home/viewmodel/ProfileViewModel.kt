package com.desarrollodroide.nextcloudapps.feature.home.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import kotlinx.coroutines.launch

class ProfileViewModel(
    private val sessionUseCase: SessionUseCase
) : ViewModel() {
    
    private val logger = Logger.withTag("ProfileViewModel")
    
    fun logout() {
        viewModelScope.launch {
            try {
                sessionUseCase.logout()
                logger.d { "User logged out successfully" }
            } catch (e: Exception) {
                logger.e(e) { "Error during logout: ${e.message}" }
            }
        }
    }
}
