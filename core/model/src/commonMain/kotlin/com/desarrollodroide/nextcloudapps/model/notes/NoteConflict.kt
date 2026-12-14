package com.desarrollodroide.nextcloudapps.model.notes

/**
 * A note parked in a deferred 412 conflict, **with both versions**.
 *
 * The conflict tray offers "keep mine / the server's / both", and two of those three write to the
 * server: it is the only action in the app that can destroy the user's text. It used to show only
 * **the note title**, so the choice was made blind.
 *
 * That is why this type exists instead of reusing [Note]: the remote content lives in the Room row
 * (`conflictRemoteContent`) and not in the domain model, and putting it in [Note] would have added
 * a field to a `data class` that Swift builds. Kotlin default values do not cross to Obj-C, so the
 * iOS `doCopy(...)` calls would break while Android compiles fine, silently.
 */
data class NoteConflict(
    /** The note as it is on the device: the **local** version, the one the user wrote. */
    val note: Note,
    /** The body the **server** has, saved when the 412 was detected. */
    val remoteContent: String
) {
    val id: Int get() = note.id
    val title: String get() = note.title
    val localContent: String get() = note.content
}
