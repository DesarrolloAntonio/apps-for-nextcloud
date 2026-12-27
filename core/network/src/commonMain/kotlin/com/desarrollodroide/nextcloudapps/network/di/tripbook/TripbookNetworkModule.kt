package com.desarrollodroide.nextcloudapps.network.di.tripbook

import com.desarrollodroide.nextcloudapps.network.dav.createDavClient
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookApi
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.NEXTCLOUD_CLIENT
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookOnlineApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.tripbook.KtorTripbookApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.tripbook.KtorTripbookOnlineApi
import org.koin.core.qualifier.named
import org.koin.dsl.module

val tripbookNetworkModule = module {
    single<TripbookApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorTripbookApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = { networkSession.requireSession() }
        )
    }

    single<TripbookOnlineApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorTripbookOnlineApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            dav = createDavClient(get(named(NEXTCLOUD_CLIENT)), networkSession),
            sessionProvider = { networkSession.requireSession() }
        )
    }
}
