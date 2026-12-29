package com.desarrollodroide.nextcloudapps.data.database.converters

import androidx.room.TypeConverter
import com.desarrollodroide.nextcloudapps.model.tasks.TaskAccess
import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus
import kotlinx.serialization.json.Json

/** Where a task stands with the server. */
enum class TaskSyncStatus {
    SYNCED,
    PENDING,
    PENDING_DELETE,

    /** It is not where it was, or where it was sent. Whether somebody moved it is known once every list has come. */
    MISSING,

    // The ones that wait for an answer of the user.
    /** The title or the notes changed on both sides. */
    CONFLICT,
    /** It was deleted elsewhere, and there is something written here. */
    GONE,
    LIST_GONE,
    /** The server does not let it be written in the list. */
    NOT_ALLOWED,
    /** The server does not take the file. */
    REFUSED
}

class TasksTypeConverters {
    @TypeConverter
    fun fromTaskStatus(value: TaskStatus): String = value.name

    @TypeConverter
    fun toTaskStatus(value: String): TaskStatus = TaskStatus.valueOf(value)

    @TypeConverter
    fun fromTaskAccess(value: TaskAccess): String = value.name

    @TypeConverter
    fun toTaskAccess(value: String): TaskAccess = TaskAccess.valueOf(value)

    @TypeConverter
    fun fromSyncStatus(value: TaskSyncStatus): String = value.name

    @TypeConverter
    fun toSyncStatus(value: String): TaskSyncStatus = TaskSyncStatus.valueOf(value)

    @TypeConverter
    fun fromTexts(value: List<String>): String = Json.encodeToString(value)

    @TypeConverter
    fun toTexts(value: String): List<String> = Json.decodeFromString(value)
}
