package com.desarrollodroide.nextcloudapps.feature.login.model

import com.desarrollodroide.nextcloudapps.network.api.nextcloud.ServerValidationResult

/**
 * Inline validation state shown on the `ServerUrlTextField`, driven by the
 * debounced `validateServer()` call in `LoginViewModel`.
 *
 * Keeps the live feedback loop on the login form tight:
 *   - [Idle]     → nothing to say yet (empty field, or syntactic error
 *                  already surfaced via `LoginFormState.urlError`).
 *   - [Checking] → we've sent `GET /status.php` and are waiting.
 *                  Shown as a spinner in the trailing icon slot.
 *   - [Valid]    → server responded as a healthy Nextcloud. Shown as a
 *                  green check plus "Nextcloud <version>" supporting text.
 *   - [Invalid]  → any failure case. Shown as a red X plus the specific
 *                  message produced by `ServerValidationResult.toUserMessage()`.
 */
sealed class ServerValidationUiState {

    data object Idle : ServerValidationUiState()

    data object Checking : ServerValidationUiState()

    data class Valid(val version: String) : ServerValidationUiState()

    /**
     * @param retryable el fallo puede ser pasajero (sin red, timeout, 5xx, mantenimiento): Connect
     *   se queda activo, porque al pulsarlo se vuelve a validar. Antes cualquier `Invalid` lo
     *   apagaba y la validación sólo se repetía al cambiar el texto: sin red → vuelve la red →
     *   Connect seguía gris con el error viejo y había que editar la URL (QA-A1-02).
     */
    data class Invalid(val message: String, val retryable: Boolean = false) : ServerValidationUiState()
}

/**
 * ¿Merece la pena dejar reintentar? Sí cuando la culpa puede ser de la red o de un estado pasajero
 * del servidor; no cuando la dirección es mala o no es un Nextcloud, que no cambia por insistir.
 */
fun ServerValidationResult.isRetryable(): Boolean = when (this) {
    ServerValidationResult.UnknownHost,
    ServerValidationResult.ConnectionTimeout,
    ServerValidationResult.RequestTimeout,
    ServerValidationResult.MaintenanceMode,
    is ServerValidationResult.ServerError,
    is ServerValidationResult.Unknown -> true
    is ServerValidationResult.Valid,
    ServerValidationResult.InvalidUrl,
    is ServerValidationResult.TlsFailure,
    ServerValidationResult.NotNextcloud,
    ServerValidationResult.NotInstalled,
    is ServerValidationResult.ClientError -> false
}
