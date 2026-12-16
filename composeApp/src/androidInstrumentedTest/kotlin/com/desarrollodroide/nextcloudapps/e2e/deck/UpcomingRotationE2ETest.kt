package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Rotating the screen in *Upcoming cards* must not undo what the user collapsed.
 *
 * `UpcomingCardsViewModel` has to be tied to the `ViewModelStore` (`viewModel { }` + `koinViewModel()`). As a
 * `factory { }` requested with `koinInject()` it would die with the Activity, and its `init` walks **all**
 * boards to fill the screen: every rotation would repeat the whole round against the server.
 *
 * ## The oracle
 *
 * The collapsed sections (`_expandedSections`). It is the only state of this screen that the user changes by
 * hand and that cannot be rebuilt from the server: if after rotating they are all open again, there is a new
 * ViewModel. Checking that "cards still show up" would not work: they would come back anyway, just reloaded.
 *
 * The chevron of each header is described as `Collapse` when the section is open and `Expand` when it is
 * collapsed, so the assertion reads directly.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class UpcomingRotationE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val LIST_TIMEOUT = 25_000L
        const val HOME_TILE_DECK = "home_tile_deck"
        const val UPCOMING_ENTRY = "deck_upcoming_entry"
        const val CARD_MENU = "deck_card_menu"
        const val EXPANDED = "Collapse"
        const val COLLAPSED = "Expand"
    }

    @After
    fun restoreOrientation() {
        device.setOrientationNatural()
        device.unfreezeRotation()
        expandAllSections()
    }

    private fun openUpcoming() {
        assertNotNull(
            "The Deck tile is not visible in Home ($HOME_TILE_DECK)",
            device.wait(Until.findObject(By.res(HOME_TILE_DECK)), TIMEOUT)
        )
        device.findObject(By.res(HOME_TILE_DECK))?.click()

        assertNotNull(
            "The 'Upcoming cards' entry is not visible in the board list",
            device.wait(Until.findObject(By.res(UPCOMING_ENTRY)), LIST_TIMEOUT)
        )
        device.findObject(By.res(UPCOMING_ENTRY))?.click()
    }

    /**
     * Waits for the list to **stop growing**. `loadCardsOfEveryBoard` fills it board by board, so leaving as
     * soon as the first card shows up leaves the test interacting with a screen that is still recomposing.
     */
    private fun waitForCardsToSettle(): Int {
        var previous = -1
        var timesEqual = 0
        val deadline = System.currentTimeMillis() + LIST_TIMEOUT * 2
        while (System.currentTimeMillis() < deadline) {
            val n = device.findObjects(By.res(CARD_MENU)).size
            if (n > 0 && n == previous) {
                if (++timesEqual >= 3) return n
            } else {
                timesEqual = 0
            }
            previous = n
            waitFor(1_000)
        }
        return maxOf(previous, 0)
    }

    /** The app remembers the collapsed sections between launches, so a run that fails halfway leaves one for the next. */
    private fun expandAllSections() {
        repeat(6) {
            val collapsed = device.findObject(By.desc(COLLAPSED)) ?: return
            collapsed.click()
            waitFor(1_000)
        }
    }

    @Test
    fun upcoming_onRotation_keepsSectionsCollapsed() {
        launchAppAuthenticated()
        openUpcoming()

        val cardsOnEntry = waitForCardsToSettle()
        takeScreenshot("upcoming_lista")
        assertTrue(
            "Upcoming cards drew no cards, so there are no sections to collapse",
            cardsOnEntry > 0
        )

        // The oracle is **how many headers stay collapsed** (their chevron says `Expand`). Visible cards are no
        // use: the neighbouring section fills the screen anyway.
        expandAllSections()
        device.findObject(By.desc(EXPANDED))?.click()
        assertTrue(
            "Tapping the header did not collapse the section",
            device.wait(Until.hasObject(By.desc(COLLAPSED)), TIMEOUT)
        )
        takeScreenshot("upcoming_after_collapse")

        val widthBefore = device.displayWidth
        device.setOrientationLeft()
        device.waitForIdle(TIMEOUT)
        assertNotEquals(
            "The screen never rotated, so the test proved nothing",
            widthBefore.toLong(),
            device.displayWidth.toLong()
        )
        // Deliberately generous margin: if the ViewModel were recreated, it would walk the boards
        // again and the list would take a while to reappear. Without waiting, the test would pass
        // only because the reload had not arrived yet.
        waitFor(8_000)
        takeScreenshot("upcoming_landscape")

        assertEquals(
            "Rotating re-opened the section that was collapsed. " +
                "UpcomingCardsViewModel does not survive the Activity being recreated " +
                "(is it `factory` + `koinInject()` again?).",
            1,
            device.findObjects(By.desc(COLLAPSED)).size
        )
    }
}
