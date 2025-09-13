package com.desarrollodroide.nextcloudapps.network.di.nextcloud

import com.desarrollodroide.nextcloudapps.network.api.nextcloud.NextcloudAuthApi
import com.desarrollodroide.nextcloudapps.network.ktor.api.deck.KtorNextcloudAuthApi
import org.koin.core.qualifier.named
import org.koin.dsl.module

/**
 * Network module for authentication API
 */
val authNetworkModule = module {
    single<NextcloudAuthApi> {
        KtorNextcloudAuthApi(
            httpClient = get(named(NEXTCLOUD_CLIENT))
        )
    }
}
