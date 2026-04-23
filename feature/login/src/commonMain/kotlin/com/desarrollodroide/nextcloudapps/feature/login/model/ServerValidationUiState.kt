package com.desarrollodroide.nextcloudapps.feature.login.model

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

    data class Invalid(val message: String) : ServerValidationUiState()
}
