package com.desarrollodroide.nextcloudapps.feature.login.model

data class LoginFormState(
    val serverUrl: String = "",
    val urlError: Boolean = false,
    val isPolling: Boolean = false
)
