package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.Room
import androidx.room.RoomDatabase
import com.desarrollodroide.nextcloudapps.data.applicationContext

internal actual inline fun <reified T : RoomDatabase> databaseBuilder(
    fileName: String,
    inBackups: Boolean
): RoomDatabase.Builder<T> {
    val context = applicationContext()
    return Room.databaseBuilder<T>(context = context, name = context.getDatabasePath(fileName).absolutePath)
}
