package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.Room
import androidx.room.RoomDatabase

actual fun getBookmarksDatabaseBuilder(): RoomDatabase.Builder<BookmarksDatabase> {
    val context = try {
        applicationContext
    } catch (e: UninitializedPropertyAccessException) {
        throw IllegalStateException("Database not initialized. Call initDatabase(context) first.")
    }

    val dbFile = context.getDatabasePath("bookmarks_database.db")
    return Room.databaseBuilder<BookmarksDatabase>(
        context = context,
        name = dbFile.absolutePath
    )
}
