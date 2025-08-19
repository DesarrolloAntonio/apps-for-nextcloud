package com.desarrollodroide.nextcloudapps.feature.auth.model

data class LoginFormState(
    val serverUrl: String = "",
    val userName: String = "",
    val password: String = "",
    val rememberSession: Boolean = true,
    val serverUrlError: Boolean = false,
    val userNameError: Boolean = false,
    val passwordError: Boolean = false,
    val isCheckingServer: Boolean = false,
    val requires2FA: Boolean = false
)
