package com.desarrollodroide.nextcloudapps.domain.repository.deck

import kotlinx.coroutines.flow.StateFlow

interface DeckPreferencesRepository {

    fun getCompactMode(): StateFlow<Boolean>

    suspend fun setCompactMode(enabled: Boolean)

    fun getShowCardCoverImages(): StateFlow<Boolean>

    suspend fun setShowCardCoverImages(enabled: Boolean)

    fun getShowArchivedCards(): StateFlow<Boolean>

    suspend fun setShowArchivedCards(enabled: Boolean)
}
