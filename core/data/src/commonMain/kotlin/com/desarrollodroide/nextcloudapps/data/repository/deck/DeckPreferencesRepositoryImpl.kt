package com.desarrollodroide.nextcloudapps.data.repository.deck

import com.desarrollodroide.nextcloudapps.domain.repository.deck.DeckPreferencesRepository
import com.russhwolf.settings.Settings
import com.russhwolf.settings.get
import com.russhwolf.settings.set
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
}
