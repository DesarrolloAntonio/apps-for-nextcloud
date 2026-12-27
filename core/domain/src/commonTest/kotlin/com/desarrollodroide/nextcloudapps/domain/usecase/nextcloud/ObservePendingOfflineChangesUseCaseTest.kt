package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ObservePendingOfflineChangesUseCaseTest {

    private val account = testAccount()
    private val deck = FakeOfflineModule("deck")
    private val notes = FakeOfflineModule("notes")
    private val news = FakeOfflineModule("news", isFilledByReading = true)
    private val useCase = ObservePendingOfflineChangesUseCase(listOf(deck, notes, news))

    @Test
    fun `all the modules add up`() = runTest {
        deck.waiting = 1; notes.waiting = 2; news.waiting = 4

        assertEquals(7, useCase(account).first())
    }

    @Test
    fun `what is only read is left out when asked and the others still count`() = runTest {
        deck.waiting = 1; notes.waiting = 2; news.waiting = 4

        assertEquals(3, useCase(account, includeReading = false).first())
    }

    @Test
    fun `what waits for the user does not go up by itself but would be lost`() = runTest {
        deck.waiting = 1; notes.waitingForTheUser = 2

        assertEquals(1, useCase(account).first())
        assertEquals(3, useCase.onlyHere(account).first())
    }

    @Test
    fun `what was only read would be lost too`() = runTest {
        news.waiting = 1

        assertEquals(1, useCase.onlyHere(account).first())
    }

    @Test
    fun `nothing pending is zero and without modules too`() = runTest {
        assertEquals(0, useCase(account).first())

        val nobody = ObservePendingOfflineChangesUseCase(emptyList())
        assertEquals(0, nobody(account).first())
        assertEquals(0, nobody.onlyHere(account).first())
    }
}
