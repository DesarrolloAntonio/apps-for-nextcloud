package com.desarrollodroide.nextcloudapps.di

import coil3.annotation.ExperimentalCoilApi
import coil3.network.CacheStrategy
import coil3.network.NetworkFetcher
import coil3.network.ktor3.asNetworkClient
import com.desarrollodroide.nextcloudapps.data.di.dataModule
import com.desarrollodroide.nextcloudapps.domain.di.nextcloudDomainModule
import com.desarrollodroide.nextcloudapps.feature.bookmarks.di.bookmarksFeatureModule
import com.desarrollodroide.nextcloudapps.feature.login.di.loginModule
import com.desarrollodroide.nextcloudapps.feature.home.di.homeModule
import com.desarrollodroide.nextcloudapps.feature.deck.di.deckFeatureModule
import com.desarrollodroide.nextcloudapps.feature.settings.di.settingsModule
import com.desarrollodroide.nextcloudapps.feature.maps.di.mapsFeatureModule
import com.desarrollodroide.nextcloudapps.feature.news.di.newsFeatureModule
import com.desarrollodroide.nextcloudapps.feature.notes.di.notesFeatureModule
import io.ktor.client.HttpClient
import org.koin.dsl.module

/**
 * Main application module that coordinates all feature modules
 */
@OptIn(ExperimentalCoilApi::class)
val appModule = module {
    includes(
        // Core modules
        dataModule,
        nextcloudDomainModule,
        
        // Feature modules
        loginModule,
        homeModule,
        deckFeatureModule,
        bookmarksFeatureModule,
        mapsFeatureModule,
        newsFeatureModule,
        notesFeatureModule,
        settingsModule
    )

    // Coil network fetcher for loading images
    single {
        NetworkFetcher.Factory(
            networkClient = { get<HttpClient>().asNetworkClient() },
            cacheStrategy = { CacheStrategy.DEFAULT },
        )
    }
}
