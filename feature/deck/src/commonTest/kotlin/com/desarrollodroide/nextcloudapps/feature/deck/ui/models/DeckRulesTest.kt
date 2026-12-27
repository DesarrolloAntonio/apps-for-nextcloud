package com.desarrollodroide.nextcloudapps.feature.deck.ui.models

import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.testCard
import com.desarrollodroide.nextcloudapps.model.deck.Permissions
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DeckRulesTest {

    @Test
    fun `a card is done when it has the date it was marked`() {
        assertTrue(testCard(done = "2026-01-01T10:00:00+00:00").isDone)
        assertFalse(testCard(done = null).isDone)
        assertFalse(testCard(done = "").isDone)
    }

    @Test
    fun `whoever manages a board can change its cards without the permission to edit`() {
        assertTrue(Permissions(read = true, edit = true).canEditCards)
        assertTrue(Permissions(read = true, manage = true).canEditCards)
        assertFalse(Permissions(read = true, share = true).canEditCards)
    }

    @Test
    fun `whoever manages a board can share it without the permission to share`() {
        assertTrue(Permissions(read = true, share = true).canShareBoard)
        assertTrue(Permissions(read = true, manage = true).canShareBoard)
        assertFalse(Permissions(read = true, edit = true).canShareBoard)
    }
}
