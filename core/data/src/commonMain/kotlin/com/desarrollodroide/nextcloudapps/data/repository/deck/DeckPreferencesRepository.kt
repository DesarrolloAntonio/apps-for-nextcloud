package com.desarrollodroide.nextcloudapps.data.repository.deck

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface DeckPreferencesRepository {
    
    fun getCompactMode(): StateFlow<Boolean>
    
    suspend fun setCompactMode(enabled: Boolean)
    
    fun getShowCardCoverImages(): StateFlow<Boolean>
    
    suspend fun setShowCardCoverImages(enabled: Boolean)
    
    fun getShowArchivedCards(): StateFlow<Boolean>
    
    suspend fun setShowArchivedCards(enabled: Boolean)
    
    fun observeOfflineBoards(): Flow<Set<Int>>
    
    suspend fun addOfflineBoard(boardId: Int)
    
    suspend fun removeOfflineBoard(boardId: Int)
    
    suspend fun isOfflineBoard(boardId: Int): Boolean
}
