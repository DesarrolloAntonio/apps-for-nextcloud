package com.desarrollodroide.nextcloudapps.network.di.nextcloud

import co.touchlab.kermit.Logger as KermitLogger
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.engine.darwin.KtorNSURLSessionDelegate
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import platform.Foundation.NSURLSession

/**
 * Bridge object to receive a custom URLSession from Swift.
 * Used for offline simulation in UI tests.
 *
 * In production, both values remain null and Ktor uses its default session.
 * In offline tests, Swift sets these before Koin initialization.
 */
object URLSessionProvider {
    /**
     * Custom URLSession configured with OfflineBlockingProtocol.
     * Set by Swift before doInitKoin() when --simulate-offline is passed.
     */
    var customSession: NSURLSession? = null

    /**
     * The KtorNSURLSessionDelegate instance required by usePreconfiguredSession.
     * Must be created by Swift and passed alongside the session.
     */
    var customDelegate: KtorNSURLSessionDelegate? = null
}

/**
 * Creates an HttpClient for iOS with optional custom URLSession support.
 *
 * When [URLSessionProvider.customSession] and [URLSessionProvider.customDelegate] are set,
 * the client uses them via [usePreconfiguredSession]. This allows Swift to inject
 * a URLSession configured with URLProtocol for offline simulation.
 *
 * When not set, Ktor creates its own internal URLSession (normal production behavior).
 */
actual fun createPlatformHttpClient(json: Json): HttpClient {
    return HttpClient(Darwin) {
        engine {
            val session = URLSessionProvider.customSession
            val delegate = URLSessionProvider.customDelegate

            if (session != null && delegate != null) {
                // Use preconfigured session for offline testing
                usePreconfiguredSession(session, delegate)
            }
            // If no custom session, Darwin engine creates its own (default behavior)
        }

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
