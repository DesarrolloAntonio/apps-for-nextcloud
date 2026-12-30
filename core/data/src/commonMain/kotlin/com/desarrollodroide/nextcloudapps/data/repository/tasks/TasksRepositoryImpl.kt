package com.desarrollodroide.nextcloudapps.data.repository.tasks

import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.data.database.converters.TaskSyncStatus
import com.desarrollodroide.nextcloudapps.data.database.dao.TasksDao
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskListEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.created
import com.desarrollodroide.nextcloudapps.data.database.mappers.createdNow
import com.desarrollodroide.nextcloudapps.data.database.mappers.edits
import com.desarrollodroide.nextcloudapps.data.database.mappers.fieldsOf
import com.desarrollodroide.nextcloudapps.data.database.mappers.orderOf
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toProblem
import com.desarrollodroide.nextcloudapps.data.database.mappers.with
import com.desarrollodroide.nextcloudapps.data.sync.Preferred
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
import com.desarrollodroide.nextcloudapps.data.tasks.IcsDocument
import com.desarrollodroide.nextcloudapps.data.tasks.Moment
import com.desarrollodroide.nextcloudapps.data.tasks.RepeatRule
import com.desarrollodroide.nextcloudapps.data.tasks.TaskEdits
import com.desarrollodroide.nextcloudapps.data.tasks.done
import com.desarrollodroide.nextcloudapps.data.tasks.edits
import com.desarrollodroide.nextcloudapps.data.tasks.fitForIcs
import com.desarrollodroide.nextcloudapps.data.tasks.isPlain
import com.desarrollodroide.nextcloudapps.data.tasks.joinNotes
import com.desarrollodroide.nextcloudapps.data.tasks.readReminder
import com.desarrollodroide.nextcloudapps.data.tasks.readRepeat
import com.desarrollodroide.nextcloudapps.data.tasks.toTrigger
import com.desarrollodroide.nextcloudapps.data.tasks.withMoved
import com.desarrollodroide.nextcloudapps.data.tasks.writeTaskFile
import com.desarrollodroide.nextcloudapps.domain.repository.tasks.TasksRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.NewTask
import com.desarrollodroide.nextcloudapps.model.tasks.Task
import com.desarrollodroide.nextcloudapps.model.tasks.TaskAccess
import com.desarrollodroide.nextcloudapps.model.tasks.TaskAnswer
import com.desarrollodroide.nextcloudapps.model.tasks.TaskChange
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDates
import com.desarrollodroide.nextcloudapps.model.tasks.TaskList
import com.desarrollodroide.nextcloudapps.model.tasks.TaskProblem
import com.desarrollodroide.nextcloudapps.model.tasks.TaskReminder
import com.desarrollodroide.nextcloudapps.model.tasks.TaskRepeat
import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus
import com.desarrollodroide.nextcloudapps.model.tasks.TaskUndo
import com.desarrollodroide.nextcloudapps.model.text.InvalidInputException
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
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
    private val tasksDao: TasksDao,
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

    // ==================== Changing ====================

    @OptIn(ExperimentalUuidApi::class)
    override suspend fun addTask(account: NextcloudAccount, task: NewTask): Result<Long> = suspendRunCatching {
        val list = tasksDao.getList(task.listId)
        if (list == null || !list.canWrite) throw NotPossibleException(UiMessage.TASK_READ_ONLY)
        val parent = task.parentId?.let { tasksDao.getTask(it) }?.takeIf { it.listId == list.id }
        val row = TaskEntity(accountId = tasksAccountId(account), listId = list.id, path = null).with(
            TaskEdits.new(uid = Uuid.random().toString(), title = task.title.titleOrThrow()).copy(
                notes = task.notes.fitForIcs().trimEnd(),
                dates = task.dates.toIcs(TaskEdits.Dates(null, null)),
                priority = task.priority,
                tags = task.tags.cleaned(),
                parentUid = parent?.uid
            )
        ).createdNow(moment().at).settled()
        tasksDao.insertAndChange(row) { all ->
            all.firstOrNull { it.id == parent?.id }?.let { opened(listOf(it) + all.above(it)) }.orEmpty()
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
                    row.with(row.edits.dated(left.toIcs(row.edits.dates), row.baseIcs)).edited()
                }
                is TaskChange.Location ->
                    row.with(row.edits.copy(location = change.location.fitForIcs().trim())).edited()
                is TaskChange.Url -> row.with(row.edits.copy(url = change.url.inOneLine())).edited()
                is TaskChange.Pinned -> row.with(row.edits.copy(pinned = change.isPinned)).edited()
                is TaskChange.Access -> {
                    // It is for the owner to say who sees it.
                    if (list.ownerName != null) throw NotPossibleException(UiMessage.TASK_READ_ONLY)
                    row.with(row.edits.copy(access = change.access)).edited()
                }
                is TaskChange.CompletedAt -> {
                    if (row.status != TaskStatus.COMPLETED) return@change row
                    val at = IcsDate.chosen(change.date.withTime(), deviceZone(), like = null)
                    row.with(row.edits.copy(progress = row.edits.progress.copy(completedAt = at))).edited()
                }
                is TaskChange.Repeat -> row.with(row.edits.repeating(change.repeat, row.baseIcs)).edited()
                is TaskChange.Reminders -> row.with(row.edits.reminding(change)).edited()
                is TaskChange.SubtasksHidden -> row.with(row.edits.copy(hidesSubtasks = change.isHidden)).edited()
                is TaskChange.ClosedSubtasksHidden ->
                    row.with(row.edits.copy(hidesClosedSubtasks = change.isHidden)).edited()
            }
        }
    }

    /**
     * With other dates. Without any, it does not repeat any more, as on the web: there is no day to count from.
     *
     * A reminder that was counted from a date that is not there now stays at the moment it was going to be.
     */
    private fun TaskEdits.dated(left: TaskEdits.Dates, ics: String?): TaskEdits {
        val zone = deviceZone()
        val hasDay = left.start != null || left.due != null
        if (!hasDay && repeat != null && !isPlain(ics)) throw NotPossibleException(UiMessage.TASK_REPEAT_NEEDS_DATE)
        val kept = reminders.map { trigger ->
            val reminder = readReminder(trigger, zone)
            val before = reminder?.minutesBefore ?: return@map trigger
            val (then, now) = if (reminder.isFromStart) dates.start to left.start else dates.due to left.due
            if (then == null || now != null) return@map trigger
            TaskReminder(at = then.inZone(zone).withTime().plusMinutes(-before)).toTrigger(zone)
        }
        return copy(dates = left, repeat = repeat.takeIf { hasDay }, reminders = kept.distinct())
    }

    private fun TaskEdits.repeating(chosen: TaskRepeat?, ics: String?): TaskEdits {
        val zone = deviceZone()
        if (repeat?.let { readRepeat(it, zone) } == chosen) return this
        if (!isPlain(ics)) throw NotPossibleException(UiMessage.TASK_REPEATS)
        if (chosen == null) return copy(repeat = null)
        val day = dates.due ?: dates.start ?: throw NotPossibleException(UiMessage.TASK_REPEAT_NEEDS_DATE)
        return copy(repeat = RepeatRule.textOf(chosen, hasTime = day.time != null, zone))
    }

    /** Only what was put and removed, as with the tags. */
    private fun TaskEdits.reminding(change: TaskChange.Reminders): TaskEdits {
        val zone = deviceZone()
        val gone = change.from - change.reminders.toSet()
        val left = reminders.filter { readReminder(it, zone) !in gone }
        val there = left.map { readReminder(it, zone) }.toSet()
        val new = (change.reminders - change.from.toSet()).filter { it !in there }.map { it.toTrigger(zone) }
        return copy(reminders = (left + new).distinct())
    }

    /** A day alone is when it begins. */
    private fun TaskDate.withTime() = copy(minuteOfDay = minuteOfDay ?: 0)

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

    override suspend fun setDone(taskId: Long, isDone: Boolean): Result<TaskUndo> = progress(taskId) { all, task ->
        if (isDone) all.completed(task) else all.goingOn(task, OPEN)
    }

    override suspend fun setStatus(taskId: Long, status: TaskStatus): Result<TaskUndo> = progress(taskId) { all, task ->
        when (status) {
            TaskStatus.COMPLETED -> all.completed(task)
            TaskStatus.CANCELLED -> all.cancelled(task)
            // One that was done has it all, and that is no longer so.
            TaskStatus.NEEDS_ACTION -> all.goingOn(task, OPEN.copy(percent = task.percent.takeIf { it < WHOLE } ?: 0))
            TaskStatus.IN_PROCESS ->
                all.goingOn(task, TaskEdits.Progress(status, task.percent.coerceIn(1, WHOLE - 1), null))
        }
    }

    override suspend fun setPercent(taskId: Long, percent: Int): Result<TaskUndo> = progress(taskId) { all, task ->
        when {
            percent >= WHOLE -> all.completed(task)
            percent <= 0 -> all.goingOn(task, OPEN)
            else -> all.goingOn(task, TaskEdits.Progress(TaskStatus.IN_PROCESS, percent, null))
        }
    }

    /** @param change gives back only the ones that change, of all the ones of the list. */
    private suspend fun progress(
        taskId: Long,
        change: (all: List<TaskEntity>, task: TaskEntity) -> List<TaskEntity>
    ): Result<TaskUndo> = suspendRunCatching {
        val list = changeableList(taskId)
        var before = emptyList<TaskEntity>()
        val after = tasksDao.changeSeveral(list.id) { all ->
            val task = all.first { it.id == taskId }
            task.throwIfReadOnly(list)
            val changed = change(all.filter { it.syncStatus != TaskSyncStatus.PENDING_DELETE }, task)
            val ids = changed.map { it.id }.toSet()
            before = all.filter { it.id in ids }
            changed
        }
        val hasNext = after.firstOrNull { it.id == taskId }?.takeIf { row ->
            !row.isClosed && row.repeat != null && before.first { it.id == taskId }.let { it.dates != row.dates }
        }
        TaskUndo.Progress(
            changes = after.map { row ->
                TaskUndo.Progress.Change(row.id, before.first { it.id == row.id }.state, row.state)
            },
            next = hasNext?.let { it.due ?: it.start }?.let(IcsDate::stored)?.inZone(deviceZone())
        )
    }

    private val TaskEntity.dates get() = start to due

    /** [task] and the open ones inside it, done. The ones that repeat, only for this time. */
    private fun List<TaskEntity>.completed(task: TaskEntity): List<TaskEntity> {
        val left = listOf(task).filter { it.status != TaskStatus.COMPLETED } + inside(task).filter { !it.isClosed }
        return left.mapNotNull {
            val done = it.edits.done(it.baseIcs, moment())
            // One inside that is not understood stays open: a series is never ended because of its parent.
            if (done == null && it.id == task.id) throw NotPossibleException(UiMessage.TASK_REPEATS)
            done?.let { edits -> it.with(edits).edited() }
        }
    }

    /** [task] and the open ones inside it, cancelled. How far each one had got is still so. */
    private fun List<TaskEntity>.cancelled(task: TaskEntity): List<TaskEntity> =
        (listOf(task) + inside(task).filter { !it.isClosed }).map {
            val progress = it.edits.progress.copy(status = TaskStatus.CANCELLED, completedAt = null)
            it.with(it.edits.copy(progress = progress)).edited()
        }

    /** [task] at [progress], and the closed ones it is inside of, open: one cannot be over while the other is not. */
    private fun List<TaskEntity>.goingOn(task: TaskEntity, progress: TaskEdits.Progress): List<TaskEntity> =
        listOf(task.with(task.edits.copy(progress = progress)).edited()) + opened(above(task))

    private fun opened(tasks: List<TaskEntity>): List<TaskEntity> =
        tasks.filter { it.isClosed }.map { it.with(it.edits.copy(progress = OPEN)).edited() }

    /** The ones [task] is inside of, from the nearest one. */
    private fun List<TaskEntity>.above(task: TaskEntity): List<TaskEntity> {
        val byUid = associateBy { it.uid }
        return generateSequence(task) { below -> below.parentUid?.let(byUid::get) }.take(MAX_DEPTH)
            .distinctBy { it.id }.drop(1).toList()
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
            moving.throwIfTheyCannotGo(from, to)
            moving.map { if (it.id == taskId) it.copy(listId = to.id, parentUid = null) else it.copy(listId = to.id) }
                .map { it.edited() }
        }
    }

    /** The server would hide the private ones from one of the two. */
    private fun List<TaskEntity>.throwIfTheyCannotGo(from: TaskListEntity, to: TaskListEntity) {
        if (any { it.access != TaskAccess.PUBLIC } && (from.ownerName != null || to.ownerName != null)) {
            throw NotPossibleException(UiMessage.TASK_PRIVATE_NOT_MOVED)
        }
    }

    override suspend fun nestTask(taskId: Long, parentId: Long?): Result<Unit> = suspendRunCatching {
        val from = changeableList(taskId)
        val to = if (parentId == null) from else changeableList(parentId)
        if (!to.canWrite) throw NotPossibleException(UiMessage.TASK_READ_ONLY)
        tasksDao.changeSeveralIn(setOf(from.id, to.id)) { all ->
            val task = all.first { it.id == taskId }
            val parent = parentId?.let { id -> all.first { it.id == id } }
            val here = all.filter { it.listId == from.id }
            val moving = listOf(task) + here.inside(task)
            moving.forEach { it.throwIfReadOnly(from) }
            if (parent != null && moving.any { it.id == parent.id }) {
                throw NotPossibleException(UiMessage.TASK_INSIDE_ITSELF)
            }
            if (to.id != from.id) moving.throwIfTheyCannotGo(from, to)
            val there = all.filter { it.listId == to.id }
            val open = if (parent == null || task.isClosed) emptyList() else opened(listOf(parent) + there.above(parent))
            open + moving.map { row ->
                val moved = row.copy(listId = to.id)
                if (row.id == taskId) moved.copy(parentUid = parent?.uid).edited() else moved.edited()
            }
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    override suspend fun duplicateTask(taskId: Long): Result<Long> = suspendRunCatching {
        val list = changeableList(taskId)
        val createdAt = moment().at
        tasksDao.insertFrom(list.id) { all ->
            val task = all.first { it.id == taskId }
            task.throwIfReadOnly(list)
            val family = listOf(task) + all.inside(task).filter { it.syncStatus != TaskSyncStatus.PENDING_DELETE }
            val uids = family.associate { it.uid to Uuid.random().toString() }
            family.map { row ->
                val parentUid = row.parentUid.let { uids[it] ?: it }
                row.with(row.edits.copy(uid = uids.getValue(row.uid), parentUid = parentUid))
                    .copy(id = 0, baseIcs = row.baseIcs?.let { createdAt(it, createdAt) })
                    .createdNow(createdAt).toCreateAgain()
            }
        }.first()
    }

    /** The same file as if it had been created then. */
    private fun createdAt(ics: String, at: IcsDate): String {
        val document = IcsDocument.parse(ics)
        // The days that were changed apart name the task they are of, and it is not this one.
        if (document.hasExceptions) throw NotPossibleException(UiMessage.TASK_REPEATS)
        return document.edit { setDate("CREATED", at) }.toString()
    }

    override suspend fun arrangeTasks(taskId: Long, taskIds: List<Long>): Result<Unit> = suspendRunCatching {
        val moved = taskIds.indexOf(taskId)
        val rows = taskIds.mapNotNull { tasksDao.getTask(it) }
        if (moved < 0 || rows.size != taskIds.size) throw NotPossibleException(UiMessage.TASK_NOT_ON_DEVICE)
        val lists = rows.map { it.listId }.distinct().mapNotNull { tasksDao.getList(it) }.associateBy { it.id }
        tasksDao.changeSeveralIn(lists.keys) { all ->
            val tasks = taskIds.mapNotNull { id -> all.firstOrNull { it.id == id } }
            tasks.firstOrNull { it.id == taskId }?.throwIfReadOnly(lists.getValue(rows[moved].listId))
            val orders = tasks.map { it.sortOrder ?: orderOf(it.createdAt) }
            val at = tasks.indexOfFirst { it.id == taskId }
            tasks.zip(orders.withMoved(at)).zip(orders)
                // The ones that cannot be written in stay where they are, and the rest does what it can around them.
                .filter { (new, old) -> new.second != old && lists.getValue(new.first.listId).allows(new.first) }
                .map { (new, _) -> new.first.with(new.first.edits.copy(order = new.second)).edited() }
        }
    }

    override suspend fun exportTask(taskId: Long): Result<String> = suspendRunCatching {
        val task = tasksDao.getTask(taskId) ?: throw NotPossibleException(UiMessage.TASK_NOT_ON_DEVICE)
        val base = task.baseIcs
        if (base != null && fieldsOf(base)?.edits?.saysTheSameAs(task.edits) == true) base else {
            writeTaskFile(base, task.edits, moment().at, task.created)
        }
    }

    override suspend fun deleteTask(taskId: Long): Result<TaskUndo> = suspendRunCatching {
        val list = changeableList(taskId)
        delete(list) { all ->
            val task = all.first { it.id == taskId }
            // The ones that were already going do not come back with these.
            val going = listOf(task) + all.inside(task).filter { it.syncStatus != TaskSyncStatus.PENDING_DELETE }
            going.onEach { it.throwIfReadOnly(list) }
        }
    }

    override suspend fun deleteClosed(listId: Long): Result<TaskUndo> = suspendRunCatching {
        val list = tasksDao.getList(listId) ?: throw NotPossibleException(UiMessage.TASK_NOT_ON_DEVICE)
        delete(list) { all ->
            val here = all.filter { it.syncStatus != TaskSyncStatus.PENDING_DELETE && it.readable }
            here.filter { it.isClosed }.flatMap { listOf(it) + here.inside(it) }.distinctBy { it.id }
                .filter { list.allows(it) }
        }
    }

    /** @param which the ones of the list that are to be deleted. */
    private suspend fun delete(
        list: TaskListEntity,
        which: (List<TaskEntity>) -> List<TaskEntity>
    ): TaskUndo.Deletion {
        val until = now() + TasksUploader.MAX_HOLD
        val deleted = tasksDao.changeSeveral(list.id) { all ->
            which(all).map { it.copy(syncStatus = TaskSyncStatus.PENDING_DELETE, heldUntil = until) }
        }
        return TaskUndo.Deletion(deleted.map { it.id })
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
        if (!list.allows(this)) throw NotPossibleException(UiMessage.TASK_READ_ONLY)
    }

    private fun TaskListEntity.allows(task: TaskEntity) =
        canWrite && (task.access == TaskAccess.PUBLIC || ownerName == null)

    private fun String.inOneLine() = fitForIcs().replace('\n', ' ').trim()

    private fun String.titleOrThrow(): String =
        inOneLine().ifEmpty { throw InvalidInputException(UiMessage.TASK_TITLE_EMPTY) }

    private fun List<String>.cleaned() =
        map { it.inOneLine() }.filter { it.isNotEmpty() }.distinct()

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
        const val WHOLE = 100
        val OPEN = TaskEdits.Progress(TaskStatus.NEEDS_ACTION, 0, null)
        val WITH_PROBLEMS = listOf(
            TaskSyncStatus.CONFLICT, TaskSyncStatus.GONE, TaskSyncStatus.LIST_GONE, TaskSyncStatus.NOT_ALLOWED,
            TaskSyncStatus.REFUSED
        )
    }
}
