package com.desarrollodroide.nextcloudapps.model

/**
 * Structured result of pre-OAuth server validation.
 *
 * Returned by the server validation of the login flow (`AuthRepository.validateServer` and
 * `AuthRepository.probeLoginEndpoint`). Callers are expected to surface each case with a
 * tailored, user-facing message (see `LoginViewModel`).
 *
 * This sealed class is the single channel through which network/server
 * failures flow into the login UI, so every new failure mode the app wants
 * to react to should get its own case here (not a new string field).
 */
sealed class ServerValidationResult {

    /**
     * The server responded to `/status.php` with a valid Nextcloud payload,
     * it is installed and not in maintenance mode.
     *
     * @param serverUrl Where it answered from, which is the address to use from here on. It is not the one that was
     *   asked for if the server redirects: usually from `http://` to `https://`. Only reads follow a redirect, so with
     *   the typed address nothing could be saved, and every request would go out unencrypted first.
     * @param version Full numeric version (e.g. `"33.0.2.2"`).
     * @param versionString Human version (e.g. `"33.0.2"`).
     * @param productName Server product name (usually `"Nextcloud"`).
     */
    data class Valid(
        val serverUrl: String,
        val version: String,
        val versionString: String,
        val productName: String,
    ) : ServerValidationResult()

    /**
     * The URL the user typed did not parse / is syntactically invalid. This
     * is normally caught by `UrlUtils.isValid` before the validator runs; it
     * is included here to keep callers exhaustive.
     */
    data object InvalidUrl : ServerValidationResult()

    /**
     * DNS resolution failed — the hostname does not resolve from this device.
     * Typical causes: typo in URL, offline device, LAN-only hostname accessed
     * from outside, Tailscale MagicDNS with Tailscale not running on device.
     */
    data object UnknownHost : ServerValidationResult()

    /**
     * TCP connection could not be established within the configured timeout.
     * Typical causes: server offline, wrong port, firewall dropping SYN,
     * device not on the same network as a LAN-only server.
     */
    data object ConnectionTimeout : ServerValidationResult()

    /**
     * Connection established but the full request didn't complete in time.
     * Typical causes: server overloaded, large response, slow DB under load.
     */
    data object RequestTimeout : ServerValidationResult()

    /**
     * TLS handshake failed — self-signed certificate, expired cert, bad
     * hostname in cert, unsupported cipher suite.
     *
     * @param reason Short reason string pulled from the underlying exception.
     */
    data class TlsFailure(val reason: String) : ServerValidationResult()

    /**
     * The endpoint responded but the payload is not a valid Nextcloud
     * `status.php`. The URL points at something else (proxy landing page,
     * router admin, another web app, etc.).
     */
    data object NotNextcloud : ServerValidationResult()

    /**
     * Nextcloud responds but reports `installed: false` (fresh install not
     * completed). User should finish the web installer first.
     */
    data object NotInstalled : ServerValidationResult()

    /**
     * Nextcloud responds with `maintenance: true`. Any API call would fail
     * with 503 until the admin disables maintenance mode.
     */
    data object MaintenanceMode : ServerValidationResult()

    /**
     * Server returned a 5xx status code. Often transient (502 during Apache
     * reload, 504 from reverse proxy); retrying or waiting usually fixes it.
     */
    data class ServerError(val statusCode: Int) : ServerValidationResult()

    /**
     * Server returned a 4xx status code (other than 404 which is treated as
     * NotNextcloud). Commonly 401/403 when the URL is behind an auth proxy.
     */
    data class ClientError(val statusCode: Int) : ServerValidationResult()

    /**
     * Anything we don't specifically classify. Keep [cause] short — it is
     * surfaced to the user via "details" disclosures, not main messaging.
     */
    data class Unknown(val cause: String?) : ServerValidationResult()
}
