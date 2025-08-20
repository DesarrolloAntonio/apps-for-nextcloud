package com.desarrollodroide.nextcloudapps.network.api

import com.desarrollodroide.nextcloudapps.network.model.response.ConfigDTO

interface DeckConfigApi {
    /**
     * Get configuration
     */
    suspend fun getConfig(): ConfigDTO
    
    /**
     * Set configuration value
     */
    suspend fun setConfig(
        key: String,
        value: String,
        boardId: Long? = null
    ): String
}
