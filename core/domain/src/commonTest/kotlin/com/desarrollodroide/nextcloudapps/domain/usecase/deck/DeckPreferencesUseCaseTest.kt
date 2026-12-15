package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DeckPreferencesUseCaseTest {

    private lateinit var preferencesRepository: FakeDeckPreferencesRepository
    private lateinit var useCase: DeckPreferencesUseCase

    @BeforeTest
    fun setup() {
        preferencesRepository = FakeDeckPreferencesRepository()
        useCase = DeckPreferencesUseCase(preferencesRepository)
    }

    // ── Compact Mode ─────────────────────────────────────────────────

    @Test
    fun `getCompactMode returns default false`() = runTest {
        val value = useCase.getCompactMode().value
        assertFalse(value)
    }

    @Test
    fun `setCompactMode updates the value`() = runTest {
        useCase.setCompactMode(true)
        assertTrue(useCase.getCompactMode().value)
    }

    @Test
    fun `setCompactMode toggle off after on`() = runTest {
        useCase.setCompactMode(true)
        assertTrue(useCase.getCompactMode().value)

        useCase.setCompactMode(false)
        assertFalse(useCase.getCompactMode().value)
    }

    // ── Show Card Cover Images ───────────────────────────────────────

    @Test
    fun `getShowCardCoverImages returns default true`() = runTest {
        val value = useCase.getShowCardCoverImages().value
        assertTrue(value)
    }

    @Test
    fun `setShowCardCoverImages updates the value`() = runTest {
        useCase.setShowCardCoverImages(false)
        assertFalse(useCase.getShowCardCoverImages().value)
    }

    // ── Show Archived Cards ──────────────────────────────────────────

    @Test
    fun `getShowArchivedCards returns default false`() = runTest {
        val value = useCase.getShowArchivedCards().value
        assertFalse(value)
    }

    @Test
    fun `setShowArchivedCards updates the value`() = runTest {
        useCase.setShowArchivedCards(true)
        assertTrue(useCase.getShowArchivedCards().value)
    }

    // ── Offline Boards ───────────────────────────────────────────────
}
