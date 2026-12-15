package com.desarrollodroide.nextcloudapps.data.database.di

import com.desarrollodroide.nextcloudapps.data.database.NewsDatabase
import com.desarrollodroide.nextcloudapps.data.database.openNewsDatabase
import org.koin.dsl.module

val newsDatabaseModule = module {
    single<NewsDatabase> { openNewsDatabase() }

    single { get<NewsDatabase>().newsFolderDao() }
    single { get<NewsDatabase>().newsFeedDao() }
    single { get<NewsDatabase>().newsItemDao() }
}
