package com.desarrollodroide.nextcloudapps.data.database.mappers

import com.desarrollodroide.nextcloudapps.data.database.converters.TaskSyncStatus
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskListEntity
import com.desarrollodroide.nextcloudapps.data.tasks.IcsDate
import com.desarrollodroide.nextcloudapps.data.tasks.TaskEdits
import com.desarrollodroide.nextcloudapps.data.tasks.TaskFields
import com.desarrollodroide.nextcloudapps.data.tasks.TaskFile
import com.desarrollodroide.nextcloudapps.data.tasks.course
import com.desarrollodroide.nextcloudapps.data.tasks.edits
import com.desarrollodroide.nextcloudapps.data.tasks.mergeTask
import com.desarrollodroide.nextcloudapps.data.tasks.readReminder
import com.desarrollodroide.nextcloudapps.data.tasks.readRepeat
import com.desarrollodroide.nextcloudapps.data.tasks.readTaskFile
import com.desarrollodroide.nextcloudapps.model.tasks.Task
import com.desarrollodroide.nextcloudapps.model.tasks.TaskList
import com.desarrollodroide.nextcloudapps.model.tasks.TaskProblem
import com.desarrollodroide.nextcloudapps.model.tasks.TaskSync
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTask
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTaskList
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlin.time.ExperimentalTime

internal fun RemoteTaskList.toEntity(accountId: String) = TaskListEntity(
    accountId = accountId,
    path = path,
    name = name,
    color = color,
    sortOrder = order,
    canWrite = canWrite,
    ownerName = ownerName
)

internal fun TaskListEntity.toDomain() = TaskList(
    id = id,
    name = name,
    color = color,
    order = sortOrder,
    canWrite = canWrite,
    ownerName = ownerName
)

/** @return null if the file is not about a task. */
internal fun RemoteTask.toEntity(accountId: String, listId: Long): TaskEntity? {
    if (readTaskFile(ics) == TaskFile.NotATask) return null
    return TaskEntity(
        accountId = accountId,
        listId = listId,
        path = path,
        serverListId = listId,
        etag = etag,
        baseIcs = ics
    ).withFile(ics)
}

/** With what [ics] says in the columns. */
internal fun TaskEntity.withFile(ics: String): TaskEntity {
    val fields = fieldsOf(ics) ?: return copy(readable = false)
    return with(fields.edits).copy(
        readable = true,
        createdAt = fields.createdAt?.toStored(),
        modifiedAt = fields.modifiedAt?.toStored()
    )
}

internal fun fieldsOf(ics: String): TaskFields? = (readTaskFile(ics) as? TaskFile.Readable)?.fields

internal val TaskEntity.edits: TaskEdits
    get() = TaskEdits(
        uid = uid,
        title = title,
        notes = notes,
        dates = TaskEdits.Dates(start.toIcsDate(), due.toIcsDate()),
        priority = priority,
        progress = TaskEdits.Progress(status, percent, completedAt.toIcsDate()),
        tags = tags,
        parentUid = parentUid,
        repeat = repeat,
        reminders = reminders,
        location = location,
        url = url,
        access = access,
        pinned = pinned,
        hidesSubtasks = hidesSubtasks,
        hidesClosedSubtasks = hidesClosedSubtasks,
        order = sortOrder
    )

internal fun TaskEntity.with(edits: TaskEdits): TaskEntity = copy(
    uid = edits.uid,
    title = edits.title,
    notes = edits.notes,
    start = edits.dates.start?.toStored(),
    due = edits.dates.due?.toStored(),
    priority = edits.priority,
    status = edits.progress.status,
    percent = edits.progress.percent,
    completedAt = edits.progress.completedAt?.toStored(),
    tags = edits.tags,
    parentUid = edits.parentUid,
    repeat = edits.repeat,
    reminders = edits.reminders,
    location = edits.location,
    url = edits.url,
    access = edits.access,
    pinned = edits.pinned,
    hidesSubtasks = edits.hidesSubtasks,
    hidesClosedSubtasks = edits.hidesClosedSubtasks,
    sortOrder = edits.order
)

