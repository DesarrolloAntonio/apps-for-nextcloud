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
        val darwinCode = e.darwinErrorCode()

        return when {
            e is HttpRequestTimeoutException -> NetworkError.RequestTimeout
            e is ConnectTimeoutException -> NetworkError.ConnectionTimeout
            e is SocketTimeoutException -> NetworkError.RequestTimeout

            // With no connection at all, Darwin has its own errors; Android fails with a DNS error.
            darwinCode in DarwinErrorCodes.unknownHost || darwinCode in DarwinErrorCodes.offline ->
                NetworkError.UnknownHost
            darwinCode in DarwinErrorCodes.tls ->
                NetworkError.TlsFailure(reason = shortReason(e))
            darwinCode == DarwinErrorCodes.CANNOT_CONNECT || darwinCode == DarwinErrorCodes.CONNECTION_LOST ->
                NetworkError.ConnectionTimeout

            // DNS failures bubble up as UnknownHostException on OkHttp.
            className.contains("UnknownHost") ||
                message.contains("No address associated with hostname", true) ->
                NetworkError.UnknownHost

            // TLS failures: SSLHandshakeException, SSLPeerUnverifiedException,
            // CertificateException on OkHttp.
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
            //   * Sockets:          "Network is unreachable"
            className.contains("ConnectException") ||
                message.contains("Failed to connect", true) ||
                message.contains("Connection refused", true) ||
                message.contains("Connection reset", true) ||
                message.contains("Network is unreachable", true) ->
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

/**
 * The `NSURLError` code of a failure of the iOS engine, or `null` if it is not one. Ktor puts the whole `NSError` in the
 * message, and only its code can be compared: iOS writes the words in the language of the app.
 */
internal fun Throwable.darwinErrorCode(): Int? =
    DARWIN_ERROR.find(message.orEmpty())?.groupValues?.get(1)?.toIntOrNull()

private val DARWIN_ERROR = Regex("Domain=NSURLErrorDomain Code=(-\\d+)")

/** The codes of `NSURLError` that say why a request did not get through. */
internal object DarwinErrorCodes {
    /** `CannotFindHost`, `DNSLookupFailed`. */
    val unknownHost = setOf(-1003, -1006)

    /** `NotConnectedToInternet`, `InternationalRoamingOff`, `DataNotAllowed`. */
    val offline = setOf(-1009, -1018, -1020)

    /** From `SecureConnectionFailed` to `ClientCertificateRequired`. */
    val tls = -1206..-1200

    const val CANNOT_CONNECT = -1004
    const val CONNECTION_LOST = -1005
}
