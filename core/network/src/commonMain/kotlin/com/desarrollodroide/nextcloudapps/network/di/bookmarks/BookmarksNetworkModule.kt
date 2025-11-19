package com.desarrollodroide.nextcloudapps.network.di.bookmarks

import com.desarrollodroide.nextcloudapps.network.api.bookmarks.BookmarksApi
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.NEXTCLOUD_CLIENT
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.desarrollodroide.nextcloudapps.network.ktor.api.bookmarks.KtorBookmarksApi
import org.koin.core.qualifier.named
import org.koin.dsl.module

val bookmarksNetworkModule = module {
    single<BookmarksApi> {
        val networkSession = get<NextcloudNetworkSession>()
        KtorBookmarksApi(
            httpClient = get(named(NEXTCLOUD_CLIENT)),
            sessionProvider = { networkSession.requireSession() },
            json = get()
        )
    }
}
