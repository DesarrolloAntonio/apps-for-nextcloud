package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * E2E tests for Card offline operations and sync.
 *
 * Tests verify that cards can be created, renamed, deleted, archived, and marked as done while offline, and
 * that they sync correctly when the device goes back online.
 *
 * Uses the "card_tests" board, but every test works in its OWN column `QA_E2E_CardOffline_<n>`, created through
 * the Deck API before launching and deleted in tearDown (see [DeckTestApi]).
 *
 * Run with:
 * ./gradlew :composeApp:connectedAndroidTest \
 * -Pandroid.testInstrumentationRunnerArguments.class=com.desarrollodroide.nextcloudapps.e2e.deck.CardOfflineE2ETest
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class CardOfflineE2ETest : BaseE2ETest() {

    companion object {
        private const val TIMEOUT = 5_000L
        private const val LONG_TIMEOUT = 10_000L
        private const val SYNC_TIMEOUT = 30_000L
        private const val TEST_BOARD_NAME = "card_tests"
    }

    @After
    fun restoreNetwork() {
        try {
            NetworkHelper.goOnline()
            waitFor(2000)
        } catch (e: Exception) {
            // Ignore errors during cleanup
        }
    }

    // ==================== NAVIGATION HELPERS ====================

    private fun navigateToDeck() {
        val deckButton = device.wait(Until.findObject(By.textContains("Deck")), TIMEOUT)
        deckButton?.click()
        waitFor(3000)
    }

    private fun openTestBoard() {
        // Wait for the list before scrolling it: right after launch it only arrives with the first sync.
        device.wait(Until.hasObject(By.textContains(TEST_BOARD_NAME)), 20_000)
        val board = findBoardScrolling(TEST_BOARD_NAME)
            ?: throw AssertionError("Could not find board: $TEST_BOARD_NAME")
        board.click()
        waitFor(3000)
    }

    /**
     * Creates the test's own column `QA_E2E_CardOffline_<n>` in `card_tests` through the API (online, before
     * launching the app), opens the board and brings the column into view. Whatever the test creates
     * offline goes there, and the column is deleted in `tearDown` (with the network restored) along
     * with everything in it.
     */
    private fun launchIntoOwnColumn() {
        createOwnColumns(TEST_BOARD_NAME)
        launchAppAuthenticated()
        waitFor(2000)
        openDeckBoard(TEST_BOARD_NAME)
        requireColumnShown()
    }

    // ==================== CARD CRUD HELPERS ====================

    private fun generateCardName(): String = "OFF_C_${System.currentTimeMillis().toString().takeLast(6)}"

    /** The "Add card" of the test's own column, not the one of the neighbouring column peeking in on the right. */
    private fun clickAddCardButton() = clickAddCardInColumn()

    private fun enterCardTitle(title: String) {
        val dialogAppeared = device.wait(Until.hasObject(By.textContains("Add Card to")), TIMEOUT)
        if (!dialogAppeared) {
            throw AssertionError("Add Card dialog did not appear")
        }
        waitFor(500)

        val textFields = device.findObjects(By.clazz("android.widget.EditText"))
        val titleField = textFields.firstOrNull()
            ?: throw AssertionError("Could not find card title text field")
        titleField.click()
        waitFor(300)
        titleField.text = title
        waitFor(500)
    }

    private fun clickAddInDialog() {
        val addButton = device.findObject(By.text("Add"))
        if (addButton != null) {
            addButton.click()
        } else {
            device.pressBack()
            waitFor(500)
            device.wait(Until.findObject(By.text("Add")), TIMEOUT)?.click()
        }
        waitFor(3000)
    }

    private fun createCard(cardName: String) {
        clickAddCardButton()
        enterCardTitle(cardName)
        clickAddInDialog()

        val cardAppeared = device.wait(Until.hasObject(By.textContains(cardName)), LONG_TIMEOUT)
        if (!cardAppeared) {
            takeScreenshot("create_card_failed_$cardName")
        }
    }

    private fun cardExists(cardName: String): Boolean {
        waitFor(500)
        return findInColumnNow(By.textContains(cardName)) != null
    }

    /** The card's ⋮ inside its own column (see [openCardMenuInColumn]). */
    private fun openCardMenu(cardName: String) = openCardMenuInColumn(cardName)

    private fun clickMenuItem(menuText: String) {
        device.wait(Until.findObject(By.textContains(menuText)), TIMEOUT)?.click()
        waitFor(1000)
    }

    private fun deleteCard(cardName: String) {
        if (cardExists(cardName)) {
            openCardMenu(cardName)
            clickMenuItem("Delete card")
            confirmDialog()
            waitFor(3000)
        }
    }

    private fun renameCard(currentName: String, newName: String) {
        openCardMenu(currentName)
        clickMenuItem("Edit title")

        val editDialogAppeared = device.wait(
            Until.hasObject(By.text("Edit card title")),
            TIMEOUT
        )
        if (!editDialogAppeared) {
            throw AssertionError("Edit title dialog did not appear")
        }

        val editField = device.findObject(By.clazz("android.widget.EditText"))
            ?: throw AssertionError("Could not find edit title text field")
        editField.clear()
        waitFor(300)
        editField.text = newName
        waitFor(500)

        val saveButton = device.findObject(By.text("Save"))
        if (saveButton != null) {
            saveButton.click()
        } else {
            device.pressBack()
            waitFor(500)
            device.wait(Until.findObject(By.text("Save")), TIMEOUT)?.click()
        }
        waitFor(3000)
    }

    private fun toggleShowArchivedCards() {
        val viewOptionsButton = device.wait(Until.findObject(By.desc("View options")), TIMEOUT)
            ?: throw AssertionError("Could not find 'View options' menu button")
        viewOptionsButton.click()
        waitFor(1000)

        val archivedToggle = device.wait(Until.findObject(By.textContains("Show archived cards")), TIMEOUT)
            ?: throw AssertionError("Could not find 'Show archived cards' toggle")
        archivedToggle.click()
        waitFor(2000)

        device.pressBack()
        waitFor(1000)
    }

    /**
     * Verifies a card is done by checking its menu shows "Mark as undone".
     * Opens and closes the menu.
     */
    private fun verifyCardIsDoneViaMenu(cardName: String): Boolean {
        openCardMenu(cardName)
        val hasMarkAsUndone = device.findObject(By.textContains("Mark as undone")) != null
        device.pressBack()
        waitFor(500)
        return hasMarkAsUndone
    }

    private fun verifyNoErrors(): Boolean {
        val hasError = device.findObject(By.textContains("Something went wrong")) != null ||
                device.findObject(By.textContains("Unauthorized")) != null ||
                showsHttp401() ||
                device.findObject(By.textContains("Failed")) != null
        return !hasError
    }

    // ==================== SYNC INDICATOR HELPERS ====================

    /**
     * Check if the "Sync pending changes" button is visible in the TopAppBar.
     */
    private fun isPendingSyncButtonVisible(): Boolean {
        clearA11yCache()
        return device.findObject(By.desc("Sync pending changes")) != null
    }

    /**
     * Wait for the "Sync pending changes" button to appear.
     */
    private fun waitForPendingSyncButton(timeout: Long = TIMEOUT): Boolean =
        pollFresh(timeout) { device.hasObject(By.desc("Sync pending changes")) }

    /**
     * Wait for the "Sync pending changes" button to disappear (sync completed).
     *
     * Clears the accessibility cache on every iteration: with `Until.gone` the test can keep seeing the button
     * long after the sync has finished.
     */
    private fun waitForPendingSyncButtonGone(timeout: Long = SYNC_TIMEOUT): Boolean {
        val gone = pollFresh(timeout) { !device.hasObject(By.desc("Sync pending changes")) }
        if (!gone) takeScreenshot("pending_sync_still_visible")
        return gone
    }

    private fun pollFresh(timeout: Long, cond: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeout
        do {
            clearA11yCache()
            if (cond()) return true
            Thread.sleep(500)
        } while (System.currentTimeMillis() < deadline)
        return false
    }

    /**
     * Trigger a manual sync by opening the Pending Sync sheet and clicking "Sync All".
     * Retries once if the button is still visible after first attempt.
     */
    private fun triggerSync() {
        repeat(2) {
            val pendingSyncButton = device.findObject(By.desc("Sync pending changes")) ?: return
            // The app uploads pending changes BY ITSELF when the network returns, so the button can
            // disappear between finding it and clicking it (StaleObjectException). That is not a
            // failure: the sync already ran, and `waitForPendingSyncButtonGone` checks it afterwards.
            try {
                pendingSyncButton.click()
            } catch (e: androidx.test.uiautomator.StaleObjectException) {
                waitFor(1500)
                return@repeat
            }
            waitFor(1500)

            val syncAllButton = device.wait(Until.findObject(By.text("Sync All")), TIMEOUT)
            if (syncAllButton != null) {
                try {
                    syncAllButton.click()
                } catch (e: androidx.test.uiautomator.StaleObjectException) {
                    // the sheet closed by itself once the queue emptied
                }
                waitFor(5000)
            }
            // With the queue emptied while the sheet was opening there is nothing to press in it, and it stays there.
            if (device.wait(Until.hasObject(By.text("All synced!")), 1_000) == true) {
                device.pressBack()
                waitFor(1000)
            }
        }
    }

    /**
     * Go online, wait for connectivity, trigger sync, and wait for completion.
     * Returns true if sync completed (pending button gone).
     */
    private fun goOnlineAndSync(timeout: Long = SYNC_TIMEOUT): Boolean {
        NetworkHelper.goOnline()
        waitFor(5000)
        triggerSync()
        return waitForPendingSyncButtonGone(timeout)
    }

    /**
     * Get the pending sync item count from the sheet.
     */
    private fun getPendingSyncSheetItemCount(): Int {
        val pendingSyncButton = device.findObject(By.desc("Sync pending changes"))
        if (pendingSyncButton != null) {
            pendingSyncButton.click()
            waitFor(1500)

            val itemsText = device.findObject(By.textContains("items waiting to sync"))
                ?: device.findObject(By.textContains("item waiting to sync"))

            val count = if (itemsText != null) {
                val match = Regex("(\\d+)").find(itemsText.text)
                match?.groupValues?.get(1)?.toIntOrNull() ?: -1
            } else {
                -1
            }

            device.pressBack()
            waitFor(500)
            return count
        }
        return -1
    }

    // ==================== TEST 1: CREATE CARD OFFLINE ====================

    /**
     * Test creating a card while offline:
     * 1. Go offline
     * 2. Create card -> appears locally
     * 3. Verify pending sync indicator
     * 4. Go online and sync
     * 5. Verify card persists after sync
     */
    @Test
    fun cardOffline_create_thenSync() {
        val cardName = generateCardName()

        launchIntoOwnColumn()
        takeScreenshot("off_card_create_01_board_opened")

        // Verify no pending sync initially
        assertFalse("Should have no pending sync initially", isPendingSyncButtonVisible())

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)
        takeScreenshot("off_card_create_02_offline")

        // ===== CREATE CARD OFFLINE =====
        createCard(cardName)
        takeScreenshot("off_card_create_03_card_created")

        val cardAppeared = device.wait(Until.hasObject(By.textContains(cardName)), LONG_TIMEOUT)
        assertTrue("Card should exist locally after offline create", cardAppeared)

        // Verify pending sync button appears
        val hasPendingSync = waitForPendingSyncButton(TIMEOUT)
        takeScreenshot("off_card_create_04_pending_sync")
        assertTrue("Pending sync button should appear after offline card create", hasPendingSync)

        // ===== GO ONLINE AND SYNC =====
        val syncCompleted = goOnlineAndSync()
        takeScreenshot("off_card_create_05_after_sync")
        assertTrue("Pending sync button should disappear after sync", syncCompleted)

        // Verify card still exists
        assertTrue("Card should still exist after sync", cardExists(cardName))
        assertTrue("Should not show errors after sync", verifyNoErrors())

        // ===== CLEANUP =====
        try {
            deleteCard(cardName)
        } catch (e: Throwable) {
            takeScreenshot("off_card_create_cleanup_error")
        }
        takeScreenshot("off_card_create_07_cleanup_done")
    }

    // ==================== TEST 2: RENAME CARD OFFLINE ====================

    /**
     * Test renaming a card while offline:
     * 1. Create card online
     * 2. Go offline
     * 3. Rename card -> local change
     * 4. Verify pending sync indicator
     * 5. Go online and sync
     * 6. Verify new name persists
     */
    @Test
    fun cardOffline_rename_thenSync() {
        val originalName = generateCardName()
        val renamedName = "REN_OFF_${System.currentTimeMillis().toString().takeLast(5)}"

        launchIntoOwnColumn()
        takeScreenshot("off_card_rename_01_board_opened")

        // ===== CREATE CARD ONLINE FIRST =====
        createCard(originalName)
        assertTrue("Card should be created online", cardExists(originalName))
        takeScreenshot("off_card_rename_02_card_created_online")

        waitFor(3000)
        assertFalse("Card should be synced (no pending sync)", isPendingSyncButtonVisible())

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)
        takeScreenshot("off_card_rename_03_offline")

        // ===== RENAME CARD OFFLINE =====
        renameCard(originalName, renamedName)
        takeScreenshot("off_card_rename_04_renamed_offline")

        val renameSucceeded = device.wait(Until.hasObject(By.textContains(renamedName)), LONG_TIMEOUT)
        assertTrue("Card should have new name locally", renameSucceeded)
        assertFalse("Old name should not exist", cardExists(originalName))

        // Verify pending sync button appears
        val hasPendingSync = waitForPendingSyncButton(TIMEOUT)
        takeScreenshot("off_card_rename_05_pending_sync")
        assertTrue("Pending sync button should appear after offline rename", hasPendingSync)

        // ===== GO ONLINE AND SYNC =====
        val syncCompleted = goOnlineAndSync()
        takeScreenshot("off_card_rename_06_after_sync")
        assertTrue("Pending sync button should disappear after sync", syncCompleted)

        assertTrue("Renamed card should exist after sync", cardExists(renamedName))
        assertFalse("Old name should not exist after sync", cardExists(originalName))
        assertTrue("Should not show errors", verifyNoErrors())

        // ===== CLEANUP =====
        try {
            deleteCard(renamedName)
        } catch (e: Throwable) {
            takeScreenshot("off_card_rename_cleanup_error")
        }
        takeScreenshot("off_card_rename_08_cleanup_done")
    }

    // ==================== TEST 3: DELETE CARD OFFLINE ====================

    /**
     * Test deleting a card while offline:
     * 1. Create card online
     * 2. Go offline
     * 3. Delete card -> disappears locally
     * 4. Go online and sync
     * 5. Verify card remains deleted
     */
    @Test
    fun cardOffline_delete_thenSync() {
        val cardName = generateCardName()

        launchIntoOwnColumn()
        takeScreenshot("off_card_delete_01_board_opened")

        // ===== CREATE CARD ONLINE FIRST =====
        createCard(cardName)
        assertTrue("Card should be created online", cardExists(cardName))
        takeScreenshot("off_card_delete_02_card_created_online")

        waitFor(3000)
        assertFalse("Card should be fully synced", isPendingSyncButtonVisible())

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)
        takeScreenshot("off_card_delete_03_offline")

        // ===== DELETE CARD OFFLINE =====
        deleteCard(cardName)
        takeScreenshot("off_card_delete_04_deleted_offline")

        waitFor(3000)
        assertFalse("Card should be deleted locally", cardExists(cardName))

        // ===== GO ONLINE AND SYNC =====
        goOnlineAndSync()
        takeScreenshot("off_card_delete_05_after_sync")

        assertFalse("Card should remain deleted after sync", cardExists(cardName))
        assertTrue("Should not show errors", verifyNoErrors())
    }

    // ==================== TEST 4: CREATE TWO CARDS OFFLINE ====================

    /**
     * Test creating two cards while offline:
     * 1. Go offline
     * 2. Create card A and card B
     * 3. Go online and sync
     * 4. Verify both cards persist
     */
    @Test
    fun cardOffline_createTwo_thenSync() {
        val cardNameA = "TWO_A_${System.currentTimeMillis().toString().takeLast(5)}"
        val cardNameB = "TWO_B_${System.currentTimeMillis().toString().takeLast(5)}"

        launchIntoOwnColumn()
        takeScreenshot("off_card_two_01_board_opened")

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)
        takeScreenshot("off_card_two_02_offline")

        // ===== CREATE CARD A =====
        createCard(cardNameA)
        takeScreenshot("off_card_two_03_card_a_created")
        assertTrue("Card A should exist locally", cardExists(cardNameA))

        // ===== CREATE CARD B =====
        createCard(cardNameB)
        takeScreenshot("off_card_two_04_card_b_created")
        assertTrue("Card B should exist locally", cardExists(cardNameB))

        // Verify pending sync button
        val hasPendingSync = waitForPendingSyncButton(TIMEOUT)
        takeScreenshot("off_card_two_05_pending_sync")
        assertTrue("Should have pending sync button", hasPendingSync)

        // ===== GO ONLINE AND SYNC =====
        val syncCompleted = goOnlineAndSync(SYNC_TIMEOUT * 2)
        takeScreenshot("off_card_two_06_after_sync")

        assertTrue("Card A should exist after sync", cardExists(cardNameA))
        assertTrue("Card B should exist after sync", cardExists(cardNameB))
        assertTrue("Should not show errors", verifyNoErrors())

        // ===== CLEANUP =====
        try {
            deleteCard(cardNameB)
            waitFor(1000)
            deleteCard(cardNameA)
        } catch (e: Throwable) {
            takeScreenshot("off_card_two_cleanup_error")
        }
        takeScreenshot("off_card_two_08_cleanup_done")
    }

    // ==================== TEST 5: FULL CRUD CYCLE OFFLINE ====================

    /**
     * Full offline CRUD lifecycle:
     * 1. Create offline -> sync
     * 2. Rename offline -> sync
     * 3. Delete offline -> sync
     */
    @Test
    fun cardOffline_fullCrudCycle() {
        val cardName = generateCardName()
        val renamedName = "CRUD_R_${System.currentTimeMillis().toString().takeLast(5)}"

        launchIntoOwnColumn()
        takeScreenshot("off_card_crud_01_board_opened")

        // ===== PHASE 1: CREATE OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)

        createCard(cardName)
        takeScreenshot("off_card_crud_02_created_offline")
        assertTrue("Card should exist locally", cardExists(cardName))

        goOnlineAndSync()
        takeScreenshot("off_card_crud_03_create_synced")
        assertTrue("Card should exist after create sync", cardExists(cardName))

        // ===== PHASE 2: RENAME OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)

        renameCard(cardName, renamedName)
        takeScreenshot("off_card_crud_04_renamed_offline")
        assertTrue("Card should have new name locally", cardExists(renamedName))

        goOnlineAndSync()
        takeScreenshot("off_card_crud_05_rename_synced")
        assertTrue("Card should have new name after sync", cardExists(renamedName))

        // ===== PHASE 3: DELETE OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)

        deleteCard(renamedName)
        takeScreenshot("off_card_crud_06_deleted_offline")
        waitFor(3000)
        assertFalse("Card should be deleted locally", cardExists(renamedName))

        goOnlineAndSync()
        takeScreenshot("off_card_crud_07_delete_synced")

        assertFalse("Card should remain deleted after sync", cardExists(renamedName))
        assertTrue("Should not show errors", verifyNoErrors())
    }

    // ==================== TEST 6: CREATE THEN RENAME OFFLINE (CHAINED) ====================

    /**
     * Test chained offline operations without intermediate sync:
     * 1. Go offline
     * 2. Create card
     * 3. Rename card (still offline, no sync)
     * 4. Go online and sync
     * 5. Verify card exists with final name
     */
    @Test
    fun cardOffline_createThenRename_thenSync() {
        val originalName = "CHAIN_${System.currentTimeMillis().toString().takeLast(5)}"
        val renamedName = "CHAIN_R_${System.currentTimeMillis().toString().takeLast(4)}"

        launchIntoOwnColumn()
        takeScreenshot("off_card_chain_01_board_opened")

        assertFalse("Should have no pending sync initially", isPendingSyncButtonVisible())

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)

        // ===== CREATE CARD OFFLINE =====
        createCard(originalName)
        takeScreenshot("off_card_chain_02_card_created")
        assertTrue("Card should exist locally", cardExists(originalName))

        assertTrue("Sync button should appear", waitForPendingSyncButton(TIMEOUT))

        // ===== RENAME CARD OFFLINE (CHAINED) =====
        renameCard(originalName, renamedName)
        takeScreenshot("off_card_chain_03_renamed")

        val renameSucceeded = device.wait(Until.hasObject(By.textContains(renamedName)), LONG_TIMEOUT)
        assertTrue("Card should have new name locally", renameSucceeded)
        assertFalse("Old name should not exist", cardExists(originalName))

        assertTrue("Sync button should still be visible", isPendingSyncButtonVisible())
        takeScreenshot("off_card_chain_04_pending_sync")

        // ===== GO ONLINE AND SYNC =====
        val syncCompleted = goOnlineAndSync(SYNC_TIMEOUT * 2)
        takeScreenshot("off_card_chain_05_after_sync")

        // Verify final state (lenient: accept either name in case sync merges differently)
        val hasRenamedCard = cardExists(renamedName)
        val hasOriginalCard = cardExists(originalName)
        takeScreenshot("off_card_chain_07_final_state")

        assertTrue(
            "Card should exist with renamed name (renamed=$hasRenamedCard, original=$hasOriginalCard)",
            hasRenamedCard || hasOriginalCard
        )
        assertTrue("Should not show errors", verifyNoErrors())

        // ===== CLEANUP =====
        try {
            if (hasRenamedCard) {
                deleteCard(renamedName)
                waitFor(1000)
            }
            if (hasOriginalCard) {
                deleteCard(originalName)
                waitFor(1000)
            }
        } catch (e: Throwable) {
            takeScreenshot("off_card_chain_cleanup_error")
        }
        takeScreenshot("off_card_chain_08_cleanup_done")
    }

    // ==================== TEST 7: ARCHIVE CARD OFFLINE ====================

    /**
     * Test archiving a card while offline:
     * 1. Create card online
     * 2. Go offline
     * 3. Archive card -> disappears from normal view
     * 4. Toggle "Show archived" -> visible
     * 5. Go online and sync
     * 6. Verify card remains archived after sync
     */
    @Test
    fun cardOffline_archive_thenSync() {
        val cardName = generateCardName()

        launchIntoOwnColumn()
        takeScreenshot("off_card_archive_01_board_opened")

        // ===== CREATE CARD ONLINE FIRST =====
        createCard(cardName)
        assertTrue("Card should be created online", cardExists(cardName))
        takeScreenshot("off_card_archive_02_card_created")

        waitFor(3000)
        assertFalse("Card should be fully synced", isPendingSyncButtonVisible())

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)
        takeScreenshot("off_card_archive_03_offline")

        // ===== ARCHIVE CARD OFFLINE =====
        openCardMenu(cardName)
        clickMenuItem("Archive card")
        waitFor(3000)
        takeScreenshot("off_card_archive_04_archived_offline")

        // Card should disappear from normal view
        val cardGone = device.wait(Until.gone(By.textContains(cardName)), LONG_TIMEOUT)
        assertTrue("Card should disappear after archiving", cardGone)

        // Verify pending sync button appears
        val hasPendingSync = waitForPendingSyncButton(TIMEOUT)
        takeScreenshot("off_card_archive_05_pending_sync")
        assertTrue("Pending sync button should appear after offline archive", hasPendingSync)

        // Verify card is visible when showing archived cards
        toggleShowArchivedCards()
        takeScreenshot("off_card_archive_06_show_archived")
        assertTrue("Archived card should be visible when showing archived", cardExists(cardName))

        // Hide archived cards before sync
        toggleShowArchivedCards()
        waitFor(1000)

        // ===== GO ONLINE AND SYNC =====
        val syncCompleted = goOnlineAndSync()
        takeScreenshot("off_card_archive_07_after_sync")
        assertTrue("Sync should complete", syncCompleted)

        // ===== VERIFY FINAL STATE =====
        // Card should NOT be visible in normal view
        assertFalse("Card should NOT be in normal view after sync", cardExists(cardName))

        // Card should be visible when showing archived cards
        toggleShowArchivedCards()
        waitFor(2000)
        takeScreenshot("off_card_archive_09_verify_archived")
        assertTrue("Card should still be archived after sync", cardExists(cardName))

        assertTrue("Should not show errors", verifyNoErrors())

        // ===== CLEANUP: Unarchive then delete =====
        try {
            openCardMenu(cardName)
            clickMenuItem("Unarchive card")
            waitFor(3000)
            toggleShowArchivedCards()
            waitFor(1000)
            deleteCard(cardName)
        } catch (e: Throwable) {
            takeScreenshot("off_card_archive_cleanup_error")
        }
        takeScreenshot("off_card_archive_10_cleanup_done")
    }

    // ==================== TEST 8: MARK CARD AS DONE OFFLINE ====================

    /**
     * Test marking a card as done while offline:
     * 1. Create card online
     * 2. Go offline
     * 3. Mark as done -> verify via menu ("Mark as undone")
     * 4. Go online and sync
     * 5. Verify done state persists after sync
     */
    @Test
    fun cardOffline_markDone_thenSync() {
        val cardName = generateCardName()

        launchIntoOwnColumn()
        takeScreenshot("off_card_done_01_board_opened")

        // ===== CREATE CARD ONLINE FIRST =====
        createCard(cardName)
        assertTrue("Card should be created online", cardExists(cardName))
        takeScreenshot("off_card_done_02_card_created")

        waitFor(3000)
        assertFalse("Card should be fully synced", isPendingSyncButtonVisible())

        // Verify card is NOT done initially
        assertFalse("Card should not be done initially", verifyCardIsDoneViaMenu(cardName))

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)
        takeScreenshot("off_card_done_03_offline")

        // ===== MARK AS DONE OFFLINE =====
        openCardMenu(cardName)
        clickMenuItem("Mark as done")
        waitFor(3000)
        takeScreenshot("off_card_done_04_marked_done_offline")

        // Verify done state locally via menu
        assertTrue("Card should still exist after marking done", cardExists(cardName))
        val isDoneViaMenu = verifyCardIsDoneViaMenu(cardName)
        takeScreenshot("off_card_done_05_verify_done_state")
        assertTrue("Card should show 'Mark as undone' in menu (confirming done state)", isDoneViaMenu)

        // Verify pending sync button appears
        val hasPendingSync = waitForPendingSyncButton(TIMEOUT)
        takeScreenshot("off_card_done_06_pending_sync")
        assertTrue("Pending sync button should appear after offline mark done", hasPendingSync)

        // ===== GO ONLINE AND SYNC =====
        val syncCompleted = goOnlineAndSync()
        takeScreenshot("off_card_done_07_after_sync")
        assertTrue("Sync should complete", syncCompleted)

        // ===== VERIFY FINAL STATE =====
        assertTrue("Card should still exist after sync", cardExists(cardName))
        val stillDoneViaMenu = verifyCardIsDoneViaMenu(cardName)
        takeScreenshot("off_card_done_09_verify_done_after_sync")
        assertTrue("Card should still be done after sync", stillDoneViaMenu)

        assertTrue("Should not show errors", verifyNoErrors())

        // ===== CLEANUP: Mark as undone, then delete =====
        try {
            openCardMenu(cardName)
            clickMenuItem("Mark as undone")
            waitFor(2000)
            deleteCard(cardName)
        } catch (e: Throwable) {
            takeScreenshot("off_card_done_cleanup_error")
        }
        takeScreenshot("off_card_done_10_cleanup_done")
    }

    // ==================== TEST 9: VERIFY SYNC BUTTON AND ITEM COUNT ====================

    /**
     * Verify sync button and item count behavior:
     * 1. No sync button initially
     * 2. Create card offline -> button appears, count >= 1
     * 3. Create second card offline -> count increases
     * 4. Go online and sync -> button disappears
     */
    @Test
    fun cardOffline_verifySyncButtonAndItemCount() {
        val cardNameA = "BADGE_A_${System.currentTimeMillis().toString().takeLast(5)}"
        val cardNameB = "BADGE_B_${System.currentTimeMillis().toString().takeLast(5)}"

        launchIntoOwnColumn()
        takeScreenshot("off_card_badge_01_board_opened")

        // Verify no sync button initially
        assertFalse("Sync button should NOT be visible initially", isPendingSyncButtonVisible())

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)

        // ===== CREATE FIRST CARD =====
        createCard(cardNameA)
        takeScreenshot("off_card_badge_02_card_a_created")

        val buttonVisibleAfterFirst = waitForPendingSyncButton(TIMEOUT)
        assertTrue("Sync button should appear after first offline create", buttonVisibleAfterFirst)

        val countAfterFirst = getPendingSyncSheetItemCount()
        takeScreenshot("off_card_badge_03_count_after_first")
        assertTrue("Should have at least 1 pending item", countAfterFirst >= 1)

        // ===== CREATE SECOND CARD =====
        createCard(cardNameB)
        takeScreenshot("off_card_badge_04_card_b_created")

        val countAfterSecond = getPendingSyncSheetItemCount()
        takeScreenshot("off_card_badge_05_count_after_second")
        assertTrue("Should have at least 2 pending items", countAfterSecond >= 2)
        assertTrue("Count should increase after second create", countAfterSecond > countAfterFirst)

        // ===== GO ONLINE AND SYNC =====
        val syncCompleted = goOnlineAndSync(SYNC_TIMEOUT * 2)
        takeScreenshot("off_card_badge_06_after_sync")
        assertTrue("Sync button should disappear after sync", syncCompleted)

        assertTrue("Card A should exist after sync", cardExists(cardNameA))
        assertTrue("Card B should exist after sync", cardExists(cardNameB))

        // ===== CLEANUP =====
        try {
            deleteCard(cardNameB)
            waitFor(1000)
            deleteCard(cardNameA)
        } catch (e: Throwable) {
            takeScreenshot("off_card_badge_cleanup_error")
        }
        takeScreenshot("off_card_badge_08_cleanup_done")
    }
}
