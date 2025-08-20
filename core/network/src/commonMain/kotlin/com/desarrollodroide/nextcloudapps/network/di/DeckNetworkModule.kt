package com.desarrollodroide.nextcloudapps.network.di

import com.desarrollodroide.nextcloudapps.network.api.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.DeckAttachmentsApi
import com.desarrollodroide.nextcloudapps.network.api.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.network.api.DeckConfigApi
import com.desarrollodroide.nextcloudapps.network.api.DeckImportApi
import com.desarrollodroide.nextcloudapps.network.api.DeckSessionApi
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.desarrollodroide.nextcloudapps.network.ktor.api.KtorDeckApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.KtorDeckAttachmentsApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.KtorDeckImportApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.KtorDeckCommentsApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.KtorDeckConfigApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.KtorDeckSessionApi
import org.koin.core.qualifier.named
import org.koin.dsl.module

val deckNetworkModule = module {
    single<DeckApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorDeckApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = { networkSession.requireSession() }
        )
    }

    single<DeckCommentsApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorDeckCommentsApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = { networkSession.requireSession() }
        )
    }

    single<DeckAttachmentsApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorDeckAttachmentsApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = { networkSession.requireSession() }
        )
    }

    single<DeckImportApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorDeckImportApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = { networkSession.requireSession() }
        )
    }

    single<DeckSessionApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorDeckSessionApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = { networkSession.requireSession() }
        )
    }

    single<DeckConfigApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorDeckConfigApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = { networkSession.requireSession() }
        ) 
    }
}
