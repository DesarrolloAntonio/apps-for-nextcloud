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
 * [SizeCappedNetworkClient]: an image above the cap is rejected from its headers, without reading
 * the body, and is not requested again; below it — or without `Content-Length` — it passes intact.
 * And [isImageTooLarge] tells that rejection apart from any other failure, which decides whether
 * the News row stays without a thumbnail or shows the broken-image icon.
 *
 * The sizes are real ones from the "NASA Image of the Day" feed (`Content-Length` header from
 * nasa.gov). Each test uses its own [OversizedImages]: the shared one would carry rejected URLs
 * over from one test to the next.
 */
class SizeCappedNetworkClientTest {

    private val webbPng = 208_563_652L // «Webb Captures Stellar Jets», 11958×11156
    private val catsHeadPng = 6_140_890L // "… Captures Eerie Cat's Head", this one loads

    @Test
    fun given_contentLengthOverTheCap_throwsAndNeverReadsTheBody() {
        val body = FakeBody()
        val client = SizeCappedNetworkClient(FakeNetworkClient(response(webbPng, body)), oversized = OversizedImages())
        var blockRan = false

        val error = assertFailsWith<ImageTooLargeException> {
            runBlocking { client.executeRequest(NetworkRequest(URL)) { blockRan = true } }
        }

        assertFalse(blockRan, "Coil must not get to write the body to disk")
        assertFalse(body.read)
        assertTrue(body.closed, "the connection is closed instead of left open")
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

        assertEquals(1, network.calls, "the second time it is already known not to fit")
        assertTrue(URL in oversized, "the list row checks it to avoid drawing a thumbnail")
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
        // `chunked` response: the size is not known beforehand and it is not cut (documented limit).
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
        // No network or a 404: the row keeps showing the broken-image icon.
        assertFalse(IOException("Unable to resolve host \"www.nasa.gov\"").isImageTooLarge())
        assertFalse(IllegalStateException("HTTP 404").isImageTooLarge())
    }

    private fun response(contentLength: Long, body: FakeBody) = NetworkResponse(
        code = 200,
        headers = NetworkHeaders.Builder()
            .set("content-length", contentLength.toString()) // lowercase, as it arrives over HTTP/2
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
