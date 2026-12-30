package com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel

import com.desarrollodroide.nextcloudapps.domain.repository.tasks.TaskListsRepository
import com.desarrollodroide.nextcloudapps.domain.repository.tasks.TasksPreferencesRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.ListSharee
import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList
import com.desarrollodroide.nextcloudapps.model.tasks.TasksTrash

internal class FakePreferences : TasksPreferencesRepository {
    override var sortBy: String? = null
    override var isSortReversed = false
    override var defaultListId: Long? = null
    override var views: Map<String, String> = emptyMap()
}

/** For the tests that have nothing to do with them. */
internal object NoLists : FakeTaskLists()

/** Answers right away, or with [failure], and keeps what it was asked for. */
internal open class FakeTaskLists : TaskListsRepository {
    val asked = mutableListOf<String>()
    var failure: Exception? = null
    var before: suspend () -> Unit = {}
    var sharees = emptyList<ListSharee>()
    var people = emptyList<ListSharee>()
    var trash = TasksTrash()

    private suspend fun <T> did(what: String, result: () -> T): Result<T> {
        before()
        asked += what
        return failure?.let { Result.failure(it) } ?: Result.success(result())
    }

    override suspend fun createList(account: NextcloudAccount, list: NewTaskList) = did("create ${list.name}") {}
    override suspend fun editList(listId: Long, name: String, color: String) = did("edit $listId $name $color") {}
    override suspend fun deleteList(listId: Long) = did("delete $listId") {}
    override suspend fun orderLists(listIds: List<Long>) = did("order $listIds") {}
    override suspend fun getSharees(listId: Long) = did("sharees $listId") { sharees }
    override suspend fun findPeople(account: NextcloudAccount, query: String) = did("people $query") { people }
    override suspend fun share(listId: Long, sharee: ListSharee) =
        did("share $listId ${sharee.name} ${sharee.canWrite}") {}
    override suspend fun stopSharing(listId: Long, sharee: ListSharee) = did("stop $listId ${sharee.name}") {}
    override suspend fun getTrash(account: NextcloudAccount) = did("trash") { trash }
    override suspend fun restore(account: NextcloudAccount, itemIds: List<String>) = did("restore $itemIds") {
        trash = trash.copy(items = trash.items.filter { it.id !in itemIds })
    }
    override suspend fun deleteForGood(itemIds: List<String>) = did("for good $itemIds") {}
    override suspend fun exportList(listId: Long) = did("export $listId") { "BEGIN:VCALENDAR" }
    override suspend fun addressOf(listId: Long) = did("address $listId") { "https://c/$listId" }
    override suspend fun calendarAddress(epochDay: Long) = did("calendar $epochDay") { "https://c/day/$epochDay" }
}
