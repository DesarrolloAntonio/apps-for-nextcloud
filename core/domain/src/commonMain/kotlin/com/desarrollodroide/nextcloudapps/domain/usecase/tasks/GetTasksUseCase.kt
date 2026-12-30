package com.desarrollodroide.nextcloudapps.domain.usecase.tasks

import com.desarrollodroide.nextcloudapps.domain.repository.tasks.TasksRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.Task
import com.desarrollodroide.nextcloudapps.model.tasks.TaskList
import com.desarrollodroide.nextcloudapps.model.tasks.TaskProblem
import kotlinx.coroutines.flow.Flow

class GetTasksUseCase(
    private val tasksRepository: TasksRepository
) {
    fun observeLists(account: NextcloudAccount): Flow<List<TaskList>> = tasksRepository.observeLists(account)

    fun observeTasks(account: NextcloudAccount): Flow<List<Task>> = tasksRepository.observeTasks(account)

    fun observeProblems(account: NextcloudAccount): Flow<List<TaskProblem>> = tasksRepository.observeProblems(account)
}
