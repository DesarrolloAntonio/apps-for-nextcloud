package com.desarrollodroide.nextcloudapps.feature.login.model

import com.desarrollodroide.nextcloudapps.model.ServerValidationResult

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
     * @param retryable the failure may be transient (no network, timeout, 5xx, maintenance):
     *   Connect stays enabled, because tapping it validates again. If every `Invalid` disabled it,
     *   validation would only repeat when the text changed: no network → network comes back →
     *   Connect still grey with the old error and the user had to edit the URL.
     */
    data class Invalid(val message: String, val retryable: Boolean = false) : ServerValidationUiState()
}

/**
 * Is it worth allowing a retry? Yes when the cause may be the network or a transient server
 * state; no when the address is bad or is not a Nextcloud, which does not change by insisting.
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
