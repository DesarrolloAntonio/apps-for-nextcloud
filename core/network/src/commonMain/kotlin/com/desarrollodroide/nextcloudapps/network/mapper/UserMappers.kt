package com.desarrollodroide.nextcloudapps.network.mapper

import com.desarrollodroide.nextcloudapps.model.User
import com.desarrollodroide.nextcloudapps.network.model.response.SearchResultDTO

fun SearchResultDTO.toDomain(): User {
    return User(
        id = id,
        username = id,
        displayName = label,
        email = shareWithDisplayNameUnique,
        avatarUrl = null,
        isGroup = source == "groups"
    )
}
