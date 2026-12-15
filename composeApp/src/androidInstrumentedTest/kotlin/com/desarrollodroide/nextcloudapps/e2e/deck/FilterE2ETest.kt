package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * E2E tests for the Filter system in Deck boards.
 *
 * Tests verify that the filter panel correctly filters cards by:
 * - Status (All / Active / Completed / Archived)
 * - Tags (Bug, Feature — OR logic within tags)
 * - Assigned Users (OR logic within users)
 * - Due Date (No due date)
 * - Combined filters (AND logic between categories)
 *
 * Uses the "filter_tests" board (for its labels Bug/Feature), but every test seeds its OWN column
 * `QA_E2E_Filter_<n>` through the Deck API with the 11 cards below and deletes it in tearDown (see
 * [DeckTestApi]). The UI side is read-only.
 *
 * Board setup: see E2E_SERVER_SETUP.md and filter_tests.json
 *
 * Run with:
 * ./gradlew :composeApp:connectedAndroidTest \
 * -Pandroid.testInstrumentationRunnerArguments.class=com.desarrollodroide.nextcloudapps.e2e.deck.FilterE2ETest
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class FilterE2ETest : BaseE2ETest() {

    companion object {
        private const val TIMEOUT = 5_000L
        private const val LONG_TIMEOUT = 10_000L
        private const val TEST_BOARD_NAME = "filter_tests"
        private const val MAX_SCROLL_ATTEMPTS = 5

        // Card names as configured on the server
        private const val ACTIVE_SIMPLE = "QF Active Simple"
        private const val ACTIVE_BUG = "QF Active Bug"
        private const val ACTIVE_FEATURE = "QF Active Feature"
        private const val ACTIVE_BOTH_LABELS = "QF Active Both Labels"
        private const val ACTIVE_ASSIGNED = "QF Active Assigned"
        private const val ACTIVE_BUG_ASSIGNED = "QF Active Bug Assigned"
        private const val ACTIVE_WITH_DUE = "QF Active With Due"
        private const val ACTIVE_NO_DUE = "QF Active No Due"
        private const val DONE_SIMPLE = "QF Done Simple"
        private const val DONE_BUG = "QF Done Bug"
        private const val DONE_ASSIGNED = "QF Done Assigned"

        // All 11 cards
        private val ALL_CARDS = listOf(
            ACTIVE_SIMPLE, ACTIVE_BUG, ACTIVE_FEATURE, ACTIVE_BOTH_LABELS,
            ACTIVE_ASSIGNED, ACTIVE_BUG_ASSIGNED, ACTIVE_WITH_DUE, ACTIVE_NO_DUE,
            DONE_SIMPLE, DONE_BUG, DONE_ASSIGNED
        )

        // Active cards (not done)
        private val ACTIVE_CARDS = listOf(
            ACTIVE_SIMPLE, ACTIVE_BUG, ACTIVE_FEATURE, ACTIVE_BOTH_LABELS,
            ACTIVE_ASSIGNED, ACTIVE_BUG_ASSIGNED, ACTIVE_WITH_DUE, ACTIVE_NO_DUE
        )

        // Completed cards (done)
        private val COMPLETED_CARDS = listOf(DONE_SIMPLE, DONE_BUG, DONE_ASSIGNED)

        // Cards with Bug label
        private val BUG_CARDS = listOf(ACTIVE_BUG, ACTIVE_BOTH_LABELS, ACTIVE_BUG_ASSIGNED, DONE_BUG)

        // Cards with Feature label
        private val FEATURE_CARDS = listOf(ACTIVE_FEATURE, ACTIVE_BOTH_LABELS)

        // Cards with Bug OR Feature label
        private val BUG_OR_FEATURE_CARDS = listOf(
            ACTIVE_BUG, ACTIVE_FEATURE, ACTIVE_BOTH_LABELS, ACTIVE_BUG_ASSIGNED, DONE_BUG
        )

        // Cards assigned to user
        private val ASSIGNED_CARDS = listOf(ACTIVE_ASSIGNED, ACTIVE_BUG_ASSIGNED, DONE_ASSIGNED)

        // Cards with no due date (all except Active With Due)
        private val NO_DUE_DATE_CARDS = ALL_CARDS - listOf(ACTIVE_WITH_DUE)
    }

    // ==================== SETUP / TEARDOWN ====================

    @Before
    override fun setUp() {
        super.setUp()
        seedOwnColumn()
        launchAppAuthenticated()
        openDeckBoard(TEST_BOARD_NAME)
        requireColumnShown()
    }

    /**
     * Creates the own column `QA_E2E_Filter_<n>` on `filter_tests` and seeds it through the API with the 11
     * cards of the catalogue (same labels, assignees, due dates and done state as those of "main", with a `QF `
     * prefix so they aren't confused with them). Deleted in `tearDown`.
     *
     * This way the suite does not depend on what other suites leave in "main" (a colour, an extra card…). The
     * filter applies to the whole board, so it also filters "main"; that doesn't matter, only the `QF *` cards
     * are searched for.
     */
    private fun seedOwnColumn() {
        val col = createOwnColumns(TEST_BOARD_NAME).first()
        val b = col.boardId
        val st = col.id
        val bug = DeckTestApi.labelId(b, "Bug")
        val feature = DeckTestApi.labelId(b, "Feature")
        ALL_CARDS.forEachIndexed { i, title ->
            val due = if (title == ACTIVE_WITH_DUE) "2026-02-11T10:34:22+00:00" else null
            val id = DeckTestApi.createCard(b, st, title, order = i, duedate = due)
            if (title in BUG_CARDS) DeckTestApi.assignLabel(b, st, id, bug)
            if (title in FEATURE_CARDS) DeckTestApi.assignLabel(b, st, id, feature)
            if (title in ASSIGNED_CARDS) DeckTestApi.assignUser(b, st, id, E2ETestConfig.username)
            if (title in COMPLETED_CARDS) DeckTestApi.markDone(b, st, id, title)
        }
    }

    // ==================== SCROLL HELPERS ====================

    /**
     * Scrolls down in the card list (LazyColumn).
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
     * Scrolls to the top of the card list.
     */
    private fun scrollToTopOfCardList() {
        val displayHeight = device.displayHeight
        val displayWidth = device.displayWidth
        repeat(3) {
            device.swipe(
                displayWidth / 2,
                displayHeight / 4,
                displayWidth / 2,
                displayHeight * 3 / 4,
                10
            )
            waitFor(300)
        }
    }

    /**
     * Scrolls down inside the filter panel (ModalBottomSheet).
     */
    private fun scrollDownInFilterPanel() {
        val displayHeight = device.displayHeight
        val displayWidth = device.displayWidth
        device.swipe(
            displayWidth / 2,
            displayHeight * 2 / 3,
            displayWidth / 2,
            displayHeight / 3,
            10
        )
        waitFor(500)
    }

    // ==================== NAVIGATION HELPERS ====================

    private fun navigateToDeck() {
        val deckButton = device.wait(Until.findObject(By.textContains("Deck")), TIMEOUT)
        deckButton?.click()
        waitFor(3000)
    }

    private fun openTestBoard() {
        // Wait for the list before scrolling down it: right after launch it arrives from the first sync.
        device.wait(Until.hasObject(By.textContains(TEST_BOARD_NAME)), 20_000)
        val board = findBoardScrolling(TEST_BOARD_NAME)
            ?: throw AssertionError("Could not find board: $TEST_BOARD_NAME")
        board.click()
        waitFor(3000)
    }

    private fun navigateToTestBoard() {
        navigateToDeck()
        openTestBoard()
    }

    // ==================== FILTER PANEL HELPERS ====================

    /**
     * Opens the filter panel by tapping the filter icon in the top bar.
     */
    private fun openFilterPanel() {
        val filterButton = device.wait(Until.findObject(By.desc("Filters")), TIMEOUT)
            ?: throw AssertionError("Could not find filter button")
        filterButton.click()
        waitFor(1500)

        // Verify the filter panel is open
        val filtersTitle = device.wait(Until.hasObject(By.text("Filters")), TIMEOUT)
        assertTrue("Filter panel should be visible", filtersTitle)
    }

    /**
     * Clicks "Apply" to close the filter panel.
     * Scrolls down first to ensure the Apply button is visible.
     */
    private fun applyFilters() {
        // Apply button might be off-screen if we scrolled in the filter panel
        var applyButton = device.findObject(By.text("Apply"))
        if (applyButton == null) {
            scrollDownInFilterPanel()
            waitFor(500)
            applyButton = device.wait(Until.findObject(By.text("Apply")), TIMEOUT)
        }
        applyButton?.click() ?: throw AssertionError("Could not find Apply button")
        waitFor(2000)
    }

    /**
     * Clicks "Clear all" in the filter panel to reset all filters.
     * Scrolls down first to ensure the button is visible.
     */
    private fun clearAllFilters() {
        var clearButton = device.findObject(By.text("Clear all"))
        if (clearButton == null) {
            scrollDownInFilterPanel()
            waitFor(500)
            clearButton = device.wait(Until.findObject(By.text("Clear all")), TIMEOUT)
        }
        clearButton?.click() ?: throw AssertionError("Could not find Clear all button")
        waitFor(1000)
    }

    /**
     * Selects a status filter chip in the filter panel.
     */
    private fun selectStatusFilter(status: String) {
        val statusChip = device.wait(Until.findObject(By.text(status)), TIMEOUT)
            ?: throw AssertionError("Could not find status filter chip: $status")
        statusChip.click()
        waitFor(500)
    }

    /**
     * Toggles a tag filter checkbox in the filter panel.
     */
    private fun toggleTagFilter(tagName: String) {
        val tagItem = device.wait(Until.findObject(By.text(tagName)), TIMEOUT)
            ?: throw AssertionError("Could not find tag filter: $tagName")
        tagItem.click()
        waitFor(500)
    }

    /**
     * Toggles a user filter checkbox in the filter panel.
     */
    private fun toggleUserFilter(userName: String) {
        val userItem = device.wait(Until.findObject(By.textContains(userName)), TIMEOUT)
            ?: throw AssertionError("Could not find user filter: $userName")
        userItem.click()
        waitFor(500)
    }

    /**
     * Selects a due date filter chip in the filter panel.
     * Scrolls down in the filter panel first since due date options are at the bottom.
     */
    private fun selectDueDateFilter(dueDateOption: String) {
        // Due date section is at the bottom of the filter panel — scroll to find it
        var dueDateChip = device.findObject(By.text(dueDateOption))
        if (dueDateChip == null) {
            scrollDownInFilterPanel()
            waitFor(500)
            dueDateChip = device.findObject(By.text(dueDateOption))
        }
        if (dueDateChip == null) {
            // Scroll again in case the panel is very long
            scrollDownInFilterPanel()
            waitFor(500)
            dueDateChip = device.wait(Until.findObject(By.text(dueDateOption)), TIMEOUT)
        }
        dueDateChip?.click() ?: throw AssertionError("Could not find due date filter: $dueDateOption")
        waitFor(500)
    }

    // ==================== CARD VERIFICATION HELPERS ====================

    /**
     * Searches for a card across the entire scrollable card list.
     * Returns true if found anywhere in the list.
     */
    private fun findCardWithScroll(cardName: String): Boolean {
        // Check if visible without scrolling
        if (device.findObject(By.text(cardName)) != null) return true

        // Scroll down progressively to find it
        for (i in 0 until MAX_SCROLL_ATTEMPTS) {
            scrollDownInCardList()
            if (device.findObject(By.text(cardName)) != null) return true
        }
        return false
    }

    /**
     * Asserts that all cards in the expected list are visible (scrolling to find them),
     * and all cards NOT in the expected list are NOT visible anywhere in the list.
     */
    private fun assertVisibleCards(expectedVisible: List<String>) {
        val expectedHidden = ALL_CARDS - expectedVisible.toSet()

        // --- Phase 1: Find all expected visible cards with scroll ---
        scrollToTopOfCardList()
        waitFor(500)

        val found = mutableSetOf<String>()

        for (attempt in 0..MAX_SCROLL_ATTEMPTS) {
            for (cardName in expectedVisible) {
                if (cardName !in found && device.findObject(By.text(cardName)) != null) {
                    found.add(cardName)
                }
            }
            if (found.size == expectedVisible.size) break
            if (attempt < MAX_SCROLL_ATTEMPTS) {
                scrollDownInCardList()
            }
        }

        for (cardName in expectedVisible) {
            assertTrue("Card '$cardName' should be visible", cardName in found)
        }

        // --- Phase 2: Verify hidden cards are NOT found anywhere ---
        scrollToTopOfCardList()
        waitFor(500)

        val hiddenButFound = mutableSetOf<String>()

        for (attempt in 0..MAX_SCROLL_ATTEMPTS) {
            for (cardName in expectedHidden) {
                if (device.findObject(By.text(cardName)) != null) {
                    hiddenButFound.add(cardName)
                }
            }
            if (attempt < MAX_SCROLL_ATTEMPTS) {
                scrollDownInCardList()
            }
        }

        for (cardName in expectedHidden) {
            assertFalse("Card '$cardName' should be hidden", cardName in hiddenButFound)
        }
    }

    // ==================== TESTS ====================

    /**
     * Test 1: Default state — all cards visible (status = ALL).
     * No filters applied, all 11 cards should be visible.
     */
    @Test
    fun filter_defaultShowsAllCards() {
        assertVisibleCards(ALL_CARDS)
    }

    /**
     * Test 2: Filter by Status = Active.
     * Only the 8 active cards should be visible (not done, not archived).
     */
    @Test
    fun filter_statusActive_showsOnlyActiveCards() {
        openFilterPanel()
        selectStatusFilter("Active")
        applyFilters()

        assertVisibleCards(ACTIVE_CARDS)
    }

    /**
     * Test 3: Filter by Status = Completed.
     * Only the 3 done cards should be visible.
     */
    @Test
    fun filter_statusCompleted_showsOnlyDoneCards() {
        openFilterPanel()
        selectStatusFilter("Completed")
        applyFilters()

        assertVisibleCards(COMPLETED_CARDS)
    }

    /**
     * Test 4: Filter by Tag = Bug.
     * Cards with Bug label: Active Bug, Active Both Labels, Active Bug Assigned, Done Bug.
     */
    @Test
    fun filter_tagBug_showsOnlyBugCards() {
        openFilterPanel()
        toggleTagFilter("Bug")
        applyFilters()

        assertVisibleCards(BUG_CARDS)
    }

    /**
     * Test 5: Filter by Tag = Feature.
     * Cards with Feature label: Active Feature, Active Both Labels.
     */
    @Test
    fun filter_tagFeature_showsOnlyFeatureCards() {
        openFilterPanel()
        toggleTagFilter("Feature")
        applyFilters()

        assertVisibleCards(FEATURE_CARDS)
    }

    /**
     * Test 6: Filter by Tag = Bug + Feature (OR logic).
     * Should show any card that has Bug OR Feature label.
     */
    @Test
    fun filter_tagBugAndFeature_showsCardsWithEitherLabel() {
        openFilterPanel()
        toggleTagFilter("Bug")
        toggleTagFilter("Feature")
        applyFilters()

        assertVisibleCards(BUG_OR_FEATURE_CARDS)
    }

    /**
     * Test 7: Filter by Assigned User.
     * Cards assigned to user: Active Assigned, Active Bug Assigned, Done Assigned.
     */
    @Test
    fun filter_byUser_showsOnlyAssignedCards() {
        openFilterPanel()
        toggleUserFilter(E2ETestConfig.username)
        applyFilters()

        assertVisibleCards(ASSIGNED_CARDS)
    }

    /**
     * Test 8: Combined filter — Status Active + Tag Bug (AND logic).
     * Active cards with Bug label: Active Bug, Active Both Labels, Active Bug Assigned.
     */
    @Test
    fun filter_statusActiveAndTagBug_showsActiveBugCards() {
        openFilterPanel()
        selectStatusFilter("Active")
        toggleTagFilter("Bug")
        applyFilters()

        val expected = listOf(ACTIVE_BUG, ACTIVE_BOTH_LABELS, ACTIVE_BUG_ASSIGNED)
        assertVisibleCards(expected)
    }

    /**
     * Test 9: Filter by Due Date = No due date.
     * All cards except "Active With Due" should be visible.
     */
    @Test
    fun filter_noDueDate_hidesCardWithDueDate() {
        openFilterPanel()
        selectDueDateFilter("No due date")
        applyFilters()

        assertVisibleCards(NO_DUE_DATE_CARDS)
    }

    /**
     * Test 10: Clear all filters restores full view.
     * Apply a filter, clear it, verify all cards visible again.
     */
    @Test
    fun filter_clearAll_restoresAllCards() {
        // Apply a restrictive filter first
        openFilterPanel()
        selectStatusFilter("Completed")
        applyFilters()

        // Only done cards visible
        assertVisibleCards(COMPLETED_CARDS)

        // Clear all filters
        openFilterPanel()
        clearAllFilters()
        applyFilters()

        // All cards should be visible again
        assertVisibleCards(ALL_CARDS)
    }

    /**
     * Test 11: Combined filter — Status Active + User (AND logic).
     * Active cards assigned to user: Active Assigned, Active Bug Assigned.
     */
    @Test
    fun filter_statusActiveAndUser_showsActiveAssignedCards() {
        openFilterPanel()
        selectStatusFilter("Active")
        toggleUserFilter(E2ETestConfig.username)
        applyFilters()

        val expected = listOf(ACTIVE_ASSIGNED, ACTIVE_BUG_ASSIGNED)
        assertVisibleCards(expected)
    }
}
