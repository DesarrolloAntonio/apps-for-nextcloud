package com.desarrollodroide.nextcloudapps.network.di.nextcloud

import com.desarrollodroide.nextcloudapps.network.api.nextcloud.NextcloudUserApi
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.desarrollodroide.nextcloudapps.network.ktor.api.nextcloud.KtorNextcloudUserApi
import io.ktor.http.HttpMethod
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.plugin
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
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
        // DATA-6: la política estaba mal en los dos sentidos.
        //
        // (a) `retryOnServerErrors` reintenta CUALQUIER método, POST incluido. Un POST que llega
        //     al servidor y cuya respuesta se pierde acaba ejecutándose dos o tres veces: bookmarks,
        //     tarjetas, notas y comentarios DUPLICADOS. Solo se reintentan los métodos idempotentes;
        //     un POST fallido lo decide quien llama, no el cliente HTTP.
        //
        // (b) NO se reintentaba el 429. El NAS de este proyecto rate-limitea de verdad (incidente
        //     del 2026-07-16: 429 a las 12 operaciones encoladas, todas perdidas), y ese es
        //     justamente el caso en el que esperar y repetir funciona. `exponentialDelay` respeta
        //     la cabecera `Retry-After` por defecto, así que se honra lo que pida el servidor.
        val idempotentMethods: Set<HttpMethod> = setOf(
            HttpMethod.Get, HttpMethod.Head, HttpMethod.Options, HttpMethod.Put, HttpMethod.Delete
        )
        retryIf(maxRetries = MAX_RETRIES) { request, response ->
            if (request.method !in idempotentMethods) return@retryIf false
            response.status.value in 500..599 || response.status.value == 429
        }
        retryOnExceptionIf(maxRetries = MAX_RETRIES) { _, cause -> isRetryableNetworkException(cause) }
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
                    // Login Flow v2 poll token (A20)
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
        // DATA-43: apagado en el binario que se publica.
        //
        // Kermit escribe también en release, así que `HEADERS` mandaba a logcat/oslog la URL
        // COMPLETA de cada petición y sus cabeceras. Las de credenciales van redactadas más arriba,
        // pero la URL no: el polling del Login Flow v2 lleva el token en la query, y los endpoints
        // de Bookmarks llevan el nombre del tag o de la carpeta. Cualquier app con permiso de
        // lectura de logs, o un informe de fallo adjunto, se lo llevaba.
        //
        // Para depurar, sube esto a HEADERS o BODY **en local** y devuélvelo a NONE antes de
        // commitear. Los `logger.d` de cada API siguen dando el método y el endpoint.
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
 * Avisa a [session] de cada 401 (QA17-01-11). Va en `HttpSend` para ver **cada envío real** con
 * sus cabeceras, sea cual sea la API que lo hizo; la sesión decide si el 401 era suyo.
 */
fun HttpClient.reportRejectedSessionTo(session: NextcloudNetworkSession): HttpClient = apply {
    plugin(HttpSend).intercept { request ->
        val call = execute(request)
        if (call.response.status == HttpStatusCode.Unauthorized) {
            session.reportUnauthorized(request.headers[HttpHeaders.Authorization])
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
        createPlatformHttpClient(get()).reportRejectedSessionTo(get())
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

    // DNS lookups and TLS handshakes are checked by class-name substring to avoid pulling
    // platform-specific Darwin/JVM types into commonMain (identical pattern to `classifyException`
    // in `KtorNextcloudAuthApi`).
    val name = cause::class.simpleName.orEmpty()
    val msg = cause.message.orEmpty()
    val isDnsFailure = name.contains("UnknownHost") ||
        msg.contains("No address associated with hostname", true) ||
        msg.contains("hostname could not be found", true)
    val isTlsFailure = name.contains("SSL") ||
        name.contains("Certificate") ||
        name.contains("Handshake")
    // "Failed to connect" / "Connection refused" usually means the service isn't listening on that
    // port — retrying won't help.
    val isConnectionRefused = name.contains("ConnectException") ||
        msg.contains("Failed to connect", true) ||
        msg.contains("Connection refused", true)
    // iOS with no connection at all (airplane mode, Wi-Fi off): NSURLErrorNotConnectedToInternet,
    // -1009, which Ktor's Darwin engine passes on in the message. Android fails with a DNS error in
    // the same situation, already covered above.
    val isOffline = msg.contains("Code=-1009") ||
        msg.contains("appears to be offline", true)
    return !(isDnsFailure || isTlsFailure || isConnectionRefused || isOffline)
}
