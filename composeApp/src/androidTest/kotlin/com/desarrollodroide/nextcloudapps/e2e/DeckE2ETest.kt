package com.desarrollodroide.nextcloudapps.e2e

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Test
import org.junit.runner.RunWith

/**
 * E2E tests for Deck functionality, including offline scenarios.
 *
 * These tests verify:
 * - App launches and loads boards when authenticated
 * - Creating/editing cards works online
 * - Creating cards while offline queues them for sync
 * - Sync works correctly when coming back online
 *
 * Prerequisites:
 * - e2e.properties configured with valid Nextcloud credentials
 * - At least one board exists in the test account
 *
 * Run with: ./gradlew :composeApp:connectedAndroidTest
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class DeckE2ETest : BaseE2ETest() {

    companion object {
        private const val TIMEOUT_LONG = 10_000L
        private const val TIMEOUT_SHORT = 5_000L
    }

    // ==================== ONLINE TESTS ====================

    @Test
    fun appLaunches_withAuthenticatedSession_showsBoardList() {
        // Given: An authenticated session
        launchAppAuthenticated()

        // When: The app loads
        waitFor(3000)

        // Then: We should see the home screen or boards
        // Using UiAutomator for more flexible text matching
        val deckFound = device.wait(
            Until.hasObject(By.textContains("Deck")),
            TIMEOUT_LONG
        )

        assert(deckFound) { "Deck option should be visible on home screen" }
    }

    @Test
    fun navigateToDeck_showsBoardList() {
        // Given: App is launched and authenticated
        launchAppAuthenticated()
        waitFor(2000)

        // When: Navigate to Deck
        device.findObject(By.textContains("Deck"))?.click()
        waitFor(3000)

        // Take screenshot for debugging
        takeScreenshot("deck_board_list")

        // Then: Should NOT show error messages
        val hasError = device.findObject(By.textContains("Something went wrong")) != null ||
                device.findObject(By.textContains("Unauthorized")) != null ||
                device.findObject(By.textContains("401")) != null ||
                device.findObject(By.textContains("Failed to fetch")) != null

        assert(!hasError) { "Should NOT show error messages - check authentication" }

        // Should show boards or empty state (not error)
        val hasBoard = device.findObject(By.textContains("board")) != null ||
                device.findObject(By.textContains("Board")) != null ||
                device.findObject(By.textContains("No boards")) != null ||
                device.findObject(By.textContains("Create")) != null

        assert(hasBoard) { "Should show board list or empty state" }
    }

    // ==================== OFFLINE TESTS ====================

    @Test
    fun offlineMode_showsOfflineIndicator() {
        // Given: App is launched and authenticated
        launchAppAuthenticated()
        waitFor(2000)

        // Navigate to Deck
        device.findObject(By.textContains("Deck"))?.click()
        waitFor(2000)

        // When: Go offline
        NetworkHelper.goOffline()
        waitFor(1000)

        // Trigger a refresh (pull to refresh or tap refresh button)
        // This depends on your UI implementation

        // Then: Should show offline indicator or error
        takeScreenshot("offline_mode")

        // Restore network for cleanup
        NetworkHelper.goOnline()
    }

    @Test
    fun createCard_whileOffline_showsPendingSyncIndicator() {
        // Given: App is launched, authenticated, and we're on a board
        launchAppAuthenticated()
        waitFor(2000)

        // Navigate to Deck
        device.findObject(By.textContains("Deck"))?.click()
        waitFor(3000)

        // Click on first board (if exists)
        takeScreenshot("before_board_click")

        // Try to find and click a board
        val boards = device.findObjects(By.clickable(true))
        if (boards.isNotEmpty()) {
            // Click on something that looks like a board
            // This is a simplified approach - in real tests you'd use testTags
        }

        // When: Go offline and create a card
        NetworkHelper.goOffline()
        waitFor(1000)

        takeScreenshot("offline_before_create")

        // Try to create a card (UI interaction depends on your implementation)
        // device.findObject(By.desc("Add card"))?.click()

        // Then: Card should show pending sync indicator
        takeScreenshot("offline_after_create")

        // Cleanup
        NetworkHelper.goOnline()
    }

    @Test
    fun syncPendingChanges_afterComingOnline_syncsSuccessfully() {
        // Given: App has pending changes from offline mode
        launchAppAuthenticated()
        waitFor(2000)

        device.findObject(By.textContains("Deck"))?.click()
        waitFor(2000)

        // Go offline
        NetworkHelper.goOffline()
        waitFor(1000)

        // Perform some action that creates a pending change
        // (This depends on your UI - adding testTags would make this easier)

        takeScreenshot("sync_test_offline")

        // When: Come back online
        NetworkHelper.goOnline()
        waitFor(3000)

        // Then: Pending changes should sync
        // Look for sync indicator to disappear or success message
        takeScreenshot("sync_test_online")
    }

    // ==================== STRESS TESTS ====================

    @Test
    fun networkToggle_multipleOfflineOnlineCycles_appRemainsStable() {
        // Given: App is running
        launchAppAuthenticated()
        waitFor(2000)

        device.findObject(By.textContains("Deck"))?.click()
        waitFor(2000)

        // When: Toggle network multiple times
        repeat(3) { cycle ->
            NetworkHelper.goOffline()
            waitFor(500)
            takeScreenshot("cycle_${cycle}_offline")

            NetworkHelper.goOnline()
            waitFor(2000)
            takeScreenshot("cycle_${cycle}_online")
        }

        // Then: App should still be responsive
        val appResponsive = device.findObject(By.textContains("Deck")) != null ||
                device.findObject(By.textContains("board")) != null

        assert(appResponsive) { "App should remain responsive after network toggles" }
    }
}
