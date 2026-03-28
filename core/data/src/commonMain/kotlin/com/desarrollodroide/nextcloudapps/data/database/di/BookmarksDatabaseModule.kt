package com.desarrollodroide.nextcloudapps.data.database.di

import com.desarrollodroide.nextcloudapps.data.database.BookmarksDatabase
import com.desarrollodroide.nextcloudapps.data.database.getBookmarksDatabaseBuilder
import com.desarrollodroide.nextcloudapps.data.database.getBookmarksRoomDatabase
import org.koin.dsl.module

val bookmarksDatabaseModule = module {
    single<BookmarksDatabase> {
        getBookmarksRoomDatabase(getBookmarksDatabaseBuilder())
    }

    single { get<BookmarksDatabase>().bookmarkDao() }
    single { get<BookmarksDatabase>().bookmarkFolderDao() }
    single { get<BookmarksDatabase>().bookmarkTagDao() }
}
