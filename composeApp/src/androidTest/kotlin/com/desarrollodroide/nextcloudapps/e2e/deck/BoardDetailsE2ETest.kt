package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * E2E tests for Board Details (Share, Labels, Activity tabs).
 *
 * These tests use the existing "Welcome to Nextcloud Deck!" board
 * and clean up after themselves to leave data unchanged.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BoardDetailsE2ETest : BaseE2ETest() {

    companion object {
        private const val TIMEOUT = 5_000L
        private const val TEST_BOARD = "Welcome to Nextcloud Deck"
    }

    // ==================== HELPER METHODS ====================

    private fun navigateToDeck() {
        val deckButton = device.wait(Until.findObject(By.textContains("Deck")), TIMEOUT)
        deckButton?.click()
        waitFor(3000)
    }

    private fun openBoard(boardName: String) {
        val board = device.wait(Until.findObject(By.textContains(boardName)), TIMEOUT)
        board?.click()
        waitFor(2000)
    }

    private fun openBoardMenu(boardName: String) {
        waitFor(500)
        val board = device.wait(Until.findObject(By.textContains(boardName)), TIMEOUT)
            ?: throw AssertionError("Could not find board: $boardName")

        val boardBounds = board.visibleBounds
        val allMenuButtons = device.findObjects(By.desc("Board menu"))
        val menuButton = allMenuButtons.firstOrNull { menuBtn ->
            val menuBounds = menuBtn.visibleBounds
            Math.abs(menuBounds.centerY() - boardBounds.centerY()) < 100
        }

        if (menuButton != null) {
            menuButton.click()
        } else {
            board.longClick()
        }
        waitFor(1000)
    }

    private fun clickMenuItem(menuText: String) {
        device.wait(Until.findObject(By.textContains(menuText)), TIMEOUT)?.click()
        waitFor(1000)
    }

    private fun clickTab(tabName: String) {
        // Tabs are identified by content description (icons with no text)
        // Wait for the tab to be available
        val tab = device.wait(Until.findObject(By.desc(tabName)), TIMEOUT)
        if (tab != null) {
            tab.click()
            waitFor(1500) // Wait for tab transition animation
        } else {
            // Fallback: try by text
            val tabByText = device.findObject(By.textContains(tabName))
            if (tabByText != null) {
                tabByText.click()
                waitFor(1500)
            } else {
                takeScreenshot("tab_not_found_$tabName")
                throw AssertionError("Could not find tab: $tabName")
            }
        }
    }

    private fun goBack() {
        device.pressBack()
        waitFor(1000)
    }

    private fun elementExists(text: String): Boolean {
        waitFor(500)
        return device.findObject(By.textContains(text)) != null
    }

    // ==================== SHARE TAB TEST ====================

    /**
     * Test Share tab functionality:
     * 1. Open board details via menu
     * 2. Verify Share tab shows owner
     * 3. Verify "Add user" button exists
     * Note: We don't actually add a user since we'd need another user account
     */
    @Test
    fun shareTab_showsOwnerAndAddButton() {
        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        takeScreenshot("share_01_board_list")

        // Open board details
        openBoardMenu(TEST_BOARD)
        clickMenuItem("Show details")
        waitFor(1500)
        takeScreenshot("share_02_details_opened")

        // Should be on Share tab by default (first tab) - use active waiting
        val hasAddUserButton = device.wait(Until.hasObject(By.textContains("Add user")), 10_000)
        assertTrue("Should show 'Add user' button", hasAddUserButton)
        assertTrue("Should show board owner", elementExists("Board owner"))
        takeScreenshot("share_03_share_tab")

        // Go back
        goBack()
        takeScreenshot("share_04_back_to_list")
    }

    // ==================== LABELS TAB TEST ====================

    /**
     * Test Labels tab functionality:
     * 1. Go to Labels tab
     * 2. Verify Create label button exists
     * 3. Create a new label
     * 4. Verify it appears
     * 5. Delete the label (cleanup)
     *
     * Note: Edit functionality is tested separately as it's less reliable in UI tests
     */
    @Test
    fun labelsTab_createAndDeleteLabel() {
        val testLabelName = "E2E_${System.currentTimeMillis().toString().takeLast(6)}"

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        takeScreenshot("labels_01_board_list")

        // Open board details
        openBoardMenu(TEST_BOARD)
        clickMenuItem("Show details")
        waitFor(1500)

        // Go to Labels tab (second tab - the tag icon)
        clickTab("Labels")
        takeScreenshot("labels_02_labels_tab")

        // Wait for Labels tab content to load
        val hasCreateLabelButton = device.wait(Until.hasObject(By.textContains("Create label")), 10_000)
        takeScreenshot("labels_03_existing_labels")

        if (!hasCreateLabelButton) {
            takeScreenshot("labels_03b_no_create_button")
            throw AssertionError("Should show 'Create label' button (user may lack manage permissions)")
        }

        // ===== CREATE NEW LABEL =====
        device.findObject(By.textContains("Create label"))?.click()
        waitFor(2000)

        // Wait for the EditText to be ready inside the BottomSheet
        val editTextAppeared = device.wait(Until.hasObject(By.clazz("android.widget.EditText")), 10_000)
        takeScreenshot("labels_04_create_dialog")

        if (!editTextAppeared) {
            takeScreenshot("labels_04b_no_edittext")
            throw AssertionError("EditText not found in BottomSheet")
        }

        // Enter label name
        val labelNameField = device.findObject(By.clazz("android.widget.EditText"))
        labelNameField?.click()
        waitFor(500)
        labelNameField?.setText(testLabelName)
        waitFor(500)
        takeScreenshot("labels_05_name_entered")

        // Hide keyboard
        device.pressBack()
        waitFor(500)

        // Click Create button
        val createButton = device.wait(Until.findObject(By.text("Create").enabled(true)), TIMEOUT)
        takeScreenshot("labels_05b_before_create_click")
        createButton?.click() ?: device.findObject(By.text("Save"))?.click()

        waitFor(5000)
        takeScreenshot("labels_06_label_created")

        // Verify label was created
        val labelCreated = device.wait(Until.hasObject(By.textContains(testLabelName)), 15_000)
        takeScreenshot("labels_06b_after_wait")
        assertTrue("New label should appear (looking for: $testLabelName)", labelCreated)

        // ===== DELETE THE LABEL (cleanup) =====
        waitFor(1000)
        val labelRow = device.findObject(By.textContains(testLabelName))
        if (labelRow != null) {
            val labelBounds = labelRow.visibleBounds
            val deleteButtons = device.findObjects(By.desc("Delete"))
            val deleteButton = deleteButtons.firstOrNull { btn ->
                Math.abs(btn.visibleBounds.centerY() - labelBounds.centerY()) < 100
            }
            deleteButton?.click()
            waitFor(1000)
            takeScreenshot("labels_07_delete_confirm")

            // Confirm deletion
            val confirmDeleteButton = device.wait(Until.findObject(By.text("Delete")), TIMEOUT)
            confirmDeleteButton?.click()
            waitFor(8000)
            takeScreenshot("labels_08_label_deleted")
        }

        // Verify label was deleted
        waitFor(2000)
        device.wait(Until.gone(By.textContains(testLabelName)), 10_000)
        takeScreenshot("labels_09_checking_deletion")

        val labelStillExists = elementExists(testLabelName)
        assertTrue("Label should be deleted", !labelStillExists)

        // Go back
        goBack()
        takeScreenshot("labels_10_back_to_list")
    }

    // ==================== ACTIVITY TAB TEST ====================

    /**
     * Test Activity tab functionality:
     * 1. Go to Activity tab
     * 2. Verify activity items are shown
     * This is read-only, no cleanup needed
     */
    @Test
    fun activityTab_showsRecentActivity() {
        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        takeScreenshot("activity_01_board_list")

        // Open board details
        openBoardMenu(TEST_BOARD)
        clickMenuItem("Show details")
        waitFor(1500)

        // Go to Activity tab (third tab - the lightning icon)
        clickTab("Activity")
        waitFor(1500)
        takeScreenshot("activity_02_activity_tab")

        // Verify activity content is shown - use active waiting
        val hasActivity = device.wait(Until.hasObject(By.textContains("created")), 5_000) ||
                         device.wait(Until.hasObject(By.textContains("modified")), 2_000) ||
                         device.wait(Until.hasObject(By.textContains("added")), 2_000) ||
                         device.wait(Until.hasObject(By.textContains("Recent activity")), 2_000)

        assertTrue("Should show activity items", hasActivity)
        takeScreenshot("activity_03_activity_content")

        // Go back
        goBack()
        takeScreenshot("activity_04_back_to_list")
    }

    // ==================== COMBINED TEST ====================

    /**
     * Full board details flow:
     * Tests all three tabs in sequence
     */
    @Test
    fun boardDetails_fullFlow() {
        val testLabelName = "Flow_${System.currentTimeMillis().toString().takeLast(6)}"

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        takeScreenshot("flow_01_board_list")

        // Open board details
        openBoardMenu(TEST_BOARD)
        clickMenuItem("Show details")
        waitFor(1500)
        takeScreenshot("flow_02_details_opened")

        // ===== 1. SHARE TAB =====
        // Wait for Share tab content to load
        val hasAddUserButton = device.wait(Until.hasObject(By.textContains("Add user")), 10_000)
        takeScreenshot("flow_03_share_tab")
        assertTrue("Share tab: Should show Add user", hasAddUserButton)

        // ===== 2. LABELS TAB =====
        clickTab("Labels")
        // Wait for Labels tab content to load (use same pattern as labelsTab test)
        val hasCreateLabelButton = device.wait(Until.hasObject(By.textContains("Create label")), 10_000)
        takeScreenshot("flow_04_labels_tab")
        assertTrue("Labels tab: Should show Create label", hasCreateLabelButton)

        // Create label - opens BottomSheet
        device.findObject(By.textContains("Create label"))?.click()
        waitFor(2000) // Wait for BottomSheet animation

        // Wait for the EditText to be ready
        device.wait(Until.hasObject(By.clazz("android.widget.EditText")), TIMEOUT)

        // Find and fill the label name field
        val labelField = device.findObject(By.clazz("android.widget.EditText"))
        if (labelField != null) {
            labelField.click()
            waitFor(500)
            labelField.setText(testLabelName)
            waitFor(500)
        }

        // Hide keyboard
        device.pressBack()
        waitFor(500)

        // Click Create button
        val createButton = device.wait(Until.findObject(By.text("Create").enabled(true)), TIMEOUT)
        createButton?.click() ?: device.findObject(By.text("Save"))?.click()
        waitFor(5000) // Wait for API call
        takeScreenshot("flow_05_label_created")

        // Verify label was created (longer timeout)
        val labelCreated = device.wait(Until.hasObject(By.textContains(testLabelName)), 15_000)
        assertTrue("Label should be created (looking for: $testLabelName)", labelCreated)

        // Delete label (cleanup)
        waitFor(500)
        val labelRow = device.findObject(By.textContains(testLabelName))
        if (labelRow != null) {
            val labelBounds = labelRow.visibleBounds
            val deleteButtons = device.findObjects(By.desc("Delete"))
            val deleteButton = deleteButtons.firstOrNull { btn ->
                Math.abs(btn.visibleBounds.centerY() - labelBounds.centerY()) < 100
            }
            deleteButton?.click()
            waitFor(1000)
            // Confirm in AlertDialog
            val confirmDelete = device.wait(Until.findObject(By.text("Delete")), TIMEOUT)
            confirmDelete?.click() ?: device.findObject(By.text("Yes"))?.click()
            waitFor(3000) // Wait for API call
        }
        takeScreenshot("flow_06_label_deleted")

        // ===== 3. ACTIVITY TAB =====
        clickTab("Activity")
        // Wait for activity content to load
        waitFor(2000)
        takeScreenshot("flow_07_activity_tab")

        // Check for various activity indicators with active waiting
        val hasActivity = device.wait(Until.hasObject(By.textContains("created")), 5_000) ||
                         device.wait(Until.hasObject(By.textContains("modified")), 2_000) ||
                         device.wait(Until.hasObject(By.textContains("added")), 2_000)
        assertTrue("Activity tab: Should show activity", hasActivity)

        // Go back
        goBack()
        takeScreenshot("flow_08_complete")
    }
}
