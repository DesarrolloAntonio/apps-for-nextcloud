package com.desarrollodroide.nextcloudapps.network.di.nextcloud

import com.desarrollodroide.nextcloudapps.network.api.nextcloud.NextcloudUserApi
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.desarrollodroide.nextcloudapps.network.ktor.api.nextcloud.KtorNextcloudUserApi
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
                logger = object : Logger {
                    override fun log(message: String) {
                        // Redactar headers sensibles para no exponer credenciales
                        val sanitized = message
                            .replace(Regex("Authorization: [^\\n]+"), "Authorization: [REDACTED]")
                            .replace(Regex("Cookie: [^\\n]+"), "Cookie: [REDACTED]")

                        if (sanitized.contains("{") || sanitized.contains("[")) {
                            sanitized.chunked(3000).forEach { chunk ->
                                println(chunk)
                            }
                        } else {
                            println(sanitized)
                        }
                    }
                }
                level = LogLevel.ALL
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
