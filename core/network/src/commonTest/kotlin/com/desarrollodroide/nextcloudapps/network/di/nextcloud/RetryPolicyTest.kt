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

    private fun darwin(code: Int, text: String) =
        DarwinHttpRequestException("Exception in http request: Error Domain=NSURLErrorDomain Code=$code \"$text\"")

    /** iOS writes the words in the language of the app: only the code can be trusted. */
    @Test
    fun givenIosFailureThatWaitingDoesNotFix_whenChecked_isNotRetried() {
        for (
            e in listOf(
                darwin(-1009, "The Internet connection appears to be offline."),
                darwin(-1009, "Parece que la conexión a Internet está desactivada."),
                darwin(-1003, "A server with the specified hostname could not be found."),
                darwin(-1003, "No se ha encontrado ningún servidor con el nombre de host especificado."),
                darwin(-1004, "No se ha podido establecer conexión con el servidor."),
                darwin(-1202, "El certificado de este servidor no es válido.")
            )
        ) assertFalse(isRetryableNetworkException(e), e.message)
    }

    @Test
    fun givenIosTransientFailure_whenChecked_isRetried() {
        // The pair of the test above.
        assertTrue(isRetryableNetworkException(darwin(-1001, "The request timed out.")))
        assertTrue(isRetryableNetworkException(darwin(-1005, "Se ha perdido la conexión de red.")))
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
