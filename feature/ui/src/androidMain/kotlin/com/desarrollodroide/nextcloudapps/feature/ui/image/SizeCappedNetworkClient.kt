package com.desarrollodroide.nextcloudapps.feature.ui.image

import coil3.network.NetworkClient
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Tope de bytes de una imagen remota: por encima, ni se descarga.
 *
 * Los feeds sirven a veces el original sin comprimir como `enclosureLink` —«NASA Image of the Day»
 * trae PNG de 97, 109 y 209 MB—, y Coil lo baja ENTERO a disco antes de reducirlo a 56 dp. La caché
 * de disco de Coil mide el 2 % del espacio libre (≈146 MB en el AVD), así que el de 209 MB ni cabe:
 * se borra al terminar de leerlo y cada vez que la fila vuelve a pintarse sin la caché de memoria se
 * descarga otra vez, también con datos móviles.
 *
 * De los 443 adjuntos de imagen del emulador, 30 MiB deja pasar los de ≤28 MB y bloquea 4 (tres
 * PNG de NASA y un JPG de 64 MB). Sin tope, Webb y Hubble acaban saliendo tras 20–40 s de spinner
 * (las otras dos no se han probado); con él no salen: la fila de la lista se queda sin miniatura y
 * el artículo ofrece «Open Image». Decidido el 2026-11-19. Ver `NEWS-IMG-1` en
 * `docs/NEWS_STATUS.md`.
 *
 * Vive en `feature/ui` y no en `composeApp` para que las filas de News distingan este fallo de los
 * demás ([isImageTooLarge]); `composeApp` depende de `feature/ui`, al revés no.
 */
const val MAX_IMAGE_BYTES: Long = 30L * 1024 * 1024

class ImageTooLargeException(
    val url: String,
    val contentLength: Long,
    val maxBytes: Long,
) : IOException("Image of $contentLength bytes is over the $maxBytes-byte cap: $url")

/**
 * `true` si el fallo de una imagen es el tope de tamaño y no otro (sin red, 404…). Mira también las
 * causas por si alguna capa la envuelve.
 */
fun Throwable.isImageTooLarge(): Boolean =
    generateSequence(this) { it.cause }.take(MAX_CAUSE_DEPTH).any { it is ImageTooLargeException }

private const val MAX_CAUSE_DEPTH = 8

/**
 * URLs que el tope ya rechazó en este proceso, con su tamaño. Así una fila que vuelve a entrar en
 * pantalla se pinta sin miniatura desde el primer fotograma (sin spinner ni salto), y el cliente no
 * vuelve a abrir la conexión. Sólo en memoria: al reabrir la app se mira otra vez cada URL, una vez.
 */
class OversizedImages {
    private val sizes = ConcurrentHashMap<String, Long>()

    operator fun contains(url: String): Boolean = sizes.containsKey(url)

    internal fun sizeOf(url: String): Long? = sizes[url]

    internal fun record(url: String, contentLength: Long) {
        sizes[url] = contentLength
    }

    companion object {
        /** El que comparten el loader de la app (`App.kt`) y las filas de News. */
        val shared = OversizedImages()
    }
}

/**
 * [NetworkClient] de Coil que rechaza la respuesta en cuanto llegan las cabeceras si su
 * `Content-Length` pasa de [maxBytes]: el cuerpo no se lee, se cierra, la URL se apunta en
 * [oversized] y la petición acaba en [ImageTooLargeException]. Las siguientes peticiones a esa URL
 * fallan igual sin tocar la red.
 *
 * Sin `Content-Length` (respuesta `chunked`) no hay nada que mirar y pasa: contar bytes mientras se
 * descarga obligaría a envolver el cuerpo, y los servidores de imágenes estáticas lo mandan.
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
