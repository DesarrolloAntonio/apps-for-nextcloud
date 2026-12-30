package com.desarrollodroide.nextcloudapps.domain.repository.tripbook

import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.MapArea

/** The maps kept on the device. Each platform has its own, together with the map that draws them. */
interface OfflineMaps {

    /**
     * Downloads [areas] and keeps them as [id], in place of what [id] had. Returns the bytes they take.
     *
     * @param onProgress from 0 to 1.
     */
    suspend fun download(id: String, areas: List<MapArea>, onProgress: (Float) -> Unit): Long

    suspend fun delete(id: String)

    suspend fun deleteAll()
}
