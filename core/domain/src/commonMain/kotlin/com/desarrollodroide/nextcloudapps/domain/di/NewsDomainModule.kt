package com.desarrollodroide.nextcloudapps.domain.di

import com.desarrollodroide.nextcloudapps.domain.sync.NewsOfflineModule
import com.desarrollodroide.nextcloudapps.domain.sync.OfflineModule
import com.desarrollodroide.nextcloudapps.domain.usecase.news.*
import org.koin.core.qualifier.named
import org.koin.dsl.module

val newsDomainModule = module {
    factory<OfflineModule>(named("news")) { NewsOfflineModule(get(), get()) }

    // News Use Cases
    factory { GetNewsItemsUseCase(get()) }
    factory { ManageNewsItemsUseCase(get()) }
    factory { ManageNewsFeedsUseCase(get()) }
    factory { ManageNewsFoldersUseCase(get()) }
    factory { SyncNewsUseCase(get()) }
    factory { NewsPreferencesUseCase(get()) }
}
