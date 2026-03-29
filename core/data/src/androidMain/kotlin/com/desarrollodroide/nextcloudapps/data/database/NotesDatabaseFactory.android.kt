package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.Room
import androidx.room.RoomDatabase

actual fun getNotesDatabaseBuilder(): RoomDatabase.Builder<NotesDatabase> {
    val context = try {
        applicationContext
    } catch (e: UninitializedPropertyAccessException) {
        throw IllegalStateException("Database not initialized. Call initDatabase(context) first.")
    }

    val dbFile = context.getDatabasePath("notes_database.db")
    return Room.databaseBuilder<NotesDatabase>(
        context = context,
        name = dbFile.absolutePath
    )
}
