package com.desarrollodroide.nextcloudapps.network.di.nextcloud

import com.desarrollodroide.nextcloudapps.network.api.nextcloud.NextcloudUserApi
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.desarrollodroide.nextcloudapps.network.ktor.api.nextcloud.KtorNextcloudUserApi
import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import co.touchlab.kermit.Logger as KermitLogger
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import org.koin.core.qualifier.named
import org.koin.dsl.module

const val NEXTCLOUD_CLIENT = "NextcloudClient"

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
        HttpClient {
            install(ContentNegotiation) {
                json(get())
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
                level = LogLevel.HEADERS // Reduced from ALL to HEADERS for production
            }
        }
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
