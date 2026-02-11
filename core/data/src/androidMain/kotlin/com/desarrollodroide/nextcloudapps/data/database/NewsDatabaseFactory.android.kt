package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.Room
import androidx.room.RoomDatabase

actual fun getNewsDatabaseBuilder(): RoomDatabase.Builder<NewsDatabase> {
    val context = try {
        applicationContext
    } catch (e: UninitializedPropertyAccessException) {
        throw IllegalStateException("Database not initialized. Call initDatabase(context) first.")
    }

    val dbFile = context.getDatabasePath("news_database.db")
    return Room.databaseBuilder<NewsDatabase>(
        context = context,
        name = dbFile.absolutePath
    )
}
