package com.desarrollodroide.nextcloudapps.domain.usecase.tasks

import com.desarrollodroide.nextcloudapps.domain.repository.tasks.TasksRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.NewTask
import com.desarrollodroide.nextcloudapps.model.tasks.TaskAnswer
import com.desarrollodroide.nextcloudapps.model.tasks.TaskChange
import com.desarrollodroide.nextcloudapps.model.tasks.TaskUndo

/** Everything is done on this device, with or without a connection. [SyncTasksUseCase] takes it to the server. */
class ManageTasksUseCase(
    private val tasksRepository: TasksRepository
) {
    /** @return the id of the new task. */
    suspend fun add(account: NextcloudAccount, task: NewTask): Result<Long> = tasksRepository.addTask(account, task)

    suspend fun change(taskId: Long, change: TaskChange): Result<Unit> = tasksRepository.changeTask(taskId, change)

    suspend fun setDone(taskId: Long, isDone: Boolean): Result<TaskUndo> = tasksRepository.setDone(taskId, isDone)

    suspend fun move(taskId: Long, listId: Long): Result<Unit> = tasksRepository.moveTask(taskId, listId)

    suspend fun delete(taskId: Long): Result<TaskUndo> = tasksRepository.deleteTask(taskId)

    suspend fun undo(undo: TaskUndo): Result<Unit> = tasksRepository.undo(undo)

    suspend fun answer(taskId: Long, answer: TaskAnswer): Result<Unit> = tasksRepository.answer(taskId, answer)
}
