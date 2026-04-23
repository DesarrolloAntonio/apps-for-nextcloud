package com.desarrollodroide.nextcloudapps.network.api

/**
 * Transport-layer network error, normalised across Ktor engines
 * (OkHttp on Android, Darwin on iOS, CIO / OkHttp on JVM).
 *
 * Produced by [NetworkErrorClassifier.classify] from a raw [Throwable] so
 * features don't have to repeat the same `when (e is UnknownHostException …)`
 * dance that differs subtly on every engine.
 *
 * This is **transport-only** — it doesn't know anything about Nextcloud's
 * status.php payloads, maintenance flags, or anything else application-level.
 * Feature-specific result types (see `ServerValidationResult` for the login
 * flow) can compose on top of this.
 */
sealed class NetworkError {

    /**
     * DNS resolution failed — the hostname does not resolve from this device.
     * Typical causes: typo in URL, offline device, LAN-only hostname accessed
     * from outside, Tailscale MagicDNS with Tailscale not running on device.
     */
    data object UnknownHost : NetworkError()

    /**
     * TCP connection could not be established within the configured timeout.
     * Typical causes: server offline, wrong port, firewall dropping SYN,
     * device not on the same network as a LAN-only server.
     */
    data object ConnectionTimeout : NetworkError()

    /**
     * Connection established but the full request didn't complete in time.
     * Typical causes: server overloaded, large response, slow DB under load.
     */
    data object RequestTimeout : NetworkError()

    /**
     * TLS handshake failed — self-signed certificate, expired cert, bad
     * hostname in cert, unsupported cipher suite.
     *
     * @param reason Short reason string pulled from the underlying exception.
     */
    data class TlsFailure(val reason: String) : NetworkError()

    /**
     * Server returned a 5xx status code. Often transient (502 during Apache
     * reload, 504 from reverse proxy); retrying or waiting usually fixes it.
     */
    data class ServerError(val statusCode: Int) : NetworkError()

    /**
     * Server returned a 4xx status code. Auth (401/403) and not-found (404)
     * usually mean the URL or credentials are wrong; rate limits (429) are
     * transient.
     */
    data class ClientError(val statusCode: Int) : NetworkError()

    /**
     * Anything we don't specifically classify. Keep [cause] short — it is
     * surfaced to the user via "details" disclosures, not main messaging.
     */
    data class Unknown(val cause: String?) : NetworkError()
}
