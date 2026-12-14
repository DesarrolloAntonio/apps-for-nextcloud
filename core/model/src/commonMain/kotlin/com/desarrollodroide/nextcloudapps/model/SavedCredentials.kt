package com.desarrollodroide.nextcloudapps.model

import kotlinx.serialization.Serializable

@Serializable
data class SavedCredentials(
    val serverUrl: String,
    val username: String,
    /**
     * **Always empty.** The repository clears it when saving and when reading.
     * The field is kept so that whatever is already on disk from earlier versions can still be
     * deserialized (and cleaned up). Do not repopulate it: the primary password must not live on the device.
     */
    val password: String = "",
    val rememberCredentials: Boolean = true
)
