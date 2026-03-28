package com.desarrollodroide.nextcloudapps.network.di.maps

import com.desarrollodroide.nextcloudapps.network.api.maps.MapsApi
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.NEXTCLOUD_CLIENT
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.desarrollodroide.nextcloudapps.network.ktor.api.maps.KtorMapsApi
import org.koin.core.qualifier.named
import org.koin.dsl.module

val mapsNetworkModule = module {
    single<MapsApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorMapsApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = { networkSession.requireSession() },
            json = get()
        )
    }
}
