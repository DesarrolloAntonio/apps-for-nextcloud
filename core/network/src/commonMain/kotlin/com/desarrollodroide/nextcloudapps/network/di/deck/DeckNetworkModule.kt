package com.desarrollodroide.nextcloudapps.network.di.deck

import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckAttachmentsApi
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckImportApi
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckSessionApi
import com.desarrollodroide.nextcloudapps.network.cache.deck.HttpCache
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.NEXTCLOUD_CLIENT
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.desarrollodroide.nextcloudapps.network.ktor.api.deck.KtorDeckApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.deck.KtorDeckAttachmentsApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.deck.KtorDeckImportApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.deck.KtorDeckCommentsApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.deck.KtorDeckSessionApi
import org.koin.core.qualifier.named
import org.koin.dsl.module

val deckNetworkModule = module {
    single { HttpCache() }
    
    single<DeckApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorDeckApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = { networkSession.requireSession() },
            cache = get(),
            json = get()
        )
    }

    single<DeckCommentsApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorDeckCommentsApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = { networkSession.requireSession() },
            json = get()
        )
    }

    single<DeckAttachmentsApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorDeckAttachmentsApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = { networkSession.requireSession() },
            json = get()
        )
    }

    single<DeckImportApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorDeckImportApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = { networkSession.requireSession() },
            json = get()
        )
    }

    single<DeckSessionApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorDeckSessionApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = { networkSession.requireSession() },
            json = get()
        )
    }
}
