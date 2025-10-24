package com.desarrollodroide.nextcloudapps.network.api.nextcloud

import com.desarrollodroide.nextcloudapps.network.model.response.OcsUserSearchResponse

interface NextcloudUserApi {
    suspend fun searchUsers(
        search: String,
        itemType: String = "deck-board",
        shareTypes: List<Int> = listOf(0, 1),
        limit: Int = 10
    ): OcsUserSearchResponse
}
