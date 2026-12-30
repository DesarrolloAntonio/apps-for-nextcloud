package com.desarrollodroide.nextcloudapps.network.di.nextcloud

import com.desarrollodroide.nextcloudapps.model.AppNotOnServerException
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.network.api.DarwinErrorCodes
import com.desarrollodroide.nextcloudapps.network.api.darwinErrorCode
import com.desarrollodroide.nextcloudapps.network.api.nextcloud.NextcloudUserApi
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.desarrollodroide.nextcloudapps.network.ktor.api.nextcloud.KtorNextcloudUserApi
import com.desarrollodroide.nextcloudapps.network.ktor.closesSessionIfUnauthorized
import io.ktor.http.HttpMethod
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.plugin
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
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

/** See [createDavHttpClient]. */
const val DAV_CLIENT = "DavClient"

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

/** The longest that a request waits, with somebody in front, because the server asks for it. */
private const val LONGEST_WAIT_SECONDS = 10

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
        // Retry policy, in two parts:
        //
        // (a) Only idempotent methods are retried, whether the server answers with an error or does not answer. A POST
        // that reaches the server but whose response is lost would run again: DUPLICATED bookmarks, cards, notes and
        // comments. A failed POST is for the caller to decide, not the HTTP client.
        //
        // (b) 429 must be retried. A server can rate-limit after a dozen queued operations, and that is exactly
        // the case where waiting and trying again works. `exponentialDelay` honors the `Retry-After` header by
        // default, so whatever the server asks for is respected.
        //
        // (c) Unless it asks for more than a moment. A server that is being updated asks for two minutes, and with
        // three retries whoever is saving something would wait for six. It is left for the queue.
        val idempotentMethods: Set<HttpMethod> = setOf(
            HttpMethod.Get, HttpMethod.Head, HttpMethod.Options, HttpMethod.Put, HttpMethod.Delete,
            // The reads of WebDAV and CalDAV.
            HttpMethod("PROPFIND"), HttpMethod("REPORT")
        )
        retryIf(maxRetries = MAX_RETRIES) { request, response ->
            if (request.method !in idempotentMethods) return@retryIf false
            val asksFor = response.headers[HttpHeaders.RetryAfter]?.toLongOrNull() ?: 0
            if (asksFor > LONGEST_WAIT_SECONDS) return@retryIf false
            response.status.value in 500..599 || response.status.value == 429
        }
        retryOnExceptionIf(maxRetries = MAX_RETRIES) { request, cause ->
            request.method in idempotentMethods && isRetryableNetworkException(cause)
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
                    // Login Flow v2 poll token
                    .replace(Regex("token=[^&\\s]+"), "token=[REDACTED]")
                    .replace(Regex("\"token\"\\s*:\\s*\"[^\"]+\""), "\"token\": \"[REDACTED]\"")

                if (sanitized.length > 3000) {
                    sanitized.chunked(3000).forEach { chunk ->
                        kermitLogger.v { chunk }
                    }
                } else {
                    kermitLogger.v { sanitized }
                }
            }
        }
        // Off in the published binary.
        //
        // Kermit also writes in release builds, so `HEADERS` would send the FULL URL of every
        // request and its headers to logcat/oslog. Credential headers are redacted above, but the
        // URL is not: Login Flow v2 polling carries the token in the query, and the Bookmarks
        // endpoints carry the tag or folder name. Any app with log-reading permission, or an
        // attached crash report, would pick it up.
        //
        // To debug, raise this to HEADERS or BODY **locally** and put it back to NONE before
        // committing. The `logger.d` calls in each API still give the method and the endpoint.
        level = LogLevel.NONE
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

/**
 * The client for WebDAV and CalDAV, whose methods (`PROPFIND`, `REPORT`, `MOVE`…) the usual Android engine
 * cannot send: `HttpURLConnection` only knows the ones of plain HTTP.
 */
expect fun createDavHttpClient(json: Json): HttpClient

/**
 * The engine of every client that is not for DAV. It has to be named: with two engines in the app,
 * `HttpClient()` takes whichever is found first.
 */
internal expect val defaultHttpEngine: HttpClientEngineFactory<*>

/**
 * Reports every 401 to [session], except the ones that are not about it (see `unauthorizedMeansNotAllowed`). It sits in
 * `HttpSend` to see **every real send** with its headers, whichever API made it; the session decides whether the 401
 * was its own.
 */
