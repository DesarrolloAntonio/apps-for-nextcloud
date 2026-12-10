package com.desarrollodroide.nextcloudapps.network.di.nextcloud

import io.ktor.client.network.sockets.SocketTimeoutException
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Covers [isRetryableNetworkException]. Like `NetworkErrorClassifierTest`, it uses fake exceptions
 * whose simple names and messages mirror the real engine ones, which aren't visible in commonMain.
 */
class RetryPolicyTest {

    /** What Ktor's Darwin engine throws: the NSError description ends up in the message. */
    private class DarwinHttpRequestException(message: String) : RuntimeException(message)
    private class UnknownHostException(message: String? = null) : RuntimeException(message)

    @Test
    fun givenIosNotConnectedToInternet_whenChecked_isNotRetried() {
        val e = DarwinHttpRequestException(
            "Exception in http request: Error Domain=NSURLErrorDomain Code=-1009 " +
                "\"The Internet connection appears to be offline.\""
        )
        assertFalse(isRetryableNetworkException(e))
    }

    @Test
    fun givenIosTimeout_whenChecked_isRetried() {
        // The pair of the test above: another Darwin error, transient, still retried.
        val e = DarwinHttpRequestException(
            "Exception in http request: Error Domain=NSURLErrorDomain Code=-1001 " +
                "\"The request timed out.\""
        )
        assertTrue(isRetryableNetworkException(e))
    }

    @Test
    fun givenUnknownHost_whenChecked_isNotRetried() {
        assertFalse(isRetryableNetworkException(UnknownHostException("nube.example.com")))
    }

    @Test
    fun givenSocketTimeout_whenChecked_isRetried() {
        assertTrue(isRetryableNetworkException(SocketTimeoutException("read timed out")))
    }

    @Test
    fun givenCancellation_whenChecked_isNotRetried() {
        assertFalse(isRetryableNetworkException(kotlinx.coroutines.CancellationException("cancelled")))
    }
}
