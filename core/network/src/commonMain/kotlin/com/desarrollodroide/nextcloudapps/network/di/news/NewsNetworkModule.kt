package com.desarrollodroide.nextcloudapps.network.di.news

import com.desarrollodroide.nextcloudapps.network.api.news.NewsApi
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.NEXTCLOUD_CLIENT
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.desarrollodroide.nextcloudapps.network.ktor.api.news.KtorNewsApi
import org.koin.core.qualifier.named
import org.koin.dsl.module

val newsNetworkModule = module {
    single<NewsApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorNewsApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = { networkSession.requireSession() },
            json = get()
        )
    }
}
