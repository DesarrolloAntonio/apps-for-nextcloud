package com.desarrollodroide.nextcloudapps.domain.repository.deck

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

    /**
     * Records when the last boards sync returned 304 (not modified).
     * Used to avoid unnecessary getStacks calls when entering a board.
     */
    suspend fun setLastBoardsSyncNotModified(timestamp: Long)

    /**
     * Gets the timestamp of the last 304 response from boards sync.
     * Returns 0 if never set or if data was modified.
     */
    fun getLastBoardsSyncNotModified(): Long

    /**
     * Clears the 304 timestamp, forcing next board load to fetch from server.
     * Should be called when user makes local changes or forces refresh.
     */
    suspend fun clearBoardsSyncNotModified()
}
