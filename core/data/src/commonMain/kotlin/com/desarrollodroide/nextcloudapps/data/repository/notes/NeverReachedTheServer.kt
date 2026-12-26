package com.desarrollodroide.nextcloudapps.data.repository.notes

import com.desarrollodroide.nextcloudapps.network.api.NetworkError
import com.desarrollodroide.nextcloudapps.network.api.NetworkErrorClassifier

/**
 * The request did not even go out, so a note that was being created CANNOT be on the server: one there with the same
 * title is somebody else's. With a failure after it went out —a response timeout, a 5xx, a connection that breaks— it
 * may have arrived. When in doubt it may: looking for it costs one request, and creating it again leaves two.
 */
internal fun Exception.neverReachedTheServer(): Boolean {
    val text = message.orEmpty()
    if (MAY_HAVE_GONE_OUT.any { text.contains(it, ignoreCase = true) }) return false
    return when (NetworkErrorClassifier.classify(this)) {
        is NetworkError.UnknownHost, is NetworkError.ConnectionTimeout -> true
        // Reading and writing on a secure connection that breaks is an SSL error too.
        is NetworkError.TlsFailure -> HANDSHAKE.containsMatchIn(this::class.simpleName + " " + text)
        else -> false
    }
}

/** The iOS ones are "connection lost" and "not connected", which it also gives to a request that was halfway. */
private val MAY_HAVE_GONE_OUT = listOf("Connection reset", "Code=-1005", "Code=-1009")

private val HANDSHAKE = Regex("Handshake|Certificate|CertPath|PeerUnverified|Code=-120\\d", RegexOption.IGNORE_CASE)
