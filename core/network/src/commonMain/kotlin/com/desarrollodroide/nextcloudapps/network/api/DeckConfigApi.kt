package com.desarrollodroide.nextcloudapps.network.api

import com.desarrollodroide.nextcloudapps.model.deck.ConfigResponse

interface DeckConfigApi {
    /**
     * Get configuration
     */
    suspend fun getConfig(
        serverUrl: String,
        username: String,
        appPassword: String
    ): ConfigOcsResponse<ConfigResponse>
    
    /**
     * Set configuration value
     */
    suspend fun setConfig(
        serverUrl: String,
        username: String,
        appPassword: String,
        key: String,
        value: String,
        boardId: Long? = null
    ): ConfigOcsResponse<String>
}

data class ConfigOcsResponse<T>(
    val ocs: ConfigOcsWrapper<T>
)

data class ConfigOcsWrapper<T>(
    val meta: ConfigOcsMeta,
    val data: T
)

data class ConfigOcsMeta(
    val status: String,
    val statuscode: Int,
    val message: String
)
