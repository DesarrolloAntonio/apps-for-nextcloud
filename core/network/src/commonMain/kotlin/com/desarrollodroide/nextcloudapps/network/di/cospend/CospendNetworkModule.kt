package com.desarrollodroide.nextcloudapps.network.di.cospend

import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendApi
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.NEXTCLOUD_CLIENT
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.desarrollodroide.nextcloudapps.network.ktor.api.cospend.KtorCospendApi
import org.koin.core.qualifier.named
import org.koin.dsl.module

val cospendNetworkModule = module {
    single<CospendApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorCospendApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = { networkSession.requireSession() }
        )
    }
}
