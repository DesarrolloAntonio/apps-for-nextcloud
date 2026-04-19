package com.desarrollodroide.nextcloudapps.network.di.nextcloud

import com.desarrollodroide.nextcloudapps.network.api.nextcloud.NextcloudUserApi
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.desarrollodroide.nextcloudapps.network.ktor.api.nextcloud.KtorNextcloudUserApi
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import org.koin.core.qualifier.named
import org.koin.dsl.module
import co.touchlab.kermit.Logger as KermitLogger

const val NEXTCLOUD_CLIENT = "NextcloudClient"

/**
 * Timeouts tuned for a self-hosted Nextcloud server. Tight enough to surface
 * problems quickly, loose enough to tolerate slow TLS handshakes on residential
 * networks and large responses (e.g. News initial sync can return MB of JSON).
 */
private const val REQUEST_TIMEOUT_MS = 30_000L
private const val CONNECT_TIMEOUT_MS = 10_000L
private const val SOCKET_TIMEOUT_MS = 20_000L

/** Retry transient 5xx + network exceptions with exponential backoff. */
private const val MAX_RETRIES = 3

/**
 * Cross-platform HttpClient configuration shared by Android, iOS and JVM actuals.
 *
 * Installs:
 *  - [ContentNegotiation] with the provided [Json]
 *  - [Logging] with sensitive-header redaction (Kermit-backed)
 *  - [HttpTimeout] — prevents hangs on unresponsive servers
 *  - [HttpRequestRetry] — retries transient failures with exponential backoff
 *
 * Platform actuals are expected to call [configureCommonPlugins] after any
 * engine-specific block (e.g. Darwin `engine { … }` on iOS).
 */
fun HttpClientConfig<*>.configureCommonPlugins(json: Json) {
    install(ContentNegotiation) {
        json(json)
    }

    install(HttpTimeout) {
        requestTimeoutMillis = REQUEST_TIMEOUT_MS
        connectTimeoutMillis = CONNECT_TIMEOUT_MS
        socketTimeoutMillis = SOCKET_TIMEOUT_MS
    }

    install(HttpRequestRetry) {
        // Retry on 500/502/503/504 and on I/O exceptions (timeouts, connection resets).
        retryOnServerErrors(maxRetries = MAX_RETRIES)
        retryOnExceptionIf(maxRetries = MAX_RETRIES) { _, cause ->
            // Don't retry on cancellation or client-side programming errors.
            cause !is kotlinx.coroutines.CancellationException &&
                cause !is IllegalArgumentException &&
                cause !is IllegalStateException
        }
        exponentialDelay()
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

/**
 * Platform-specific HttpClient factory.
 * On iOS, this allows injecting a custom URLSession for offline testing.
 * On Android/JVM, returns a standard HttpClient.
 *
 * Implementations should call [configureCommonPlugins] to wire the shared
 * plugin stack (ContentNegotiation, Logging, HttpTimeout, HttpRequestRetry).
 */
expect fun createPlatformHttpClient(json: Json): HttpClient

val networkModule = module {
    single {
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            explicitNulls = false
            prettyPrint = true
            coerceInputValues = true
            encodeDefaults = true
        }
    }

    single(named(NEXTCLOUD_CLIENT)) {
        createPlatformHttpClient(get())
    }
    
    single {
        HttpClient()
    }
    
    single {
        NextcloudNetworkSession()
    }
    
    single<NextcloudUserApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorNextcloudUserApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = { networkSession.requireSession() },
            json = get()
        )
    }
}
