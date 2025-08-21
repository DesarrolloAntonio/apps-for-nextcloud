package com.desarrollodroide.nextcloudapps.feature.login.model

data class LoginFormState(
    val serverUrl: String = "http://192.168.1.27:8081",
    val urlError: Boolean = false,
    val isPolling: Boolean = false
)
