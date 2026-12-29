package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.database.converters.TaskSyncStatus
import com.desarrollodroide.nextcloudapps.data.database.entities.TaskEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.edits
import com.desarrollodroide.nextcloudapps.data.database.mappers.fieldsOf
import com.desarrollodroide.nextcloudapps.data.database.mappers.with
import com.desarrollodroide.nextcloudapps.data.database.mappers.withFile
import com.desarrollodroide.nextcloudapps.data.tasks.IcsDate
import com.desarrollodroide.nextcloudapps.data.tasks.IcsDocument
import com.desarrollodroide.nextcloudapps.data.tasks.IcsFormatException
import com.desarrollodroide.nextcloudapps.data.tasks.Moment
import com.desarrollodroide.nextcloudapps.data.tasks.TaskEdits
import com.desarrollodroide.nextcloudapps.data.tasks.edits
import com.desarrollodroide.nextcloudapps.data.tasks.isOnlyDoneIn
import com.desarrollodroide.nextcloudapps.data.tasks.isRepeatChosenIn
import com.desarrollodroide.nextcloudapps.data.tasks.joinNotes
import com.desarrollodroide.nextcloudapps.data.tasks.mergeCourse
import com.desarrollodroide.nextcloudapps.data.tasks.mergeTask
import com.desarrollodroide.nextcloudapps.data.tasks.writeTaskFile
import com.desarrollodroide.nextcloudapps.network.api.tasks.RemoteTask
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

// What becomes of the row of a task with each thing that may happen to it. They only work it out: they are applied
// inside a transaction, on the row as it is at that moment, because the user may be writing while something is on its
// way.

/**
 * Whether the server has yet to hear something of it. It is not written down: it is what tells the row from the last
 * file of the server. While the answer to a request is not known, neither is this.
 */
private val TaskEntity.isAhead: Boolean
    get() = path == null || sentPath != null || serverListId != listId ||
        baseIcs?.let(::fieldsOf)?.edits?.let(edits::saysTheSameAs) != true

/** With the state that corresponds to what is in it. If nothing is left to upload, it is as the server has it. */
internal fun TaskEntity.settled(): TaskEntity {
    val ics = remoteIcs ?: baseIcs
    if (isAhead || ics == null) return copy(syncStatus = TaskSyncStatus.PENDING)
    return asOnServer(ics, if (remoteIcs != null) remoteEtag else etag)
}

private fun TaskEntity.asOnServer(ics: String, version: String?) = withFile(ics).copy(
    listId = serverListId ?: listId,
    baseIcs = ics,
    etag = version,
    sentIcs = null,
    sentPath = null,
    remoteIcs = null,
    remoteEtag = null,
    heldUntil = 0,
    syncStatus = TaskSyncStatus.SYNCED
)

/** After the user has changed it. */
internal fun TaskEntity.edited(): TaskEntity = when (syncStatus) {
    // There is a question about it, and writing more does not answer it. One being deleted stays so.
    TaskSyncStatus.GONE, TaskSyncStatus.LIST_GONE, TaskSyncStatus.MISSING, TaskSyncStatus.PENDING_DELETE -> this
    TaskSyncStatus.CONFLICT -> settled().let { if (it.syncStatus == TaskSyncStatus.SYNCED) it else this }
    else -> settled()
}

/** The server has [task], and it is this one. */
internal fun TaskEntity.arrived(task: RemoteTask, serverListId: Long): TaskEntity {
    if (syncStatus == TaskSyncStatus.SYNCED) {
        return copy(path = task.path, serverListId = serverListId, listId = serverListId)
            .asOnServer(task.ics, task.etag)
    }
    // Something was sent to that path. What is there now may come from it, although somebody has gone on since.
    val isAnswer = sentPath == task.path
    val hasLanded = isAnswer && (path != task.path || hasWhatWasSent(baseIcs, sentIcs, task.ics))
    val row = if (!isAnswer) this else copy(
        path = task.path,
        serverListId = serverListId,
        baseIcs = if (hasLanded) sentIcs else baseIcs,
        sentIcs = null,
        sentPath = null
    )
    val isKnown = saysTheSame(task.ics, row.baseIcs) || isAnswer && saysTheSame(task.ics, sentIcs)
    val next = if (isKnown) {
        row.copy(baseIcs = task.ics, etag = task.etag, remoteIcs = null, remoteEtag = null)
    } else {
        row.copy(remoteIcs = task.ics, remoteEtag = task.etag)
    }
    return when {
        syncStatus == TaskSyncStatus.PENDING_DELETE -> next
        isKnown -> next.settled()
        // It is merged when its turn to upload comes.
        else -> next.copy(syncStatus = TaskSyncStatus.PENDING)
    }
}

/** Whether [there] has everything that made [sent] another thing than [before]. */
private fun hasWhatWasSent(before: String?, sent: String?, there: String): Boolean {
    val old = before?.let(::fieldsOf)?.edits ?: return false
    val new = sent?.let(::fieldsOf)?.edits ?: return false
    val now = fieldsOf(there)?.edits ?: return false
    return TaskEdits.PARTS.all { it(new) == it(old) || it(now) == it(new) }
}

/** One that was going to be deleted, and is not: the server has it as [task]. */
internal fun TaskEntity.keptWith(task: RemoteTask, serverListId: Long): TaskEntity =
    copy(syncStatus = TaskSyncStatus.PENDING, heldUntil = 0).arrived(task, serverListId)

/** The last version of the server, without what was written here. Null if the server never had it. */
internal fun TaskEntity.withoutChanges(): TaskEntity? {
    val ics = remoteIcs ?: baseIcs
    if (path == null || ics == null) return null
    return asOnServer(ics, if (remoteIcs != null) remoteEtag else etag)
}

