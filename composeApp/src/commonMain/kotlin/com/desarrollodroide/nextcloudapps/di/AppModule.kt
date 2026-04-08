package com.desarrollodroide.nextcloudapps.di

import com.desarrollodroide.nextcloudapps.data.di.dataModule
import com.desarrollodroide.nextcloudapps.domain.di.nextcloudDomainModule
import com.desarrollodroide.nextcloudapps.feature.bookmarks.di.bookmarksFeatureModule
import com.desarrollodroide.nextcloudapps.feature.login.di.loginModule
import com.desarrollodroide.nextcloudapps.feature.home.di.homeModule
import com.desarrollodroide.nextcloudapps.feature.deck.di.deckFeatureModule
import com.desarrollodroide.nextcloudapps.feature.settings.di.settingsModule
import com.desarrollodroide.nextcloudapps.feature.news.di.newsFeatureModule
import com.desarrollodroide.nextcloudapps.feature.notes.di.notesFeatureModule
import org.koin.dsl.module

/**
 * Main application module that coordinates all feature modules
 */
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
        newsFeatureModule,
        notesFeatureModule,
        settingsModule
    )
}
