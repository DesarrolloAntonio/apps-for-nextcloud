package com.desarrollodroide.nextcloudapps.feature.login.model

data class LoginFormState(
    val serverUrl: String = "http://192.168.1.50:8085",
    val urlError: Boolean = false,
    val isPolling: Boolean = false
)
