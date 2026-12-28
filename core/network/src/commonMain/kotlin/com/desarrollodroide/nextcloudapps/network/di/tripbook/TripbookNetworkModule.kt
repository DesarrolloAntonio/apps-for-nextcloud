package com.desarrollodroide.nextcloudapps.network.di.tripbook

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookApi
import com.desarrollodroide.nextcloudapps.network.dav.DavRequests
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.DAV_CLIENT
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
            dav = DavRequests(
                httpClient = get(named(DAV_CLIENT)),
                sessionProvider = { networkSession.requireSession() },
                logger = Logger.withTag("TripbookDav")
            ),
            sessionProvider = { networkSession.requireSession() }
        )
    }
}
