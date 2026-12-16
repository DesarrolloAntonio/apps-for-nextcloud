package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The ⋮ menu of the cards in *Upcoming cards*.
 *
 * The reference is **the web UI**: at `/index.php/apps/deck/upcoming` every card has a menu with 8 active
 * actions. This checks that the ⋮ **opens** and offers those entries. The full list is required: checking only
 * that "the menu appears" would let an entry with an empty handler through.
 *
 * *Change card color* is the only one not required: this menu does not offer it.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class UpcomingCardsMenuE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val LIST_TIMEOUT = 25_000L

        const val HOME_TILE_DECK = "home_tile_deck"
        const val UPCOMING_ENTRY = "deck_upcoming_entry"
        const val CARD_MENU = "deck_card_menu"

        /** The entries the web offers and the app must wire up. */
        val EXPECTED_ITEMS = listOf(
            "deck_card_menu_card_details",
            "deck_card_menu_edit_title",
            "deck_card_menu_assign_to_me",
            "deck_card_menu_mark_as_done",
            "deck_card_menu_move_copy_card",
            "deck_card_menu_archive_card",
            "deck_card_menu_delete_card"
        )
    }

    private fun openUpcoming() {
        assertNotNull(
            "The Deck tile is not visible in Home ($HOME_TILE_DECK). If no other identifier shows " +
                "up either, suspect testTagsAsResourceId in MainActivity.",
            device.wait(Until.findObject(By.res(HOME_TILE_DECK)), TIMEOUT)
        )
        device.findObject(By.res(HOME_TILE_DECK))?.click()

        assertNotNull(
            "The 'Upcoming cards' entry is not visible in the board list",
            device.wait(Until.findObject(By.res(UPCOMING_ENTRY)), LIST_TIMEOUT)
        )
        device.findObject(By.res(UPCOMING_ENTRY))?.click()
    }

    /** Waits for at least one ⋮ to show up, i.e. for the list to bring cards. */
    private fun waitForCards(): Boolean {
        val deadline = System.currentTimeMillis() + LIST_TIMEOUT
        while (System.currentTimeMillis() < deadline) {
            if (device.findObjects(By.res(CARD_MENU)).isNotEmpty()) return true
            waitFor(500)
        }
        return false
    }

    @Test
    fun upcoming_cardMenuOpensAndHasTheWebActions() {
        launchAppAuthenticated()
        openUpcoming()

        val hasCards = waitForCards()
        // The screenshot goes BEFORE the assertion: if there are no cards, what matters is seeing
        // what was on screen, and an assert that fires first would lose it.
        takeScreenshot("upcoming_lista")
        assertTrue(
            "Upcoming cards drew no card with a menu. The test account has cards with a date " +
                "(seen on the web), so this is a loading failure.",
            hasCards
        )

        // Look it up again right before tapping: the list recomposes when loading finishes and the
        // earlier reference goes stale (StaleObjectException).
        device.findObjects(By.res(CARD_MENU)).first()
        device.findObject(By.res(CARD_MENU))?.click()

        val missing = EXPECTED_ITEMS.filter {
            device.wait(Until.findObject(By.res(it)), 2_000) == null
        }
        takeScreenshot("upcoming_menu")

        assertTrue(
            "The ⋮ menu of Upcoming cards lacks these entries, which the web has: $missing",
            missing.isEmpty()
        )
    }
}
