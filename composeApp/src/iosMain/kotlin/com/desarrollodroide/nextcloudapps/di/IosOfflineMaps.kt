package com.desarrollodroide.nextcloudapps.di

import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.OfflineMaps
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.MapArea
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** The maps that are kept on the device, which only Swift can download: the map library is a Swift package. */
interface OfflineMapsBridge {

    /**
     * Downloads [areas] as [id], in place of what [id] had. [onDone] gets the bytes, or what went wrong. Returns how to
     * stop it.
     */
    fun download(
        id: String,
        areas: List<MapArea>,
        onProgress: (Float) -> Unit,
        onDone: (Long, String?) -> Unit
    ): () -> Unit

    /** A null [id] is all of them. */
    fun delete(id: String?, onDone: () -> Unit)
}

/** Everything goes from the main thread, which is where the library speaks from. */
internal class IosOfflineMaps(private val bridge: OfflineMapsBridge) : OfflineMaps {

    override suspend fun download(id: String, areas: List<MapArea>, onProgress: (Float) -> Unit): Long =
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { continuation ->
                val stop = bridge.download(id, areas, onProgress) { bytes, error ->
                    if (!continuation.isActive) return@download
                    if (error == null) continuation.resume(bytes)
                    else continuation.resumeWithException(IllegalStateException(error))
                }
                continuation.invokeOnCancellation { stop() }
            }
        }

    override suspend fun delete(id: String) = remove(id)

    override suspend fun deleteAll() = remove(null)

    private suspend fun remove(id: String?) = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { continuation -> bridge.delete(id) { continuation.resume(Unit) } }
    }
}
