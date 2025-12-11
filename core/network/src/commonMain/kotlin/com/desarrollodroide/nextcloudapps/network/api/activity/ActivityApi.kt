package com.desarrollodroide.nextcloudapps.network.api.activity

import com.desarrollodroide.nextcloudapps.network.model.response.deck.ActivityDTO

/**
 * API interface for Nextcloud Activity API (OCS)
 * Endpoint: /ocs/v2.php/apps/activity/api/v2/activity/filter
 */
interface ActivityApi {

    /**
     * Get activity for a specific Deck board
     * @param boardId The board ID to get activity for
     * @return List of activities for the board
     */
    suspend fun getBoardActivity(boardId: Int): List<ActivityDTO>

    /**
     * Get activity for a specific Deck card
     * @param cardId The card ID to get activity for
     * @return List of activities for the card
     */
    suspend fun getCardActivity(cardId: Int): List<ActivityDTO>
}
