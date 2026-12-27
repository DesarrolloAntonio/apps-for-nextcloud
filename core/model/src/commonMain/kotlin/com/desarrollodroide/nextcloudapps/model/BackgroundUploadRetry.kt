package com.desarrollodroide.nextcloudapps.model

/** How many background uploads are tried for the same changes until the app is opened again. */
const val MAX_BACKGROUND_UPLOADS = 5

/**
 * Whether a background upload has to ask the system for another one.
 *
 * It looks at what is [stillWaiting] and not at which modules failed: one that the server does not have installed fails
 * every time with nothing to upload. And it stops after [MAX_BACKGROUND_UPLOADS], because what the server refuses also
 * stays waiting, and nothing changes that until the user opens the app.
 *
 * @param stillWaiting how many changes are left, or a negative number if they could not be counted.
 * @param attemptsMade how many uploads there have been, counting the one that has just ended.
 */
fun needsAnotherBackgroundUpload(stillWaiting: Int, attemptsMade: Int): Boolean =
    stillWaiting != 0 && attemptsMade < MAX_BACKGROUND_UPLOADS
