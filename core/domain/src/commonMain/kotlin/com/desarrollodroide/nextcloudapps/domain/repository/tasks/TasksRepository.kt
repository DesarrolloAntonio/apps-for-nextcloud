package com.desarrollodroide.nextcloudapps.domain.repository.tasks

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.NewTask
import com.desarrollodroide.nextcloudapps.model.tasks.Task
import com.desarrollodroide.nextcloudapps.model.tasks.TaskAnswer
import com.desarrollodroide.nextcloudapps.model.tasks.TaskChange
import com.desarrollodroide.nextcloudapps.model.tasks.TaskList
import com.desarrollodroide.nextcloudapps.model.tasks.TaskProblem
import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus
import com.desarrollodroide.nextcloudapps.model.tasks.TaskUndo
import kotlinx.coroutines.flow.Flow

/**
 * The tasks as this device has them. What is changed is changed here, with or without a connection:
 * `TasksSyncManagerContract` takes it to the server and brings what is new.
 */
interface TasksRepository {

    fun observeLists(account: NextcloudAccount): Flow<List<TaskList>>

    /** Every task of every list. A subtask may come without its parent. */
    fun observeTasks(account: NextcloudAccount): Flow<List<Task>>

    /** What the user has to decide on. */
    fun observeProblems(account: NextcloudAccount): Flow<List<TaskProblem>>

    /** @return the id of the new task. The ones it goes inside of are opened again if they were closed. */
    suspend fun addTask(account: NextcloudAccount, task: NewTask): Result<Long>

    suspend fun changeTask(taskId: Long, change: TaskChange): Result<Unit>

    /** Closes it with the ones inside, or opens it with the ones it is inside of. */
    suspend fun setDone(taskId: Long, isDone: Boolean): Result<TaskUndo>

    /** As [setDone]. The ones inside go with it when it is completed or cancelled. */
    suspend fun setStatus(taskId: Long, status: TaskStatus): Result<TaskUndo>

    /** @param percent with 100 it is done, as in [setDone]. */
    suspend fun setPercent(taskId: Long, percent: Int): Result<TaskUndo>

    /** Another one the same, with the ones inside. @return its id. */
    suspend fun duplicateTask(taskId: Long): Result<Long>

    /**
     * Puts it inside [parentId], with the ones it has inside, or takes it out if there is none. It goes to the list of
     * the other one if it is not in the same.
     */
    suspend fun nestTask(taskId: Long, parentId: Long?): Result<Unit>

    /** @param taskIds the ones that go together, in their new order, with [taskId], the one that was moved. */
    suspend fun arrangeTasks(taskId: Long, taskIds: List<Long>): Result<Unit>

    /** Every closed task of the list, as in [deleteTask]. */
    suspend fun deleteClosed(listId: Long): Result<TaskUndo>

    /** @return the task in a file other apps can read. */
    suspend fun exportTask(taskId: Long): Result<String>

    /** Moves it with the ones inside. If it was inside another one, it is not any more. */
    suspend fun moveTask(taskId: Long, listId: Long): Result<Unit>

    /** Deletes it with the ones inside. It does not go out to the server until there is no time to take it back. */
    suspend fun deleteTask(taskId: Long): Result<TaskUndo>

    /** It fails if what was deleted has already been deleted on the server. */
    suspend fun undo(undo: TaskUndo): Result<Unit>

    suspend fun answer(taskId: Long, answer: TaskAnswer): Result<Unit>
}
