package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.uiautomator.By
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.Until

/**
 * What the suites that open the **card detail** share: getting to the card, moving between tabs
 * and scrolling down the screen.
 *
 * It lives here and is not copied into each class because these helpers are exactly what breaks
 * when the screen is redesigned, and then they must be fixed in ONE place. It happened when the
 * tabs were redesigned: the attachments tab stopped being called «Attachments» and every `By.desc`
 * that looked for it started failing with «the tab does not exist».
 */
abstract class CardDetailE2EBase : BaseE2ETest() {

    protected companion object {
        const val TIMEOUT = 5_000L
        const val LONG_TIMEOUT = 10_000L
    }

    // ==================== NAVIGATION ====================

    protected fun navigateToDeck() {
        val deckButton = device.wait(Until.findObject(By.textContains("Deck")), TIMEOUT)
        deckButton?.click()
        waitFor(3000)
    }

    /**
     * Opens a board from the list.
     *
     * Waits for the list to have SOMETHING before searching: right after launch the app tries to
     * sync, and **without a network that call takes a while to give up**. The first test of a run
     * used to find the list still empty and fail with «the board does not exist» when it was
     * perfectly fine in the cache. The following tests passed.
     */
    protected fun openBoard(boardName: String) {
        device.wait(Until.hasObject(By.textContains("member")), LONG_TIMEOUT)
        val board = findBoardScrolling(boardName)
            ?: throw AssertionError("Could not find board: $boardName")
        board.click()
        waitFor(3000)
    }

    protected fun navigateToBoard(boardName: String) = openDeckBoard(boardName)

    /**
     * Opens the detail through the card's ⋮ menu → «Card details».
     *
     * Tapping the card directly does NOT work from UiAutomator: the `dragAfterLongPress` gesture of
     * the board drag & drop swallows the pointer events.
     */
    protected fun openCardDetail(cardName: String, attempts: Int = 2) {
        repeat(attempts) { attempt ->
            openCardMenu(cardName)
            clickMenuItem("Card details")
            // Check that the detail OPENED instead of carrying on as if it had.
            //
            // `clickMenuItem` taps with `?.click()`: if the menu never showed up, nothing happens and
            // the test stays **on the board**. There the assertions fail for the wrong reason: a
            // test looking for «2026» fails because the board row draws the date as «11/02», with
            // no year, so the failure says «the due date is not visible» when the card never
            // even opened.
            if (device.wait(Until.hasObject(By.res("card_tab_details")), TIMEOUT)) {
                waitFor(1000)
                return
            }
            if (attempt < attempts - 1) device.waitForIdle(1_000)
        }
        throw AssertionError(
            "The detail of «$cardName» never opened: the Details tab does not show up after " +
                "«Card details». It is usually the ⋮ menu, which closes if the column recomposes."
        )
    }

    /** Like [openCardDetail], but scrolling the column down if the card is below the edge. */
    protected fun openCardDetailWithScroll(cardName: String, maxScrolls: Int = 5) {
        if (device.findObject(By.text(cardName)) != null) {
            openCardDetail(cardName)
            return
        }
        repeat(maxScrolls) {
            scrollDownInDetail()
            if (device.findObject(By.text(cardName)) != null) {
                openCardDetail(cardName)
                return
            }
        }
        throw AssertionError("Could not find card: $cardName after scrolling")
    }

    /** Moves to the next stack of the board. */
    protected fun swipeToNextStack() {
        device.swipe(
            device.displayWidth * 3 / 4, device.displayHeight / 2,
            device.displayWidth / 4, device.displayHeight / 2,
            10
        )
        waitFor(1500)
    }

    /**
     * Opens the ⋮ menu of a card.
     *
     * It is retried because the `UiObject2` **goes stale**: between locating the title and reading
     * its bounds the column recomposes and `StaleObjectException` is thrown, which says nothing
     * about what is actually wrong. `SettingsAccountE2ETest` takes the same care when tapping.
     */
    protected fun openCardMenu(cardName: String, attempts: Int = 3) {
        // With an own column (or a seeded column pinned in `activeColumn`), the ⋮ is searched
        // INSIDE it and the menu is checked to have opened: see BaseE2ETest.openCardMenuInColumn.
        if (activeColumn != null) {
            openCardMenuInColumn(cardName, attempts = attempts)
            return
        }
        waitFor(500)
        repeat(attempts) { attempt ->
            try {
                // Scroll the list down before giving up: the stack column is lazy and a card
                // below the edge does not exist in the tree.
                var cardTitle = findInColumn(By.text(cardName))
                    ?: throw AssertionError("Could not find card: $cardName even after scrolling the column")

                // If the card falls in the bottom strip, **scroll it up before tapping**.
                //
                // Since the action bar floats, the list passes UNDER it: a card there still exists
                // in the tree and its bounds are correct, but the tap goes to the bar, which is on
                // top. It happened with «Active With Due» on a phone: the ⋮ was at y=2213 and the
                // tap opened the FAB's «Add List» dialog.
                if (cardTitle.visibleBounds.centerY() > device.displayHeight * 0.78) {
                    device.swipe(
                        device.displayWidth / 3, device.displayHeight * 70 / 100,
                        device.displayWidth / 3, device.displayHeight * 45 / 100,
                        10
                    )
                    waitFor(800)
                    cardTitle = findInColumn(By.text(cardName))
                        ?: throw AssertionError("Could not find card: $cardName after scrolling it up")
                }

                val cardBounds = cardTitle.visibleBounds
                val menuButton = device.findObjects(By.desc("Card options")).firstOrNull { menuBtn ->
                    Math.abs(menuBtn.visibleBounds.centerY() - cardBounds.centerY()) < 80
                } ?: throw AssertionError("Could not find 'Card options' button for card: $cardName")
                menuButton.click()
                waitFor(1000)
                return
            } catch (e: StaleObjectException) {
                if (attempt == attempts - 1) throw e
                device.waitForIdle(1_000)
            }
        }
    }

