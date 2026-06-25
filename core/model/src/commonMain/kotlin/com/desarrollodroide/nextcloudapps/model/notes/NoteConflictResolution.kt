package com.desarrollodroide.nextcloudapps.model.notes

/**
 * How the user chooses to resolve a deferred 412 conflict on a note (plan §5).
 *
 * - [KEEP_LOCAL]  — overwrite the server with the local edit (using the server's current ETag).
 * - [KEEP_REMOTE] — discard the local edit and adopt the server's version.
 * - [KEEP_BOTH]   — create a new "(conflict)" note with the local content; the original takes
 *   the remote version. Safest default: never loses data.
 */
enum class NoteConflictResolution {
    KEEP_LOCAL,
    KEEP_REMOTE,
    KEEP_BOTH
}
