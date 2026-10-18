package com.desarrollodroide.nextcloudapps.feature.ui.components.share

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.HttpURLConnection
import java.net.URL

/**
 * El título de la página de [url] para la hoja de compartir, cuando la app de origen no lo manda
 * (Chrome sí lo pone en `EXTRA_SUBJECT`; muchas otras sólo mandan la URL).
 *
 * Con un `HttpURLConnection` suelto y no con el cliente de Ktor de la app a propósito: ése lleva
 * las credenciales de Nextcloud, y aquí se habla con una web cualquiera.
 *
 * Nunca hace esperar: como mucho [timeoutMs], sólo lee el principio de la página y cualquier fallo
 * (sin red, no es HTML, redirección rara) es `null` y la hoja se queda con lo que tenía.
 */
suspend fun fetchLinkTitle(url: String, timeoutMs: Long = 2_500): String? = withContext(Dispatchers.IO) {
    withTimeoutOrNull(timeoutMs) {
        runCatching {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = timeoutMs.toInt()
                connection.readTimeout = timeoutMs.toInt()
                connection.instanceFollowRedirects = true
                connection.setRequestProperty("Accept", "text/html")
                // Hay webs que a un cliente sin User-Agent le sirven una página de error.
                connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) NextcloudApps")
                if (connection.responseCode !in 200..299) return@runCatching null
                if (connection.contentType?.contains("html", ignoreCase = true) == false) return@runCatching null
                val head = connection.inputStream.use { stream ->
                    val buffer = ByteArray(MAX_BYTES)
                    var read = 0
                    while (read < MAX_BYTES) {
                        val n = stream.read(buffer, read, MAX_BYTES - read)
                        if (n < 0) break
                        read += n
                        // El título está en el <head>: en cuanto ha pasado, no hace falta más.
                        if (String(buffer, 0, read, Charsets.UTF_8).contains("</head>", ignoreCase = true)) break
                    }
                    String(buffer, 0, read, Charsets.UTF_8)
                }
                extractHtmlTitle(head)
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }
}

private const val MAX_BYTES = 128 * 1024
