package com.desarrollodroide.nextcloudapps.network.api.deck

import com.desarrollodroide.nextcloudapps.network.model.response.deck.ConfigDTO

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
        boardId: Int? = null
    ): String
}
