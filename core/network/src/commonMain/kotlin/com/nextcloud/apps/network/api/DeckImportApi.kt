package com.nextcloud.apps.network.api

import com.nextcloud.apps.network.model.response.BoardDTO

interface DeckImportApi {
    /**
     * Get available import systems
     */
    suspend fun getImportSystems(): List<String>
    
    /**
     * Get import configuration schema for a specific system
     * @param system The import system name (e.g., "trello")
     */
    suspend fun getImportConfig(system: String): String
    
    /**
     * Import a board from an external system
     * @param system The import system name
     * @param config Configuration object (JSON)
     * @param data Data object to import (JSON)
     */
    suspend fun importBoard(
        system: String,
        config: String,
        data: String
    ): BoardDTO
}
