package com.desarrollodroide.nextcloudapps.feature.login.model

data class LoginFormState(
    val serverUrl: String = "http://192.168.1.50:8085",
    val urlError: Boolean = false,
    val isPolling: Boolean = false,
    /**
     * Live inline-validation state for the server URL, driven by the
     * debounced validator in `LoginViewModel`. Independent from [urlError],
     * which is the purely-syntactic regex check we already had.
     */
    val serverValidation: ServerValidationUiState = ServerValidationUiState.Idle,
)
