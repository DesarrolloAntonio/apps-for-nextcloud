package com.desarrollodroide.nextcloudapps.feature.login.model

data class LoginFormState(
    val serverUrl: String = "",
    val urlError: Boolean = false,
    val isPolling: Boolean = false,
    /**
     * Live inline-validation state for the server URL, driven by the
     * debounced validator in `LoginViewModel`. Independent from [urlError],
     * which is the purely-syntactic regex check we already had.
     */
    val serverValidation: ServerValidationUiState = ServerValidationUiState.Idle,
    /**
     * The server uses `http://` and an internet address, so the password and the content travel
     * unencrypted. It is a **warning**, not an error: it does not block the login. On local network
     * addresses (the normal case for a home Nextcloud) it is `false` and nothing is shown.
     */
    val insecureConnectionWarning: Boolean = false,
)
