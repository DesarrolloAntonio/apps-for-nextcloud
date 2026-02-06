package com.desarrollodroide.nextcloudapps.network.di.nextcloud

import co.touchlab.kermit.Logger as KermitLogger
import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/**
 * Creates a standard HttpClient for Android.
 *
 * This is the same implementation that was previously in commonMain.
 * Android doesn't need custom session injection - offline testing on Android
 * uses different mechanisms (e.g., MockWebServer, Airplane mode toggle).
 */
actual fun createPlatformHttpClient(json: Json): HttpClient {
    return HttpClient {
        install(ContentNegotiation) {
            json(json)
        }

        install(Logging) {
            val kermitLogger = KermitLogger.withTag("HttpClient")
            logger = object : Logger {
                override fun log(message: String) {
                    // Redact sensitive headers to avoid exposing credentials
                    val sanitized = message
                        .replace(Regex("Authorization: [^\\n]+"), "Authorization: [REDACTED]")
                        .replace(Regex("Cookie: [^\\n]+"), "Cookie: [REDACTED]")
                        .replace(Regex("password=[^&\\s]+"), "password=[REDACTED]")
                        .replace(Regex("\"password\"\\s*:\\s*\"[^\"]+\""), "\"password\": \"[REDACTED]\"")

                    // Use Kermit logger instead of println
                    if (sanitized.length > 3000) {
                        sanitized.chunked(3000).forEach { chunk ->
                            kermitLogger.v { chunk }
                        }
                    } else {
                        kermitLogger.v { sanitized }
                    }
                }
            }
            level = LogLevel.HEADERS
        }
    }
}
