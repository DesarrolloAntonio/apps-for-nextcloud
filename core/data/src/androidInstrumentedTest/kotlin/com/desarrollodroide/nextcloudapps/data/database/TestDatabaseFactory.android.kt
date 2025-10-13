package com.desarrollodroide.nextcloudapps.data.database

import android.content.Context
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers

fun createTestDatabase(): DeckDatabase {
    val context = ApplicationProvider.getApplicationContext<Context>()
    
    return Room.inMemoryDatabaseBuilder<DeckDatabase>(
        context = context
    )
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
}
