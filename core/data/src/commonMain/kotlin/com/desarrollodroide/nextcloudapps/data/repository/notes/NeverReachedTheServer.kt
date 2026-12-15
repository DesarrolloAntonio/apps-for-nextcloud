package com.desarrollodroide.nextcloudapps.data.repository.notes

import com.desarrollodroide.nextcloudapps.network.api.NetworkError
import com.desarrollodroide.nextcloudapps.network.api.NetworkErrorClassifier

/**
 * The request did not even go out, so a note that was being created CANNOT be on the server: one there with the same
 * title is somebody else's. With a failure after it went out —a response timeout, a 5xx— it may have arrived.
 */
internal fun Exception.neverReachedTheServer(): Boolean = when (NetworkErrorClassifier.classify(this)) {
    is NetworkError.UnknownHost,
    is NetworkError.ConnectionTimeout,
    is NetworkError.TlsFailure -> true
    is NetworkError.Unknown -> message.orEmpty().contains("connect", ignoreCase = true) ||
        this::class.simpleName.orEmpty().contains("Connect")
    else -> false
}
