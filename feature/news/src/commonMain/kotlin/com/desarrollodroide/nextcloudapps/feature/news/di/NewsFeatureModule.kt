package com.desarrollodroide.nextcloudapps.feature.news.di

import com.desarrollodroide.nextcloudapps.feature.news.viewmodel.NewsViewModel
import org.koin.dsl.module

val newsFeatureModule = module {
    single {
        NewsViewModel(
            getNewsItemsUseCase = get(),
            manageNewsItemsUseCase = get(),
            manageNewsFeedsUseCase = get(),
            manageNewsFoldersUseCase = get(),
            syncNewsUseCase = get(),
            sessionUseCase = get(),
            newsPreferencesUseCase = get(),
            newsSyncManager = get()
        )
    }
}
