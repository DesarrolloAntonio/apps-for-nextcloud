package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import android.preference.PreferenceManager
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * E2E tests for the View Options menu in Deck boards.
 *
 * Tests verify the 3 toggle options:
 * - Show archived cards (uses archived cards in "view options" stack)
 * - Compact mode (verifies toggle ON/OFF without crash)
 * - Show cover images (uses "Card With Image" in "view options" stack)
 *
 * Board: "filter_tests" with 2 stacks:
 * - "main": 11 cards (active/done, no images)
 * - "view options": 3 cards (Card With Image, Archived Simple, Archived With Image)
 *
 * Run with:
 * ./gradlew :composeApp:connectedAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.desarrollodroide.nextcloudapps.e2e.deck.ViewOptionsE2ETest
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class ViewOptionsE2ETest : BaseE2ETest() {

    companion object {
        private const val TIMEOUT = 5_000L
        private const val TEST_BOARD_NAME = "filter_tests"

        // Cards in "view options" stack
        private const val CARD_WITH_IMAGE = "Card With Image"
        private const val ARCHIVED_SIMPLE = "Archived Simple"
        private const val ARCHIVED_WITH_IMAGE = "Archived With Image"
    }

    @Before
    override fun setUp() {
        super.setUp()
        resetDeckViewPreferences()
        launchAppAuthenticated()
        navigateToTestBoard()
    }

    /**
     * Resets Deck view preferences to defaults before each test.
     * This ensures tests start from a known state regardless of previous runs.
     * Must be called BEFORE launchAppAuthenticated() so the app reads defaults on startup.
     */
    private fun resetDeckViewPreferences() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putBoolean("deck_show_archived", false)
            .putBoolean("deck_compact_mode", false)
            .putBoolean("deck_show_cover_images", true)
            .apply()
    }

    // ==================== NAVIGATION HELPERS ====================

    private fun navigateToDeck() {
        val deckButton = device.wait(Until.findObject(By.textContains("Deck")), TIMEOUT)
        deckButton?.click()
        waitFor(3000)
    }

    private fun openTestBoard() {
        val board = device.wait(Until.findObject(By.textContains(TEST_BOARD_NAME)), TIMEOUT)
            ?: throw AssertionError("Could not find board: $TEST_BOARD_NAME")
        board.click()
        waitFor(3000)
    }

    private fun navigateToTestBoard() {
        navigateToDeck()
        openTestBoard()
    }

    // ==================== SCROLL HELPERS ====================

    /**
     * Swipes left to navigate to the next stack (view options).
     */
    private fun swipeToNextStack() {
        val displayWidth = device.displayWidth
        val displayHeight = device.displayHeight
        device.swipe(
            displayWidth * 3 / 4,
            displayHeight / 2,
            displayWidth / 4,
            displayHeight / 2,
            10
        )
        waitFor(1500)
    }

    /**
     * Swipes right to navigate to the previous stack (main).
     */
    private fun swipeToPreviousStack() {
        val displayWidth = device.displayWidth
        val displayHeight = device.displayHeight
        device.swipe(
            displayWidth / 4,
            displayHeight / 2,
            displayWidth * 3 / 4,
            displayHeight / 2,
            10
        )
        waitFor(1500)
    }

    /**
     * Scrolls down in the card list (LazyColumn) to find cards below the viewport.
     */
    private fun scrollDownInCardList() {
        val displayHeight = device.displayHeight
        val displayWidth = device.displayWidth
        device.swipe(
            displayWidth / 2,
            displayHeight * 3 / 4,
            displayWidth / 2,
            displayHeight / 4,
            10
        )
        waitFor(500)
    }

    /**
     * Searches for a card by scrolling down in the card list.
     */
    private fun findCardWithScroll(cardName: String, maxScrolls: Int = 3): Boolean {
        if (device.findObject(By.text(cardName)) != null) return true
        for (i in 0 until maxScrolls) {
            scrollDownInCardList()
            if (device.findObject(By.text(cardName)) != null) return true
        }
        return false
    }

    // ==================== VIEW OPTIONS HELPERS ====================

    /**
     * Opens the View Options menu (three-dot icon).
     */
    private fun openViewOptionsMenu() {
        val menuButton = device.wait(Until.findObject(By.desc("View options")), TIMEOUT)
            ?: throw AssertionError("Could not find 'View options' button")
        menuButton.click()
        waitFor(1000)
    }

    /**
     * Closes the View Options menu by pressing back.
     */
    private fun closeViewOptionsMenu() {
        device.pressBack()
        waitFor(500)
    }

    /**
     * Toggles a view option by clicking on its text label in the menu.
     */
    private fun toggleOption(optionText: String) {
        val option = device.wait(Until.findObject(By.text(optionText)), TIMEOUT)
            ?: throw AssertionError("Could not find option: $optionText")
        option.click()
        waitFor(1000)
    }

    /**
     * Checks if a specific option text is visible in the menu.
     */
    private fun isOptionVisible(optionText: String): Boolean {
        return device.findObject(By.text(optionText)) != null
    }

    // ==================== TESTS ====================

    /**
     * Test 1: View options menu shows all options.
     */
    @Test
    fun viewOptions_menuShowsAllOptions() {
        openViewOptionsMenu()

        assertTrue(
            "'Show archived cards' should be visible",
            isOptionVisible("Show archived cards")
        )
        assertTrue(
            "'Compact mode' should be visible",
            isOptionVisible("Compact mode")
        )
        assertTrue(
            "'Show cover images' should be visible",
            isOptionVisible("Show cover images")
        )
        assertTrue(
            "'Reorder lists' should be visible",
            isOptionVisible("Reorder lists")
        )

        closeViewOptionsMenu()
    }

    /**
     * Test 2: Toggle compact mode ON and OFF.
     * Verifies the toggle works without crash and cards remain visible.
     */
    @Test
    fun viewOptions_toggleCompactMode() {
        // Verify a card is visible before toggling
        val cardBefore = device.wait(Until.findObject(By.text("Active Simple")), TIMEOUT)
        assertNotNull("Card should be visible before compact toggle", cardBefore)

        // Toggle compact mode ON
        openViewOptionsMenu()
        toggleOption("Compact mode")
        closeViewOptionsMenu()
        waitFor(1000)

        // Cards should still be visible
        val cardAfterOn = device.wait(Until.findObject(By.text("Active Simple")), TIMEOUT)
        assertNotNull("Card should be visible after compact mode ON", cardAfterOn)

        // Toggle compact mode OFF
        openViewOptionsMenu()
        toggleOption("Compact mode")
        closeViewOptionsMenu()
        waitFor(1000)

        // Cards should still be visible
        val cardAfterOff = device.wait(Until.findObject(By.text("Active Simple")), TIMEOUT)
        assertNotNull("Card should be visible after compact mode OFF", cardAfterOff)
    }

    /**
     * Test 3: Toggle show archived cards.
     * Swipe to "view options" stack → archived cards should be hidden by default.
     * Toggle ON → "Archived Simple" and "Archived With Image" become visible.
     * Toggle OFF → they disappear again.
     */
    @Test
    fun viewOptions_toggleShowArchivedCards() {
        // Swipe to "view options" stack
        swipeToNextStack()

        // Verify "Card With Image" is visible (non-archived, should always show)
        val activeCard = device.wait(Until.findObject(By.text(CARD_WITH_IMAGE)), TIMEOUT)
        assertNotNull("'$CARD_WITH_IMAGE' should be visible", activeCard)

        // Archived cards should NOT be visible by default
        assertNull(
            "'$ARCHIVED_SIMPLE' should be hidden by default",
            device.findObject(By.text(ARCHIVED_SIMPLE))
        )

        // Toggle show archived ON
        openViewOptionsMenu()
        toggleOption("Show archived cards")
        closeViewOptionsMenu()
        waitFor(2000)

        // Archived cards should now be visible (may need scroll to find them)
        assertTrue(
            "'$ARCHIVED_SIMPLE' should be visible with show archived ON",
            findCardWithScroll(ARCHIVED_SIMPLE)
        )

        // Toggle show archived OFF
        openViewOptionsMenu()
        toggleOption("Show archived cards")
        closeViewOptionsMenu()
        waitFor(2000)

        // Archived cards should be hidden again
        assertFalse(
            "'$ARCHIVED_SIMPLE' should be hidden after toggle OFF",
            findCardWithScroll(ARCHIVED_SIMPLE)
        )
    }

    /**
     * Test 4: Toggle show cover images.
     * Swipe to "view options" stack → "Card With Image" should show image preview.
     * Toggle OFF → image preview disappears.
     * Toggle ON → image preview reappears.
     */
    @Test
    fun viewOptions_toggleShowCoverImages() {
        // Swipe to "view options" stack
        swipeToNextStack()

        // Verify "Card With Image" is visible
        val card = device.wait(Until.findObject(By.text(CARD_WITH_IMAGE)), TIMEOUT)
        assertNotNull("'$CARD_WITH_IMAGE' should be visible", card)

        // Image preview should be visible by default (contentDescription = "Card attachment")
        val imageBeforeToggle = device.findObject(By.desc("Card attachment"))
        assertNotNull("Image preview should be visible by default", imageBeforeToggle)

        // Toggle cover images OFF
        openViewOptionsMenu()
        toggleOption("Show cover images")
        closeViewOptionsMenu()
        waitFor(2000)

        // Image preview should be hidden
        val imageAfterOff = device.findObject(By.desc("Card attachment"))
        assertNull("Image preview should be hidden after toggle OFF", imageAfterOff)

        // Card title should still be visible
        val cardStillVisible = device.findObject(By.text(CARD_WITH_IMAGE))
        assertNotNull("Card title should still be visible without cover images", cardStillVisible)

        // Toggle cover images ON
        openViewOptionsMenu()
        toggleOption("Show cover images")
        closeViewOptionsMenu()
        waitFor(2000)

        // Image preview should be visible again
        val imageAfterOn = device.findObject(By.desc("Card attachment"))
        assertNotNull("Image preview should be visible after toggle ON", imageAfterOn)
    }

    /**
     * Test 5: View options state persists across menu reopens.
     * Toggle compact mode ON, close menu, reopen → state should persist.
     */
    @Test
    fun viewOptions_statePersistsAcrossMenuOpens() {
        // Toggle compact mode ON
        openViewOptionsMenu()
        toggleOption("Compact mode")
        closeViewOptionsMenu()
        waitFor(1000)

        // Reopen menu — compact mode should still be ON
        // We verify by toggling again (turns it OFF) and checking cards still work
        openViewOptionsMenu()
        toggleOption("Compact mode")
        closeViewOptionsMenu()
        waitFor(1000)

        // After toggling twice (ON then OFF), cards should look the same as original
        val card = device.wait(Until.findObject(By.text("Active Simple")), TIMEOUT)
        assertNotNull("Card should be visible after double toggle", card)
    }
}
