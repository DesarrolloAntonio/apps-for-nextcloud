package com.desarrollodroide.nextcloudapps.feature.login.ui.models

import com.desarrollodroide.nextcloudapps.model.text.UiText

data class LoginFormState(
    val serverUrl: String = "",
    val urlError: Boolean = false,
    val isPolling: Boolean = false,
    /**
     * Live inline-validation state for the server URL, driven by the debounced validator in `LoginViewModel`.
     * Independent from [urlError], which is only the syntax check.
     */
    val serverValidation: ServerValidationUiState = ServerValidationUiState.Idle,
    /**
     * The server uses `http://` and an internet address, so the password and the content travel
     * unencrypted. It is a **warning**, not an error: it does not block the login. On local network
     * addresses (the normal case for a home Nextcloud) it is `false` and nothing is shown.
     */
    val insecureConnectionWarning: Boolean = false,
    /** What signing in would delete, waiting for the user to decide. See `LoginViewModel.answerChangesToLose`. */
    val changesToLose: UiText? = null,
)
