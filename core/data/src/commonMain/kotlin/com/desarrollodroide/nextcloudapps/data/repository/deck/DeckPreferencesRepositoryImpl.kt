package com.desarrollodroide.nextcloudapps.data.repository.deck

import com.desarrollodroide.nextcloudapps.domain.repository.deck.DeckPreferencesRepository
import com.russhwolf.settings.Settings
import com.russhwolf.settings.get
import com.russhwolf.settings.set
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class DeckPreferencesRepositoryImpl(
    private val settings: Settings
) : DeckPreferencesRepository {

    companion object {
        private const val KEY_DECK_COMPACT_MODE = "deck_compact_mode"
        private const val KEY_DECK_SHOW_COVER_IMAGES = "deck_show_cover_images"
        private const val KEY_DECK_SHOW_ARCHIVED = "deck_show_archived"
        private const val KEY_OFFLINE_BOARDS = "deck_offline_boards"
        private const val KEY_BOARDS_SYNC_NOT_MODIFIED = "deck_boards_sync_not_modified"
        private const val SEPARATOR = ","
    }

    private val _compactMode = MutableStateFlow(
        settings.get(KEY_DECK_COMPACT_MODE, false)
    )
    private val _showCardCoverImages = MutableStateFlow(
        settings.get(KEY_DECK_SHOW_COVER_IMAGES, true)
    )
    private val _showArchivedCards = MutableStateFlow(
        settings.get(KEY_DECK_SHOW_ARCHIVED, false)
    )
    
    private val _offlineBoards = MutableStateFlow(getOfflineBoardsFromSettings())
    
    override fun getCompactMode(): StateFlow<Boolean> = _compactMode.asStateFlow()
    
    override suspend fun setCompactMode(enabled: Boolean) {
        settings[KEY_DECK_COMPACT_MODE] = enabled
        _compactMode.value = enabled
    }
    
    override fun getShowCardCoverImages(): StateFlow<Boolean> = _showCardCoverImages.asStateFlow()
    
    override suspend fun setShowCardCoverImages(enabled: Boolean) {
        settings[KEY_DECK_SHOW_COVER_IMAGES] = enabled
        _showCardCoverImages.value = enabled
    }
    
    override fun getShowArchivedCards(): StateFlow<Boolean> = _showArchivedCards.asStateFlow()
    
    override suspend fun setShowArchivedCards(enabled: Boolean) {
        settings[KEY_DECK_SHOW_ARCHIVED] = enabled
        _showArchivedCards.value = enabled
    }
    
    override fun observeOfflineBoards(): Flow<Set<Int>> = _offlineBoards.asStateFlow()
    
    override suspend fun addOfflineBoard(boardId: Int) {
        val current = _offlineBoards.value.toMutableSet()
        current.add(boardId)
        saveOfflineBoardsToSettings(current)
        _offlineBoards.value = current
    }
    
    override suspend fun removeOfflineBoard(boardId: Int) {
        val current = _offlineBoards.value.toMutableSet()
        current.remove(boardId)
        saveOfflineBoardsToSettings(current)
        _offlineBoards.value = current
    }
    
    override suspend fun isOfflineBoard(boardId: Int): Boolean {
        return _offlineBoards.value.contains(boardId)
    }
    
    private fun getOfflineBoardsFromSettings(): Set<Int> {
        val stored = settings.get(KEY_OFFLINE_BOARDS, "")
        return if (stored.isBlank()) {
            emptySet()
        } else {
            stored.split(SEPARATOR)
                .mapNotNull { it.toIntOrNull() }
                .toSet()
        }
    }
    
    private fun saveOfflineBoardsToSettings(boards: Set<Int>) {
        val stored = boards.joinToString(SEPARATOR)
        settings[KEY_OFFLINE_BOARDS] = stored
    }

    override suspend fun setLastBoardsSyncNotModified(timestamp: Long) {
        settings[KEY_BOARDS_SYNC_NOT_MODIFIED] = timestamp
    }

    override fun getLastBoardsSyncNotModified(): Long {
        return settings.get(KEY_BOARDS_SYNC_NOT_MODIFIED, 0L)
    }

    override suspend fun clearBoardsSyncNotModified() {
        settings.remove(KEY_BOARDS_SYNC_NOT_MODIFIED)
    }
}
