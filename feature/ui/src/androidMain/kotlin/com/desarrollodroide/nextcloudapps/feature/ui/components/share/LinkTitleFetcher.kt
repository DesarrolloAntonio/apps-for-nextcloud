package com.desarrollodroide.nextcloudapps.feature.ui.components.share

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.HttpURLConnection
import java.net.URL

/**
 * The title of the page at [url] for the share sheet, when the source app does not send it
 * (Chrome does put it in `EXTRA_SUBJECT`; many others only send the URL).
 *
 * It uses a plain `HttpURLConnection` and not the app's Ktor client on purpose: that one carries
 * the Nextcloud credentials, and here we are talking to an arbitrary website.
 *
 * It never makes the user wait: at most [timeoutMs], it only reads the start of the page, and any
 * failure (no network, not HTML, odd redirect) is `null` and the sheet keeps what it had.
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
                // Some sites serve an error page to a client without a User-Agent.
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
                        // The title is in the <head>: once it has gone by, nothing more is needed.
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
