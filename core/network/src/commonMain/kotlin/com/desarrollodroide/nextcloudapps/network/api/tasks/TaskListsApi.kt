package com.desarrollodroide.nextcloudapps.network.api.tasks

import com.desarrollodroide.nextcloudapps.model.tasks.ListSharee
import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList

/** The lists of tasks, which are calendars of the server, and its trash bin. For what is in them there is [TasksApi]. */
interface TaskListsApi {

    /**
     * Creates [list] in [home]. Asking for the same one again does not create another: it is left with the name and the
     * color of the last time.
     *
     * @return the path of the new list.
     */
    suspend fun createList(home: String, list: NewTaskList): String

    /** @param color `#RRGGBB` */
    suspend fun editList(path: String, name: String, color: String)

    suspend fun orderList(path: String, order: Int)

    /** It goes to the trash bin, if there is one. One that somebody shares is only taken away from the user. */
    suspend fun deleteList(path: String)

    suspend fun getSharees(path: String): List<ListSharee>

    /** Who the server knows with [query] in their name, besides the user of [home]. */
    suspend fun findPeople(home: String, query: String): List<ListSharee>

    /** Doing it again with the same one changes whether they can write. */
    suspend fun share(path: String, sharee: ListSharee)

    suspend fun stopSharing(path: String, shareeId: String)

    suspend fun getTrash(home: String): RemoteTrash

    /** Puts back a task or a list of the trash bin of [home]. */
    suspend fun restore(home: String, path: String)

    suspend fun deleteForGood(path: String)

    /** @return a calendar with every task of the list. */
    suspend fun export(path: String): String

    /** The whole address of [path], for another app. */
    fun addressOf(path: String): String

    /**
     * Where the calendar of the web shows [day], as in `2026-12-28`. Null if the user has no such app.
     */
    suspend fun getCalendarAddress(day: String): String?
}

/** @property isThere false if the server has no trash bin, or does not keep anything in it. */
data class RemoteTrash(
    val lists: List<RemoteTrashedList>,
    val tasks: List<RemoteTrashedTask>,
    val keptSeconds: Long?,
    val isThere: Boolean
)

/** @property deletedAt as in `2026-12-28T12:26:29+00:00`. */
data class RemoteTrashedList(val path: String, val name: String, val color: String?, val deletedAt: String?)

/** @property listName the last part of the path of the list it was in. */
data class RemoteTrashedTask(val path: String, val ics: String, val listName: String?, val deletedAt: String?)
