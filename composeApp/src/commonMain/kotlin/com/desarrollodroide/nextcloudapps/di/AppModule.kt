package com.desarrollodroide.nextcloudapps.di

import com.desarrollodroide.nextcloudapps.data.di.dataModule
import com.desarrollodroide.nextcloudapps.domain.di.nextcloudDomainModule
import com.desarrollodroide.nextcloudapps.feature.bookmarks.di.bookmarksFeatureModule
import com.desarrollodroide.nextcloudapps.feature.cospend.di.cospendFeatureModule
import com.desarrollodroide.nextcloudapps.feature.login.di.loginFeatureModule
import com.desarrollodroide.nextcloudapps.feature.deck.di.deckFeatureModule
import com.desarrollodroide.nextcloudapps.feature.settings.di.settingsFeatureModule
import com.desarrollodroide.nextcloudapps.feature.news.di.newsFeatureModule
import com.desarrollodroide.nextcloudapps.feature.notes.di.notesFeatureModule
import com.desarrollodroide.nextcloudapps.feature.tripbook.di.tripbookFeatureModule
import com.desarrollodroide.nextcloudapps.feature.tasks.di.tasksFeatureModule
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
        loginFeatureModule,
        deckFeatureModule,
        bookmarksFeatureModule,
        newsFeatureModule,
        notesFeatureModule,
        tripbookFeatureModule,
        tasksFeatureModule,
        cospendFeatureModule,
        settingsFeatureModule
    )
}
