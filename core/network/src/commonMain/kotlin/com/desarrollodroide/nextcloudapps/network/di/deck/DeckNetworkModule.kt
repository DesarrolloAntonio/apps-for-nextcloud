package com.desarrollodroide.nextcloudapps.network.di.deck

import com.desarrollodroide.nextcloudapps.network.api.activity.ActivityApi
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckAttachmentsApi
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.NEXTCLOUD_CLIENT
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.desarrollodroide.nextcloudapps.network.ktor.api.activity.KtorActivityApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.deck.KtorDeckApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.deck.KtorDeckAttachmentsApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.deck.KtorDeckCommentsApi
import org.koin.core.qualifier.named
import org.koin.dsl.module

val deckNetworkModule = module {
    single<DeckApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorDeckApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = { networkSession.requireSession() },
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

    single<ActivityApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorActivityApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = { networkSession.requireSession() },
            json = get()
        )
    }
}
