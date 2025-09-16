package com.desarrollodroide.nextcloudapps.data.repository.deck

import kotlinx.coroutines.flow.StateFlow

/**
 * Repository for managing Deck-specific preferences.
 * Handles UI preferences and settings specific to the Deck module.
 */
interface DeckPreferencesRepository {
    
    /**
     * Gets whether compact mode is enabled for cards
     */
    fun getCompactMode(): StateFlow<Boolean>
    
    /**
     * Sets compact mode for cards
     */
    suspend fun setCompactMode(enabled: Boolean)
    
    /**
     * Gets whether to show card cover images
     */
    fun getShowCardCoverImages(): StateFlow<Boolean>
    
    /**
     * Sets whether to show card cover images
     */
    suspend fun setShowCardCoverImages(enabled: Boolean)
    
    /**
     * Gets whether to show archived cards by default
     */
    fun getShowArchivedCards(): StateFlow<Boolean>
    
    /**
     * Sets whether to show archived cards by default
     */
    suspend fun setShowArchivedCards(enabled: Boolean)
}
