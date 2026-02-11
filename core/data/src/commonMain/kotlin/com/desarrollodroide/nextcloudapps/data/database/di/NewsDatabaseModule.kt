package com.desarrollodroide.nextcloudapps.data.database.di

import com.desarrollodroide.nextcloudapps.data.database.NewsDatabase
import com.desarrollodroide.nextcloudapps.data.database.getNewsDatabaseBuilder
import com.desarrollodroide.nextcloudapps.data.database.getNewsRoomDatabase
import org.koin.dsl.module

val newsDatabaseModule = module {
    single<NewsDatabase> {
        getNewsRoomDatabase(getNewsDatabaseBuilder())
    }

    single { get<NewsDatabase>().newsFolderDao() }
    single { get<NewsDatabase>().newsFeedDao() }
    single { get<NewsDatabase>().newsItemDao() }
}
