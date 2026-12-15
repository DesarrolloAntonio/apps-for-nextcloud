package com.desarrollodroide.nextcloudapps.domain.usecase.news

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class GetNewsItemsUseCaseTest {

    private lateinit var repository: FakeNewsRepository
    private lateinit var useCase: GetNewsItemsUseCase
    private val account = testAccount()

    @BeforeTest
    fun setup() {
        repository = FakeNewsRepository()
        useCase = GetNewsItemsUseCase(repository)
    }

    // MARK: - invoke (getItems)

    // MARK: - getUnreadItems

    // MARK: - getStarredItems

    // MARK: - getFeedItems

    // MARK: - getFolderItems

    // MARK: - observe flows

    @Test
    fun `observeItems returns repository flow`() = runTest {
        val items = listOf(testNewsItem(id = 1), testNewsItem(id = 2))
        repository.observeItemsFlow = flowOf(items)

        val result = useCase.observeItems(account).first()

        assertEquals(2, result.size)
    }

    @Test
    fun `observeUnreadItems returns repository flow`() = runTest {
        val items = listOf(testNewsItem(id = 1, unread = true))
        repository.observeUnreadItemsFlow = flowOf(items)

        val result = useCase.observeUnreadItems(account).first()

        assertEquals(1, result.size)
        assertTrue(result.first().unread)
    }

    @Test
    fun `observeStarredCount returns repository flow`() = runTest {
        repository.observeStarredCountFlow = flowOf(42)

        val result = useCase.observeStarredCount(account).first()

        assertEquals(42, result)
    }
}
