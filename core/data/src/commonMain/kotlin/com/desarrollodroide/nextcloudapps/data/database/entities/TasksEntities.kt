package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.desarrollodroide.nextcloudapps.data.database.converters.TaskSyncStatus
import com.desarrollodroide.nextcloudapps.model.tasks.TaskAccess
import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus

/** @property home where the calendars of the account are, which has to be asked to the server. */
@Entity(tableName = "tasks_accounts")
data class TasksAccountEntity(
    @PrimaryKey val accountId: String,
    val home: String
)

/**
 * @property token the one the server gave the last time everything of the list was here; null if it never was.
 * @property fullCheckAt when every task of the list was last compared with the server, in milliseconds.
 */
@Entity(
    tableName = "task_lists",
    indices = [Index(value = ["accountId", "path"], unique = true)]
)
data class TaskListEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: String,
    val path: String,
    val name: String,
    val color: String? = null,
    val sortOrder: Int = 0,
    val canWrite: Boolean = true,
    val ownerName: String? = null,
    val token: String? = null,
    val fullCheckAt: Long = 0
)

/**
 * A task as it is shown, next to the file the server has of it.
 *
 * What is left to upload is not written down anywhere: it is what tells the columns from [baseIcs].
 *
 * @property listId the list the user wants it in, and [serverListId] the one it is in for the server, where [path] is.
 * @property path null while the server does not have it.
 * @property etag the version of [baseIcs] for the server.
 * @property baseIcs the file, as the server last confirmed it. Without a [path], what to create it again from.
 * @property readable false for a file that could not be understood. It is kept to not ask for it again until it
 * changes, and it is not shown.
 * @property start as [due], in the format of `IcsDate.toStored`.
 * @property repeat as the file has it: `FREQ=WEEKLY`.
 * @property reminders the line of the file that says when each one is: `TRIGGER;RELATED=END:-PT15M`.
 * @property sortOrder the place the user gave it among the others, if any did.
 * @property heldUntil a deletion does not go out before, in milliseconds: there is still time to take it back.
 * @property sentIcs what was being sent, and [sentPath] where to, written before each request: if the answer is lost,
 * it is how a change of this device is told from somebody else's.
 * @property remoteIcs a newer version that arrived while there was something to upload, and [remoteEtag] its own.
 */
@Entity(
    tableName = "tasks",
    indices = [
        Index(value = ["accountId", "path"], unique = true),
        Index("listId"),
        Index("serverListId"),
        Index("uid")
    ]
)
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: String,
    val listId: Long,
    val path: String?,
    val serverListId: Long? = null,
    val etag: String? = null,
    val baseIcs: String? = null,
    val readable: Boolean = true,
    val uid: String = "",
    val title: String = "",
    val notes: String = "",
    val start: String? = null,
    val due: String? = null,
    val priority: Int = 0,
    val status: TaskStatus = TaskStatus.NEEDS_ACTION,
    val percent: Int = 0,
    val completedAt: String? = null,
    val tags: List<String> = emptyList(),
    val parentUid: String? = null,
    val pinned: Boolean = false,
    val repeat: String? = null,
    val reminders: List<String> = emptyList(),
    val location: String = "",
    val url: String = "",
    val access: TaskAccess = TaskAccess.PUBLIC,
    val hidesSubtasks: Boolean = false,
    val hidesClosedSubtasks: Boolean = false,
    val sortOrder: Long? = null,
    val createdAt: String? = null,
    val modifiedAt: String? = null,
    val syncStatus: TaskSyncStatus = TaskSyncStatus.SYNCED,
    val heldUntil: Long = 0,
    val sentIcs: String? = null,
    val sentPath: String? = null,
    val remoteIcs: String? = null,
    val remoteEtag: String? = null
)
