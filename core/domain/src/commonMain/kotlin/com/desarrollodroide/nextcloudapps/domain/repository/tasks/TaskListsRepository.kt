package com.desarrollodroide.nextcloudapps.domain.repository.tasks

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.ListSharee
import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList
import com.desarrollodroide.nextcloudapps.model.tasks.TasksTrash

/**
 * The lists themselves, and not their tasks. All of it is of the server: it needs a connection, and nothing is left for
 * later. What it changes is seen on this device at once.
 */
interface TaskListsRepository {

    suspend fun createList(account: NextcloudAccount, list: NewTaskList): Result<Unit>

    /** @param color `#RRGGBB` */
    suspend fun editList(listId: Long, name: String, color: String): Result<Unit>

    /** Deletes it with its tasks. One that somebody shares is only not seen any more. */
    suspend fun deleteList(listId: Long): Result<Unit>

    /** @param listIds every list, in the order they are to be seen in. */
    suspend fun orderLists(listIds: List<Long>): Result<Unit>

    suspend fun getSharees(listId: Long): Result<List<ListSharee>>

    /** Whoever the list may be shared with whose name has [query] in it. */
    suspend fun findPeople(account: NextcloudAccount, query: String): Result<List<ListSharee>>

    /** Shares it with [sharee] or, if it is already so, changes whether they can write in it. */
    suspend fun share(listId: Long, sharee: ListSharee): Result<Unit>

    suspend fun stopSharing(listId: Long, sharee: ListSharee): Result<Unit>

    /** What was deleted, the last thing first. */
    suspend fun getTrash(account: NextcloudAccount): Result<TasksTrash>

    /** Puts them back where they were. A task goes with the ones it was inside of, and with the ones inside it. */
    suspend fun restore(account: NextcloudAccount, itemIds: List<String>): Result<Unit>

    suspend fun deleteForGood(itemIds: List<String>): Result<Unit>

    /** @return every task of the list in a file other apps can read. */
    suspend fun exportList(listId: Long): Result<String>

    /** The address of the list, for another app that asks for one. */
    suspend fun addressOf(listId: Long): Result<String>

    /** Where that day is seen in the calendar of the server. It fails if it does not have one. */
    suspend fun calendarAddress(epochDay: Long): Result<String>
}
