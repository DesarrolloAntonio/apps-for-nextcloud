package com.desarrollodroide.nextcloudapps.network.di.nextcloud

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.engine.darwin.KtorNSURLSessionDelegate
import kotlinx.serialization.json.Json
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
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
 *
 * All plugin configuration (ContentNegotiation, Logging, HttpTimeout,
 * HttpRequestRetry) lives in commonMain's [configureCommonPlugins] to keep
 * Android/iOS behavior identical.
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

            // NSURLSession honours HTTP response caching by default (shared NSURLCache) —
            // Android's engine does not. A cached `/folder` or `/folder/-1/hash` response makes
            // pull-to-refresh a no-op on iOS: the hash gate reads its own stale cache and skips
            // the sync. API responses must always be fresh — the app has
            // its own change detection. Bypass the URL cache at both levels; Swift-side image
            // loading (`/core/preview`) uses its own URLSession and keeps its cache.
            configureRequest {
                setCachePolicy(NSURLRequestReloadIgnoringLocalCacheData)
            }
            configureSession {
                requestCachePolicy = NSURLRequestReloadIgnoringLocalCacheData
                URLCache = null
            }
        }

        configureCommonPlugins(json)
    }
}

/** Darwin sends any method: the usual client is enough. */
actual fun createDavHttpClient(json: Json): HttpClient = createPlatformHttpClient(json)

internal actual val defaultHttpEngine: HttpClientEngineFactory<*> = Darwin
