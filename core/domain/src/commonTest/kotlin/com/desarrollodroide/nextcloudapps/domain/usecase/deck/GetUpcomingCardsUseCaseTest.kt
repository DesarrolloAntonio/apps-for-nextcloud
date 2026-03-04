package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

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

    @Test
    fun `getUpcomingCards filters out archived cards`() = runTest {
        cardRepository.allCards = listOf(
            testCard(id = 1, archived = false, duedate = "2024-12-01"),
            testCard(id = 2, archived = true, duedate = "2024-12-02"),
            testCard(id = 3, archived = false, duedate = "2024-12-03")
        )

        val result = useCase.getUpcomingCards()

        assertEquals(2, result.size)
        assertTrue(result.none { it.archived })
    }

    @Test
    fun `getUpcomingCards filters out done cards`() = runTest {
        cardRepository.allCards = listOf(
            testCard(id = 1, done = null, duedate = "2024-12-01"),
            testCard(id = 2, done = "2024-01-01T00:00:00Z", duedate = "2024-12-02"),
            testCard(id = 3, done = "", duedate = "2024-12-03") // empty string treated as not done
        )

        val result = useCase.getUpcomingCards()

        // done = null → not done (included)
        // done = "2024-..." → done (excluded)
        // done = "" → isNullOrEmpty() = true → not done (included)
        assertEquals(2, result.size)
        assertEquals(1, result[0].id)
        assertEquals(3, result[1].id)
    }

    @Test
    fun `getUpcomingCards sorts by duedate with nulls last`() = runTest {
        cardRepository.allCards = listOf(
            testCard(id = 1, duedate = null),
            testCard(id = 2, duedate = "2024-12-15"),
            testCard(id = 3, duedate = "2024-12-01"),
            testCard(id = 4, duedate = "2024-12-31")
        )

        val result = useCase.getUpcomingCards()

        assertEquals(3, result[0].id) // 2024-12-01
        assertEquals(2, result[1].id) // 2024-12-15
        assertEquals(4, result[2].id) // 2024-12-31
        assertEquals(1, result[3].id) // null (last)
    }

    @Test
    fun `getUpcomingCards returns empty when no cards`() = runTest {
        cardRepository.allCards = emptyList()

        val result = useCase.getUpcomingCards()

        assertTrue(result.isEmpty())
    }

    @Test
    fun `getUpcomingCards excludes archived AND done cards`() = runTest {
        cardRepository.allCards = listOf(
            testCard(id = 1, archived = true, done = "2024-01-01T00:00:00Z"),
            testCard(id = 2, archived = false, done = null)
        )

        val result = useCase.getUpcomingCards()

        assertEquals(1, result.size)
        assertEquals(2, result[0].id)
    }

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
