package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.model.HttpException

/**
 * The server will never accept this **delete**.
 *
 * Deck answers the same 403 to what no longer exists and to what this account cannot delete, and trying again
 * changes neither. So it leaves the queue, it is removed here and the server is asked again without its ETag: if
 * it still exists, it comes back.
 */
internal fun Throwable.isDeleteRefused(): Boolean =
    this is HttpException && (statusCode == 403 || statusCode == 404)
