package com.desarrollodroide.nextcloudapps.domain.usecase.tasks

import com.desarrollodroide.nextcloudapps.domain.repository.tasks.TaskListsRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.ListSharee
import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList
import com.desarrollodroide.nextcloudapps.model.tasks.TasksTrash
import com.desarrollodroide.nextcloudapps.model.text.InvalidInputException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage

/** Everything here needs a connection: see [TaskListsRepository]. */
class ManageTaskListsUseCase(
    private val listsRepository: TaskListsRepository
) {
    suspend fun createList(account: NextcloudAccount, list: NewTaskList): Result<Unit> =
        named(list.name) { listsRepository.createList(account, list.copy(name = it)) }

    suspend fun edit(listId: Long, name: String, color: String): Result<Unit> =
        named(name) { listsRepository.editList(listId, it, color) }

    private suspend fun named(name: String, action: suspend (name: String) -> Result<Unit>): Result<Unit> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return Result.failure(InvalidInputException(UiMessage.TASK_LIST_NAME_EMPTY))
        return action(trimmed)
    }

    suspend fun delete(listId: Long): Result<Unit> = listsRepository.deleteList(listId)

    suspend fun order(listIds: List<Long>): Result<Unit> = listsRepository.orderLists(listIds)

    suspend fun sharees(listId: Long): Result<List<ListSharee>> = listsRepository.getSharees(listId)

    /** @param without the ones it is shared with already. */
    suspend fun findPeople(
        account: NextcloudAccount,
        query: String,
        without: List<ListSharee>
    ): Result<List<ListSharee>> {
        if (query.isBlank()) return Result.success(emptyList())
        val known = without.map { it.id }.toSet()
        return listsRepository.findPeople(account, query.trim()).map { people -> people.filter { it.id !in known } }
    }

    suspend fun share(listId: Long, sharee: ListSharee): Result<Unit> = listsRepository.share(listId, sharee)

    suspend fun stopSharing(listId: Long, sharee: ListSharee): Result<Unit> =
        listsRepository.stopSharing(listId, sharee)

    suspend fun trash(account: NextcloudAccount): Result<TasksTrash> = listsRepository.getTrash(account)

    suspend fun restore(account: NextcloudAccount, itemId: String): Result<Unit> =
        listsRepository.restore(account, listOf(itemId))

    suspend fun deleteForGood(itemIds: List<String>): Result<Unit> = listsRepository.deleteForGood(itemIds)

    suspend fun export(listId: Long): Result<String> = listsRepository.exportList(listId)

    suspend fun address(listId: Long): Result<String> = listsRepository.addressOf(listId)

    suspend fun calendarAddress(epochDay: Long): Result<String> = listsRepository.calendarAddress(epochDay)
}