/** To be created as if the server had never had it, with everything it had. */
internal fun TaskEntity.toCreateAgain(): TaskEntity = copy(
    path = null,
    serverListId = null,
    etag = null,
    sentIcs = null,
    sentPath = null,
    remoteIcs = null,
    remoteEtag = null,
    heldUntil = 0
).settled()

/** What the user prefers of the title and the notes when both sides changed them. */
internal enum class Preferred { MINE, SERVERS, BOTH }

/**
 * Puts the version of the server that was waiting under what was written here.
 *
 * @param moment for a task that was done here: see [mergeCourse].
 */
internal fun TaskEntity.merged(moment: Moment, preferred: Preferred? = null): TaskEntity {
    val ics = remoteIcs ?: return settled()
    val server = fieldsOf(ics) ?: return copy(syncStatus = TaskSyncStatus.REFUSED)
    val before = (baseIcs?.let(::fieldsOf) ?: server).edits
    val done = Moment(edits.progress.completedAt ?: moment.at, moment.device)
    val course = mergeCourse(before, edits, server.edits, baseIcs, ics, done)
    val merge = mergeTask(before, mine = edits, theirs = server.edits, course)
    if (merge.asks && preferred == null) return copy(syncStatus = TaskSyncStatus.CONFLICT)
    if (merge.asksTitle && merge.asksNotes && preferred == Preferred.BOTH) {
        // There are not two titles to keep: about that one it is asked again.
        return copy(notes = joinNotes(mine = notes, server = server.notes))
            .writtenOn { it.copy(notes = server.notes) }.merged(moment)
    }
    val decided = merge.edits.copy(
        title = if (merge.asksTitle && preferred == Preferred.SERVERS) server.title else merge.edits.title,
        notes = when {
            !merge.asksNotes || preferred == Preferred.MINE -> merge.edits.notes
            preferred == Preferred.BOTH -> joinNotes(mine = merge.edits.notes, server = server.notes)
            else -> server.notes
        }
    )
    return withFile(ics).with(decided)
        .copy(baseIcs = ics, etag = remoteEtag, remoteIcs = null, remoteEtag = null).settled()
}

/**
 * As if the last version of the server had said something else, to compare with it what is written here.
 *
 * @param change what it said instead.
 */
private fun TaskEntity.writtenOn(change: (TaskEdits) -> TaskEdits): TaskEntity {
    val ics = baseIcs ?: return this
    val fields = fieldsOf(ics) ?: return this
    val then = fields.modifiedAt ?: fields.createdAt ?: IcsDate(LocalDate(1970, 1, 1), LocalTime(0, 0), IcsDate.UTC)
    return copy(baseIcs = writeTaskFile(ics, change(fields.edits), then))
}

/**
 * With [text] in one of its fields, written by the user on [from], which is not what the row says any more.
 *
 * @param read which field it is, and [put] how it is filled.
 * @param both what to leave when it cannot be asked.
 */
internal fun TaskEntity.writtenOver(
    from: String,
    text: String,
    read: (TaskEdits) -> String,
    put: (TaskEdits, String) -> TaskEdits,
    both: (mine: String, theirs: String) -> String,
    moment: Moment
): TaskEntity {
    val theirs = read(edits)
    val ics = baseIcs
    return when {
        // It was written here too, and this is later.
        ics == null || fieldsOf(ics)?.edits?.let(read) != theirs -> with(put(edits, text)).edited()
        // The version that came meanwhile is the one of the server, and the one that was being read what both had.
        remoteIcs == null && sentPath == null && path != null -> with(put(edits, text)).writtenOn { put(it, from) }
            .copy(remoteIcs = ics, remoteEtag = etag, syncStatus = TaskSyncStatus.PENDING).merged(moment)
        // Something is on its way, and it is not known yet what the server will have.
        else -> with(put(edits, both(text, theirs))).edited()
    }
}

/** With what was written in [other], which is this same task where it was before. What was written later prevails. */
internal fun TaskEntity.withWritingOf(other: TaskEntity): TaskEntity {
    val before = other.baseIcs?.let(::fieldsOf) ?: return this
    val course = mergeCourse(before.edits, other.edits, edits, other.baseIcs, baseIcs, Moment.now())
    val merge = mergeTask(before.edits, mine = other.edits, theirs = edits, course)
    return with(
        merge.edits.copy(
            title = if (merge.asksTitle) title else merge.edits.title,
            notes = if (merge.asksNotes) joinNotes(notes, other.notes) else merge.edits.notes
        )
    ).edited()
}

/**
 * Whether there is something here the user would miss, and not only that it was done or moved. In a task that repeats,
 * being done is a change of date.
 */
internal val TaskEntity.hasWriting: Boolean
    get() {
        val base = baseIcs?.let(::fieldsOf)?.edits ?: return true
        val mine = edits
        return mine.title != base.title || mine.notes != base.notes || mine.tags.toSet() != base.tags.toSet() ||
            mine.dates != base.dates && !base.isOnlyDoneIn(mine, baseIcs) || mine.priority != base.priority ||
            mine.location != base.location || mine.url != base.url || mine.access != base.access ||
            mine.reminders.toSet() != base.reminders.toSet() || base.isRepeatChosenIn(mine)
    }

internal fun saysTheSame(ics: String?, other: String?): Boolean {
    if (ics == null || other == null || ics == other) return ics == other
    return try {
        IcsDocument.parse(ics).saysTheSameAs(IcsDocument.parse(other))
    } catch (_: IcsFormatException) {
        false
    }
}
