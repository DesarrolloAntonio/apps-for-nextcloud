package com.desarrollodroide.nextcloudapps.domain.usecase.tasks

import com.desarrollodroide.nextcloudapps.domain.repository.tasks.TasksRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.NewTask
import com.desarrollodroide.nextcloudapps.model.tasks.TaskAnswer
import com.desarrollodroide.nextcloudapps.model.tasks.TaskChange
import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus
import com.desarrollodroide.nextcloudapps.model.tasks.TaskUndo

/** Everything is done on this device, with or without a connection. [SyncTasksUseCase] takes it to the server. */
class ManageTasksUseCase(
    private val tasksRepository: TasksRepository
) {
    /** @return the id of the new task. */
    suspend fun add(account: NextcloudAccount, task: NewTask): Result<Long> = tasksRepository.addTask(account, task)

    suspend fun change(taskId: Long, change: TaskChange): Result<Unit> = tasksRepository.changeTask(taskId, change)

    suspend fun setDone(taskId: Long, isDone: Boolean): Result<TaskUndo> = tasksRepository.setDone(taskId, isDone)

    suspend fun setStatus(taskId: Long, status: TaskStatus): Result<TaskUndo> =
        tasksRepository.setStatus(taskId, status)

    suspend fun setPercent(taskId: Long, percent: Int): Result<TaskUndo> = tasksRepository.setPercent(taskId, percent)

    /** @return the id of the new one. */
    suspend fun duplicate(taskId: Long): Result<Long> = tasksRepository.duplicateTask(taskId)

    suspend fun nest(taskId: Long, parentId: Long?): Result<Unit> = tasksRepository.nestTask(taskId, parentId)

    suspend fun arrange(taskId: Long, taskIds: List<Long>): Result<Unit> =
        tasksRepository.arrangeTasks(taskId, taskIds)

    suspend fun deleteClosed(listId: Long): Result<TaskUndo> = tasksRepository.deleteClosed(listId)

    suspend fun export(taskId: Long): Result<String> = tasksRepository.exportTask(taskId)

    suspend fun move(taskId: Long, listId: Long): Result<Unit> = tasksRepository.moveTask(taskId, listId)

    suspend fun delete(taskId: Long): Result<TaskUndo> = tasksRepository.deleteTask(taskId)

    suspend fun undo(undo: TaskUndo): Result<Unit> = tasksRepository.undo(undo)

    suspend fun answer(taskId: Long, answer: TaskAnswer): Result<Unit> = tasksRepository.answer(taskId, answer)
}
