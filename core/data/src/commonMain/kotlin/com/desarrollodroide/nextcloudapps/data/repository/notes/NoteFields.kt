package com.desarrollodroide.nextcloudapps.data.repository.notes

import com.desarrollodroide.nextcloudapps.data.database.entities.NoteEntity
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NotesSyncStatus
import com.desarrollodroide.nextcloudapps.network.api.notes.NotesApi
import com.desarrollodroide.nextcloudapps.network.model.response.notes.NoteDTO

/**
 * The fields of a note that the user has changed and that have not been uploaded yet.
 *
 * They are needed to read a **412** correctly. The server changes the note's `etag` on any
 * change —also marking it as favorite from the web—, so a 412 does not say which field collided.
 * Before, only the content was compared: if it matched, "the server already has ours", and the row
 * was counted as uploaded. Changing the category offline while someone else marked the note as
 * favorite ended like that: the category was never sent and the next refresh brought back the old
 * one, with no warning (measured).
 */
internal object NoteFields {
    const val TITLE = "title"
    const val CONTENT = "content"
    const val CATEGORY = "category"
    const val FAVORITE = "favorite"

    /** `null` = a row queued by an earlier version, which did not record them. */
    fun parse(stored: String?): Set<String>? =
        stored?.split(",")?.filter { it.isNotBlank() }?.toSet()

    /**
     * What this edit really changes with respect to the row, added to what was already pending.
     *
     * `null` if the row was already pending from an earlier version: it is not known what was
     * touched, so it keeps being uploaded in full until it is uploaded.
     */
    fun touched(
        existing: NoteEntity,
        title: String?,
        content: String?,
        category: String?,
        favorite: Boolean?
    ): Set<String>? {
        val previous = parse(existing.pendingFields)
        if (previous == null && existing.syncStatus in PENDING_FROM_EARLIER_VERSIONS) return null
        return buildSet {
            if (title != null && title != existing.title) add(TITLE)
            if (content != null && content != existing.content) add(CONTENT)
            if (category != null && category != existing.category) add(CATEGORY)
            if (favorite != null && favorite != existing.favorite) add(FAVORITE)
        } + previous.orEmpty()
    }

    private val PENDING_FROM_EARLIER_VERSIONS = setOf(NotesSyncStatus.PENDING_UPDATE, NotesSyncStatus.CONFLICT)
}

/** What to do with an edit the server answered with 412. */
internal sealed interface PreconditionOutcome {
    /** The server already has what we sent: it was our own write. */
    data class AlreadyApplied(val remote: Note) : PreconditionOutcome

    /** Someone else changed fields that are not ours: ours are resent on top of their `etag`. */
    data class Resend(val remote: Note) : PreconditionOutcome

    data class ReadOnly(val remote: Note) : PreconditionOutcome

    /** The content really collided: the user decides. */
    data class Conflict(val remote: Note) : PreconditionOutcome

    /**
     * The server version could not be read (the network dropped right after the 412). There is
     * nothing to compare: parking it as a conflict showed a conflict against an EMPTY side. It stays
     * pending and the next attempt decides with data.
     */
    data object RemoteUnavailable : PreconditionOutcome
}

/**
 * Only the **content** can be a conflict: it is the only thing two people write at the same time
 * that cannot be merged. If another field collides, ours is resent and the other person's stays.
 *
 * A row with no recorded fields ([touched] `null`) is judged as before: by its content.
 */
internal fun resolve412(local: NoteEntity, remote: Note?, touched: Set<String>?): PreconditionOutcome {
    if (remote == null) return PreconditionOutcome.RemoteUnavailable
    val fields = touched ?: setOf(NoteFields.CONTENT)
    fun same(field: String) = when (field) {
        NoteFields.TITLE -> remote.title == local.title
        NoteFields.CONTENT -> remote.content == local.content
        NoteFields.CATEGORY -> remote.category == local.category
        NoteFields.FAVORITE -> remote.favorite == local.favorite
        else -> true
    }
    return when {
        fields.all(::same) -> PreconditionOutcome.AlreadyApplied(remote)
        remote.readonly -> PreconditionOutcome.ReadOnly(remote)
        NoteFields.CONTENT in fields && !same(NoteFields.CONTENT) -> PreconditionOutcome.Conflict(remote)
        else -> PreconditionOutcome.Resend(remote)
    }
}

/** The PUT with only the touched fields (all of them, if the row did not record them). */
internal suspend fun NotesApi.updateTouchedFields(local: NoteEntity, touched: Set<String>?, ifMatch: String?): NoteDTO {
    fun included(field: String) = touched == null || field in touched
    return updateNote(
        id = local.id,
        title = local.title.takeIf { included(NoteFields.TITLE) },
        content = local.content.takeIf { included(NoteFields.CONTENT) },
        category = local.category.takeIf { included(NoteFields.CATEGORY) },
        favorite = local.favorite.takeIf { included(NoteFields.FAVORITE) },
        ifMatch = ifMatch
    )
}
