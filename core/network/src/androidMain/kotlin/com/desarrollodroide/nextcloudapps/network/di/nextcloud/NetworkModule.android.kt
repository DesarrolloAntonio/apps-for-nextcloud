package com.desarrollodroide.nextcloudapps.network.di.nextcloud

import io.ktor.client.HttpClient
import kotlinx.serialization.json.Json

/**
 * Creates a standard HttpClient for Android.
 *
 * Android doesn't need custom session injection — offline testing on Android
 * uses different mechanisms (e.g. MockWebServer, Airplane mode toggle).
 *
 * All plugin configuration (ContentNegotiation, Logging, HttpTimeout,
 * HttpRequestRetry) lives in commonMain's [configureCommonPlugins] to keep
 * Android/iOS behavior identical.
 */
actual fun createPlatformHttpClient(json: Json): HttpClient {
    return HttpClient {
        configureCommonPlugins(json)
    }
}
