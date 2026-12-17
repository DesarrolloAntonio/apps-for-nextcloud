package com.desarrollodroide.nextcloudapps.network.api

import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Covers the main classification branches of [NetworkErrorClassifier].
 *
 * The classifier matches on exception **class-name substring** and
 * **message substring** rather than concrete types — this is deliberate,
 * because the real types vary between Darwin / OkHttp / JVM engines and
 * aren't visible in commonMain. These tests therefore use a handful of
 * fake [Throwable] subclasses whose simple names mirror the real ones
 * (e.g. `UnknownHostException`, `SSLHandshakeException`).
 */
class NetworkErrorClassifierTest {

    private class UnknownHostException(message: String? = null) : RuntimeException(message)
    private class SSLHandshakeException(message: String? = null) : RuntimeException(message)
    private class SSLPeerUnverifiedException(message: String? = null) : RuntimeException(message)
    private class CertificateException(message: String? = null) : RuntimeException(message)
    private class ConnectException(message: String? = null) : RuntimeException(message)

    @Test
    fun givenHttpRequestTimeout_whenClassified_returnsRequestTimeout() {
        val e = HttpRequestTimeoutException("GET http://example.com", 5000L)
        assertEquals(NetworkError.RequestTimeout, NetworkErrorClassifier.classify(e))
    }

    @Test
    fun givenConnectTimeout_whenClassified_returnsConnectionTimeout() {
        val e = ConnectTimeoutException("http://example.com")
        assertEquals(NetworkError.ConnectionTimeout, NetworkErrorClassifier.classify(e))
    }

    @Test
    fun givenSocketTimeout_whenClassified_returnsRequestTimeout() {
        val e = SocketTimeoutException("http://example.com")
        assertEquals(NetworkError.RequestTimeout, NetworkErrorClassifier.classify(e))
    }

    @Test
    fun givenUnknownHostExceptionByClassName_whenClassified_returnsUnknownHost() {
        val e = UnknownHostException("nope.invalid")
        assertEquals(NetworkError.UnknownHost, NetworkErrorClassifier.classify(e))
    }

    @Test
    fun givenDarwinHostMessage_whenClassified_returnsUnknownHost() {
        // Darwin NSURLError doesn't match by class name, but the message does.
        val e = RuntimeException("A server with the specified hostname could not be found.")
        assertEquals(NetworkError.UnknownHost, NetworkErrorClassifier.classify(e))
    }

    @Test
    fun givenOkHttpNoAddressMessage_whenClassified_returnsUnknownHost() {
        val e = RuntimeException("No address associated with hostname")
        assertEquals(NetworkError.UnknownHost, NetworkErrorClassifier.classify(e))
    }

    @Test
    fun givenSSLHandshakeException_whenClassified_returnsTlsFailure() {
        val e = SSLHandshakeException("Chain validation failed")
        val result = NetworkErrorClassifier.classify(e)
        assertIs<NetworkError.TlsFailure>(result)
        assertTrue(result.reason.contains("Chain validation"))
    }

    @Test
    fun givenCertificateException_whenClassified_returnsTlsFailure() {
        val e = CertificateException("Hostname mismatch")
        assertIs<NetworkError.TlsFailure>(NetworkErrorClassifier.classify(e))
    }

    @Test
    fun givenSSLPeerUnverified_whenClassified_returnsTlsFailure() {
        val e = SSLPeerUnverifiedException("Peer not verified")
        assertIs<NetworkError.TlsFailure>(NetworkErrorClassifier.classify(e))
    }

    @Test
    fun givenTlsMessageOnGenericException_whenClassified_returnsTlsFailure() {
        val e = RuntimeException("The certificate for this server is invalid.")
        assertIs<NetworkError.TlsFailure>(NetworkErrorClassifier.classify(e))
    }

    @Test
    fun givenConnectExceptionByClassName_whenClassified_returnsConnectionTimeout() {
        val e = ConnectException("Connection refused")
        assertEquals(NetworkError.ConnectionTimeout, NetworkErrorClassifier.classify(e))
    }

    @Test
    fun givenOkHttpFailedToConnectMessage_whenClassified_returnsConnectionTimeout() {
        val e = RuntimeException("Failed to connect to /192.0.2.1:9999")
        assertEquals(NetworkError.ConnectionTimeout, NetworkErrorClassifier.classify(e))
    }

    @Test
    fun givenDarwinNetworkUnreachableMessage_whenClassified_returnsConnectionTimeout() {
        val e = RuntimeException("Network is unreachable")
        assertEquals(NetworkError.ConnectionTimeout, NetworkErrorClassifier.classify(e))
    }

    /** The whole error of iOS must not reach the screen: it is several lines of technical text. */
    @Test
    fun givenDarwinErrors_whenClassified_areNotUnknown() {
        fun darwin(code: Int, text: String) =
            RuntimeException("Exception in http request: Error Domain=NSURLErrorDomain Code=$code \"$text\"")

        assertEquals(
            NetworkError.UnknownHost,
            NetworkErrorClassifier.classify(darwin(-1009, "The Internet connection appears to be offline."))
        )
        for (
            e in listOf(
                darwin(-1004, "Could not connect to the server."), darwin(-1005, "The network connection was lost.")
            )
        ) assertEquals(NetworkError.ConnectionTimeout, NetworkErrorClassifier.classify(e))
    }

    @Test
    fun givenTotallyUnknownException_whenClassified_returnsUnknownWithCause() {
        val e = RuntimeException("something weird happened")
        val result = NetworkErrorClassifier.classify(e)
        assertIs<NetworkError.Unknown>(result)
        assertEquals("something weird happened", result.cause)
    }

    @Test
    fun givenVeryLongMessage_whenClassified_truncatesToTwoHundredChars() {
        val longMessage = "x".repeat(1000)
        val e = RuntimeException(longMessage)
        val result = NetworkErrorClassifier.classify(e)
        assertIs<NetworkError.Unknown>(result)
        assertEquals(200, result.cause?.length)
    }
}
