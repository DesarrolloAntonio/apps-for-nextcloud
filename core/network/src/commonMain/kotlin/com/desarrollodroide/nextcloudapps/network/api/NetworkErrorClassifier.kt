package com.desarrollodroide.nextcloudapps.network.api

import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.ServerResponseException

/**
 * Maps a raw [Throwable] raised by a Ktor call to a normalised [NetworkError].
 *
 * Identifies TLS and DNS failures by class-name substring to avoid pulling
 * platform-specific dependencies into commonMain — the concrete exception
 * types vary between Darwin / OkHttp / JVM engines, but the simple names
 * (`UnknownHostException`, `SSLHandshakeException`, `ConnectException`…)
 * don't.
 *
 * Use this anywhere in the stack that wants a tailored error — not just
 * login. Feature-specific result types can wrap the returned [NetworkError]
 * (see `ServerValidationResult.Transport` on top of this for the login flow).
 */
object NetworkErrorClassifier {

    /**
     * @return the [NetworkError] that best describes [e], falling back to
     *   [NetworkError.Unknown] with a short cause string.
     */
    fun classify(e: Throwable): NetworkError {
        val className = e::class.simpleName.orEmpty()
        val message = e.message.orEmpty()

        return when {
            e is HttpRequestTimeoutException -> NetworkError.RequestTimeout
            e is ConnectTimeoutException -> NetworkError.ConnectionTimeout
            e is SocketTimeoutException -> NetworkError.RequestTimeout

            // DNS failures bubble up as UnknownHostException on OkHttp and as
            // an NSURLError on Darwin whose message mentions "hostname".
            className.contains("UnknownHost") ||
                message.contains("No address associated with hostname", true) ||
                message.contains("hostname could not be found", true) ||
                // Darwin with no connection at all; Android fails with a DNS error in the same situation.
                message.contains("appears to be offline", true) ->
                NetworkError.UnknownHost

            // TLS failures: SSLHandshakeException, SSLPeerUnverifiedException,
            // CertificateException on OkHttp; NSURLErrorSecureConnection on
            // Darwin.
            className.contains("SSL") ||
                className.contains("Certificate") ||
                className.contains("Handshake") ||
                message.contains("certificate", true) ||
                message.contains("SSL", true) ||
                message.contains("TLS", true) ->
                NetworkError.TlsFailure(reason = shortReason(e))

            // Several engines report TCP-level failures as plain IOException
            // / ConnectException without a specific subclass. Message strings
            // vary:
            //   * OkHttp (Android): "Failed to connect to /192.0.2.1:9999"
            //   * JVM / JDK:        "Connection refused", "Connection reset"
            //   * Darwin:           "Network is unreachable", "Could not connect to the server",
            //                       "The network connection was lost"
            className.contains("ConnectException") ||
                message.contains("Failed to connect", true) ||
                message.contains("Connection refused", true) ||
                message.contains("Connection reset", true) ||
                message.contains("Network is unreachable", true) ||
                message.contains("Could not connect to the server", true) ||
                message.contains("network connection was lost", true) ->
                NetworkError.ConnectionTimeout

            e is ClientRequestException ->
                NetworkError.ClientError(e.response.status.value)
            e is ServerResponseException ->
                NetworkError.ServerError(e.response.status.value)
            e is ResponseException ->
                NetworkError.Unknown(cause = shortReason(e))

            else -> NetworkError.Unknown(cause = shortReason(e))
        }
    }

    /**
     * Trims exception messages to a UI-safe length. Some engines embed
     * 2 KB of certificate PEM or a stack trace into the message string;
     * we don't want that surfaced verbatim in a Snackbar.
     */
    private fun shortReason(e: Throwable): String =
        e.message?.take(200) ?: e::class.simpleName ?: "unknown"
}
