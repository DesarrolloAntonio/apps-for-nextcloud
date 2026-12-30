package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * [SyncAllPendingChangesUseCase]: what WorkManager (Android) and the move to the foreground
 * (iOS) trigger. It has to upload every module, and one failing must not stop the others.
 */
class SyncAllPendingChangesUseCaseTest {

    private val diary = mutableListOf<String>()
    private val news = FakeOfflineModule("news", isFilledByReading = true, diary)
    private val notes = FakeOfflineModule("notes", diary = diary)
    private val bookmarks = FakeOfflineModule("bookmarks", diary = diary)

    private fun useCase(session: NextcloudAccount? = testAccount()) = SyncAllPendingChangesUseCase(
        authRepository = FakeAuthRepository().apply { currentSession = session },
        offlineModules = listOf(news, notes, bookmarks)
    )

    @Test
    fun given_pendingInEveryModule_allArePushedAndAddedUp() = runTest {
        news.uploaded = { Result.success(1) }
        notes.uploaded = { Result.success(2) }
        bookmarks.uploaded = { Result.success(4) }

        val outcome = useCase()()

        assertEquals(7, outcome.synced)
        assertTrue(outcome.allSucceeded)
    }

    @Test
    fun given_severalModules_whatWasWrittenGoesBeforeWhatWasOnlyReadAndTheShortestQueueFirst() = runTest {
        bookmarks.waiting = 20; notes.waiting = 1

        useCase()()

        assertEquals(listOf("upload notes", "upload bookmarks", "upload news"), diary)
    }

    @Test
    fun given_oneModuleFails_theOthersStillRun() = runTest {
        bookmarks.uploaded = { Result.failure(IllegalStateException("no network")) }
        notes.uploaded = { Result.success(1) }

        val outcome = useCase()()

        assertEquals(listOf("bookmarks"), outcome.failedModules)
        assertEquals(1, outcome.synced)
        assertEquals(listOf(1, 1), listOf(notes.uploads, news.uploads))
    }

    @Test
    fun given_aModuleThrows_itCountsAsFailedInsteadOfCrashing() = runTest {
        bookmarks.uploaded = { throw RuntimeException("boom") }

        val outcome = useCase()()

        assertEquals(listOf("bookmarks"), outcome.failedModules)
        assertEquals(listOf(1, 1), listOf(notes.uploads, news.uploads))
    }

    @Test
    fun given_aChangeIsLeftBehindWithoutAFailure_itIsNotAllDone() = runTest {
        notes.waiting = 1

        val outcome = useCase()()

        assertEquals(emptyList(), outcome.failedModules)
        assertFalse(outcome.allSucceeded)
    }

    @Test
    fun given_somethingThatOnlyTheUserCanDecide_itIsAllDone() = runTest {
        // Trying again would not take it anywhere.
        notes.waitingForTheUser = 1

        assertTrue(useCase()().allSucceeded)
    }

    @Test
    fun given_noSession_nothingIsPushed() = runTest {
        val outcome = useCase(session = null)()

        assertTrue(outcome.allSucceeded)
        assertEquals(emptyList(), diary)
    }

    @Test
    fun given_pendingChanges_pendingCountAddsAllTheModules() = runTest {
        bookmarks.waiting = 1; news.waiting = 2

        assertEquals(3, useCase().pendingCount())
        assertEquals(0, useCase(session = null).pendingCount())
    }
}
