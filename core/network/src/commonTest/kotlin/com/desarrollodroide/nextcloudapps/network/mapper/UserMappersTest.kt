package com.desarrollodroide.nextcloudapps.network.mapper

import com.desarrollodroide.nextcloudapps.network.model.response.SearchResultDTO
import kotlin.test.Test
import kotlin.test.assertEquals

class UserMappersTest {

    @Test
    fun `the search tells the people from the groups`() {
        val found = listOf(
            SearchResultDTO(id = "marketing", label = "Marketing", source = "groups"),
            SearchResultDTO(id = "alice", label = "Alice", source = "users"),
            SearchResultDTO(id = "bob", label = "Bob")
        )

        assertEquals(listOf(true, false, false), found.map { it.toDomain().isGroup })
    }
}
