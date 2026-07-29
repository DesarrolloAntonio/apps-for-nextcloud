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
     * AND-15: el servidor va por `http://` y hacia una dirección de internet, así que la
     * contraseña y el contenido viajan sin cifrar. Es un **aviso**, no un error: no bloquea el
     * login. En direcciones de red local (lo normal en un Nextcloud casero) va a `false` y no se
     * enseña nada.
     */
    val insecureConnectionWarning: Boolean = false,
)
