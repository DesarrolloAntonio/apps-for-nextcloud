package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

internal actual inline fun <reified T : RoomDatabase> databaseBuilder(fileName: String): RoomDatabase.Builder<T> =
    Room.databaseBuilder<T>(name = "${documentsPath()}/$fileName")

@OptIn(ExperimentalForeignApi::class)
internal fun documentsPath(): String {
    val documents = NSFileManager.defaultManager.URLForDirectory(
        directory = NSDocumentDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = false,
        error = null,
    )
    return requireNotNull(documents?.path)
}
