package com.desarrollodroide.nextcloudapps.data.repository.notes

import com.desarrollodroide.nextcloudapps.data.database.entities.NoteEntity
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.notes.NoteTitle
import com.desarrollodroide.nextcloudapps.model.notes.NotesSyncStatus
import com.desarrollodroide.nextcloudapps.network.model.response.notes.NoteDTO

/**
 * The note, unless the server could not read its file (somebody is writing it, for example). Then it answers 200 with
 * the error as the text of the note and says that it is read-only, and neither is true.
 */
internal fun NoteDTO.orUnreadable(): NoteDTO =
    if (error) throw HttpException(423, "Note $id cannot be read right now: $errorType") else this

/** It has no real id, but its POST went out: the server may have it, if what got lost was the answer. */
internal fun NoteEntity.mayBeOnServer() = id < 0 && postAttempted

/**
 * Whether [remote] is what our POST created. It is recognised by the text, which the server keeps as it is, and by the
 * title that it gives to ours, unless it is not known whether that is the one that went out. With no text, the title
 * and the category are all there is.
 */
internal fun NoteEntity.wentOutAs(remote: NoteEntity): Boolean {
    if (remote.content != textSent) return false
    if (textSent.isBlank()) {
        return hasTitleOf(remote) && (changedSinceSent(NoteFields.CATEGORY) || isInCategoryOf(remote))
    }
    val titleIsTheSent = pendingFields != null && !changedSinceSent(NoteFields.TITLE)
    return !titleIsTheSent || hasTitleOf(remote)
}

/**
 * Whether [remote] is ours beyond doubt, because it is going to be deleted: ours may never have arrived, and the user
 * may have written the same one somewhere else. If in doubt it stays, and comes back to the list.
 */
internal fun NoteEntity.surelyWentOutAs(remote: NoteEntity): Boolean {
    val name = NoteTitle.asFileName(title)
    if (name.isEmpty() || changedSinceSent(NoteFields.TITLE) || !wentOutAs(remote)) return false
    return remote.title == name || textSent.isNotBlank() && hasTitleOf(remote)
}

private val NoteEntity.textSent: String get() = sentContent ?: content

/** Whether a new note has now another [field] than the one that went out in its POST. */
internal fun NoteEntity.changedSinceSent(field: String): Boolean = field in NoteFields.parse(pendingFields).orEmpty()

/**
 * The text that the server had when the edit that is waiting started, or `null` if it is not known. It goes with
 * [NoteEntity.baseEtag]: with another ETag, it is what is left of a conflict that nobody has answered.
 */
internal val NoteEntity.serverContent: String?
    get() = conflictRemoteContent.takeIf { syncStatus == NotesSyncStatus.CONFLICT || conflictRemoteEtag == baseEtag }

/** The same edit, on top of what the server has now. */
internal fun NoteEntity.startingFrom(content: String, etag: String): NoteEntity = copy(
    syncStatus = NotesSyncStatus.PENDING_UPDATE,
    etag = etag,
    baseEtag = etag,
    sentContent = null,
    conflictRemoteContent = content,
    conflictRemoteEtag = etag
)

/** The same note, to be created on the server. */
internal fun NoteEntity.asNewNote(newId: Int): NoteEntity = copy(
    id = newId,
    readonly = false,
    etag = "",
    baseEtag = "",
    syncStatus = NotesSyncStatus.PENDING_CREATE,
    postAttempted = false,
    sentContent = null,
    pendingFields = null,
    conflictRemoteContent = null,
    conflictRemoteEtag = null
)

/** Whether [remote] can have been created with this title. */
internal fun NoteEntity.hasTitleOf(remote: NoteEntity): Boolean = NoteTitle.comesFrom(remote.title, written = title)

internal fun NoteEntity.isInCategoryOf(remote: NoteEntity): Boolean = remote.category == NoteTitle.asFolder(category)
