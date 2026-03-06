package com.desarrollodroide.nextcloudapps.domain.usecase.news

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class NewsPreferencesUseCaseTest {

    private lateinit var repository: FakeNewsPreferencesRepository
    private lateinit var useCase: NewsPreferencesUseCase

    @BeforeTest
    fun setup() {
        repository = FakeNewsPreferencesRepository()
        useCase = NewsPreferencesUseCase(repository)
    }

    // MARK: - Display Settings

    @Test
    fun `getShowThumbnails returns default value`() {
        assertEquals(true, useCase.getShowThumbnails().value)
    }

    @Test
    fun `setShowThumbnails updates value and tracks call`() = runTest {
        useCase.setShowThumbnails(false)

        assertEquals(false, useCase.getShowThumbnails().value)
        assertEquals(1, repository.setShowThumbnailsCalls.size)
        assertEquals(false, repository.setShowThumbnailsCalls.first())
    }

    @Test
    fun `getDimReadArticles returns default value`() {
        assertEquals(false, useCase.getDimReadArticles().value)
    }

    @Test
    fun `setDimReadArticles updates value and tracks call`() = runTest {
        useCase.setDimReadArticles(true)

        assertEquals(true, useCase.getDimReadArticles().value)
        assertEquals(1, repository.setDimReadArticlesCalls.size)
        assertEquals(true, repository.setDimReadArticlesCalls.first())
    }

    @Test
    fun `getImagePosition returns default value`() {
        assertEquals("right", useCase.getImagePosition().value)
    }

    @Test
    fun `setImagePosition updates value and tracks call`() = runTest {
        useCase.setImagePosition("left")

        assertEquals("left", useCase.getImagePosition().value)
        assertEquals(1, repository.setImagePositionCalls.size)
        assertEquals("left", repository.setImagePositionCalls.first())
    }

    @Test
    fun `getImageSize returns default value`() {
        assertEquals("compact", useCase.getImageSize().value)
    }

    @Test
    fun `setImageSize updates value and tracks call`() = runTest {
        useCase.setImageSize("large")

        assertEquals("large", useCase.getImageSize().value)
        assertEquals(1, repository.setImageSizeCalls.size)
        assertEquals("large", repository.setImageSizeCalls.first())
    }

    // MARK: - Navigation Settings

    @Test
    fun `getFolderTapBehavior returns default value`() {
        assertEquals("entireRow", useCase.getFolderTapBehavior().value)
    }

    @Test
    fun `setFolderTapBehavior updates value and tracks call`() = runTest {
        useCase.setFolderTapBehavior("chevronOnly")

        assertEquals("chevronOnly", useCase.getFolderTapBehavior().value)
        assertEquals(1, repository.setFolderTapBehaviorCalls.size)
    }

    // MARK: - Reading Settings

    @Test
    fun `getMarkReadOnOpen returns default value`() {
        assertEquals(true, useCase.getMarkReadOnOpen().value)
    }

    @Test
    fun `setMarkReadOnOpen updates value and tracks call`() = runTest {
        useCase.setMarkReadOnOpen(false)

        assertEquals(false, useCase.getMarkReadOnOpen().value)
        assertEquals(1, repository.setMarkReadOnOpenCalls.size)
    }

    @Test
    fun `getMarkReadOnScroll returns default value`() {
        assertEquals(false, useCase.getMarkReadOnScroll().value)
    }

    @Test
    fun `setMarkReadOnScroll updates value and tracks call`() = runTest {
        useCase.setMarkReadOnScroll(true)

        assertEquals(true, useCase.getMarkReadOnScroll().value)
        assertEquals(1, repository.setMarkReadOnScrollCalls.size)
    }

    @Test
    fun `getOpenInExternalBrowser returns default value`() {
        assertEquals(false, useCase.getOpenInExternalBrowser().value)
    }

    @Test
    fun `setOpenInExternalBrowser updates value and tracks call`() = runTest {
        useCase.setOpenInExternalBrowser(true)

        assertEquals(true, useCase.getOpenInExternalBrowser().value)
        assertEquals(1, repository.setOpenInExternalBrowserCalls.size)
    }

    // MARK: - Sync Settings

    @Test
    fun `getRefreshOnOpen returns default value`() {
        assertEquals(true, useCase.getRefreshOnOpen().value)
    }

    @Test
    fun `setRefreshOnOpen updates value and tracks call`() = runTest {
        useCase.setRefreshOnOpen(false)

        assertEquals(false, useCase.getRefreshOnOpen().value)
        assertEquals(1, repository.setRefreshOnOpenCalls.size)
    }

    // MARK: - Article Settings

    @Test
    fun `getSortNewestFirst returns default value`() {
        assertEquals(true, useCase.getSortNewestFirst().value)
    }

    @Test
    fun `setSortNewestFirst updates value and tracks call`() = runTest {
        useCase.setSortNewestFirst(false)

        assertEquals(false, useCase.getSortNewestFirst().value)
        assertEquals(1, repository.setSortNewestFirstCalls.size)
    }

    @Test
    fun `getSortOption returns default value`() {
        assertEquals("newestFirst", useCase.getSortOption().value)
    }

    @Test
    fun `setSortOption updates value and tracks call`() = runTest {
        useCase.setSortOption("oldestFirst")

        assertEquals("oldestFirst", useCase.getSortOption().value)
        assertEquals(1, repository.setSortOptionCalls.size)
    }

    @Test
    fun `getSwipeLeftAction returns default value`() {
        assertEquals("star", useCase.getSwipeLeftAction().value)
    }

    @Test
    fun `setSwipeLeftAction updates value and tracks call`() = runTest {
        useCase.setSwipeLeftAction("markRead")

        assertEquals("markRead", useCase.getSwipeLeftAction().value)
        assertEquals(1, repository.setSwipeLeftActionCalls.size)
    }

    @Test
    fun `getSwipeRightAction returns default value`() {
        assertEquals("markRead", useCase.getSwipeRightAction().value)
    }

    @Test
    fun `setSwipeRightAction updates value and tracks call`() = runTest {
        useCase.setSwipeRightAction("star")

        assertEquals("star", useCase.getSwipeRightAction().value)
        assertEquals(1, repository.setSwipeRightActionCalls.size)
    }

    // MARK: - Multiple updates

    @Test
    fun `multiple preference changes are tracked independently`() = runTest {
        useCase.setShowThumbnails(false)
        useCase.setShowThumbnails(true)
        useCase.setDimReadArticles(true)

        assertEquals(2, repository.setShowThumbnailsCalls.size)
        assertEquals(1, repository.setDimReadArticlesCalls.size)
        assertEquals(true, useCase.getShowThumbnails().value)
        assertEquals(true, useCase.getDimReadArticles().value)
    }
}
