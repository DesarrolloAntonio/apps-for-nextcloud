package com.desarrollodroide.nextcloudapps.domain.usecase.tasks

import com.desarrollodroide.nextcloudapps.domain.repository.tasks.TasksRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList
import com.desarrollodroide.nextcloudapps.model.text.InvalidInputException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage

class ManageTaskListsUseCase(
    private val tasksRepository: TasksRepository
) {
    suspend fun createList(account: NextcloudAccount, list: NewTaskList): Result<Unit> {
        val name = list.name.trim()
        if (name.isEmpty()) return Result.failure(InvalidInputException(UiMessage.TASK_LIST_NAME_EMPTY))
        return tasksRepository.createList(account, list.copy(name = name))
    }
}