    /**
     * Searches inside a **column** of the board, scrolling down by hand.
     *
     * It does not use `findScrolling`: that one goes through `By.scrollable(true)`, which returns
     * the FIRST scrollable container, and on the board that is the **horizontal carousel** of
     * columns. Asking it for `Direction.DOWN` moves nothing, so a newly created card (which is
     * born at the end of the column) never showed up no matter how many times it was retried.
     */
    protected fun findInColumn(
        selector: androidx.test.uiautomator.BySelector,
        maxScrolls: Int = 8,
    ): androidx.test.uiautomator.UiObject2? {
        device.findObject(selector)?.let { return it }
        // First scroll all the way UP and then sweep down. Just scrolling down only finds what is
        // below: if the column was left scrolled by a previous test, a card at the top
        // («Active Assigned») never showed up.
        repeat(maxScrolls) {
            device.swipe(
                device.displayWidth / 3, device.displayHeight * 40 / 100,
                device.displayWidth / 3, device.displayHeight * 75 / 100,
                10
            )
            device.waitForIdle(400)
        }
        device.findObject(selector)?.let { return it }
        repeat(maxScrolls) {
            device.swipe(
                device.displayWidth / 3, device.displayHeight * 75 / 100,
                device.displayWidth / 3, device.displayHeight * 40 / 100,
                10
            )
            device.waitForIdle(800)
            device.findObject(selector)?.let { return it }
        }
        return null
    }

    protected fun clickMenuItem(menuText: String) {
        device.wait(Until.findObject(By.textContains(menuText)), TIMEOUT)?.click()
        waitFor(1000)
    }

    protected fun closeCardDetail() {
        val backButton = device.wait(Until.findObject(By.desc("Back")), TIMEOUT)
            ?: throw AssertionError("Could not find Back button")
        backButton.click()
        waitFor(1500)
    }

    // ==================== INSIDE THE DETAIL ====================

    /**
     * Selects a tab **by its `testTag`**, not by the `contentDescription`.
     *
     * The tag (`card_tab_files`) does not change when the label the user sees changes, which is
     * what broke these tests last time.
     */
    protected fun selectTab(tabName: String) {
        val tag = "card_tab_${tabName.lowercase()}"
        val tab = device.wait(Until.findObject(By.res(tag)), TIMEOUT)
            ?: throw AssertionError("Could not find tab: $tabName ($tag)")
        tab.click()
        waitFor(1500)
    }

    protected fun scrollDownInDetail() {
        device.swipe(
            device.displayWidth / 2, device.displayHeight * 3 / 4,
            device.displayWidth / 2, device.displayHeight / 4,
            10
        )
        waitFor(500)
    }

    protected fun scrollUpInDetail() {
        device.swipe(
            device.displayWidth / 2, device.displayHeight / 4,
            device.displayWidth / 2, device.displayHeight * 3 / 4,
            10
        )
        waitFor(500)
    }

    /**
     * Waits up to [timeoutMs] for an exact text to show up on screen.
     *
     * A deadline is needed, not a fixed `sleep`, for writes **without a network**: the repository
     * tries the PUT first and only writes locally when the call gives up, so the new value takes
     * about six seconds to show up on screen (measured: 6.03 s).
     *
     * It deliberately looks WITHOUT scrolling: an earlier version scrolled down on every round and
     * within twenty seconds reached the end of the description, leaving the very row it was
     * waiting for off screen. [findTextWithScroll] exists for that; this one is for a value that
     * changes where it is.
     */
    protected fun waitForText(text: String, timeoutMs: Long = 20_000): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            clearA11yCache()
            if (device.findObject(By.text(text)) != null) return true
            device.waitForIdle(500)
        }
        return false
    }

    /**
     * Is this `testTag` visible, scrolling up first in case the tab was left scrolled?
     *
     * Each tab keeps its own scroll, so when going back to *Details* from another tab the page may
     * still be where it was left and the attributes panel stay above, off screen. Searching
     * without moving gave a failure saying «it is not there» when it was simply not in view.
     */
    protected fun findResScrollingUp(tag: String, maxScrolls: Int = 3): Boolean {
        if (device.findObject(By.res(tag)) != null) return true
        repeat(maxScrolls) {
            scrollUpInDetail()
            if (device.findObject(By.res(tag)) != null) return true
        }
        return false
    }

    /** Like [waitForText] but by substring: waits in place, without scrolling. */
    protected fun waitForTextContains(text: String, timeoutMs: Long = 20_000): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            clearA11yCache()
            if (device.findObject(By.textContains(text)) != null) return true
            device.waitForIdle(500)
        }
        return false
    }

    /** Is this exact text visible, scrolling down if needed? */
    protected fun findTextWithScroll(text: String, maxScrolls: Int = 3): Boolean {
        if (device.findObject(By.text(text)) != null) return true
        repeat(maxScrolls) {
            scrollDownInDetail()
            if (device.findObject(By.text(text)) != null) return true
        }
        return false
    }

    /** Is any text containing this visible, scrolling down if needed? */
    protected fun findTextContainsWithScroll(text: String, maxScrolls: Int = 3): Boolean {
        if (device.findObject(By.textContains(text)) != null) return true
        repeat(maxScrolls) {
            scrollDownInDetail()
            if (device.findObject(By.textContains(text)) != null) return true
        }
        return false
    }
}
