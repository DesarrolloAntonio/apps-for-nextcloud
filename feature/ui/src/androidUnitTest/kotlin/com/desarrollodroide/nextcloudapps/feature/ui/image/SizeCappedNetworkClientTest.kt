package com.desarrollodroide.nextcloudapps.feature.ui.image

import coil3.network.NetworkClient
import coil3.network.NetworkHeaders
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.network.NetworkResponseBody
import kotlinx.coroutines.runBlocking
import okio.BufferedSink
import okio.FileSystem
import okio.Path
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * [SizeCappedNetworkClient]: una imagen por encima del tope se rechaza con las cabeceras, sin leer
 * el cuerpo, y no se vuelve a pedir; por debajo —o sin `Content-Length`— pasa intacta. Y
 * [isImageTooLarge] distingue ese rechazo de cualquier otro fallo, que es lo que decide si la fila
 * de News se queda sin miniatura o enseña el icono de imagen rota.
 *
 * Los tamaños son los reales del feed «NASA Image of the Day» (cabecera `Content-Length` de
 * nasa.gov, 2026-11-19). Cada test usa su propio [OversizedImages]: el compartido arrastraría las
 * URLs rechazadas de un test a otro.
 */
class SizeCappedNetworkClientTest {

    private val webbPng = 208_563_652L // «Webb Captures Stellar Jets», 11958×11156
    private val catsHeadPng = 6_140_890L // «… Captures Eerie Cat's Head», sí carga

    @Test
    fun given_contentLengthOverTheCap_throwsAndNeverReadsTheBody() {
        val body = FakeBody()
        val client = SizeCappedNetworkClient(FakeNetworkClient(response(webbPng, body)), oversized = OversizedImages())
        var blockRan = false

        val error = assertFailsWith<ImageTooLargeException> {
            runBlocking { client.executeRequest(NetworkRequest(URL)) { blockRan = true } }
        }

        assertFalse(blockRan, "Coil no debe llegar a escribir el cuerpo en disco")
        assertFalse(body.read)
        assertTrue(body.closed, "la conexión se cierra en vez de dejarla abierta")
        assertEquals(webbPng, error.contentLength)
        assertEquals(MAX_IMAGE_BYTES, error.maxBytes)
        assertEquals(URL, error.url)
    }

    @Test
    fun given_urlAlreadyRejected_failsAgainWithoutTouchingTheNetwork() {
        val oversized = OversizedImages()
        val network = FakeNetworkClient(response(webbPng, FakeBody()))
        val client = SizeCappedNetworkClient(network, oversized = oversized)

        repeat(2) {
            assertFailsWith<ImageTooLargeException> {
                runBlocking { client.executeRequest(NetworkRequest(URL)) { "loaded" } }
            }
        }

        assertEquals(1, network.calls, "la segunda vez ya se sabe que no cabe")
        assertTrue(URL in oversized, "la fila de la lista lo consulta para no pintar miniatura")
    }

    @Test
    fun given_contentLengthUnderTheCap_passesTheResponseThrough() {
        val body = FakeBody()
        val oversized = OversizedImages()
        val client = SizeCappedNetworkClient(FakeNetworkClient(response(catsHeadPng, body)), oversized = oversized)

        val result = runBlocking { client.executeRequest(NetworkRequest(URL)) { "loaded" } }

        assertEquals("loaded", result)
        assertFalse(body.closed)
        assertFalse(URL in oversized)
    }

    @Test
    fun given_contentLengthExactlyTheCap_passes() {
        val client = SizeCappedNetworkClient(
            FakeNetworkClient(response(MAX_IMAGE_BYTES, FakeBody())),
            oversized = OversizedImages(),
        )

        assertEquals("loaded", runBlocking { client.executeRequest(NetworkRequest(URL)) { "loaded" } })
    }

    @Test
    fun given_noContentLength_passes() {
        // Respuesta `chunked`: no se sabe el tamaño de antemano y no se corta (límite documentado).
        val noLength = NetworkResponse(code = 200, body = FakeBody())
        val client = SizeCappedNetworkClient(FakeNetworkClient(noLength), maxBytes = 1, oversized = OversizedImages())

        assertEquals("loaded", runBlocking { client.executeRequest(NetworkRequest(URL)) { "loaded" } })
    }

    @Test
    fun given_capRejection_isImageTooLarge_evenWhenWrapped() {
        val rejection = ImageTooLargeException(URL, webbPng, MAX_IMAGE_BYTES)

        assertTrue(rejection.isImageTooLarge())
        assertTrue(IOException("wrapped", rejection).isImageTooLarge())
    }

    @Test
    fun given_otherFailure_isNotImageTooLarge() {
        // Sin red o un 404: la fila sigue enseñando el icono de imagen rota.
        assertFalse(IOException("Unable to resolve host \"www.nasa.gov\"").isImageTooLarge())
        assertFalse(IllegalStateException("HTTP 404").isImageTooLarge())
    }

    private fun response(contentLength: Long, body: FakeBody) = NetworkResponse(
        code = 200,
        headers = NetworkHeaders.Builder()
            .set("content-length", contentLength.toString()) // en minúsculas, como llega por HTTP/2
            .set("Content-Type", "image/png")
            .build(),
        body = body,
    )

    private class FakeNetworkClient(private val response: NetworkResponse) : NetworkClient {
        var calls = 0

        override suspend fun <T> executeRequest(
            request: NetworkRequest,
            block: suspend (response: NetworkResponse) -> T,
        ): T {
            calls++
            return block(response)
        }
    }

    private class FakeBody : NetworkResponseBody {
        var read = false
        var closed = false

        override suspend fun writeTo(sink: BufferedSink) {
            read = true
        }

        override suspend fun writeTo(fileSystem: FileSystem, path: Path) {
            read = true
        }

        override fun close() {
            closed = true
        }
    }

    private companion object {
        const val URL = "https://www.nasa.gov/wp-content/uploads/2026/10/55572978759-545472774e-o.png"
    }
}
