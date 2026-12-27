package com.desarrollodroide.nextcloudapps.feature.deck.ui.models

import com.desarrollodroide.nextcloudapps.feature.deck.utils.DateUtils.UpcomingCategory
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.testCard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UpcomingSectionsTest {

    @Test
    fun `the sections go from the most urgent to the ones without a date and the empty ones are not there`() {
        val state = UpcomingCardsUiState(
            noDueDateCards = listOf(testCard(id = 1), testCard(id = 2)),
            overdueCards = listOf(testCard(id = 3)),
            tomorrowCards = listOf(testCard(id = 4))
        )

        assertEquals(
            listOf(UpcomingCategory.OVERDUE, UpcomingCategory.TOMORROW, UpcomingCategory.NO_DUE_DATE),
            state.sections.map { it.category }
        )
        assertEquals(listOf(listOf(3), listOf(4), listOf(1, 2)), state.sections.map { s -> s.cards.map { it.id } })
    }

    @Test
    fun `without cards there are no sections`() {
        assertTrue(UpcomingCardsUiState().sections.isEmpty())
    }
}
