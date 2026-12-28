package com.desarrollodroide.nextcloudapps.network.api.tasks

import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList

/**
 * The tasks of Nextcloud. They have no API of their own: each one is a text file of a calendar, and this is CalDAV, so
 * the server needs no app for it.
 *
 * Every path is the one the server gives, encoded and without the host.
 */
interface TasksApi {

    /**
     * Where the calendars of the user are. It is asked for and not built: the name to sign in with may be an email, and
     * it is not the one of the path.
     */
    suspend fun findHome(): String

    /** The lists that hold tasks. The boards of Deck, which the server also offers as lists, are left out. */
    suspend fun getLists(home: String): List<RemoteTaskList>

    /**
     * What changed in [listPath] since [token].
     *
     * @throws TaskListTokenRefusedException if the server does not know [token] any more.
     */
    suspend fun getChanges(listPath: String, token: String): RemoteTaskChanges

    /** Every task of the list, only with its version. */
    suspend fun getAllRefs(listPath: String): List<RemoteTaskRef>

    /** The ones of [paths] that exist. A missing one is not an error: the server leaves it out of the answer. */
    suspend fun getTasks(listPath: String, paths: List<String>): List<RemoteTask>

    /**
     * Leaves [ics] as the file of [path]. It only works if the server has the version [etag] of it or, without one, if
     * there is nothing at [path]: otherwise it is a 412, and nothing changes.
     *
     * @return the new version, or null if the server does not tell it: it may have kept the file with some change.
     */
    suspend fun saveTask(path: String, ics: String, etag: String?): String?

    /** Moves the task to the trash bin of the server, if it has one. As in [saveTask], only the version [etag]. */
    suspend fun deleteTask(path: String, etag: String?)

    /** It does not work if there is something at [to]. */
    suspend fun moveTask(path: String, to: String)

    /**
     * Creates [list] in [home]. Asking for the same one again does not create another: it is left with the name and the
     * color of the last time.
     *
     * @return the path of the new list.
     */
    suspend fun createList(home: String, list: NewTaskList): String
}

/**
 * @property token changes with anything that changes in the list; with the same one there is nothing to ask for.
 * @property color `#RRGGBB`, or null if it has none.
 * @property ownerName who shares it, or null if it belongs to the user.
 */
data class RemoteTaskList(
    val path: String,
    val name: String,
    val color: String?,
    val order: Int,
    val canWrite: Boolean,
    val ownerName: String?,
    val token: String?
)

data class RemoteTaskRef(val path: String, val etag: String)

data class RemoteTask(val path: String, val etag: String, val ics: String)

/**
 * @property gone the paths the server tells as deleted. Not to be trusted by itself: one deleted and put back since the
 * token is among them too.
 * @property complete false if the answer was cut: the rest comes by asking again with [token].
 */
data class RemoteTaskChanges(
    val changed: List<RemoteTaskRef>,
    val gone: List<String>,
    val token: String,
    val complete: Boolean
)

class TaskListTokenRefusedException : Exception("The server does not know the token of the list any more")
