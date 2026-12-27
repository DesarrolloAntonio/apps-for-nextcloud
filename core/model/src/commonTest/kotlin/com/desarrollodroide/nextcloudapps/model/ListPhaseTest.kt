package com.desarrollodroide.nextcloudapps.model

import kotlin.test.Test
import kotlin.test.assertEquals

class ListPhaseTest {

    @Test
    fun given_contentOnTheDevice_isShownWhateverHappensWithTheLoad() {
        for (isLoading in listOf(false, true)) {
            for (hasFailed in listOf(false, true)) {
                assertEquals(
                    ListPhase.CONTENT,
                    listPhaseOf(hasContent = true, isLoading = isLoading, hasFailed = hasFailed)
                )
            }
        }
    }

    @Test
    fun given_nothingYetAndALoadRunning_itIsLoading() {
        assertEquals(ListPhase.LOADING, listPhaseOf(hasContent = false, isLoading = true, hasFailed = false))
    }

    @Test
    fun given_aRetryAfterAFailure_itIsLoadingAndNotFailed() {
        assertEquals(ListPhase.LOADING, listPhaseOf(hasContent = false, isLoading = true, hasFailed = true))
    }

    @Test
    fun given_nothingBecauseTheLoadFailed_itIsNotEmpty() {
        assertEquals(ListPhase.FAILED, listPhaseOf(hasContent = false, isLoading = false, hasFailed = true))
    }

    @Test
    fun given_nothingAfterAGoodLoad_itIsEmpty() {
        assertEquals(ListPhase.EMPTY, listPhaseOf(hasContent = false, isLoading = false, hasFailed = false))
    }
}
