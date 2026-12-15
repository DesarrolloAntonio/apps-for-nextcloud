package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.domain.repository.deck.DeckPreferencesRepository
import kotlinx.coroutines.flow.StateFlow

class DeckPreferencesUseCase(
    private val preferencesRepository: DeckPreferencesRepository
) {
    fun getCompactMode(): StateFlow<Boolean> = preferencesRepository.getCompactMode()

    suspend fun setCompactMode(enabled: Boolean) {
        preferencesRepository.setCompactMode(enabled)
    }

    fun getShowCardCoverImages(): StateFlow<Boolean> = preferencesRepository.getShowCardCoverImages()

    suspend fun setShowCardCoverImages(enabled: Boolean) {
        preferencesRepository.setShowCardCoverImages(enabled)
    }

    fun getShowArchivedCards(): StateFlow<Boolean> = preferencesRepository.getShowArchivedCards()

    suspend fun setShowArchivedCards(enabled: Boolean) {
        preferencesRepository.setShowArchivedCards(enabled)
    }
}
