package com.desarrollodroide.nextcloudapps.network.di

import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.plugins.logging.SIMPLE
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import org.koin.core.qualifier.named
import org.koin.dsl.module

const val NEXTCLOUD_CLIENT = "NextcloudClient"

/**
 * Base network module with HTTP client configuration
 * Each Nextcloud app (Deck, Notes, Bookmarks, etc.) will have its own module
 */
val networkModule = module {
    // JSON configuration shared across all APIs
    single {
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            explicitNulls = false
            prettyPrint = true
            coerceInputValues = true
        }
    }
    
    // HTTP Client for Nextcloud APIs
    single(named(NEXTCLOUD_CLIENT)) {
        HttpClient {
            install(ContentNegotiation) {
                json(get())
            }
            install(Logging) {
                logger = Logger.SIMPLE
                level = LogLevel.ALL
            }
        }
    }
    
    // Default HTTP Client (for other uses like image loading)
    single {
        HttpClient()
    }
}
