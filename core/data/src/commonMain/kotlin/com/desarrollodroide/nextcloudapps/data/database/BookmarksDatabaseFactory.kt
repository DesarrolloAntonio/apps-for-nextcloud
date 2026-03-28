package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

fun getBookmarksRoomDatabase(
    builder: RoomDatabase.Builder<BookmarksDatabase>
): BookmarksDatabase {
    return builder
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .fallbackToDestructiveMigration(dropAllTables = true)
        .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
        .build()
}

expect fun getBookmarksDatabaseBuilder(): RoomDatabase.Builder<BookmarksDatabase>
