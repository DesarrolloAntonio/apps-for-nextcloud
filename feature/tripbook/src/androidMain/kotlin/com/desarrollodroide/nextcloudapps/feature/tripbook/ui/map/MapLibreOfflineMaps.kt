package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map

import android.content.Context
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.OfflineMaps
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.MapArea
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs

/**
 * The maps that MapLibre keeps for when there is no connection. They are in its own database, and the map uses them on
 * its own: what is asked for and is there is not asked for again.
 *
 * The library only speaks from the main thread.
 */
class MapLibreOfflineMaps(private val context: Context) : OfflineMaps {

    private val logger = Logger.withTag("OfflineMaps")

    private val manager: OfflineManager by lazy {
        MapLibre.getInstance(context)
        OfflineManager.getInstance(context)
    }

    override suspend fun download(id: String, areas: List<MapArea>, onProgress: (Float) -> Unit): Long =
        withContext(Dispatchers.Main) {
            // What an earlier attempt left halfway goes on from there.
            val before = regions(id).toMutableList()
            // The theme can change once there is no connection.
            val styles = listOf(LIGHT_STYLE, DARK_STYLE)
            val kept = styles.mapIndexed { row, style ->
                areas.mapIndexed { column, area ->
                    val index = row * areas.size + column
                    val region = before.firstOrNull { it.isOf(style, area) }?.also { before -= it } ?: create(id, style, area)
                    keep(region) { part -> onProgress((index + part) / (styles.size * areas.size)) }
                }
            }
            // After the new ones are here: what both have is not downloaded twice.
            before.forEach { it.remove() }
            // Each part tells all it uses, also what others have brought already: the tiles are the same in the two
            // styles, and the letters and icons the same in all the areas of one.
            kept.first().sumOf { it.completedTileSize } +
                kept.sumOf { areas -> areas.maxOfOrNull { it.completedResourceSize - it.completedTileSize } ?: 0 }
        }

    override suspend fun delete(id: String) = withContext(Dispatchers.Main) { regions(id).forEach { it.remove() } }

    override suspend fun deleteAll() = withContext(Dispatchers.Main) { regions(null).forEach { it.remove() } }

    /** Whoever stops this may be in any thread, but the library does not speak from the others: that is why it is caught. */
    private suspend fun keep(region: OfflineRegion, onProgress: (Float) -> Unit): OfflineRegionStatus = try {
        suspendCancellableCoroutine { continuation ->
            region.setObserver(object : OfflineRegion.OfflineRegionObserver {
                override fun onStatusChanged(status: OfflineRegionStatus) {
                    if (status.requiredResourceCount > 0) {
                        val part = status.completedResourceCount.toFloat() / status.requiredResourceCount
                        onProgress(part.coerceIn(0f, 1f))
                    }
                    if (status.isComplete && continuation.isActive) continuation.resume(status)
                }

                // It tries again on its own, also when the connection comes back.
                override fun onError(error: OfflineRegionError) = logger.d { "A piece of the map: ${error.reason}" }
                override fun mapboxTileCountLimitExceeded(limit: Long) = Unit
            })
            region.setDownloadState(OfflineRegion.STATE_ACTIVE)
        }
    } finally {
        region.setObserver(null)
        region.setDownloadState(OfflineRegion.STATE_INACTIVE)
    }

    private fun OfflineRegion.isOf(style: String, area: MapArea): Boolean {
        val own = definition as? OfflineTilePyramidRegionDefinition ?: return false
        val bounds = own.bounds ?: return false
        fun same(a: Double, b: Double) = abs(a - b) < SAME_PLACE
        return own.styleURL == style && own.minZoom == area.minZoom && own.maxZoom == area.maxZoom &&
            same(bounds.latitudeSouth, area.south) && same(bounds.latitudeNorth, area.north) &&
            same(bounds.longitudeWest, area.west) && same(bounds.longitudeEast, area.east)
    }

    private suspend fun create(id: String, style: String, area: MapArea): OfflineRegion {
        val bounds = LatLngBounds.Builder()
            .include(LatLng(area.south, area.west)).include(LatLng(area.north, area.east)).build()
        val definition = OfflineTilePyramidRegionDefinition(
            style, bounds, area.minZoom, area.maxZoom, context.resources.displayMetrics.density,
            // The letters of Chinese and Japanese are thousands, and the device has them.
            false
        )
        return suspendCancellableCoroutine { continuation ->
            manager.createOfflineRegion(
                definition, id.encodeToByteArray(),
                object : OfflineManager.CreateOfflineRegionCallback {
                    override fun onCreate(offlineRegion: OfflineRegion) = continuation.resume(offlineRegion)
                    override fun onError(error: String) = continuation.resumeWithException(IllegalStateException(error))
                }
            )
        }
    }

    /** The ones of [id], or all of them. */
    private suspend fun regions(id: String?): List<OfflineRegion> = suspendCancellableCoroutine { continuation ->
        manager.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
            override fun onList(offlineRegions: Array<OfflineRegion>?) = continuation.resume(
                offlineRegions.orEmpty().filter { id == null || it.metadata.decodeToString() == id }
            )

            override fun onError(error: String) = continuation.resumeWithException(IllegalStateException(error))
        })
    }

    private suspend fun OfflineRegion.remove() = suspendCancellableCoroutine { continuation ->
        delete(object : OfflineRegion.OfflineRegionDeleteCallback {
            override fun onDelete() = continuation.resume(Unit)
            override fun onError(error: String) {
                logger.w { "The maps of a trip were not deleted: $error" }
                continuation.resume(Unit)
            }
        })
    }

    private companion object {
        /** Less than a metre. */
        const val SAME_PLACE = 1e-6
    }
}
