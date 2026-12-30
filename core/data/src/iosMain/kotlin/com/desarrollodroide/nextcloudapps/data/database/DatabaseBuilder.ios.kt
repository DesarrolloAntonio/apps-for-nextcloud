package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask

internal actual inline fun <reified T : RoomDatabase> databaseBuilder(
    fileName: String,
    inBackups: Boolean
): RoomDatabase.Builder<T> =
    Room.databaseBuilder<T>(name = "${if (inBackups) documentsPath() else notBackedUpPath()}/$fileName")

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

/**
 * A folder of its own, and not a mark on each file: SQLite keeps the last changes in a second file that comes and goes,
 * and one that is restored without the other could be taken for good.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun notBackedUpPath(): String {
    val folder = NSURL.fileURLWithPath("${documentsPath()}/not-backed-up", isDirectory = true)
    NSFileManager.defaultManager.createDirectoryAtURL(folder, true, null, null)
    folder.setResourceValue(true, forKey = NSURLIsExcludedFromBackupKey, error = null)
    return requireNotNull(folder.path)
}