fun HttpClient.reportRejectedSessionTo(session: NextcloudNetworkSession): HttpClient = apply {
    plugin(HttpSend).intercept { request ->
        val call = execute(request)
        if (call.response.status == HttpStatusCode.Unauthorized && request.closesSessionIfUnauthorized) {
            session.reportUnauthorized(request.headers[HttpHeaders.Authorization])
        }
        call
    }
}

/**
 * An update of the server leaves off the apps that do not support it yet, and then everything of that app is a 404 with
 * a web page. When it is the app that says 404, about one thing, it says it in JSON.
 *
 * Taken for the same, whatever is waiting to go up would be about things that somebody has deleted, and would be thrown
 * away. See [AppNotOnServerException].
 */
fun HttpClient.failWithoutTheApp(): HttpClient = apply {
    plugin(HttpSend).intercept { request ->
        val call = execute(request)
        val response = call.response
        val isPage = response.contentType()?.match(ContentType.Application.Json) != true
        if (response.status == HttpStatusCode.NotFound && isPage && "/apps/" in request.url.buildString()) {
            throw AppNotOnServerException("Failed to find the app: ${response.status}")
        }
        call
    }
}

/**
 * The same with WebDAV and CalDAV, which are of the server itself. When it does not have a task or a list it says so in
 * XML. A 404 in anything else is of somebody in between, as a proxy whose server is off, and says nothing about them.
 */
fun HttpClient.failWithoutDav(): HttpClient = apply {
    plugin(HttpSend).intercept { request ->
        val call = execute(request)
        val response = call.response
        val type = response.contentType()
        val isDav = type?.match(ContentType.Application.Xml) == true || type?.match(ContentType.Text.Xml) == true
        if (response.status == HttpStatusCode.NotFound && !isDav) {
            throw HttpException(HttpStatusCode.ServiceUnavailable.value, "Failed to find WebDAV: ${response.status}")
        }
        call
    }
}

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
        createPlatformHttpClient(get()).reportRejectedSessionTo(get()).failWithoutTheApp()
    }

    single(named(DAV_CLIENT)) {
        createDavHttpClient(get()).reportRejectedSessionTo(get()).failWithoutDav()
    }
    
    single {
        HttpClient(defaultHttpEngine)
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

/**
 * Whether [HttpRequestRetry] should repeat a request that failed with [cause].
 *
 * Deterministic failures aren't retried: waiting won't fix them and it only delays the error. Offline
 * that delay is worse than it looks, because the offline-first fallback (queue the change, update the
 * screen) only runs once the last retry fails: three retries with exponential delay are about 10 s
 * of a deleted board still on screen.
 */
internal fun isRetryableNetworkException(cause: Throwable): Boolean {
    // Don't retry on cancellation or client-side programming errors.
    if (cause is kotlinx.coroutines.CancellationException) return false
    if (cause is IllegalArgumentException) return false
    if (cause is IllegalStateException) return false
    // The server did answer. See [failWithoutTheApp].
    if (cause is HttpException) return false

    // iOS. A connection that was lost (-1005) is worth another try; the rest are the same cases as below.
    cause.darwinErrorCode()?.let { code ->
        return code !in DarwinErrorCodes.unknownHost && code !in DarwinErrorCodes.offline &&
            code !in DarwinErrorCodes.tls && code != DarwinErrorCodes.CANNOT_CONNECT
    }

    // DNS lookups and TLS handshakes are checked by class-name substring to avoid pulling
    // platform-specific Darwin/JVM types into commonMain (identical pattern to `classifyException`
    // in `KtorNextcloudAuthApi`).
    val name = cause::class.simpleName.orEmpty()
    val msg = cause.message.orEmpty()
    val isDnsFailure = name.contains("UnknownHost") ||
        msg.contains("No address associated with hostname", true)
    val isTlsFailure = name.contains("SSL") ||
        name.contains("Certificate") ||
        name.contains("Handshake")
    // "Failed to connect" / "Connection refused" usually means the service isn't listening on that
    // port — retrying won't help.
    val isConnectionRefused = name.contains("ConnectException") ||
        // The server is off, or cannot be reached from here: each try would be another CONNECT_TIMEOUT_MS.
        name.contains("ConnectTimeout") ||
        msg.contains("Failed to connect", true) ||
        msg.contains("Connection refused", true)
    return !(isDnsFailure || isTlsFailure || isConnectionRefused)
}
