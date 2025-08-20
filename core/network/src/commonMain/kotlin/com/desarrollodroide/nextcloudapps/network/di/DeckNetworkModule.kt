package com.desarrollodroide.nextcloudapps.network.di

import com.desarrollodroide.nextcloudapps.network.api.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.DeckAttachmentsApi
import com.desarrollodroide.nextcloudapps.network.api.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.network.api.DeckConfigApi
import com.desarrollodroide.nextcloudapps.network.api.DeckImportApi
import com.desarrollodroide.nextcloudapps.network.api.DeckSessionApi
import com.desarrollodroide.nextcloudapps.network.ktor.SessionInfo
import com.desarrollodroide.nextcloudapps.network.ktor.api.KtorDeckApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.KtorDeckAttachmentsApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.KtorDeckImportApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.KtorDeckCommentsApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.KtorDeckConfigApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.KtorDeckSessionApi
import org.koin.core.qualifier.named
import org.koin.dsl.module

/**
 * Network module for Deck app APIs
 */
val deckNetworkModule = module {
    // Session provider function - will be provided by data layer
    single<() -> SessionInfo>(named("deckSessionProvider")) {
        // This will be overridden by the data module
        { SessionInfo("", "", "") }
    }

    // Deck API implementations
    single<DeckApi> {
        KtorDeckApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = get(named("deckSessionProvider"))
        )
    }

    single<DeckCommentsApi> {
        KtorDeckCommentsApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = get(named("deckSessionProvider"))
        )
    }

    single<DeckAttachmentsApi> {
        KtorDeckAttachmentsApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = get(named("deckSessionProvider"))
        )
    }

    single<DeckImportApi> {
        KtorDeckImportApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = get(named("deckSessionProvider"))
        )
    }

    single<DeckSessionApi> {
        KtorDeckSessionApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = get(named("deckSessionProvider"))
        )
    }

    single<DeckConfigApi> {
        KtorDeckConfigApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = get(named("deckSessionProvider"))
        ) 
    }
}
