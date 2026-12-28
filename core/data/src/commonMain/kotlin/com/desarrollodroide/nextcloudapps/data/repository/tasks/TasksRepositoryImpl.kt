package com.desarrollodroide.nextcloudapps.data.repository.tasks

import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.data.database.converters.TaskSyncStatus
import com.desarrollodroide.nextcloudapps.data.database.dao.TasksDao
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskListEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TasksAccountEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.edits
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toProblem
import com.desarrollodroide.nextcloudapps.data.database.mappers.with
import com.desarrollodroide.nextcloudapps.data.sync.Preferred
import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
import com.desarrollodroide.nextcloudapps.data.sync.TasksUploader
import com.desarrollodroide.nextcloudapps.data.sync.edited
import com.desarrollodroide.nextcloudapps.data.sync.inside
import com.desarrollodroide.nextcloudapps.data.sync.merged
import com.desarrollodroide.nextcloudapps.data.sync.restored
import com.desarrollodroide.nextcloudapps.data.sync.settled
import com.desarrollodroide.nextcloudapps.data.sync.tasksAccountId
import com.desarrollodroide.nextcloudapps.data.sync.toCreateAgain
import com.desarrollodroide.nextcloudapps.data.sync.withoutChanges
import com.desarrollodroide.nextcloudapps.data.sync.writtenOver
import com.desarrollodroide.nextcloudapps.data.tasks.IcsDate
import com.desarrollodroide.nextcloudapps.data.tasks.Moment
import com.desarrollodroide.nextcloudapps.data.tasks.TaskEdits
import com.desarrollodroide.nextcloudapps.data.tasks.done
import com.desarrollodroide.nextcloudapps.data.tasks.fitForIcs
import com.desarrollodroide.nextcloudapps.data.tasks.joinNotes
import com.desarrollodroide.nextcloudapps.domain.repository.tasks.TasksRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.NewTask
import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList
import com.desarrollodroide.nextcloudapps.model.tasks.Task
import com.desarrollodroide.nextcloudapps.model.tasks.TaskAnswer
import com.desarrollodroide.nextcloudapps.model.tasks.TaskChange
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDates
import com.desarrollodroide.nextcloudapps.model.tasks.TaskList
import com.desarrollodroide.nextcloudapps.model.tasks.TaskProblem
import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus
import com.desarrollodroide.nextcloudapps.model.tasks.TaskUndo
import com.desarrollodroide.nextcloudapps.model.text.InvalidInputException
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.network.api.tasks.TasksApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalTime::class)
class TasksRepositoryImpl(
    private val tasksApi: TasksApi,
    private val tasksDao: TasksDao,
    private val signOutGuard: SignOutGuard,
    private val deviceZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() }
) : TasksRepository {

    override fun observeLists(account: NextcloudAccount): Flow<List<TaskList>> =
        tasksDao.observeLists(tasksAccountId(account))
            .map { lists -> lists.map { it.toDomain() } }
            .distinctUntilChanged()

    override fun observeTasks(account: NextcloudAccount): Flow<List<Task>> =
        tasksDao.observeTasks(tasksAccountId(account)).map { tasks ->
            val zone = deviceZone()
            tasks.map { it.toDomain(zone) }
            // There may be thousands, and they come whole with each change.
        }.distinctUntilChanged().flowOn(Dispatchers.Default)

    override fun observeProblems(account: NextcloudAccount): Flow<List<TaskProblem>> = combine(
        tasksDao.observeTasksIn(tasksAccountId(account), WITH_PROBLEMS),
        tasksDao.observeLists(tasksAccountId(account))
    ) { tasks, lists ->
        val names = lists.associate { it.id to it.name }
        tasks.mapNotNull { it.toProblem(names[it.listId], deviceZone()) }
    }.distinctUntilChanged()

    override suspend fun createList(account: NextcloudAccount, list: NewTaskList): Result<Unit> = suspendRunCatching {
        val session = signOutGuard.begin()
        val accountId = tasksAccountId(account)
        val home = tasksDao.getHome(accountId)
            ?: tasksApi.findHome().also { session.save { tasksDao.saveAccount(TasksAccountEntity(accountId, it)) } }
        tasksApi.createList(home, list)
        // Whoever has asked for it brings the lists next, and they would be of nobody.
        session.ensureOpen()
    }

    // ==================== Changing ====================

    @OptIn(ExperimentalUuidApi::class)
    override suspend fun addTask(account: NextcloudAccount, task: NewTask): Result<Long> = suspendRunCatching {
        val list = tasksDao.getList(task.listId)
        if (list == null || !list.canWrite) throw NotPossibleException(UiMessage.TASK_READ_ONLY)
        val parent = task.parentId?.let { tasksDao.getTask(it) }?.takeIf { it.listId == list.id }
        val row = TaskEntity(accountId = tasksAccountId(account), listId = list.id, path = null).with(
            TaskEdits(
                uid = Uuid.random().toString(),
                title = task.title.titleOrThrow(),
                notes = task.notes.fitForIcs().trimEnd(),
                dates = task.dates.toIcs(TaskEdits.Dates(null, null)),
                priority = task.priority,
                progress = OPEN,
                tags = task.tags.cleaned(),
                parentUid = parent?.uid
            )
        ).settled()
        tasksDao.insertAndChange(row) { all ->
            all.firstOrNull { it.id == parent?.id }?.let { all.opened(it) }.orEmpty()
        }
    }

    override suspend fun changeTask(taskId: Long, change: TaskChange): Result<Unit> = suspendRunCatching {
        val list = changeableList(taskId)
        tasksDao.change(taskId) { row ->
            row.throwIfReadOnly(list)
            when (change) {
                is TaskChange.Title -> {
                    val title = change.title.titleOrThrow()
                    row.written(
                        title, change.from, { it.title }, { edits, text -> edits.copy(title = text) },
                        both = { mine, _ -> mine }
                    )
                }
                is TaskChange.Notes -> {
                    val notes = change.notes.fitForIcs().trimEnd()
                    row.written(
                        notes, change.from, { it.notes }, { edits, text -> edits.copy(notes = text) }, ::joinNotes
                    )
                }
                is TaskChange.Priority -> row.with(row.edits.copy(priority = change.priority.coerceIn(0, 9))).edited()
                is TaskChange.Tags -> {
                    // Only what was put and removed: there may be others that came meanwhile.
                    val from = change.from ?: row.tags
                    val tags = change.tags.cleaned()
                    val left = row.tags - (from - tags.toSet()).toSet()
                    row.with(row.edits.copy(tags = (left + (tags - from.toSet())).distinct())).edited()
                }
                is TaskChange.Dates -> {
                    val zone = deviceZone()
                    val now = TaskDates(row.edits.dates.start?.inZone(zone), row.edits.dates.due?.inZone(zone))
                    val left = now.changed(change.dates, from = change.from ?: now)
                    if (left == now) return@change row
                    val dates = left.toIcs(row.edits.dates)
                    // It would stop repeating: there would be no day to count from.
                    if (row.repeat != null && dates.start == null && dates.due == null) {
                        throw NotPossibleException(UiMessage.TASK_REPEAT_NEEDS_DATE)
                    }
                    row.with(row.edits.copy(dates = dates)).edited()
                }
            }
        }
    }

    /**
     * With [text] in the field of [read]: see [writtenOver].
     *
     * @param from what it said when the user started to write. If it says something else by now, it came from outside.
     */
    private fun TaskEntity.written(
        text: String,
        from: String?,
        read: (TaskEdits) -> String,
        put: (TaskEdits, String) -> TaskEdits,
        both: (mine: String, theirs: String) -> String
    ): TaskEntity {
        val start = from?.fitForIcs()?.trimEnd()
        return when {
            // It was only looked at.
            start == text -> this
            start == null || start == read(edits).trimEnd() -> with(put(edits, text)).edited()
            else -> writtenOver(start, text, read, put, both, moment())
        }
    }

    override suspend fun setDone(taskId: Long, isDone: Boolean): Result<TaskUndo> = suspendRunCatching {
        val list = changeableList(taskId)
        var before = emptyList<TaskEntity>()
        val after = tasksDao.changeSeveral(list.id) { all ->
            val task = all.first { it.id == taskId }
            task.throwIfReadOnly(list)
            val left = all.filter { it.syncStatus != TaskSyncStatus.PENDING_DELETE }
            val changed = if (isDone) left.closed(task) else left.opened(task)
            val ids = changed.map { it.id }.toSet()
            before = all.filter { it.id in ids }
            changed
        }
        val hasNext = after.firstOrNull { it.id == taskId }?.takeIf { isDone && !it.isClosed }
        TaskUndo.Progress(
            changes = after.map { row ->
                TaskUndo.Progress.Change(row.id, before.first { it.id == row.id }.state, row.state)
            },
            next = hasNext?.let { it.due ?: it.start }?.let(IcsDate::stored)?.inZone(deviceZone())
        )
    }

    /** [task] and the open ones inside it, done. The ones that repeat, only for this time. */
    private fun List<TaskEntity>.closed(task: TaskEntity): List<TaskEntity> {
        val open = (listOf(task) + inside(task)).filter { !it.isClosed }
        return open.mapNotNull {
            val done = it.edits.done(it.baseIcs, moment())
            // One inside that is not understood stays open: a series is never ended because of its parent.
            if (done == null && it.id == task.id) throw NotPossibleException(UiMessage.TASK_REPEATS)
            done?.let { edits -> it.with(edits).edited() }
        }
    }

    /** [task] and the closed ones it is inside of, open: one cannot be done while something inside it is not. */
    private fun List<TaskEntity>.opened(task: TaskEntity): List<TaskEntity> {
        val byUid = associateBy { it.uid }
        return generateSequence(task) { below -> below.parentUid?.let(byUid::get) }.take(MAX_DEPTH).distinctBy { it.id }
            .filter { it.isClosed }.map { it.with(it.edits.copy(progress = OPEN)).edited() }.toList()
    }

    private val TaskEntity.isClosed get() = status == TaskStatus.COMPLETED || status == TaskStatus.CANCELLED

    override suspend fun moveTask(taskId: Long, listId: Long): Result<Unit> = suspendRunCatching {
        val from = changeableList(taskId)
        if (from.id == listId) return@suspendRunCatching
        val to = tasksDao.getList(listId)
        if (to == null || !to.canWrite) throw NotPossibleException(UiMessage.TASK_READ_ONLY)
        tasksDao.changeSeveral(from.id) { all ->
            val task = all.first { it.id == taskId }
            val moving = listOf(task) + all.inside(task)
            moving.forEach { it.throwIfReadOnly(from) }
            // The server would hide it from one of the two.
            if (moving.any { !it.isPublic } && (from.ownerName != null || to.ownerName != null)) {
                throw NotPossibleException(UiMessage.TASK_PRIVATE_NOT_MOVED)
            }
            moving.map { if (it.id == taskId) it.copy(listId = to.id, parentUid = null) else it.copy(listId = to.id) }
                .map { it.edited() }
        }
    }

    override suspend fun deleteTask(taskId: Long): Result<TaskUndo> = suspendRunCatching {
        val list = changeableList(taskId)
        val until = now() + TasksUploader.MAX_HOLD
        val deleted = tasksDao.changeSeveral(list.id) { all ->
            val task = all.first { it.id == taskId }
            // The ones that were already going do not come back with these.
            val going = listOf(task) + all.inside(task).filter { it.syncStatus != TaskSyncStatus.PENDING_DELETE }
            going.forEach { it.throwIfReadOnly(list) }
            going.map { it.copy(syncStatus = TaskSyncStatus.PENDING_DELETE, heldUntil = until) }
        }
        TaskUndo.Deletion(deleted.map { it.id })
    }

    override suspend fun undo(undo: TaskUndo): Result<Unit> = suspendRunCatching {
        when (undo) {
            is TaskUndo.Deletion -> {
                val here = undo.taskIds.mapNotNull { id ->
                    tasksDao.change(id) { if (it.syncStatus == TaskSyncStatus.PENDING_DELETE) it.restored() else it }
                }
                if (here.isEmpty()) throw NotPossibleException(UiMessage.TASK_ALREADY_DELETED)
            }
            is TaskUndo.Progress -> for (change in undo.changes) {
                tasksDao.change(change.taskId) { if (it.isStill(change.after)) it.back(change.before) else it }
            }
        }
    }

    private val TaskEntity.state get() = TaskUndo.Progress.State(status, percent, completedAt, start, due, repeat)

    /** Whether nobody has done anything else to it. Without repeating, a task may have changed its dates since. */
    private fun TaskEntity.isStill(after: TaskUndo.Progress.State): Boolean =
        if (after.repeat == null) state.copy(start = after.start, due = after.due) == after else state == after

    private fun TaskEntity.back(to: TaskUndo.Progress.State): TaskEntity {
        val row = copy(status = to.status, percent = to.percent, completedAt = to.completedAt)
        return (if (to.repeat == null) row else row.copy(start = to.start, due = to.due, repeat = to.repeat)).edited()
    }

    // ==================== What the server did not take ====================

    @OptIn(ExperimentalUuidApi::class)
    override suspend fun answer(taskId: Long, answer: TaskAnswer): Result<Unit> = suspendRunCatching {
        val problem = tasksDao.getTask(taskId) ?: return@suspendRunCatching
        when (answer) {
            TaskAnswer.KeepMine -> tasksDao.change(taskId) { it.merged(moment(), Preferred.MINE) }
            TaskAnswer.KeepServers -> tasksDao.change(taskId) { it.merged(moment(), Preferred.SERVERS) }
            TaskAnswer.KeepBoth -> tasksDao.change(taskId) { it.merged(moment(), Preferred.BOTH) }
            TaskAnswer.CreateAgain -> tasksDao.change(taskId) { it.toCreateAgain() }
            TaskAnswer.TryAgain -> tasksDao.change(taskId) { it.settled() }
            TaskAnswer.Discard -> tasksDao.change(taskId) {
                // What was deleted elsewhere, or went with its list, is not anywhere to go back to.
                if (it.syncStatus == TaskSyncStatus.GONE) null else it.withoutChanges()
            }
            is TaskAnswer.SaveIn -> {
                val list = tasksDao.getList(answer.listId)
                if (list == null || !list.canWrite) throw NotPossibleException(UiMessage.TASK_READ_ONLY)
                val isOnServer = problem.path != null && problem.listId == problem.serverListId
                if (isOnServer) {
                    // It stays where it is, as the server has it. What was written goes on in another one.
                    val uid = Uuid.random().toString()
                    tasksDao.insertCopyAndChange(
                        id = taskId,
                        copy = { it.copy(id = 0, listId = list.id, uid = uid, parentUid = null).toCreateAgain() },
                        change = { it.withoutChanges() }
                    )
                } else {
                    tasksDao.change(taskId) { it.copy(listId = list.id, parentUid = null).settled() }
                }
            }
        }
    }

    private fun moment() = Moment(IcsDate.of(Instant.fromEpochMilliseconds(now())), deviceZone())

    // ==================== Rules ====================

    private suspend fun changeableList(taskId: Long): TaskListEntity {
        val list = tasksDao.getTask(taskId)?.let { tasksDao.getList(it.listId) }
        return list ?: throw NotPossibleException(UiMessage.TASK_NOT_ON_DEVICE)
    }

    private fun TaskEntity.throwIfReadOnly(list: TaskListEntity) {
        if (!list.canWrite || !isPublic && list.ownerName != null) throw NotPossibleException(UiMessage.TASK_READ_ONLY)
    }

    private fun String.titleOrThrow(): String =
        fitForIcs().replace('\n', ' ').trim().ifEmpty { throw InvalidInputException(UiMessage.TASK_TITLE_EMPTY) }

    private fun List<String>.cleaned() =
        map { it.fitForIcs().replace('\n', ' ').trim() }.filter { it.isNotEmpty() }.distinct()

    /** The ones that are the same as in [before] are left as they were told, with their zone and their seconds. */
    private fun TaskDates.toIcs(before: TaskEdits.Dates): TaskEdits.Dates {
        val zone = deviceZone()
        val chosen = mended()
        fun date(date: TaskDate?, own: IcsDate?, other: IcsDate?) = when (date) {
            null -> null
            own?.inZone(zone) -> own
            else -> IcsDate.chosen(date, zone, like = own?.takeIf { it.time != null } ?: other)
        }
        return TaskEdits.Dates(
            start = date(chosen.start, before.start, before.due),
            due = date(chosen.due, before.due, before.start)
        )
    }

    private companion object {
        const val MAX_DEPTH = 50
        val OPEN = TaskEdits.Progress(TaskStatus.NEEDS_ACTION, 0, null)
        val WITH_PROBLEMS = listOf(
            TaskSyncStatus.CONFLICT, TaskSyncStatus.GONE, TaskSyncStatus.LIST_GONE, TaskSyncStatus.NOT_ALLOWED,
            TaskSyncStatus.REFUSED
        )
    }
}
