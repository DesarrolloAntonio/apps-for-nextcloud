package com.desarrollodroide.nextcloudapps.feature.ui.image

import coil3.network.NetworkClient
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Byte cap for a remote image: above it, it is not even downloaded.
 *
 * Feeds sometimes serve the uncompressed original as `enclosureLink` — "NASA Image of the Day"
 * ships PNGs of 97, 109 and 209 MB — and Coil downloads it WHOLE to disk before shrinking it to
 * 56 dp. Coil's disk cache is 2 % of the free space (≈146 MB on an emulator), so the 209 MB one
 * does not even fit: it is deleted after being read and every time the row is drawn again without
 * the memory cache it is downloaded again, also over mobile data.
 *
 * Among 443 image attachments in a test feed set, 30 MiB lets through those of ≤28 MB and blocks 4
 * (three NASA PNGs and a 64 MB JPG). Without a cap, some of them end up showing after 20–40 s of
 * spinner; with it they do not: the list row has no thumbnail and the article offers "Open Image".
 *
 * It lives in `feature/ui` and not in `composeApp` so the News rows can tell this failure apart
 * from the others ([isImageTooLarge]); `composeApp` depends on `feature/ui`, not the other way.
 */
const val MAX_IMAGE_BYTES: Long = 30L * 1024 * 1024

class ImageTooLargeException(
    val url: String,
    val contentLength: Long,
    val maxBytes: Long,
) : IOException("Image of $contentLength bytes is over the $maxBytes-byte cap: $url")

/**
 * `true` if an image failure is the size cap and not another one (no network, 404…). It also
 * checks the causes in case a layer wraps it.
 */
fun Throwable.isImageTooLarge(): Boolean =
    generateSequence(this) { it.cause }.take(MAX_CAUSE_DEPTH).any { it is ImageTooLargeException }

private const val MAX_CAUSE_DEPTH = 8

/**
 * URLs the cap has already rejected in this process, with their size. That way a row that comes
 * back on screen is drawn without a thumbnail from the first frame (no spinner, no jump), and the
 * client does not open the connection again. In memory only: when the app is reopened each URL is
 * checked once more.
 */
class OversizedImages {
    private val sizes = ConcurrentHashMap<String, Long>()

    operator fun contains(url: String): Boolean = sizes.containsKey(url)

    internal fun sizeOf(url: String): Long? = sizes[url]

    internal fun record(url: String, contentLength: Long) {
        sizes[url] = contentLength
    }

    companion object {
        /** The one shared by the app's loader (`App.kt`) and the News rows. */
        val shared = OversizedImages()
    }
}

/**
 * A Coil [NetworkClient] that rejects the response as soon as the headers arrive if its
 * `Content-Length` exceeds [maxBytes]: the body is not read, it is closed, the URL is recorded in
 * [oversized] and the request ends in [ImageTooLargeException]. Later requests to that URL fail the
 * same way without touching the network.
 *
 * Without `Content-Length` (a `chunked` response) there is nothing to check and it passes: counting
 * bytes while downloading would require wrapping the body, and static image servers send it.
 */
class SizeCappedNetworkClient(
    private val delegate: NetworkClient,
    private val maxBytes: Long = MAX_IMAGE_BYTES,
    private val oversized: OversizedImages = OversizedImages.shared,
) : NetworkClient {

    override suspend fun <T> executeRequest(
        request: NetworkRequest,
        block: suspend (response: NetworkResponse) -> T,
    ): T {
        oversized.sizeOf(request.url)?.let { known ->
            throw ImageTooLargeException(request.url, known, maxBytes)
        }
        return delegate.executeRequest(request) { response ->
            val contentLength = response.headers[CONTENT_LENGTH]?.toLongOrNull()
            if (contentLength != null && contentLength > maxBytes) {
                response.body?.close()
                oversized.record(request.url, contentLength)
                throw ImageTooLargeException(request.url, contentLength, maxBytes)
            }
            block(response)
        }
    }

    private companion object {
        const val CONTENT_LENGTH = "Content-Length"
    }
}
