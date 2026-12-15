package com.desarrollodroide.nextcloudapps.model.notes

/**
 * A note parked in a deferred 412 conflict, **with both versions**.
 *
 * The conflict tray offers "keep mine / the server's / both", and two of those three write to the
 * server: it is the only action in the app that can destroy the user's text, so both texts are shown.
 *
 * It is a type of its own because the remote content lives in the Room row (`conflictRemoteContent`) and
 * only matters here. Adding it to [Note] would also break the `doCopy(...)` calls in Swift, since Kotlin
 * default values do not cross to Obj-C.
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
