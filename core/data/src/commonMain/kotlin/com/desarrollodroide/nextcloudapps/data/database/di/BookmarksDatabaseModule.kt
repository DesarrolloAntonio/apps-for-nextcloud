package com.desarrollodroide.nextcloudapps.data.database.di

import com.desarrollodroide.nextcloudapps.data.database.BookmarksDatabase
import com.desarrollodroide.nextcloudapps.data.database.openBookmarksDatabase
import org.koin.dsl.module

val bookmarksDatabaseModule = module {
    single<BookmarksDatabase> { openBookmarksDatabase() }

    single { get<BookmarksDatabase>().bookmarkDao() }
    single { get<BookmarksDatabase>().bookmarkFolderDao() }
    single { get<BookmarksDatabase>().bookmarkTagDao() }
}
