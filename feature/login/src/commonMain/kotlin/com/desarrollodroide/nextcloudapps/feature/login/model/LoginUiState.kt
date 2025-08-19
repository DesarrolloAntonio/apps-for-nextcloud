package com.desarrollodroide.nextcloudapps.feature.login.model

import com.desarrollodroide.nextcloudapps.model.User

sealed class LoginUiState {
    data object Loading : LoginUiState()
    data object Empty : LoginUiState()
    data class Success(val userDetails: User) : LoginUiState()
    data class Error(val message: String) : LoginUiState()
}
