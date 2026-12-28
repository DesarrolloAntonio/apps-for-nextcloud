package com.desarrollodroide.nextcloudapps.domain.repository.tasks

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.NewTask
import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList
import com.desarrollodroide.nextcloudapps.model.tasks.Task
import com.desarrollodroide.nextcloudapps.model.tasks.TaskAnswer
import com.desarrollodroide.nextcloudapps.model.tasks.TaskChange
import com.desarrollodroide.nextcloudapps.model.tasks.TaskList
import com.desarrollodroide.nextcloudapps.model.tasks.TaskProblem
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

    /** Creates a list on the server. It needs a connection. */
    suspend fun createList(account: NextcloudAccount, list: NewTaskList): Result<Unit>

    /** @return the id of the new task. The ones it goes inside of are opened again if they were closed. */
    suspend fun addTask(account: NextcloudAccount, task: NewTask): Result<Long>

    suspend fun changeTask(taskId: Long, change: TaskChange): Result<Unit>

    /** Closes it with the ones inside, or opens it with the ones it is inside of. */
    suspend fun setDone(taskId: Long, isDone: Boolean): Result<TaskUndo>

    /** Moves it with the ones inside. If it was inside another one, it is not any more. */
    suspend fun moveTask(taskId: Long, listId: Long): Result<Unit>

    /** Deletes it with the ones inside. It does not go out to the server until there is no time to take it back. */
    suspend fun deleteTask(taskId: Long): Result<TaskUndo>

    /** It fails if what was deleted has already been deleted on the server. */
    suspend fun undo(undo: TaskUndo): Result<Unit>

    suspend fun answer(taskId: Long, answer: TaskAnswer): Result<Unit>
}
