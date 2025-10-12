package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers

fun createTestDatabase(): DeckDatabase {
    val builder = Room.inMemoryDatabaseBuilder<DeckDatabase>()
    return builder
        .setDriver(driver = BundledSQLiteDriver())
        .setQueryCoroutineContext(context = Dispatchers.Default)
        .build()
}
