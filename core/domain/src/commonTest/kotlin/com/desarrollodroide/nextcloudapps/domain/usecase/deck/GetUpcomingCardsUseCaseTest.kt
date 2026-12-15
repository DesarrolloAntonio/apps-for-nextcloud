package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class GetUpcomingCardsUseCaseTest {

    private lateinit var cardRepository: FakeCardRepository
    private lateinit var useCase: GetUpcomingCardsUseCase

    @BeforeTest
    fun setup() {
        cardRepository = FakeCardRepository()
        useCase = GetUpcomingCardsUseCase(cardRepository)
    }

    // ── getUpcomingCards ─────────────────────────────────────────────

    // ── observeUpcomingCards ─────────────────────────────────────────

    @Test
    fun `observeUpcomingCards applies same filters as getUpcomingCards`() = runTest {
        cardRepository.allCards = listOf(
            testCard(id = 1, archived = false, duedate = "2024-12-15"),
            testCard(id = 2, archived = true, duedate = "2024-12-01"),
            testCard(id = 3, archived = false, done = "done", duedate = "2024-12-10")
        )
        // Note: observeAllCards returns flowOf(allCards) in the fake

        val result = useCase.observeUpcomingCards().first()

        assertEquals(1, result.size)
        assertEquals(1, result[0].id)
    }

    // ── getBoardIdForStack ───────────────────────────────────────────

    @Test
    fun `getBoardIdForStack delegates to repository`() = runTest {
        cardRepository.boardIdByStackId[10] = 5

        val boardId = useCase.getBoardIdForStack(10)

        assertEquals(5, boardId)
    }
}
