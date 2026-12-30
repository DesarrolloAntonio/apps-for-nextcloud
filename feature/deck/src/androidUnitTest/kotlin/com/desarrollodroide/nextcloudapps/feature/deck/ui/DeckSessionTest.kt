package com.desarrollodroide.nextcloudapps.feature.deck.ui

import com.desarrollodroide.nextcloudapps.model.SessionInfo
import kotlin.test.Test
import kotlin.test.assertEquals

class DeckSessionTest {

    @Test
    fun `the boards and cards of whoever signs in with their email are theirs`() {
        val session = SessionInfo("https://c", "ana@example.com", "p", "Basic x")

        assertEquals(DeckSession("https://c", "Basic x", userId = "ana"), session.copy(userId = "ana").toDeckSession())
        assertEquals("ana@example.com", session.toDeckSession().userId, "until the server says who they are")
        assertEquals(DeckSession(), null.toDeckSession())
    }
}
