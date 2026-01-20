package com.desarrollodroide.nextcloudapps.domain.di

import com.desarrollodroide.nextcloudapps.domain.usecase.news.*
import org.koin.dsl.module

val newsDomainModule = module {
    // News Use Cases
    factory { GetNewsItemsUseCase(get()) }
    factory { ManageNewsItemsUseCase(get()) }
    factory { ManageNewsFeedsUseCase(get()) }
    factory { ManageNewsFoldersUseCase(get()) }
    factory { SyncNewsUseCase(get()) }
    factory { NewsPreferencesUseCase(get()) }
}
