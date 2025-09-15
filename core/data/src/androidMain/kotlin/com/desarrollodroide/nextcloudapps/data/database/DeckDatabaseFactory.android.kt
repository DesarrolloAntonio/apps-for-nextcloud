package com.desarrollodroide.nextcloudapps.data.database

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase

lateinit var applicationContext: Context

fun initDatabase(context: Context) {
    applicationContext = context.applicationContext
}

actual fun getDatabaseBuilder(): RoomDatabase.Builder<DeckDatabase> {
    if (!::applicationContext.isInitialized) {
        throw IllegalStateException("Database not initialized. Call initDatabase(context) first.")
    }
    
    val dbFile = applicationContext.getDatabasePath("deck_database.db")
    return Room.databaseBuilder<DeckDatabase>(
        context = applicationContext,
        name = dbFile.absolutePath
    )
}
