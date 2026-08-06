package com.desarrollodroide.nextcloudapps.feature.deck.ui

import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.searchBoard
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.testCard
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.testLabel
import com.desarrollodroide.nextcloudapps.feature.deck.viewmodel.testStack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BoardSearchTest {

    private val board = listOf(
        testStack(
            id = 10,
            title = "Backlog",
            cards = listOf(
                testCard(id = 1, title = "Redesign the menus", stackId = 10),
                testCard(id = 2, title = "Fix the FAB", description = "The design is off", stackId = 10)
            )
        ),
        testStack(
            id = 20,
            title = "Design review",
            cards = listOf(
                testCard(id = 3, title = "Ship it", stackId = 20)
            )
        )
    )

    @Test
    fun given_blank_query_expect_no_results() {
        val results = searchBoard(board, "   ")
        assertTrue(results.isEmpty)
    }

    @Test
    fun given_query_expect_cards_and_lists_matched_separately() {
        val results = searchBoard(board, "design")

        assertEquals(listOf(20), results.lists.map { it.stackId })
        assertEquals(1, results.lists.single().cardCount)
        // "Redesign the menus" (título) y "Fix the FAB" (descripción). "Ship it" no casa
        // aunque su columna sí: una columna que casa no arrastra a sus tarjetas.
        assertEquals(listOf(1, 2), results.cards.map { it.card.id })
    }

    @Test
    fun given_title_and_description_matches_expect_title_matches_first() {
        val results = searchBoard(
            listOf(
                testStack(
                    id = 10,
                    cards = listOf(
                        testCard(id = 1, title = "Nothing here", description = "mentions sync", stackId = 10),
                        testCard(id = 2, title = "Sync the board", stackId = 10)
                    )
                )
            ),
            "sync"
        )

        assertEquals(listOf(2, 1), results.cards.map { it.card.id })
        assertTrue(results.cards.first().matchedTitle)
    }

    @Test
    fun given_label_match_expect_card_found() {
        val results = searchBoard(
            listOf(
                testStack(
                    id = 10,
                    cards = listOf(
                        testCard(id = 1, title = "Nothing here", stackId = 10).copy(
                            labels = listOf(testLabel(title = "urgent"))
                        )
                    )
                )
            ),
            "urg"
        )

        assertEquals(listOf(1), results.cards.map { it.card.id })
    }

    @Test
    fun given_a_hit_expect_its_list_reported_so_the_result_can_be_placed() {
        val hit = searchBoard(board, "Ship it").cards.single()

        assertEquals(20, hit.stackId)
        assertEquals("Design review", hit.stackTitle)
    }

    @Test
    fun given_query_expect_case_insensitive_match() {
        assertEquals(1, searchBoard(board, "REDESIGN").cards.size)
    }
}