internal fun TaskEntity.toDomain(device: TimeZone) = Task(
    id = id,
    listId = listId,
    uid = uid,
    title = title,
    notes = notes,
    start = start.inZone(device),
    due = due.inZone(device),
    priority = priority,
    status = status,
    percent = percent,
    completedAt = completedAt.inZone(device),
    tags = tags,
    parentUid = parentUid,
    pinned = pinned,
    repeat = repeat?.let { readRepeat(it, device) },
    reminders = reminders.mapNotNull { readReminder(it, device) },
    location = location,
    url = url,
    access = access,
    createdAt = createdAt.inZone(device),
    modifiedAt = modifiedAt.inZone(device),
    hidesSubtasks = hidesSubtasks,
    hidesClosedSubtasks = hidesClosedSubtasks,
    order = sortOrder ?: orderOf(createdAt),
    sync = when {
        syncStatus == TaskSyncStatus.SYNCED -> TaskSync.SAVED
        syncStatus.problem != null -> TaskSync.NEEDS_YOU
        else -> TaskSync.WAITING
    }
)

/** @return null if there is nothing to ask about it. */
internal fun TaskEntity.toProblem(listName: String?, device: TimeZone): TaskProblem? {
    val kind = syncStatus.problem ?: return null
    val server = remoteIcs?.takeIf { kind == TaskProblem.Kind.CHANGED_ON_BOTH_SIDES }?.let(::fieldsOf)
    val merge = server?.edits?.let { theirs ->
        // Only for what is disputed: how far it has got is not asked about.
        mergeTask(baseIcs?.let(::fieldsOf)?.edits ?: theirs, mine = edits, theirs = theirs, course = theirs.course)
    }
    return TaskProblem(
        task = toDomain(device),
        kind = kind,
        listName = listName,
        serverTitle = server?.title?.takeIf { merge?.asksTitle == true },
        serverNotes = server?.notes?.takeIf { merge?.asksNotes == true },
        serverChangedAt = server?.modifiedAt?.inZone(device)
    )
}

private val TaskSyncStatus.problem: TaskProblem.Kind?
    get() = when (this) {
        TaskSyncStatus.CONFLICT -> TaskProblem.Kind.CHANGED_ON_BOTH_SIDES
        TaskSyncStatus.GONE -> TaskProblem.Kind.DELETED_ELSEWHERE
        TaskSyncStatus.LIST_GONE -> TaskProblem.Kind.LIST_GONE
        TaskSyncStatus.NOT_ALLOWED -> TaskProblem.Kind.NOT_ALLOWED
        TaskSyncStatus.REFUSED -> TaskProblem.Kind.REFUSED
        TaskSyncStatus.SYNCED, TaskSyncStatus.PENDING, TaskSyncStatus.PENDING_DELETE, TaskSyncStatus.MISSING -> null
    }

/** Until somebody puts it in a place, a task goes in the order it was created: in seconds since 2001, as on the web. */
@OptIn(ExperimentalTime::class)
internal fun orderOf(createdAt: String?): Long {
    val created = createdAt.toIcsDate() ?: return 0
    val time = created.time ?: LocalTime(0, 0)
    return created.day.atTime(time).toInstant(TimeZone.UTC).epochSeconds - ORDER_BEGINS
}

/** The first of January of 2001. */
private const val ORDER_BEGINS = 978_307_200L

/** When it was created, on the server or here. */
internal val TaskEntity.created: IcsDate? get() = createdAt.toIcsDate()

/** Written here for the first time [at] that moment. It is known before the server says it: tasks are ordered by it. */
internal fun TaskEntity.createdNow(at: IcsDate) = copy(createdAt = at.toStored(), modifiedAt = at.toStored())

private fun String?.toIcsDate() = this?.let(IcsDate::stored)

private fun String?.inZone(device: TimeZone) = toIcsDate()?.inZone(device)
