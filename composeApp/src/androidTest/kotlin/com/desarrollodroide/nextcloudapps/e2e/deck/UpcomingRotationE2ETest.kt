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
 * ## Background
 *
 * While reproducing the same problem on the login screen it turned out the bug was not in the
 * login: `UpcomingCardsViewModel` was the other `factory { }` requested with `koinInject()`, so it
 * was not tied to the `ViewModelStore` either and died with the Activity. It hurts twice as much
 * here, because its `init` walks **all** boards to fill the screen from a cold start: every
 * rotation repeated the whole round against the server.
 *
 * ## The oracle
 *
 * The collapsed sections (`_expandedSections`). It is the only state of this screen that the user
 * changes by hand and that cannot be rebuilt from the server: if after rotating they are all open
 * again, there is a new ViewModel. Checking that «cards still show up» would not work: they would
 * come back anyway, just reloaded.
 *
 * The chevron of each header is described as `Collapse` when the section is open and `Expand`
 * when it is collapsed, so the assertion reads directly.
 *
 * ## What was measured
 *
 * On the emulator, with the fix in place: the section stays collapsed after rotating and the
 * rotation fires **0** API requests. With the fix reverted: the section opens again and **6**
 * requests go out.
 *
 * With the fix reverted this test also fails, but **earlier**, in the collapse `assert` rather
 * than the rotation one: without `viewModel { }` the toggle does not even collapse reliably. That
 * fits each recomposition possibly talking to a different instance, but that is not proven; what
 * is proven is the paragraph above.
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
     * Waits for the list to **stop growing**. `loadCardsOfEveryBoard` fills it board by board, so
     * leaving as soon as the first card shows up leaves the test interacting with a screen that is
     * still recomposing, which is where the differing results between runs came from.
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

        // The oracle is **how many headers stay collapsed**. Visible cards are no use: the
        // neighbouring section has 47 and fills the screen anyway. The chevron does publish
        // `Expand` when collapsed; what was needed was waiting for the list to stop growing,
        // because until then the headers recompose under the test's feet.
        assertEquals(
            "Some sections were already collapsed on entry; the test starts with all of them open",
            0,
            device.findObjects(By.desc(COLLAPSED)).size
        )
        device.findObject(By.desc(EXPANDED))?.click()
        waitFor(1_500)
        takeScreenshot("upcoming_after_collapse")
        assertEquals(
            "Tapping the header did not collapse the section",
            1,
            device.findObjects(By.desc(COLLAPSED)).size
        )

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
                "(is it `factory` + `koinInject()` again?). Measured on the emulator: without the " +
                "fix the rotation also fires 6 API requests; with it, 0.",
            1,
            device.findObjects(By.desc(COLLAPSED)).size
        )
    }
}
